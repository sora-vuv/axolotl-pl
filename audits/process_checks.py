"""Check bounded JDK children, binary pipes, timeout cleanup and ordered reports."""
import csv
import hashlib
import io
import json
import os
import signal
import subprocess
import zlib


CHILD = '''package audit;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
public final class Child {
    private static void write(PrintStream target, int size, boolean inverted) {
        byte[] buffer = new byte[8192];
        for (int base = 0; base < size; base += buffer.length) {
            int count = Math.min(buffer.length, size - base);
            for (int i = 0; i < count; i++) {
                int value = (base + i) % 251;
                buffer[i] = (byte) (inverted ? 255 - value : value);
            }
            target.write(buffer, 0, count);
        }
        target.flush();
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !args[2].equals("argument with spaces λ")) {
            System.err.println("bad arguments"); System.exit(90);
        }
        String mode = args[0];
        int size = Integer.parseInt(args[1]);
        switch (mode) {
            case "sleep" -> Thread.sleep(60000);
            case "echo" -> {
                System.out.write(System.in.readAllBytes());
                System.out.flush();
                System.err.write(args[2].getBytes(StandardCharsets.UTF_8));
                System.err.flush();
            }
            case "stdout" -> write(System.out, size, false);
            case "stderr" -> write(System.err, size, true);
            case "both", "fail" -> {
                write(System.out, size, false);
                write(System.err, size, true);
                if (mode.equals("fail")) System.exit(7);
            }
            default -> System.exit(91);
        }
    }
}
'''


def verify_processes(argv, java, javac, data, execute, commands):
    assert os.name == 'posix', 'Process audit requires POSIX process groups'
    source = data/'Child.java'
    source.write_text(CHILD, encoding='utf-8')
    classes = data/'child classes λ'
    classes.mkdir()
    execute([javac, '--release', '21', '-encoding', 'UTF-8', '-d', classes, source], data/'child-build.log')
    count = 0

    def run(*args):
        nonlocal count
        count += 1
        command = list(map(str, [*argv, *args]))
        commands.append(command)
        process = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                   text=True, encoding='utf-8', start_new_session=True)
        try:
            try:
                out, err = process.communicate(timeout=30)
            except subprocess.TimeoutExpired:
                try:
                    os.killpg(process.pid, signal.SIGKILL)
                except ProcessLookupError:
                    pass
                out, err = process.communicate(timeout=5)
                raise AssertionError('Process audit timed out')
            finally:
                if 'out' in locals():
                    (data/f'parent-{count}.log').write_text(out + err, encoding='utf-8')
            assert process.returncode == 0, (process.returncode, out, err)
            assert err == '', err
            # The parent has been waited for. Any member left in its private group is a leaked child.
            try:
                os.killpg(process.pid, 0)
            except ProcessLookupError:
                pass
            else:
                raise AssertionError('A child survived its parent')
            return out
        finally:
            try:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
            try:
                process.wait(timeout=5)
            finally:
                process.stdout.close()
                process.stderr.close()

    jobs = ['stdout|0|5000', 'stdout|1|5000', 'stderr|8193|5000', 'both|1048576|5000',
            'fail|262145|5000', 'echo|0|5000', 'echo|50000|5000',
            'sleep|0|500', 'sleep|262144|800', 'missing|0|5000',
            'unknown|1|5000', 'stdout|-1|5000', 'stdout|1048577|5000',
            'stdout|oops|5000', 'stdout|1|99', 'wrong fields']
    fixture = data/'jobs.txt'
    fixture.write_text('\n'.join(jobs) + '\n')
    expected = []
    for index, line in enumerate(jobs, 1):
        status, code, out, err = 'invalid-task', -1, b'', b''
        parts = line.split('|')
        if len(parts) == 3:
            mode, raw_size, raw_timeout = parts
            try:
                size, timeout = int(raw_size), int(raw_timeout)
            except ValueError:
                size, timeout = -1, -1
            if mode in ['stdout', 'stderr', 'both', 'fail', 'echo', 'sleep', 'missing'] and 0 <= size <= 1048576 and 100 <= timeout <= 10000:
                status = 'start-error' if mode == 'missing' else 'timeout' if mode == 'sleep' else 'exit' if mode == 'fail' else 'ok'
                code = 7 if mode == 'fail' else -1 if mode in ['sleep', 'missing'] else 0
                if mode in ['stdout', 'both', 'fail']:
                    out = (bytes(range(251)) * (size//251 + 1))[:size]
                if mode in ['stderr', 'both', 'fail']:
                    err = (bytes(255-v for v in range(251)) * (size//251 + 1))[:size]
                if mode == 'echo':
                    out, err = ('in-λ-' * size).encode(), 'argument with spaces λ'.encode()
        expected.append(dict(index=str(index), status=status, exit=str(code), stdoutBytes=str(len(out)),
                             stdoutCrc=str(zlib.crc32(out)), stderrBytes=str(len(err)), stderrCrc=str(zlib.crc32(err)),
                             virtual=str(status in ['ok', 'exit', 'timeout']).lower()))
    pids = []
    for _ in range(3):
        rows = list(csv.DictReader(io.StringIO(run(java, classes, fixture))))
        assert len(rows) == len(expected), rows
        for row, wanted in zip(rows, expected):
            pid = int(row.pop('pid'))
            assert row == wanted, (row, wanted)
            if wanted['virtual'] == 'true':
                assert pid > 0, pid
                pids.append(pid)
            else:
                assert pid == -1, pid
    assert run() == 'usage: Processes <java> <child-classes> <jobs.txt>\n'
    assert run(java, classes, data/'missing.txt') == 'error: cannot read jobs\n'
    (data/'invalid-utf8.txt').write_bytes(b'\xff')
    assert run(java, classes, data/'invalid-utf8.txt') == 'error: cannot read jobs\n'
    (data/'expected.json').write_text(json.dumps(expected, indent=2) + '\n')
    return dict(batches=3, jobs_per_batch=len(jobs), children=len(pids), reaped_groups=True,
                binary_stdout_stderr=True, blocked_stdin_timeout=True, ordered=True,
                child_source_sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
                child_class_sha256=hashlib.sha256((classes/'audit/Child.class').read_bytes()).hexdigest(),
                oracle='Python byte patterns and zlib CRC32; POSIX process-group liveness')
