"""Compare transactional JDBC ledger behavior with an independent integer model."""
import json
import random


def verify_jdbc(run, data):
    maximum = (1 << 63) - 1
    balances, memos = {}, {}
    commands, expected = [], []

    def number(text):
        value = int(text)
        if not -(1 << 63) <= value <= maximum:
            raise ValueError('outside Long range')
        return value

    def command(line):
        fields = line.split('|')
        result = 'error: invalid command'
        try:
            if fields[0] == 'INSERT' and len(fields) == 4:
                _, name, raw, memo = fields
                cents = number(raw)
                if name in balances or cents < 0:
                    result = 'error: integrity'
                else:
                    balances[name] = cents
                    memos[name] = memo
                    result = 'inserted'
            elif fields[0] == 'MOVE' and len(fields) == 4:
                _, source, target, raw = fields
                cents = number(raw)
                if cents <= 0:
                    result = 'invalid amount'
                elif source not in balances or balances[source] < cents:
                    result = 'insufficient'
                elif target not in balances:
                    result = 'missing recipient'
                elif balances[target] + cents - (cents if target == source else 0) > maximum:
                    result = 'error: numeric range'
                else:
                    balances[source] -= cents
                    balances[target] += cents
                    result = 'transferred'
            elif fields[0] == 'BALANCE' and len(fields) == 2:
                name = fields[1]
                result = f'{balances[name]}|{memos[name]}' if name in balances else 'missing'
        except ValueError:
            result = 'error: invalid number'
        commands.append(line)
        expected.append(result)

    names = [f'a{i}' for i in range(8)]
    for i, name in enumerate(names):
        command(f'INSERT|{name}|{8_000_000_000 + i}|{["<null>", "", "memo café", "ёжик"][i % 4]}')
    command('INSERT|max|' + str(maximum) + '|ceiling')
    for line in ['INSERT|a0|1|duplicate', 'INSERT|bad|-1|negative', 'BALANCE|bad',
                 'MOVE|a0|max|1', 'BALANCE|a0', 'BALANCE|max',
                 'MOVE|a0|missing|1', 'BALANCE|a0', 'MOVE|missing|a0|1',
                 'MOVE|max|max|1', 'BALANCE|max', 'MOVE|a0|a0|1', 'BALANCE|a0',
                 'MOVE|a0|a1|0', 'MOVE|a0|a1|-1', 'MOVE|a0|a1|oops',
                 'MOVE|a0|a1|9223372036854775808', 'INSERT|oops|NaN|x',
                 'UNKNOWN', 'MOVE|a0', 'BALANCE|missing']:
        command(line)
    rng = random.Random(71)
    for index in range(300):
        source, target = rng.choice(names + ['max', 'missing']), rng.choice(names + ['max', 'missing'])
        cents = rng.choice([-1, 0, 1, 10, (1 << 31) + 5, rng.randrange(1, 20_000_000_000)])
        command(f'MOVE|{source}|{target}|{cents}')
        if index % 10 == 0:
            for name in names + ['max', 'missing']:
                command('BALANCE|' + name)
    for name in names + ['max', 'missing']:
        command('BALANCE|' + name)
    fixture = data/'commands.txt'
    fixture.write_text('\n'.join(commands) + '\n', encoding='utf-8')
    expected_text = '\n'.join(expected) + '\n'
    (data/'expected.txt').write_text(expected_text, encoding='utf-8')
    actual = run(fixture)
    assert actual == expected_text, 'JDBC ledger differs from the model; compare run-1.log and data/expected.txt'
    assert run() == 'usage: Ledger <commands.txt>\n'
    evidence = dict(seed=71, commands=len(commands), random_transfers=300,
                    balance_checks=sum(line.startswith('BALANCE|') for line in commands),
                    nullable_and_unicode_memos=True, rollback_after_debit=True,
                    oracle='Python integer model, with atomic transfer and signed 64-bit bounds')
    (data/'model.json').write_text(json.dumps(evidence, indent=2) + '\n')
    return evidence
