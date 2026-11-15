#!/usr/bin/env python3
"""Record wildcard callback narrowing and unchecked Java contract violations."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess


# A nullable wildcard bound permits a narrower F. A wildcard annotation itself
# has no JSpecify meaning. Neither licenses an unchecked factory to violate F.
CASES = [
    ('upper_safe', 'Probe.take(Probe.upperSafe("seed"))', 'safe', 'size=0\n'),
    ('misplaced_safe', 'Probe.take(Probe.misplacedSafe("seed"))', 'safe', 'size=0\n'),
    ('misplaced_null', 'Probe.take(Probe.misplacedNull("seed"))', 'external_contract_probe', None),
    ('upper_null', 'Probe.take(Probe.upperNull("seed"))', 'external_contract_probe', None),
    ('recognized_null', 'Probe.take(Probe.recognizedNull("seed"))', 'must_reject', None),
    ('recognized_nullable', 'Probe.takeNullable(Probe.recognizedNull("seed"))', 'safe', 'null\n'),
    ('upper_nullable', 'Probe.takeNullable(Probe.upperNull("seed"))', 'safe', 'null\n'),
    ('written_f', 'Probe.take(Probe.upperSafe<String,Supplier<String>,Function<String?,List<Supplier<String>>>>("seed"))', 'fixed_safe', 'size=0\n'),
    ('argument_f', 'Probe.take(Probe.preserve(Probe.narrow()))', 'safe', 'size=0\n'),
]
INPUT_ERROR = "the stored callback cannot accept the consumer's input nullability"
RESULT_ERROR = 'the stored callback may return null, but the consumer requires a non-null result'
ERROR_LINE = re.compile(r'^.*: error:.*\[(AXL\d+)\]\s*$', re.MULTILINE)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(root):
    return {str(path.relative_to(root)): digest(path)
            for path in sorted(root.rglob('*')) if path.is_file()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jdk', type=Path, required=True)
    parser.add_argument('--cli-home', type=Path, required=True)
    parser.add_argument('--output-dir', type=Path, required=True, help='New evidence directory')
    args = parser.parse_args()
    jdk, cli, output = args.jdk.resolve(), args.cli_home.resolve(), args.output_dir.resolve()
    output.mkdir(parents=True, exist_ok=False)
    evidence = {'status': 'running', 'commands': [], 'cells': [], 'failures': []}
    env = dict(os.environ, JAVA_HOME=str(jdk))

    def save():
        (output/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n', encoding='utf-8')

    def execute(argv, log, phase, timeout=120):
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
            log.write_text(decoded(getattr(exc, 'stdout', None)) + decoded(getattr(exc, 'stderr', None))
                           + '\n' + record['failure'] + '\n', encoding='utf-8')
            save()
            raise
        record['returncode'] = result.returncode
        log.write_text(result.stdout + result.stderr, encoding='utf-8')
        save()
        return result

    def require_success(result, phase):
        if result.returncode:
            raise RuntimeError(f'{phase} failed: inspect its retained log')

    try:
        fixtures = Path(__file__).resolve().parent/'wildcard-callbacks'
        evidence['fixture_sha256'] = hashes(fixtures)
        evidence['runner_sha256'] = digest(Path(__file__).resolve())
        evidence['cli_sha256'] = hashes(cli)
        suffix = '.exe' if os.name == 'nt' else ''
        java, javac, jar, javap = [jdk/'bin'/(name + suffix) for name in ('java', 'javac', 'jar', 'javap')]
        launcher = cli/'bin'/('axl.bat' if os.name == 'nt' else 'axl')
        for tool in (java, javac, jar, javap, launcher):
            if not tool.is_file():
                raise RuntimeError(f'Missing required tool: {tool}')
        jspecify = list((cli/'lib').glob('jspecify-*.jar'))
        if len(jspecify) != 1:
            raise RuntimeError('Expected one JSpecify JAR in the CLI distribution')
        require_success(execute([java, '-version'], output/'jdk.log', 'jdk'), 'JDK identity')
        library = output/'library'
        library.mkdir()
        require_success(execute([javac, '--release', '21', '-proc:none', '-cp', jspecify[0],
                                 '-d', library, fixtures/'Probe.java'], output/'javac.log', 'javac'), 'Fixture javac')
        api_jar = output/'api.jar'
        require_success(execute([jar, '--create', '--file', api_jar, '-C', library, '.'],
                                output/'jar.log', 'jar'), 'Fixture JAR')
        metadata = execute([javap, '-v', '-classpath', api_jar, 'foreign.Probe'], output/'javap.log', 'javap')
        require_success(metadata, 'Classfile metadata inspection')
        for marker in ('METHOD_TYPE_PARAMETER_BOUND', 'TYPE_ARGUMENT(1)', 'WILDCARD', 'Nullable', 'NonNull'):
            if marker not in metadata.stdout:
                raise RuntimeError(f'Classfile metadata missing {marker}')
        for method, path, annotation in (
                ('upperSafe', 'TYPE_ARGUMENT(1), WILDCARD', 'Nullable'),
                ('misplacedSafe', 'TYPE_ARGUMENT(1)', 'Nullable'),
                ('misplacedSafe', 'TYPE_ARGUMENT(1), WILDCARD', 'NonNull'),
                ('recognizedNull', 'TYPE_ARGUMENT(1)', 'Nullable')):
            section = re.search(r'^  public static [^\n]* ' + method
                                + r'\([^\n]*\);\n(.*?)(?=^  public static |\n\})',
                                metadata.stdout, re.MULTILINE | re.DOTALL)
            location = 'METHOD_TYPE_PARAMETER_BOUND, param_index=2, bound_index=1, location=[' + path + ']'
            pattern = re.escape(location) + r'\s*\n\s*org\.jspecify\.annotations\.' + annotation + r'\b'
            if section is None or not re.search(pattern, section.group(1)):
                raise RuntimeError(f'Missing exact {method} annotation path: {path} / {annotation}')
        evidence['library_classes_sha256'] = hashes(library)
        evidence['api_jar_sha256'] = digest(api_jar)
        for name, expression, policy, expected in CASES:
            for binary in (False, True):
                for null_checks in (True, False):
                    mode = 'default' if null_checks else 'supplemental'
                    work = output/f'{name}-{"jar" if binary else "source"}-{mode}'
                    src = work/'src'
                    (src/'app').mkdir(parents=True)
                    (src/'app'/'Main.axl').write_text(
                        'package app\nimport foreign.Probe\nimport java.util.function.Function\n'
                        'import java.util.function.Supplier\nimport java.util.List\n'
                        f'fn value() -> String {{ return {expression}!! }}\n', encoding='utf-8')
                    if not binary:
                        (src/'foreign').mkdir()
                        shutil.copyfile(fixtures/'Probe.java', src/'foreign'/'Probe.java')
                    cell = {'case': name, 'binary': binary, 'mode': mode, 'policy': policy}
                    evidence['cells'].append(cell)
                    command = [launcher, '--no-daemon', 'build', src, '-d', work/'classes', '-s', work/'generated']
                    if binary:
                        command += ['--classpath', api_jar]
                    if not null_checks:
                        command += ['--no-null-checks']
                    result = execute(command, work/'build.log', 'cli-build')
                    cell['build'] = result.returncode
                    log = result.stdout + result.stderr
                    error_lines = [line for line in log.splitlines() if re.search(r'(^|\s)error:', line)]
                    codes = [match.group(1) if (match := ERROR_LINE.fullmatch(line)) else 'UNFORMATTED'
                             for line in error_lines]
                    cell['error_codes'] = codes
                    crashed = any(marker in log for marker in (
                        'Exception in thread', 'An exception has occurred in the compiler', 'java.lang.AssertionError'))
                    problem = None
                    if result.returncode:
                        nullness = result.returncode == 1 and codes and set(codes) <= {'AXL102', 'AXL104'} and not crashed
                        if not nullness:
                            problem = 'build failed without an exclusive structured nullness rejection'
                        elif policy == 'must_reject' and all(RESULT_ERROR in line for line in error_lines):
                            cell['verdict'] = 'recognized_contract_rejection'
                        elif policy != 'fixed_safe' and binary and not null_checks and all(INPUT_ERROR in line for line in error_lines):
                            cell['verdict'] = 'conservative_input_refusal'
                        else:
                            problem = 'unexpected rejection of wildcard narrowing or nullable result'
                    else:
                        cp = os.pathsep.join(map(str, [work/'classes', api_jar, jspecify[0]]))
                        require_success(execute([javac, '--release', '21', '-proc:none', '-cp', cp, '-d', work/'classes',
                                                 fixtures/'Run.java'], work/'wrapper-javac.log', 'wrapper-javac'), 'Runtime wrapper')
                        runtime_cp = os.pathsep.join(map(str, [work/'classes', api_jar, cli/'lib'/'*']))
                        runtime = execute([java, '-cp', runtime_cp, 'Run'], work/'runtime.log', 'runtime', timeout=30)
                        cell.update(runtime=runtime.returncode, stdout=runtime.stdout)
                        if policy == 'must_reject':
                            problem = 'recognized nullable callback result compiled at a non-null boundary'
                        elif policy == 'external_contract_probe':
                            if (runtime.returncode and 'java.lang.NullPointerException' in runtime.stderr
                                    and 'at foreign.Probe.take(' in runtime.stderr
                                    and 'at app.Main.value(' in runtime.stderr and not runtime.stdout):
                                cell['verdict'] = 'external_unchecked_contract_npe'
                            else:
                                problem = 'unchecked contract probe did not reproduce its expected NPE'
                        elif runtime.returncode or runtime.stdout != expected:
                            problem = 'safe callback failed or produced unexpected output'
                        else:
                            cell['verdict'] = 'accepted_safe'
                    cell['classes_sha256'] = hashes(work/'classes')
                    if problem:
                        cell.update(verdict='failed', failure=problem)
                        evidence['failures'].append({'case': name, 'binary': binary, 'mode': mode, 'reason': problem})
                    save()
        if hashes(cli) != evidence['cli_sha256']:
            evidence['failures'].append({'reason': 'CLI distribution changed during audit'})
        if hashes(fixtures) != evidence['fixture_sha256'] or digest(Path(__file__).resolve()) != evidence['runner_sha256']:
            evidence['failures'].append({'reason': 'Audit sources changed during execution'})
        evidence['summary'] = {'builds': len(evidence['cells'])}
        for verdict in ('recognized_contract_rejection', 'accepted_safe', 'conservative_input_refusal', 'external_unchecked_contract_npe'):
            evidence['summary'][verdict] = sum(c.get('verdict') == verdict for c in evidence['cells'])
        evidence['status'] = 'failed' if evidence['failures'] else 'passed'
        save()
        print(('FAIL' if evidence['failures'] else 'PASS') + ' wildcard callbacks: ' + json.dumps(evidence['summary']))
        return 1 if evidence['failures'] else 0
    except BaseException as exc:
        evidence['status'] = 'interrupted' if isinstance(exc, KeyboardInterrupt) else 'failed'
        evidence['setup_or_process_failure'] = type(exc).__name__ + ': ' + str(exc)
        save()
        raise


if __name__ == '__main__':
    raise SystemExit(main())
