#!/usr/bin/env python3
"""Audit direct Java callback consumers with source/JAR generic-bound metadata."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess


CASES = [
    ('dependent_array_bad', 'arrayStrict("safe")', 'takeArrayCallback', True),
    ('closed_array_bad', 'closedArrayStrict()', 'takeArrayCallback', True),
    ('dependent_string_bad', 'stringStrict("safe")', 'takeStringCallback', True),
    ('closed_string_bad', 'closedStringStrict()', 'takeStringCallback', True),
    ('dependent_array_safe', 'arrayNullable("safe")', 'takeArrayCallback', False),
    ('closed_array_safe', 'closedArrayNullable()', 'takeArrayCallback', False),
    ('dependent_string_safe', 'stringNullable("safe")', 'takeStringCallback', False),
]
NULLNESS = {'AXL102', 'AXL104'}
ERROR_LINE = re.compile(r'^.*: error:.*\[(AXL\d+)\]\s*$', re.MULTILINE)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(root):
    return {str(path.relative_to(root)): digest(path)
            for path in sorted(root.rglob('*')) if path.is_file()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jdk', type=Path, required=True, help='Full JDK 21 or newer')
    parser.add_argument('--cli-home', type=Path, required=True, help='Installed axl distribution')
    parser.add_argument('--output-dir', type=Path, required=True, help='New directory for evidence')
    args = parser.parse_args()
    jdk, cli, output = args.jdk.resolve(), args.cli_home.resolve(), args.output_dir.resolve()
    output.mkdir(parents=True, exist_ok=False)
    evidence = {'status': 'running', 'commands': [], 'cells': [], 'failures': []}

    def save():
        (output/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n', encoding='utf-8')

    env = dict(os.environ, JAVA_HOME=str(jdk))

    def execute(argv, log, phase, timeout=90):
        record = {'phase': phase, 'argv': list(map(str, argv)), 'log': str(log.relative_to(output))}
        evidence['commands'].append(record)
        save()
        try:
            result = subprocess.run(record['argv'], env=env, text=True, encoding='utf-8',
                                    errors='replace', capture_output=True, timeout=timeout)
        except (OSError, subprocess.TimeoutExpired) as exc:
            record['failure'] = type(exc).__name__ + ': ' + str(exc)
            def decoded(value):
                return value.decode('utf-8', errors='replace') if isinstance(value, bytes) else value or ''
            partial = decoded(getattr(exc, 'stdout', None)) + decoded(getattr(exc, 'stderr', None))
            log.write_text(partial + '\n' + record['failure'] + '\n', encoding='utf-8')
            save()
            raise
        log.write_text(result.stdout + result.stderr, encoding='utf-8')
        record['returncode'] = result.returncode
        save()
        return result

    def require_success(result, phase):
        if result.returncode != 0:
            raise RuntimeError(f'{phase} failed with exit {result.returncode}; inspect its retained log')

    try:
        fixtures = Path(__file__).resolve().parent/'direct-callbacks'
        evidence['fixture_sha256'] = hashes(fixtures)
        evidence['runner_sha256'] = digest(Path(__file__).resolve())
        evidence['cli_sha256'] = hashes(cli)
        suffix = '.exe' if os.name == 'nt' else ''
        java, javac, jar, javap = [jdk/'bin'/(name + suffix) for name in ('java', 'javac', 'jar', 'javap')]
        launcher = cli/'bin'/('axl.bat' if os.name == 'nt' else 'axl')
        for tool in (java, javac, jar, javap, launcher):
            if not tool.is_file():
                raise RuntimeError(f'Missing required tool: {tool}')
        jspecify = sorted((cli/'lib').glob('jspecify-*.jar'))
        if len(jspecify) != 1:
            raise RuntimeError(f'Expected one JSpecify jar in {cli / "lib"}, found {len(jspecify)}')
        require_success(execute([java, '-version'], output/'jdk.log', 'jdk'), 'JDK identity')
        library = output/'library'
        library.mkdir()
        require_success(execute([javac, '--release', '21', '-proc:none', '-cp', jspecify[0],
                                 '-d', library, fixtures/'Probe.java'], output/'library-javac.log',
                                'library-javac'), 'Java fixture compilation')
        api_jar = output/'probe.jar'
        require_success(execute([jar, '--create', '--file', api_jar, '-C', library, '.'],
                                output/'jar.log', 'jar'), 'Actual JAR creation')
        metadata = execute([javap, '-v', '-p', '-classpath', api_jar, 'foreign.Probe'],
                           output/'javap.log', 'javap')
        require_success(metadata, 'Classfile metadata inspection')
        for marker in ('METHOD_TYPE_PARAMETER_BOUND', 'TYPE_ARGUMENT(0)', 'Nullable', 'NonNull'):
            if marker not in metadata.stdout:
                raise RuntimeError(f'Classfile metadata missing {marker}')
        evidence['library_classes_sha256'] = hashes(library)
        evidence['api_jar_sha256'] = digest(api_jar)
        for name, factory, consumer, negative in CASES:
            for binary in (False, True):
                for null_checks in (False, True):
                    mode = 'default' if null_checks else 'supplemental'
                    work = output/(name + ('-jar-' if binary else '-source-') + mode)
                    src = work/'src'
                    (src/'app').mkdir(parents=True)
                    (src/'app'/'Main.axl').write_text(
                        'package app\nimport foreign.Probe\nfn value() -> String {\n'
                        f'    return Probe.{consumer}(Probe.{factory}.getFirst())\n}}\n', encoding='utf-8')
                    if not binary:
                        (src/'foreign').mkdir()
                        shutil.copyfile(fixtures/'Probe.java', src/'foreign'/'Probe.java')
                    required = negative or ('array_safe' in name and (not binary or null_checks))
                    policy = 'must_reject' if negative else 'must_accept' if required else 'conservative_allowed'
                    cell = {'case': name, 'binary': binary, 'mode': mode, 'policy': policy}
                    evidence['cells'].append(cell)
                    command = [launcher, '--no-daemon', 'build', src, '-d', work/'classes', '-s', work/'generated']
                    if binary:
                        command += ['--classpath', api_jar]
                    if not null_checks:
                        command += ['--no-null-checks']
                    result = execute(command, work/'build.log', 'cli-build', timeout=120)
                    cell['build'] = result.returncode
                    combined = result.stdout + result.stderr
                    error_lines = [line for line in combined.splitlines() if re.search(r'(^|\s)error:', line)]
                    errors = [match.group(1) if (match := ERROR_LINE.fullmatch(line)) else 'UNFORMATTED'
                              for line in error_lines]
                    cell['error_codes'] = errors
                    crashed = any(marker in combined for marker in (
                        'Exception in thread', 'An exception has occurred in the compiler', 'java.lang.AssertionError'))
                    cell['compiler_crash_marker'] = crashed
                    nullness_rejection = (result.returncode == 1 and errors
                                          and set(errors) <= NULLNESS and not crashed)
                    problem = None
                    if result.returncode != 0:
                        if not nullness_rejection:
                            problem = 'build failed without an exclusive AXL102/AXL104 rejection'
                        elif policy == 'must_accept':
                            problem = 'supported safe callback was rejected'
                        else:
                            cell['verdict'] = 'nullness_rejection'
                    else:
                        # Execute every accepted cell, including a newly accepted conservative positive.
                        cp = os.pathsep.join(map(str, [work/'classes', api_jar, jspecify[0]]))
                        wrapper = execute([javac, '--release', '21', '-proc:none', '-cp', cp,
                                           '-d', work/'classes', fixtures/'Run.java'], work/'wrapper-javac.log',
                                          'wrapper-javac')
                        cell['wrapper'] = wrapper.returncode
                        if wrapper.returncode:
                            problem = 'Java runtime wrapper compilation failed'
                        else:
                            runtime_cp = os.pathsep.join(map(str, [work/'classes', api_jar, cli/'lib'/'*']))
                            runtime = execute([java, '-cp', runtime_cp, 'Run'], work/'runtime.log', 'runtime', timeout=30)
                            cell['runtime'] = runtime.returncode
                            cell['stdout'] = runtime.stdout
                            if runtime.returncode != 0 or runtime.stdout != 'safe\n':
                                problem = 'accepted callback did not execute successfully with exact safe output'
                            else:
                                cell['verdict'] = 'accepted_safe'
                        if negative:
                            problem = 'strict callback compiled despite nullable consumer input'
                    cell['classes_sha256'] = hashes(work/'classes')
                    if problem:
                        cell['verdict'] = 'failed'
                        cell['failure'] = problem
                        evidence['failures'].append({'case': name, 'binary': binary, 'mode': mode, 'reason': problem})
                    save()
        if hashes(cli) != evidence['cli_sha256']:
            evidence['failures'].append({'reason': 'CLI distribution changed during the audit'})
        evidence['summary'] = {
            'builds': len(evidence['cells']),
            'strict_rejections': sum(c.get('verdict') == 'nullness_rejection' and c['policy'] == 'must_reject'
                                     for c in evidence['cells']),
            'safe_executions': sum(c.get('verdict') == 'accepted_safe' for c in evidence['cells']),
            'conservative_rejections': sum(c.get('verdict') == 'nullness_rejection'
                                           and c['policy'] == 'conservative_allowed' for c in evidence['cells']),
        }
        evidence['status'] = 'failed' if evidence['failures'] else 'passed'
        save()
        print(('FAIL' if evidence['failures'] else 'PASS') + ' direct callbacks: ' + json.dumps(evidence['summary']))
        return 1 if evidence['failures'] else 0
    except BaseException as exc:
        evidence['status'] = 'interrupted' if isinstance(exc, KeyboardInterrupt) else 'failed'
        evidence['setup_or_process_failure'] = type(exc).__name__ + ': ' + str(exc)
        save()
        raise


if __name__ == '__main__':
    raise SystemExit(main())
