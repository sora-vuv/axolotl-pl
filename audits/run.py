#!/usr/bin/env python3
"""Build and verify the retained applications with an installed CLI and JDK 21."""
import argparse
import csv
import gzip
import hashlib
import io
import json
import os
from pathlib import Path
import random
import statistics
import subprocess
import zlib
from route_checks import verify_routes
from http_checks import verify_http
from jdbc_checks import verify_jdbc
from process_checks import verify_processes
from archive_checks import verify_archives
from download_checks import verify_downloads


def main():
    if not __debug__:
        raise RuntimeError('Run without -O: assertions are part of this audit')
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cli-home', type=Path, required=True, help='Installed axl directory with bin/ and lib/')
    parser.add_argument('--jdk', type=Path, required=True)
    parser.add_argument('--output-dir', type=Path, required=True, help='New directory for fixtures and logs')
    parser.add_argument('--jdbc-jar', type=Path, help='Optional H2 2.4.240 jar to include the JDBC ledger audit')
    parser.add_argument('--processes', action='store_true', help='Include subprocess audit (requires POSIX process groups)')
    parser.add_argument('--archives', action='store_true', help='Include bounded ZIP inspection audit')
    parser.add_argument('--downloads', action='store_true', help='Include loopback HTTP client audit')
    args = parser.parse_args()
    if args.processes and os.name != 'posix':
        parser.error('--processes requires POSIX process groups')
    cli, jdk = args.cli_home.resolve(), args.jdk.resolve()
    jdbc = args.jdbc_jar.resolve() if args.jdbc_jar is not None else None
    if jdbc is not None and not jdbc.is_file():
        parser.error('--jdbc-jar must name an existing H2 jar')
    output = args.output_dir.resolve()
    output.mkdir(parents=True, exist_ok=False)
    source = Path(__file__).resolve().parent
    commands = []
    env = dict(os.environ, JAVA_HOME=str(jdk))
    java = str(jdk/'bin'/('java.exe' if os.name == 'nt' else 'java'))
    launcher = cli/'bin'/('axl.bat' if os.name == 'nt' else 'axl')

    def execute(argv, log, timeout=120):
        commands.append(list(map(str, argv)))
        p = subprocess.run(list(map(str, argv)), text=True, capture_output=True, env=env, timeout=timeout)
        log.write_text(p.stdout + p.stderr)
        assert p.returncode == 0, f'{argv}: see {log}'
        return p.stdout

    case_results = {}
    applications = [('sensors', 'SensorReport'), ('gzip', 'GzipCheck'), ('routes', 'Routes'), ('http', 'Counters')]
    if jdbc is not None:
        applications.append(('jdbc', 'Ledger'))
    if args.processes:
        applications.append(('processes', 'Processes'))
    if args.archives:
        applications.append(('archives', 'Archives'))
    if args.downloads:
        applications.append(('downloads', 'Downloads'))
    for name, main_class in applications:
        root = output/name
        root.mkdir()
        data = root/'data'
        data.mkdir()
        execute([launcher, '--no-daemon', 'build', source/name/'src', '-d', root/'classes', '-s', root/'generated'], root/'build.log')
        cp = os.pathsep.join((str(root/'classes'), str(cli/'lib'/'*')))
        if name == 'jdbc':
            cp += os.pathsep + str(jdbc)
        count = 0

        def run(*paths):
            nonlocal count
            count += 1
            return execute([java, '-cp', cp, 'audit.' + main_class, *paths], root/f'run-{count}.log', timeout=30)

        if name == 'sensors':
            fixtures = {
                'invalid.csv': ('ok,1\nbad,oops\n', 'error: line 2: invalid number\n'),
                'empty-field.csv': ('bad,\n', 'error: line 1: invalid number\n'),
                'nonfinite.csv': ('bad,NaN\n', 'error: line 1: value must be finite\n'),
                'empty.csv': ('', 'sensor,count,mean,median,slope\n'),
                'bad-fields.csv': ('a,1,2\n', 'error: line 1: expected sensor,value\n'),
            }
            for file, (contents, expected) in fixtures.items():
                (data/file).write_text(contents)
                assert run(data/file) == expected
            assert run() == 'usage: SensorReport <sensor-values.csv>\n'
            assert run(data/'missing.csv') == f'error: cannot read {data/"missing.csv"}\n'
            rng = random.Random(60)
            series = {f'sensor{i}': [rng.randrange(-10000, 10001)/10 for _ in range(n)]
                      for i, n in enumerate([1, 2, 3, 8, 31, 100])}
            (data/'corpus.csv').write_text(''.join(f'{key},{values[i]}\n'
                for i in range(100) for key, values in series.items() if i < len(values)))
            rows = list(csv.DictReader(io.StringIO(run(data/'corpus.csv'))))
            assert [row['sensor'] for row in rows] == sorted(series), rows
            for row in rows:
                values = series[row['sensor']]
                n = len(values)
                slope = statistics.linear_regression(range(n), values).slope if n > 1 else 0
                assert int(row['count']) == n, row
                for key, expected in [('mean', statistics.mean(values)), ('median', statistics.median(values)), ('slope', slope)]:
                    assert abs(float(row[key])-expected) <= 0.00051, (row, key, expected)
            print('PASS sensors: errors/usage; six series, 145 readings match Python statistics')
        elif name == 'gzip':
            rng = random.Random(61)
            payloads = {'small.gz': b'hello gzip\n', 'empty.gz': b'', 'binary.gz': rng.randbytes(262145)}
            for file, payload in payloads.items():
                (data/file).write_bytes(gzip.compress(payload, mtime=0))
            (data/'not-gzip.gz').write_bytes(b'this is not gzip\n')
            encoded = bytearray((data/'small.gz').read_bytes())
            encoded[-8] ^= 1
            (data/'bad-crc.gz').write_bytes(encoded)
            (data/'truncated.gz').write_bytes((data/'binary.gz').read_bytes()[:-5])

            def expected(file):
                if file in payloads:
                    payload = payloads[file]
                    return f'OK {data/file} bytes={len(payload)} crc32={zlib.crc32(payload)} virtual=true\n'
                return f'ERR {data/file}: ' + ('missing' if file == 'missing.gz' else 'invalid-gzip') + '\n'

            for file in [*payloads, 'not-gzip.gz', 'bad-crc.gz', 'truncated.gz', 'missing.gz']:
                assert run(data/file) == expected(file), file
            assert run() == 'usage: GzipCheck <file.gz> ...\n'
            mixed = ['binary.gz', 'missing.gz', 'small.gz', 'bad-crc.gz', 'empty.gz', 'not-gzip.gz', 'truncated.gz', 'small.gz']
            expected_batch = ''.join(map(expected, mixed))
            for _ in range(5):
                assert run(*(data/file for file in mixed)) == expected_batch
            assert run(*(data/file for file in mixed * 8)) == expected_batch * 8
            print('PASS gzip: seven file cases/usage; five mixed batches; 64 virtual-thread tasks')
        elif name == 'routes':
            case_results[name] = verify_routes(run, data)
            print('PASS routes: ' + json.dumps(case_results[name]))
        elif name == 'http':
            argv = [java, '-cp', cp, 'audit.' + main_class]
            commands.append(argv)
            case_results[name] = verify_http(argv, root)
            print('PASS http: ' + json.dumps(case_results[name]))
        elif name == 'jdbc':
            case_results[name] = verify_jdbc(run, data)
            print('PASS jdbc: ' + json.dumps(case_results[name]))
        elif name == 'downloads':
            case_results[name] = verify_downloads(run, data)
            print('PASS downloads: ' + json.dumps(case_results[name]))
        elif name == 'archives':
            case_results[name] = verify_archives(run, data)
            print('PASS archives: ' + json.dumps(case_results[name]))
        else:
            case_results[name] = verify_processes([java, '-cp', cp, 'audit.' + main_class], java,
                str(jdk/'bin'/'javac'), data, execute, commands)
            print('PASS processes: ' + json.dumps(case_results[name]))
    def hashes(paths):
        return {str(path): hashlib.sha256(path.read_bytes()).hexdigest() for path in sorted(paths)}

    execute([java, '-version'], output/'java-version.log')
    evidence = {
        'commands': commands,
        'case_results': case_results,
        'jdk': (output/'java-version.log').read_text(),
        'application_source_sha256': hashes(source.glob('*/src/audit/*.axl')),
        'cli_jar_sha256': hashes((cli/'lib').glob('*.jar')),
        'compiled_class_sha256': hashes(output.glob('*/classes/**/*.class')),
        'jdbc_driver_sha256': hashes([jdbc]) if jdbc is not None else {},
    }
    (output/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n')


if __name__ == '__main__':
    main()
