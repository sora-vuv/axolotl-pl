#!/usr/bin/env python3
"""Audit Java field-root contracts across source/JAR and both null-checking modes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess


# name, complete Axl function body, expected contract policy
CASES = [
    ('plain_nn', 'return Probe.plainNN.trim()', 'ok'),
    ('generic_alias', 'val p: Probe<String?> = Probe<String?>("safe"); val text = p.item; return text.trim()', 'ok'),
    ('generic_marked', 'val p = Probe.Marked<String?>("safe"); return p.item.trim()', 'ok'),
    ('comparable_self', 'return Probe.scalar.text().trim()', 'ok'),
    ('primitive_array', 'return if (Probe.primitiveArray.length == 1) "safe" else "bad"', 'ok'),
    ('nullable_plain', 'return Probe.plainNull.trim()', 'error'),
    ('unknown_root', 'return Probe.unknown.trim()', 'jar_error'),
    ('nullable_array', 'return if (Probe.arrayNull.length == 1) "safe" else "bad"', 'error'),
    ('reference_array', 'return if (Probe.arrayNN.length == 1) "safe" else "bad"', 'jar_supplemental_error'),
    ('list_compound', 'return if (Probe.nullableList.size() == 1) "safe" else "bad"', 'jar_supplemental_error'),
    ('callback_compound', 'return Probe.callback.toString().trim()', 'jar_supplemental_error'),
    ('generic_parent', 'return if (Probe.plainSubclass.size() == 1) "safe" else "bad"', 'jar_supplemental_error'),
    ('write_static_null', 'Probe.plainNN = null; return "safe"', 'error'),
    ('write_generic_null', 'val p: Probe<String?> = Probe<String?>("safe"); p.item = null; return "safe"', 'error'),
    ('write_marked_null', 'val p = Probe.Marked<String?>("safe"); p.item = null; return "safe"', 'error'),
    ('write_nullable_rhs', 'Probe.plainNN = Probe.plainNull; return "safe"', 'error'),
    ('write_static_safe', 'Probe.plainNN = "safe"; return Probe.plainNN.trim()', 'ok'),
    ('write_nullable_control', 'Probe.plainNull = null; return "safe"', 'ok'),
    ('write_unknown_control', 'Probe.unknown = null; return "safe"', 'ok'),
    ('write_conflict_control', 'Probe.conflict = null; return "safe"', 'ok'),
    ('read_conflict', 'return Probe.conflict.trim()', 'error'),
    ('write_array_null', 'Probe.arrayNN = null; return "safe"', 'error'),
    ('write_list_null', 'Probe.nullableList = null; return "safe"', 'error'),
    ('write_callback_null', 'Probe.callback = null; return "safe"', 'error'),
    ('direct_nullable_result', 'return Probe.nullableResult.apply("seed").trim()', 'error'),
    ('direct_list_nullable', 'return Probe.nullableList.get(0).trim()', 'error'),
]
NULLNESS = {'AXL102', 'AXL104'}
ERROR_LINE = re.compile(r'^.*: error:.*\[(AXL\d+)\]\s*$', re.MULTILINE)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(root):
    return {str(path.relative_to(root)): digest(path)
            for path in sorted(root.rglob('*')) if path.is_file()}


def expected_error(name, policy, line):
    root_fields = {
        'unknown_root': 'unknown', 'reference_array': 'arrayNN',
        'list_compound': 'nullableList', 'callback_compound': 'callback',
        'generic_parent': 'plainSubclass',
    }
    def root_error(field):
        return ('[AXL104]' in line and f'the value of `{field}` comes from Java code '
                'without nullness annotations and may be null' in line)
    if policy == 'conservative_allowed' or name == 'unknown_root':
        return root_error(root_fields[name])
    targets = {
        'write_static_null': 'plainNN', 'write_generic_null': 'item',
        'write_marked_null': 'item', 'write_nullable_rhs': 'plainNN',
        'write_array_null': 'arrayNN', 'write_list_null': 'nullableList',
        'write_callback_null': 'callback',
    }
    if name in targets:
        field = targets[name]
        return '[AXL102]' in line and (
            f'Java field `{field}` requires a non-null value' in line
            or f'`{field}` is declared as `Type`, which does not allow null' in line)
    nullable_fields = {'nullable_plain': 'plainNull', 'nullable_array': 'arrayNull',
                       'read_conflict': 'conflict'}
    if name in nullable_fields:
        return '[AXL102]' in line and f'`{nullable_fields[name]}` may be null' in line
    children = {'direct_nullable_result': ('nullableResult', 'apply("seed")'),
                'direct_list_nullable': ('nullableList', 'get(0)')}
    if name in children:
        field, operation = children[name]
        return root_error(field) or ('[AXL102]' in line and 'may be null' in line
                                    and (f'`{operation}`' in line
                                         or f'`Probe.{field}.{operation}`' in line))
    return False


def field_metadata(javap_text, expected_fields):
    observed = {}
    for field, expected in expected_fields.items():
        block = re.search(r'^  public [^\n]*\b' + re.escape(field)
                          + r';\n(.*?)(?=^  (?:public|private|protected)|^})',
                          javap_text, re.MULTILINE | re.DOTALL)
        if not block:
            raise RuntimeError(f'Missing field declaration: {field}')
        annotations = re.findall(
            r'\d+: #\d+\(\): FIELD(?:, location=\[([^\]]+)\])?\n'
            r'\s+org\.jspecify\.annotations\.(NonNull|Nullable)', block[1])
        observed[field] = annotations
        if sorted(annotations) != sorted(expected):
            raise RuntimeError(f'Unexpected FIELD annotation paths for {field}: {annotations}')
    return observed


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
        fixtures = Path(__file__).resolve().parent/'field-contracts'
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
        # Check annotation targets and paths for each declaration, rather than
        # merely finding annotation names somewhere in the constant pool.
        expected_fields = {
            'scalar': [('', 'NonNull')], 'plainSubclass': [('', 'NonNull')],
            'plainNN': [('', 'NonNull')], 'plainNull': [('', 'Nullable')],
            'unknown': [], 'item': [('', 'NonNull')],
            'arrayNN': [('', 'NonNull'), ('ARRAY', 'Nullable')],
            'arrayNull': [('', 'Nullable'), ('ARRAY', 'NonNull')],
            'primitiveArray': [('', 'NonNull')],
            'nullableList': [('', 'NonNull'), ('TYPE_ARGUMENT(0)', 'Nullable')],
            'callback': [('', 'NonNull'), ('TYPE_ARGUMENT(0)', 'Nullable'),
                         ('TYPE_ARGUMENT(1)', 'NonNull')],
            'nullableResult': [('', 'NonNull'), ('TYPE_ARGUMENT(0)', 'Nullable'),
                               ('TYPE_ARGUMENT(1)', 'Nullable')],
            'conflict': [('', 'NonNull'), ('', 'Nullable')],
        }
        evidence['field_metadata'] = field_metadata(metadata.stdout, expected_fields)
        marked = execute([javap, '-v', '-p', '-classpath', api_jar, 'foreign.Probe$Marked'],
                         output/'javap-marked.log', 'javap-marked')
        require_success(marked, 'Marked field metadata inspection')
        evidence['marked_field_metadata'] = field_metadata(marked.stdout, {'item': [('', 'NonNull')]})
        if not re.search(r'RuntimeVisibleAnnotations:\n\s+\d+: #\d+\(\)\n'
                         r'\s+org\.jspecify\.annotations\.NullMarked', marked.stdout):
            raise RuntimeError('Missing NullMarked owner annotation')
        evidence['library_classes_sha256'] = hashes(library)
        evidence['api_jar_sha256'] = digest(api_jar)
        for name, body, expectation in CASES:
            for binary in (False, True):
                for null_checks in (False, True):
                    mode = 'default' if null_checks else 'supplemental'
                    work = output/(name + ('-jar-' if binary else '-source-') + mode)
                    src = work/'src'
                    (src/'app').mkdir(parents=True)
                    (src/'app'/'Main.axl').write_text(
                        'package app\nimport foreign.Probe\nfn value() -> String {\n'
                        f'    {body}\n}}\n', encoding='utf-8')
                    if not binary:
                        (src/'foreign').mkdir()
                        shutil.copyfile(fixtures/'Probe.java', src/'foreign'/'Probe.java')
                    negative = expectation == 'error' or expectation == 'jar_error' and binary
                    conservative = expectation == 'jar_supplemental_error' and binary and not null_checks
                    policy = 'must_reject' if negative else 'conservative_allowed' if conservative else 'must_accept'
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
                                          and set(errors) <= NULLNESS and not crashed
                                          and all(expected_error(name, policy, line) for line in error_lines))
                    problem = 'compiler emitted a crash marker' if crashed else None
                    if result.returncode != 0:
                        if not nullness_rejection:
                            problem = 'build failed without an exclusive case-specific field nullness rejection'
                        elif policy == 'must_accept':
                            problem = 'supported safe field operation was rejected'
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
                                problem = 'accepted field operation did not execute successfully with exact safe output'
                            else:
                                cell['verdict'] = 'accepted_safe'
                        if negative:
                            problem = 'strict field contract violation compiled'
                    if result.returncode == 0 and error_lines:
                        problem = 'build reported errors despite a zero exit status'
                    if crashed:
                        problem = 'compiler emitted a crash marker'
                    cell['classes_sha256'] = hashes(work/'classes')
                    if problem:
                        cell['verdict'] = 'failed'
                        cell['failure'] = problem
                        evidence['failures'].append({'case': name, 'binary': binary, 'mode': mode, 'reason': problem})
                    save()
        if hashes(fixtures) != evidence['fixture_sha256'] or digest(Path(__file__).resolve()) != evidence['runner_sha256']:
            evidence['failures'].append({'reason': 'Runner or fixtures changed during the audit'})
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
        print(('FAIL' if evidence['failures'] else 'PASS') + ' field contracts: ' + json.dumps(evidence['summary']))
        return 1 if evidence['failures'] else 0
    except BaseException as exc:
        evidence['status'] = 'interrupted' if isinstance(exc, KeyboardInterrupt) else 'failed'
        evidence['setup_or_process_failure'] = type(exc).__name__ + ': ' + str(exc)
        save()
        raise


if __name__ == '__main__':
    raise SystemExit(main())
