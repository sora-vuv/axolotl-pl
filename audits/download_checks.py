"""Verify the JDK HTTP client against a controlled loopback HTTP/1.1 server."""
import csv
import gzip
import io
import json
import random
import socket
import threading
import time
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import zlib


def verify_downloads(run, data):
    rng = random.Random(82)
    payloads = {'/empty': b'', '/text': 'hello café λ\n'.encode(), '/binary': rng.randbytes(65537),
                '/boundary': b'x' * 1048576, '/large': b'x' * 1048577,
                '/chunked': rng.randbytes(262145), '/utf8/λ': 'path λ\n'.encode(),
                '/not-found': b'not found\n', '/gzip': gzip.compress(b'gzip-data\n' * 10000, mtime=0)}
    lock = threading.Lock()
    records = []
    state = {'connections': 0, 'parallel_cycles': 0}
    barrier = threading.Barrier(4)

    class Server(ThreadingHTTPServer):
        daemon_threads = True

        def process_request_thread(self, request, address):
            with lock:
                state['connections'] += 1
            try:
                super().process_request_thread(request, address)
            finally:
                with lock:
                    state['connections'] -= 1

    class Handler(BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'

        def log_message(self, *_):
            pass

        def do_HEAD(self):
            self.serve()

        def do_GET(self):
            self.serve()

        def serve(self):
            path = urllib.parse.unquote(urllib.parse.urlsplit(self.path).path)
            record = {'method': self.command, 'path': path}
            try:
                status = 404 if path == '/not-found' else 200
                body = payloads.get(path, b'')
                if path.startswith('/parallel/'):
                    if barrier.wait(timeout=4) == 0:
                        with lock:
                            state['parallel_cycles'] += 1
                    body = path.encode()
                if path == '/slow':
                    time.sleep(1.5)  # Delayed headers, longer than this job's request timeout.
                    body = b'late'
                if path == '/slow-body':
                    body = b'prefix-tail'
                if path == '/bad-length':
                    body = b'short'
                if path == '/redirect':
                    status = 302
                self.send_response(status)
                if path == '/redirect':
                    self.send_header('Location', '/binary')
                if path == '/gzip':
                    self.send_header('Content-Encoding', 'gzip')
                if path == '/chunked':
                    self.send_header('Transfer-Encoding', 'chunked')
                else:
                    self.send_header('Content-Length', str(len(body) + (7 if path == '/bad-length' else 0)))
                if path == '/bad-length':
                    self.send_header('Connection', 'close')
                    self.close_connection = True
                self.end_headers()
                if self.command != 'HEAD':
                    if path == '/chunked':
                        for offset in range(0, len(body), 8193):
                            chunk = body[offset:offset + 8193]
                            self.wfile.write(f'{len(chunk):x}\r\n'.encode() + chunk + b'\r\n')
                        self.wfile.write(b'0\r\n\r\n')
                    elif path == '/slow-body':
                        self.wfile.write(body[:6])
                        self.wfile.flush()
                        time.sleep(1.5)
                        self.wfile.write(body[6:])
                    else:
                        self.wfile.write(body)
                self.wfile.flush()
                record['status'] = status
            except (BrokenPipeError, ConnectionResetError) as error:
                record['closed_by_client'] = type(error).__name__
            except Exception as error:
                record['unexpected_error'] = repr(error)
                self.close_connection = True
            finally:
                with lock:
                    records.append(record)

    server = Server(('127.0.0.1', 0), Handler)
    thread = threading.Thread(target=lambda: server.serve_forever(poll_interval=0.05), daemon=True)
    thread.start()
    # A bound, non-listening socket reserves an unreachable local port without a reuse race.
    refused = socket.socket()
    refused.bind(('127.0.0.1', 0))
    base = f'http://127.0.0.1:{server.server_port}'
    expected_batches = []

    def ok(path, method='GET'):
        body = payloads['/binary' if path == '/redirect' else urllib.parse.unquote(path)]
        if method == 'HEAD':
            body = b''
        return {'status': 'http-404' if path == '/not-found' else 'http-200', 'bytes': str(len(body)),
                'crc32': str(zlib.crc32(body)), 'encoding': 'gzip' if path == '/gzip' else 'identity', 'virtual': 'true'}

    def error(code):
        return {'status': code, 'bytes': '0', 'crc32': '0', 'encoding': 'none', 'virtual': 'false'}

    def normal(path, method='GET'):
        return f'{method}|5000|{base}{path}', ok(path, method)

    jobs = [normal(p) for p in ('/empty', '/text', '/binary', '/boundary', '/chunked', '/gzip',
                                '/not-found', '/redirect', '/utf8/%CE%BB')]
    jobs.append(normal('/text', 'HEAD'))
    jobs += [(f'GET|5000|{base}/large', error('body-limit')),
             (f'GET|5000|{base}/bad-length', error('read-error')),
             (f'GET|200|{base}/slow', error('timeout')),
             (f'GET|200|{base}/slow-body', error('body-timeout')),
             (f'GET|5000|http://127.0.0.1:{refused.getsockname()[1]}/', error('request-failed')),
             ('GET|5000|not a uri', error('invalid-request')),
             ('GET|5000|ftp://127.0.0.1/', error('invalid-request')),
             ('broken', error('invalid-job')),
             (f'PUT|5000|{base}/text', error('invalid-job')),
             (f'GET|NaN|{base}/text', error('invalid-job')),
             (f'GET|99|{base}/text', error('invalid-job'))]
    parallel = [(f'GET|5000|{base}/parallel/{i}',
                 {'status': 'http-200', 'bytes': str(len(f'/parallel/{i}'.encode())),
                  'crc32': str(zlib.crc32(f'/parallel/{i}'.encode())), 'encoding': 'identity', 'virtual': 'true'})
                for i in range(4)]
    try:
        for batch in range(3):
            rest = list(jobs)
            rng.shuffle(rest)
            ordered = parallel + rest
            fixture = data / f'jobs-{batch}.txt'
            fixture.write_text(''.join(line + '\n' for line, _ in ordered))
            wanted = [dict(index=str(i), **row) for i, (_, row) in enumerate(ordered, 1)]
            actual = list(csv.DictReader(io.StringIO(run(fixture))))
            assert actual == wanted, (batch, actual, wanted)
            expected_batches.append(wanted)
            deadline = time.monotonic() + 5
            while True:
                with lock:
                    connected = state['connections']
                if connected == 0:
                    break
                assert time.monotonic() < deadline, f'client left {connected} server connections open'
                time.sleep(0.02)
        empty = data / 'empty.txt'
        empty.write_text('')
        assert run(empty) == 'index,status,bytes,crc32,encoding,virtual\n'
        assert run(data / 'missing.txt') == 'error: cannot read jobs\n'
        assert run() == 'usage: Downloads <jobs.txt>\n'
        assert run(empty, 'extra') == 'usage: Downloads <jobs.txt>\n'
        with lock:
            assert state['parallel_cycles'] == 3, state
            assert not any('unexpected_error' in row for row in records), records
        (data / 'expected.json').write_text(json.dumps(expected_batches, indent=2) + '\n')
        return {'seed': 82, 'batches': 3, 'jobs_per_batch': len(parallel) + len(jobs),
                'parallel_quartets': state['parallel_cycles'], 'closed_connections': True,
                'header_and_body_timeouts': True, 'raw_gzip': True, 'virtual_body_readers': True,
                'oracle': 'Python fixture bytes and zlib.crc32; four-party server barrier; connection lifecycle'}
    finally:
        refused.close()
        server.shutdown()
        server.server_close()
        thread.join(timeout=5)
        (data / 'server-records.json').write_text(json.dumps(records, indent=2) + '\n')
        assert not thread.is_alive(), 'HTTP server did not stop'
