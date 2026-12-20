#!/usr/bin/env python3
"""Audit Java array-field stores and runtime identities in source/JAR checking modes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess


# name, complete Axl function body, expected assignment policy
CASES = [
    ('static_bad', 'Probe.strict = Probe.nullable!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'array_error'),
    ('alias_bad', 'val xs = Probe.nullable!!; Probe.strict = xs; return "safe"', 'array_error'),
    ('conditional_bad', 'val xs = if (flag) Probe.nullable!! else Probe.source!!; Probe.strict = xs; return "safe"', 'array_error'),
    ('static_safe', 'Probe.strict = Probe.source!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('nullable_target_safe', 'Probe.nullable = Probe.source!!; return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: "safe"', 'ok'),
    ('nullable_elements_safe', 'Probe.nullable = Probe.nullableSource!!; return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: "safe"', 'ok'),
    ('root_null_bad', 'Probe.strict = null; return "safe"', 'root_error'),
    ('root_null_allowed', 'Probe.nullableRoot = null; return "safe"', 'ok'),
    ('nullable_root_child_bad', 'Probe.nullableRoot = Probe.nullable!!; return "safe"', 'array_error'),
    ('conflicting_target', 'Probe.conflict = Probe.nullable!!; return "safe"', 'ok'),
    ('covariant_bad', 'Probe.objects = Probe.nullable!!; return "safe"', 'array_error'),
    ('depth_stop_safe', 'Probe.objects = Probe.deepSource!!; return if (Arrays.asList(Probe.objects!!).get(0)!!.getClass().isArray()) "safe" else "bad"', 'ok'),
    ('nested_leaf_bad', 'Probe.strictDeep = Probe.deepSource!!; return "safe"', 'array_error'),
    ('nested_row_bad', 'Probe.strictDeep = Probe.rowSource!!; return "safe"', 'array_error'),
    ('nested_nullable_row', 'Probe.nullableRows = Probe.rowSource!!; return if (Probe.nullableRows!!.length == 1) "safe" else "bad"', 'ok'),
    ('nested_nullable_leaf', 'Probe.nullableDeep = Probe.deepSource!!; return if (Probe.nullableDeep!!.length == 1) "safe" else "bad"', 'ok'),
    ('primitive_annotation_misuse', 'Probe.primitiveMisuse = Probe.primitiveSource!!; return if (Probe.primitiveMisuse.length == 1) "safe" else "bad"', 'ok'),
    ('generic_bad', 'val p = Probe.box(); p.item = p.maybe!!; return "safe"', 'array_error'),
    ('generic_safe', 'val p = Probe.box(); p.item = Probe.source!!; return if (p.item!!.length == 1) "safe" else "bad"', 'ok'),
    ('marked_bad', 'val p = Probe.Marked(); p.item = Probe.nullable!!; return "safe"', 'marked_error'),
    ('marked_safe', 'val p = Probe.Marked(); p.item = Probe.source!!; return if (p.item!!.length == 1) "safe" else "bad"', 'ok'),
    ('marked_nullable', 'val p = Probe.Marked(); p.maybe = Probe.nullable!!; return if (p.maybe!!.length == 1) "safe" else "bad"', 'ok'),
    ('conflicting_source_bad', 'Probe.strict = Probe.conflictSource!!; return "safe"', 'array_error'),
    ('primitive_row_bad', 'Probe.strictInts = Probe.nullableIntSource!!; return "safe"', 'array_error'),
    ('primitive_row_safe', 'Probe.strictInts = Probe.sourceInts!!; return if (Probe.strictInts!!.length == 1) "safe" else "bad"', 'ok'),
    ('primitive_nullable_row', 'Probe.nullableIntTarget = Probe.nullableIntSource!!; return if (Probe.nullableIntTarget!!.length == 1) "safe" else "bad"', 'ok'),
]
# Preserve the original explicit-Nullable matrix above. UNKNOWN refusal is a
# strict external-JAR policy, not a claim about runtime contents or owned code.
for identity in ('typed', 'inferred', 'box'):
    for spelling in ('Nulls', 'axl.lang.Nulls'):
        for source, expectation in (('unknown', 'jar_unknown'), ('unknownSafe', 'jar_unknown'),
                                    ('source', 'ok'), ('nullable', 'array_error')):
            value = f'{spelling}.{identity}(Probe.{source}!!)'
            if identity != 'box':
                value += '.value()'
            result = 'Arrays.asList(Probe.strict!!).get(0).trim()' if source == 'source' else '"safe"'
            CASES.append((f'identity_{identity}_{spelling.replace(".", "_")}_{source}',
                          f'Probe.strict = {value}!!; return {result}', expectation))
CASES += [
    ('identity_array_alias', 'val xs = Nulls.typed(Probe.unknown!!).value()!!; Probe.strict = xs; return "safe"', 'jar_unknown'),
    ('identity_parenthesized', 'Probe.strict = (Nulls.inferred(Probe.unknown!!)).value()!!; return "safe"', 'jar_unknown'),
    ('identity_nested', 'Probe.strict = Nulls.box(Nulls.typed(Probe.unknown!!).value()!!)!!; return "safe"', 'jar_unknown'),
    ('identity_depth_stop', 'Probe.objects = Nulls.box(Probe.deepSource!!)!!; return if (Arrays.asList(Probe.objects!!).get(0)!!.getClass().isArray()) "safe" else "bad"', 'ok'),
    ('identity_nullable_target', 'Probe.nullable = Nulls.typed(Probe.unknown!!).value()!!; return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: "safe"', 'ok'),
    ('identity_foreign_accessor', 'Probe.strict = Probe.typed(Probe.unknown!!).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_foreign_factory', 'Probe.strict = Probe.RuntimeLookalike.typed(Probe.unknown!!).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_package_impostor', 'Probe.strict = axl.lang.Impostor.box(Probe.unknown!!)!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
]
# A stable record wrapper retains the same array; preserve its source/JAR
# contract distinction even when the accessor receiver is a local alias.
for identity in ('typed', 'inferred'):
    for spelling in ('Nulls', 'axl.lang.Nulls'):
        for source, expectation in (('unknown', 'jar_unknown'), ('unknownSafe', 'jar_unknown'),
                                    ('source', 'ok'), ('nullable', 'array_error')):
            result = 'Arrays.asList(Probe.strict!!).get(0).trim()' if source == 'source' else '"safe"'
            CASES.append((f'identity_wrapper_{identity}_{spelling.replace(".", "_")}_{source}',
                          f'val w = {spelling}.{identity}(Probe.{source}!!); '
                          f'Probe.strict = w.value()!!; return {result}', expectation))
CASES += [
    ('identity_wrapper_typed_chain', 'val a = Nulls.typed(Probe.unknown!!); val b = a; val c = b; Probe.strict = c.value()!!; return "safe"', 'jar_unknown'),
    ('identity_wrapper_inferred_chain', 'val a = Nulls.inferred(Probe.unknown!!); val b = a; val c = b; Probe.strict = c.value()!!; return "safe"', 'jar_unknown'),
    ('identity_wrapper_array_alias', 'val w = Nulls.typed(Probe.unknown!!); val xs = w.value()!!; Probe.strict = xs; return "safe"', 'jar_unknown'),
    ('identity_wrapper_stable_var', 'var w = Nulls.typed(Probe.unknown!!); Probe.strict = w.value()!!; return "safe"', 'jar_unknown'),
    ('identity_wrapper_parenthesized', 'val w = (Nulls.inferred(Probe.unknown!!)); Probe.strict = (w).value()!!; return "safe"', 'jar_unknown'),
    ('identity_wrapper_nested', 'val w = Nulls.typed(Probe.unknown!!); val v = Nulls.inferred(w.value()!!); Probe.strict = v.value()!!; return "safe"', 'jar_unknown'),
    ('identity_wrapper_foreign_factory', 'val w = Probe.RuntimeLookalike.typed(Probe.unknown!!); Probe.strict = w.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_wrapper_reassigned', 'var w = Nulls.typed(Probe.unknown!!); w = Nulls.typed(Probe.source!!); Probe.strict = w.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_wrapper_asserted', 'val w = Nulls.typed(Probe.unknownSafe!!); Probe.strict = w!!.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'jar_unknown'),
    ('identity_wrapper_present', 'val w = Nulls.present(Probe.unknownSafe!!); Probe.strict = w.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
]


def root_assertion(kind, value):
    return {'bang': f'({value})!!', 'sure': f'Nulls.sure({value})',
            'objects': f'java.util.Objects.requireNonNull({value})'}[kind]


for identity in ('typed', 'inferred'):
    for assertion in ('bang', 'sure', 'objects'):
        for position in ('receiver', 'initializer'):
            for source, expectation in (('unknown', 'jar_unknown'), ('unknownSafe', 'jar_unknown'),
                                        ('source', 'ok'), ('nullable', 'array_error')):
                factory = f'Nulls.{identity}(Probe.{source}!!)'
                initializer = root_assertion(assertion, factory) if position == 'initializer' else factory
                receiver = root_assertion(assertion, 'w') if position == 'receiver' else 'w'
                result = 'Arrays.asList(Probe.strict!!).get(0).trim()' if source == 'source' else '"safe"'
                CASES.append((f'identity_assert_{identity}_{assertion}_{position}_{source}',
                              f'val w = {initializer}; Probe.strict = {receiver}.value()!!; return {result}', expectation))
CASES += [
    ('identity_assert_typed_chain', 'val a = Nulls.typed(Probe.unknown!!); val b = Nulls.sure(a); Probe.strict = java.util.Objects.requireNonNull(b).value()!!; return "safe"', 'jar_unknown'),
    ('identity_assert_inferred_chain', 'val a = Nulls.inferred(Probe.unknown!!); val b = Nulls.sure(a); Probe.strict = java.util.Objects.requireNonNull(b).value()!!; return "safe"', 'jar_unknown'),
    ('identity_assert_array_alias', 'val w = Nulls.typed(Probe.unknown!!); val xs = w!!.value()!!; Probe.strict = xs; return "safe"', 'jar_unknown'),
    ('identity_assert_message_initializer', 'val w = java.util.Objects.requireNonNull(Nulls.typed(Probe.unknown!!), "wrapper"); Probe.strict = w.value()!!; return "safe"', 'jar_unknown'),
    ('identity_assert_foreign_require', 'val w = Nulls.typed(Probe.unknown!!); Probe.strict = Probe.RootLookalike.requireNonNull(w).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_assert_foreign_sure', 'val w = Nulls.inferred(Probe.unknown!!); Probe.strict = Probe.RootLookalike.sure(w).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_assert_package_require', 'val w = Nulls.typed(Probe.unknown!!); Probe.strict = axl.lang.Impostor.requireNonNull(w).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_assert_package_sure', 'val w = Nulls.inferred(Probe.unknown!!); Probe.strict = axl.lang.Impostor.sure(w).value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_assert_reassigned', 'var w = Nulls.typed(Probe.unknown!!); w = Nulls.typed(Probe.source!!); Probe.strict = w!!.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
    ('identity_assert_present', 'val w = Nulls.present(Probe.unknownSafe!!); Probe.strict = w!!.value()!!; return Arrays.asList(Probe.strict!!).get(0).trim()', 'ok'),
]
NULLNESS = {'AXL102', 'AXL104'}
ERROR_LINE = re.compile(r'^.*: error:.*\[(AXL\d+)\]\s*$', re.MULTILINE)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(root):
    return {str(path.relative_to(root)): digest(path)
            for path in sorted(root.rglob('*')) if path.is_file()}


def expected_error(name, mode, line):
    expectation = next(policy for case, _, policy in CASES if case == name)
    diagnostic = re.search(r'(?:^|\s)error:\s*(.*?)\s*\[(AXL\d+)\]\s*$', line)
    if not diagnostic:
        return False
    message, code = diagnostic.groups()
    if expectation == 'jar_unknown':
        return (code == 'AXL104' and message ==
                'an array element comes from Java code without nullness annotations, but Java field `strict` '
                'requires a non-null element at this array level')
    if code != 'AXL102':
        return False
    if name == 'root_null_bad':
        return message == ('the value is `null`, but Java field `strict` requires a non-null value; '
                           'use `?.`, `?:`, a null check or `!!`')
    if name == 'marked_bad' and mode == 'default':
        # NullAway can reject this write before the supplemental checker runs.
        if message == 'type mismatch: expected `String []`, found `String? []`':
            return True
    targets = {
        'static_bad': 'strict', 'alias_bad': 'strict', 'conditional_bad': 'strict',
        'nullable_root_child_bad': 'nullableRoot', 'covariant_bad': 'objects',
        'nested_leaf_bad': 'strictDeep', 'nested_row_bad': 'strictDeep',
        'generic_bad': 'item', 'marked_bad': 'item',
        'conflicting_source_bad': 'strict', 'primitive_row_bad': 'strictInts',
    }
    if name.startswith('identity_') and expectation == 'array_error':
        targets[name] = 'strict'
    return name in targets and message == (
        f'an array element may be null, but Java field `{targets[name]}` '
        'requires a non-null element at this array level')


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


def sanitizer_metadata(javap_text):
    observed = {}
    for method, wrapper in (('requireNonNull', 'Typed'), ('sure', 'Inferred')):
        block = re.search(r'^  public static [^\n]*\b' + method
                          + r'\([^\n]*\);\n(.*?)(?=^  (?:public|private|protected)|^})',
                          javap_text, re.MULTILINE | re.DOTALL)
        if not block:
            raise RuntimeError(f'Missing root sanitizer: {method}')
        record = f'Laxl/lang/Nulls${wrapper}'
        descriptor = re.search(r'^\s+descriptor: ([^\n]+)$', block[1], re.MULTILINE)
        signature = re.search(r'Signature: #\d+\s+// ([^\n]+)', block[1])
        expected_descriptor = f'({record};){record};'
        expected_signature = f'({record}<*>;){record}<[Ljava/lang/String;>;'
        if not descriptor or descriptor[1] != expected_descriptor:
            raise RuntimeError(f'Unexpected runtime wrapper descriptor for {method}')
        if not signature or signature[1] != expected_signature:
            raise RuntimeError(f'Unexpected runtime wrapper generic signature for {method}')
        annotations = re.findall(
            r'\d+: #\d+\(\): METHOD_RETURN(?:, location=\[([^\]]+)\])?\n'
            r'\s+org\.jspecify\.annotations\.(NonNull|Nullable)', block[1])
        expected = [('', 'NonNull'), ('TYPE_ARGUMENT(0)', 'NonNull'),
                    ('TYPE_ARGUMENT(0), ARRAY', 'NonNull')]
        if sorted(annotations) != sorted(expected):
            raise RuntimeError(f'Unexpected runtime wrapper return qualifiers for {method}: {annotations}')
        observed[method] = {'descriptor': descriptor[1], 'signature': signature[1], 'annotations': annotations}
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
        fixtures = Path(__file__).resolve().parent/'array-stores'
        evidence['fixture_sha256'] = hashes(fixtures)
        evidence['runner_sha256'] = digest(Path(__file__).resolve())
        evidence['cli_sha256'] = hashes(cli)
        if len({name for name, _, _ in CASES}) != len(CASES):
            raise RuntimeError('Duplicate audit case name')
        if any(policy not in {'ok', 'array_error', 'marked_error', 'root_error', 'jar_unknown'}
               for _, _, policy in CASES):
            raise RuntimeError('Unknown audit expectation')
        suffix = '.exe' if os.name == 'nt' else ''
        java, javac, jar, javap = [jdk/'bin'/(name + suffix) for name in ('java', 'javac', 'jar', 'javap')]
        launcher = cli/'bin'/('axl.bat' if os.name == 'nt' else 'axl')
        for tool in (java, javac, jar, javap, launcher):
            if not tool.is_file():
                raise RuntimeError(f'Missing required tool: {tool}')
        jspecify = sorted((cli/'lib').glob('jspecify-*.jar'))
        if len(jspecify) != 1:
            raise RuntimeError(f'Expected one JSpecify jar in {cli / "lib"}, found {len(jspecify)}')
        runtime_jars = sorted((cli/'lib').glob('axl-runtime-*.jar'))
        if len(runtime_jars) != 1:
            raise RuntimeError('Expected one Axl runtime jar')
        fixture_cp = os.pathsep.join(map(str, [jspecify[0], runtime_jars[0]]))
        require_success(execute([java, '-version'], output/'jdk.log', 'jdk'), 'JDK identity')
        library = output/'library'
        library.mkdir()
        require_success(execute([javac, '--release', '21', '-proc:none', '-cp', fixture_cp,
                                 '-d', library, fixtures/'Probe.java', fixtures/'axl/lang/Impostor.java'], output/'library-javac.log',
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
            'strict': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'source': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'unknown': [('', 'NonNull')],
            'unknownSafe': [('', 'NonNull')],
            'nullable': [('', 'NonNull'), ('ARRAY', 'Nullable')],
            'nullableSource': [('', 'NonNull'), ('ARRAY', 'Nullable')],
            'nullableRoot': [('', 'Nullable'), ('ARRAY', 'NonNull')],
            'conflict': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY', 'Nullable')],
            'conflictSource': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY', 'Nullable')],
            'objects': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'strictDeep': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY, ARRAY', 'NonNull')],
            'deepSource': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY, ARRAY', 'Nullable')],
            'nullableDeep': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY, ARRAY', 'Nullable')],
            'nullableRows': [('', 'NonNull'), ('ARRAY', 'Nullable'), ('ARRAY, ARRAY', 'NonNull')],
            'rowSource': [('', 'NonNull'), ('ARRAY', 'Nullable'), ('ARRAY, ARRAY', 'NonNull')],
            'primitiveSource': [('', 'NonNull')],
            'primitiveMisuse': [('', 'NonNull'), ('ARRAY', 'NonNull'), ('ARRAY', 'Nullable')],
            'strictInts': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'sourceInts': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'nullableIntSource': [('', 'NonNull'), ('ARRAY', 'Nullable')],
            'nullableIntTarget': [('', 'NonNull'), ('ARRAY', 'Nullable')],
            'item': [('', 'NonNull'), ('ARRAY', 'NonNull')],
            'maybe': [('', 'NonNull'), ('ARRAY', 'Nullable')],
        }
        evidence['field_metadata'] = field_metadata(metadata.stdout, expected_fields)
        evidence['root_sanitizer_metadata'] = {}
        for index, owner in enumerate(('foreign.Probe$RootLookalike', 'axl.lang.Impostor')):
            details = execute([javap, '-v', '-p', '-classpath', api_jar, owner],
                              output/f'javap-root-sanitizer-{index}.log', 'javap-root-sanitizer')
            require_success(details, 'Root sanitizer metadata inspection')
            evidence['root_sanitizer_metadata'][owner] = sanitizer_metadata(details.stdout)
        if not re.search(r'RuntimeVisibleAnnotations:\n\s+\d+: #\d+\(\)\n'
                         r'\s+org\.jspecify\.annotations\.NullUnmarked', metadata.stdout):
            raise RuntimeError('Missing NullUnmarked fixture owner annotation')
        marked = execute([javap, '-v', '-p', '-classpath', api_jar, 'foreign.Probe$Marked'],
                         output/'javap-marked.log', 'javap-marked')
        require_success(marked, 'Marked field metadata inspection')
        evidence['marked_field_metadata'] = field_metadata(marked.stdout, {'item': [('ARRAY', 'NonNull')], 'maybe': [('ARRAY', 'Nullable')]})
        if not re.search(r'RuntimeVisibleAnnotations:\n\s+\d+: #\d+\(\)\n'
                         r'\s+org\.jspecify\.annotations\.NullMarked', marked.stdout):
            raise RuntimeError('Missing NullMarked owner annotation')
        item_block = re.search(r'^  public [^\n]*\bitem;\n(.*?)(?=^  public)', metadata.stdout,
                               re.MULTILINE | re.DOTALL)
        if not item_block or not re.search(r'Signature: #\d+\s+// \[TT;', item_block[1]):
            raise RuntimeError('Missing generic T[] field signature')
        box_block = re.search(r'^  public static [^\n]*\bbox\(\);\n(.*?)(?=^  (?:public|private|protected)|^})',
                              metadata.stdout, re.MULTILINE | re.DOTALL)
        if not box_block or not re.search(
                r'\d+: #\d+\(\): METHOD_RETURN, location=\[TYPE_ARGUMENT\(0\)\]\n'
                r'\s+org\.jspecify\.annotations\.Nullable', box_block[1]):
            raise RuntimeError('Missing nullable actual type argument in box() return metadata')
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
                        'package app\nimport foreign.Probe\nimport java.util.Arrays\nimport axl.lang.Nulls\nfn value(flag: Boolean) -> String {\n'
                        f'    {body}\n}}\n', encoding='utf-8')
                    if not binary:
                        (src/'foreign').mkdir()
                        shutil.copyfile(fixtures/'Probe.java', src/'foreign'/'Probe.java')
                        (src/'axl/lang').mkdir(parents=True)
                        shutil.copyfile(fixtures/'axl/lang/Impostor.java', src/'axl/lang/Impostor.java')
                    negative = binary if expectation == 'jar_unknown' else expectation != 'ok'
                    policy = 'must_reject' if negative else 'must_accept'
                    cell = {'case': name, 'binary': binary, 'mode': mode, 'policy': policy,
                            'expectation': expectation}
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
                                          and all(expected_error(name, mode, line) for line in error_lines))
                    problem = 'compiler emitted a crash marker' if crashed else None
                    if result.returncode != 0:
                        if not nullness_rejection:
                            problem = 'build failed without an exclusive case-specific field nullness rejection'
                        elif policy == 'must_accept':
                            problem = 'supported safe field operation was rejected'
                        else:
                            cell['verdict'] = 'nullness_rejection'
                    else:
                        # Execute every accepted cell; strict negatives that compile still fail below.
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
                            cell['stderr'] = runtime.stderr
                            if runtime.returncode != 0 or runtime.stdout != 'safe\nsafe\n' or runtime.stderr != '':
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
        }
        evidence['status'] = 'failed' if evidence['failures'] else 'passed'
        save()
        print(('FAIL' if evidence['failures'] else 'PASS') + ' array stores: ' + json.dumps(evidence['summary']))
        return 1 if evidence['failures'] else 0
    except BaseException as exc:
        evidence['status'] = 'interrupted' if isinstance(exc, KeyboardInterrupt) else 'failed'
        evidence['setup_or_process_failure'] = type(exc).__name__ + ': ' + str(exc)
        save()
        raise


if __name__ == '__main__':
    raise SystemExit(main())
