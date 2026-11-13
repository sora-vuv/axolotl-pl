#!/usr/bin/env python3
"""Compile a release-preparation runtime and legacy client once, then swap runtime only."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile

BASELINE = 'e8a8454ae951fb5b17f5260004eaf1e3ae1a55ed'
SOURCE = Path(__file__).resolve().parent


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(directory):
    return {p.relative_to(directory).as_posix(): digest(p) for p in sorted(directory.rglob('*.class'))}


def api(text):
    result = set()
    declaration = ''
    for line in text.splitlines():
        line = line.strip()
        if line.startswith('descriptor:'):
            descriptor = line.split(':', 1)[1].strip()
            head = declaration.split('(', 1)[0] if '(' in declaration else declaration.removesuffix(';')
            name = head.rsplit(' ', 1)[-1]
            result.add((name, descriptor, 'static' in declaration.split()))
        elif line.endswith(';'):
            declaration = line
    return result


def main():
    if not __debug__:
        raise RuntimeError('Run without -O: assertions are part of this audit')
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, required=True)
    parser.add_argument('--jdk', type=Path, required=True)
    parser.add_argument('--jspecify', type=Path, required=True)
    parser.add_argument('--runtime', type=Path, required=True, help='Current runtime jar to test')
    parser.add_argument('--output-dir', type=Path, required=True, help='New directory for evidence')
    args = parser.parse_args()
    repo, jdk, jspecify = args.repo.resolve(), args.jdk.resolve(), args.jspecify.resolve()
    current = args.runtime.resolve(strict=True)
    root = args.output_dir.resolve()
    # Never clear an existing directory, including one supplied by mistake.
    root.mkdir(parents=True, exist_ok=False)
    logs = root/'logs'
    logs.mkdir(exist_ok=True)
    commands = []
    def run(name, argv):
        commands.append(argv)
        p = subprocess.run(argv, cwd=repo, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=120)
        (logs/(name+'.log')).write_text(p.stdout)
        assert p.returncode == 0, f'{name} failed; see {logs/(name+".log")}'
        return p.stdout
    def git(*argv):
        return subprocess.check_output(['git', *argv], cwd=repo)
    files = git('ls-tree', '-r', '--name-only', BASELINE, 'axl-runtime/src/main/java').decode().splitlines()
    source = root/'old-src'
    old, client = root/'old-classes', root/'client-classes'
    for directory in (source, old, client):
        directory.mkdir()
    source_hashes = {}
    for name in files:
        if not name.endswith('.java'): continue
        text = git('show', BASELINE+':'+name)
        relative = Path(name).relative_to('axl-runtime/src/main/java')
        destination = source/relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_bytes(text)
        source_hashes[str(relative)] = digest(destination)
    data = root/'data'
    data.mkdir(exist_ok=True)
    (data/'valid.csv').write_text('2,500\n1,700\n')
    (data/'invalid.csv').write_text('2,500\noops,100\n')
    assert not (data/'missing.csv').exists()
    run('compile-old-runtime', [str(jdk/'bin/javac'), '--release', '21', '-cp', str(jspecify), '-d', str(old), *map(str, sorted(source.rglob('*.java')))])
    old_cp = os.pathsep.join(map(str, (old, jspecify)))
    client_source = SOURCE/'client-src/legacy/LegacyClient.java'
    run('compile-legacy-client', [str(jdk/'bin/javac'), '--release', '21', '-cp', old_cp, '-d', str(client), str(client_source)])
    assert not (client/'axl').exists(), 'client directory must not contain copied runtime classes'
    before = hashes(client)
    old_execution_cp = os.pathsep.join(map(str, (client, old, jspecify)))
    current_execution_cp = os.pathsep.join(map(str, (client, current, jspecify)))
    assert str(old) not in current_execution_cp
    baseline_output = run('run-old-runtime', [str(jdk/'bin/java'), '-ea', '-cp', old_execution_cp, 'legacy.LegacyClient', str(data), str(old)])
    assert hashes(client) == before
    current_output = run('run-current-runtime', [str(jdk/'bin/java'), '-ea', '-cp', current_execution_cp, 'legacy.LegacyClient', str(data), str(current)])
    assert current_output == baseline_output
    assert hashes(client) == before, 'client classes changed between executions'
    missing = {}
    for file in sorted(old.rglob('*.class')):
        name = file.relative_to(old).with_suffix('').as_posix().replace('/', '.')
        old_api = run('old-api-'+name, [str(jdk/'bin/javap'), '-classpath', old_cp, '-public', '-s', name])
        new_api = run('current-api-'+name, [str(jdk/'bin/javap'), '-classpath', os.pathsep.join((str(current),str(jspecify))), '-public', '-s', name])
        absent = sorted(api(old_api) - api(new_api))
        if absent: missing[name] = absent
    metadata = {
        'baseline_commit': BASELINE,
        'baseline_description': git('show','-s','--format=%s%n%cI',BASELINE).decode().strip(),
        'baseline_identity_limit': '0.3.0 release-preparation source commit, not an independently verified published tag/artifact',
        'current_revision': git('rev-parse','HEAD').decode().strip(),
        'jdk': run('java-version',[str(jdk/'bin/java'),'-version']).strip(),
        'jspecify': {'path':str(jspecify),'sha256':digest(jspecify)},
        'current_runtime': {'path':str(current),'sha256':digest(current),'manifest':zipfile.ZipFile(current).read('META-INF/MANIFEST.MF').decode()},
        'old_source_sha256': source_hashes,
        'old_class_sha256': hashes(old),
        'client_source_sha256': digest(client_source),
        'client_class_sha256_before_and_after': before,
        'old_execution_classpath':old_execution_cp,
        'current_execution_classpath':current_execution_cp,
        'commands':commands,
        'missing_old_public_descriptors':missing,
        'old_runtime_output':baseline_output,
        'current_runtime_output':current_output,
    }
    (root/'evidence.json').write_text(json.dumps(metadata,indent=2)+'\n')
    assert not missing, missing
    print(current_output.strip())
    print(f'PASS: {len(hashes(old))} legacy runtime classes retain all observed public member descriptors; unchanged legacy client executed against current runtime only.')


if __name__=='__main__': main()
