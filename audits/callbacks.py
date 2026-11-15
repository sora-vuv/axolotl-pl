#!/usr/bin/env python3
"""Verify explicit CompletableFuture/Result callbacks against an independent integer model."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import random
import re
import subprocess


DEFAULT = ['21', 'bad', '-1', '1073741824', 'throw', '0']
TAIL = ('completion=[second, first]\n'
        'ordered=[Err[error=blocked], Ok[value=3]]\n'
        'Ok[value=9]\nErr[error=null]\nErr[error=exception]\n')


def expected(inputs):
    lines = []
    transformed = flattened = recovered = 0
    for text in inputs:
        if text == 'throw':
            lines.append('Err[error=worker-failed]')
            recovered += 1
            continue
        number = int(text) if re.fullmatch(r'[+-]?[0-9]+', text) else None
        if number is None or not -(2**31) <= number < 2**31:
            lines.append('Err[error=invalid]')
        elif number < 0:
            lines.append('Err[error=negative]')
        else:
            transformed += 1
            if number * 2 >= 2**31:
                lines.append('Err[error=worker-failed]')
                recovered += 1
                continue
            lines.append(f'Ok[value={number * 2}]')
        flattened += 1
    lines.append(f'counts={len(inputs)}:{transformed}:{flattened}:{recovered}')
    return '\n'.join(lines) + '\n' + TAIL


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    if not __debug__:
        raise RuntimeError('Run without -O: assertions are part of this audit')
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jdk', type=Path, required=True)
    parser.add_argument('--cli-home', type=Path, required=True)
    parser.add_argument('--output-dir', type=Path, required=True, help='New directory for evidence')
    args = parser.parse_args()
    jdk, cli, output = args.jdk.resolve(), args.cli_home.resolve(), args.output_dir.resolve()
    output.mkdir(parents=True, exist_ok=False)
    case = Path(__file__).resolve().parent.parent/'tests/conformance/explicit_result_callbacks'
    env = dict(os.environ, JAVA_HOME=str(jdk))
    java = jdk/'bin'/('java.exe' if os.name == 'nt' else 'java')
    launcher = cli/'bin'/('axl.bat' if os.name == 'nt' else 'axl')
    commands = []

    def execute(argv, log, timeout=90):
        commands.append(list(map(str, argv)))
        result = subprocess.run(list(map(str, argv)), env=env, text=True, encoding='utf-8',
                                capture_output=True, timeout=timeout)
        log.write_text(result.stdout + result.stderr, encoding='utf-8')
        assert result.returncode == 0, f'{argv}: see {log}'
        return result.stdout

    rng = random.Random(104)
    edges = ['', ' 2', '2 ', '+2', '0001', '-0', '-2147483648', '2147483647',
             '2147483648', '-2147483649', '1073741823', '1073741824', '--1', 'throw']
    seeded = [rng.choice([str(rng.randrange(-5000, 5001)), str(rng.randrange(2**29, 2**32)),
                          'bad', 'throw']) for _ in range(128)]
    batches = [('default', DEFAULT, []), ('edges', edges, edges), ('seeded', seeded, seeded),
               ('repeated', ['throw', 'bad', '7', '-1'] * 16, ['throw', 'bad', '7', '-1'] * 16)]
    assert expected(DEFAULT) == (case/'expected.out').read_text(encoding='utf-8')
    execute([java, '-version'], output/'jdk.log')
    modes = {}
    for mode in ['default', 'supplemental']:
        work = output/mode
        work.mkdir()
        command = [launcher, '--no-daemon', 'build', case/'src', '-d', work/'classes', '-s', work/'generated']
        if mode == 'supplemental':
            command.append('--no-null-checks')
        execute(command, work/'build.log')
        cp = os.pathsep.join([str(work/'classes'), str(cli/'lib'/'*')])
        for name, inputs, argv in batches:
            wanted = expected(inputs)
            (work/f'{name}-expected.txt').write_text(wanted, encoding='utf-8')
            actual = execute([java, '-cp', cp, 'app.Main', *argv], work/f'{name}-run.log', timeout=30)
            assert actual == wanted, f'{mode}/{name}: output differs from independent model'
        modes[mode] = {'batches': len(batches), 'inputs': sum(len(inputs) for _, inputs, _ in batches)}
    evidence = {'seed': 104, 'modes': modes, 'commands': commands,
                'source_sha256': {str(p.relative_to(case)): digest(p) for p in (case/'src').rglob('*') if p.is_file()},
                'cli_jars_sha256': {p.name: digest(p) for p in sorted((cli/'lib').glob('*.jar'))},
                'oracle': 'Python unbounded integers, ASCII parse validity and signed Int limits; exact ordered output/callback counts',
                'controlled_reverse_completion': True, 'virtual_workers': True}
    (output/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n', encoding='utf-8')
    print('PASS typed callbacks: ' + json.dumps(modes))


if __name__ == '__main__':
    main()
