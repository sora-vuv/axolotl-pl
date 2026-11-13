"""Exercise a loopback JDK HTTP server through an independent HTTP client."""
from concurrent.futures import ThreadPoolExecutor
import http.client
import json
import re
import subprocess
import threading
import time


def verify_http(argv, root):
    records = []
    lock = threading.Lock()
    stdout_path, stderr_path = root/'server.stdout', root/'server.stderr'
    with stdout_path.open('w') as stdout, stderr_path.open('w') as stderr:
        process = subprocess.Popen(argv, stdin=subprocess.PIPE, stdout=stdout, stderr=stderr, text=True)
        try:
            deadline = time.monotonic() + 20
            while True:
                line = stdout_path.read_text()
                if '\n' in line:
                    break
                assert process.poll() is None, f'server exited: see {stderr_path}'
                assert time.monotonic() < deadline, 'server startup timed out'
                time.sleep(0.02)
            match = re.fullmatch(r'PORT ([0-9]+)\n', line)
            assert match, line
            port = int(match[1])
            assert 0 < port < 65536, port

            def request(method, path, expected_status, expected_body=None):
                connection = http.client.HTTPConnection('127.0.0.1', port, timeout=10)
                try:
                    connection.request(method, path)
                    response = connection.getresponse()
                    body = response.read()
                    headers = dict(response.getheaders())
                    normalized = {k.lower(): v for k, v in headers.items()}
                    record = dict(method=method, path=path, status=response.status,
                                  body=body.decode('utf-8'), headers=headers)
                    with lock:
                        records.append(record)
                    assert response.status == expected_status, record
                    assert normalized.get('x-virtual-thread') == 'true', record
                    assert normalized.get('content-type') == 'text/plain; charset=utf-8', record
                    assert int(normalized['content-length']) == len(body), record
                    if expected_body is not None:
                        assert record['body'] == expected_body, record
                    if expected_status == 405:
                        assert normalized.get('allow') == 'GET, POST, DELETE', record
                    return record['body']
                finally:
                    connection.close()

            request('GET', '/counters/missing', 404, 'missing\n')
            request('DELETE', '/counters/missing', 404, 'missing\n')
            request('POST', '/counters/basic', 200, '1\n')
            request('POST', '/counters/basic', 200, '2\n')
            request('GET', '/counters/basic?ignored=yes', 200, '2\n')
            request('DELETE', '/counters/basic', 200, 'deleted\n')
            request('GET', '/counters/basic', 404, 'missing\n')
            request('POST', '/counters/basic', 200, '1\n')
            request('PUT', '/counters/basic', 405, 'method not allowed\n')
            request('PATCH', '/counters/basic', 405, 'method not allowed\n')
            request('GET', '/counters/basic', 200, '1\n')
            for path in ('/counters/', '/counters/a/b', '/counters/a%2Fb',
                         '/counters/%D0%BA', '/counters/' + 'a' * 33):
                request('POST', path, 400, 'invalid key\n')
            request('GET', '/other', 404, 'not found\n')
            request('POST', '/counters/' + 'a' * 32, 200, '1\n')

            # A fresh counter must produce each number once despite racing initialization.
            with ThreadPoolExecutor(max_workers=32) as pool:
                values = list(pool.map(lambda _: int(request('POST', '/counters/hot', 200)), range(160)))
            assert sorted(values) == list(range(1, 161)), values
            request('GET', '/counters/hot', 200, '160\n')

            def independent(index):
                path = '/counters/key_' + str(index)
                request('POST', path, 200, '1\n')
                request('POST', path, 200, '2\n')
                request('GET', path, 200, '2\n')
                request('DELETE', path, 200, 'deleted\n')
                request('GET', path, 404, 'missing\n')

            with ThreadPoolExecutor(max_workers=16) as pool:
                list(pool.map(independent, range(32)))
            request('GET', '/counters/hot', 200, '160\n')
            process.communicate('stop\n', timeout=15)
            assert process.returncode == 0, process.returncode
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=5)
            (root/'requests.json').write_text(json.dumps(records, indent=2) + '\n')
    assert stderr_path.read_text() == '', stderr_path.read_text()
    assert stdout_path.read_text() == line, stdout_path.read_text()
    return dict(requests=len(records), racing_increments=160, independent_keys=32,
                virtual_threads=True, clean_shutdown=True,
                oracle='Python HTTP client; exact counter sequence and response contracts')
