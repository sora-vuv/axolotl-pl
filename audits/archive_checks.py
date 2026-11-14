"""Check a bounded ZIP inspector against fixture bytes and Python CRC32."""
import base64
import csv
import io
import json
import random
import struct
import warnings
import zipfile
import zlib


def verify_archives(run, data):
    rng = random.Random(78)
    valid, invalid = {}, {}

    def archive(name, entries, compression=zipfile.ZIP_DEFLATED):
        path = data / name
        with warnings.catch_warnings():
            warnings.simplefilter('ignore', UserWarning)  # Intentional duplicate-name fixture.
            with zipfile.ZipFile(path, 'w', compression=compression) as out:
                for entry, payload in entries:
                    info = zipfile.ZipInfo(entry, date_time=(2020, 1, 1, 0, 0, 0))
                    info.compress_type = compression
                    out.writestr(info, payload)
        return path

    def good(name, entries, compression=zipfile.ZIP_DEFLATED):
        archive(name, entries, compression)
        valid[name] = entries

    good('empty.zip', [])
    mixed = [('nested/', b''), ('nested/empty', b''), ('nested/ёжик,λ.txt', 'café λ\n'.encode()),
             ('😀.bin', rng.randbytes(262145)), ('a', b'first'), ('z', b'last')]
    good('mixed.zip', mixed)
    good('stored.zip', mixed, zipfile.ZIP_STORED)
    for i in range(10):
        entries = [(f'dir-{j}/item-λ-{i}.bin', rng.randbytes(rng.choice([0, 1, 8191, 8192, 8193, 65536])))
                   for j in range(rng.randrange(1, 9))]
        rng.shuffle(entries)
        good(f'random-{i}.zip', entries, rng.choice([zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED]))
    good('entry-boundary.zip', [('limit', b'a' * 1048576)])
    good('total-boundary.zip', [('limit-a', b'a' * 1048576), ('limit-b', b'b' * 1048576)])
    good('count-boundary.zip', [(f'entry-{i:03}', b'') for i in range(128)])

    def bad(name, entries, reason):
        archive(name, entries)
        invalid[name] = reason

    for i, name in enumerate(['../outside', 'a/../outside', '/absolute', 'C:/drive', 'a\\b',
                              'a//b', './a', 'a/.', 'a\nb', 'a\tb', 'a/\x01b']):
        bad(f'name-{i}.zip', [(name, b'x')], 'invalid-name')
    bad('duplicate.zip', [('same', b'first'), ('same', b'second')], 'duplicate-name')
    bad('entry-limit.zip', [('large', b'x' * 1048577)], 'entry-limit')
    bad('total-limit.zip', [(f'large-{i}', bytes([i]) * 800000) for i in range(3)], 'total-limit')
    bad('count-limit.zip', [(f'entry-{i}', b'') for i in range(129)], 'too-many-entries')
    for name, contents in [('not-zip.zip', b'not a zip'), ('truncated.zip', (data / 'mixed.zip').read_bytes()[:-12])]:
        (data / name).write_bytes(contents)
        invalid[name] = 'invalid-archive'

    # ZipFile streams do not verify CRC themselves. Alter only the central directory CRC.
    path = archive('wrong-crc.zip', [('data', b'checksum-data')])
    encoded = bytearray(path.read_bytes())
    central = encoded.index(b'PK\x01\x02')
    encoded[central + 16] ^= 1
    path.write_bytes(encoded)
    invalid[path.name] = 'checksum'

    # A false small size must not bypass the actual decompressed byte bound.
    path = archive('false-size.zip', [('data', b'x' * 1048577)])
    encoded = bytearray(path.read_bytes())
    central = encoded.index(b'PK\x01\x02')
    struct.pack_into('<I', encoded, central + 24, 1)
    path.write_bytes(encoded)
    invalid[path.name] = 'entry-limit'

    expected = {}
    checked_entries = checked_bytes = 0
    for name, entries in valid.items():
        rows = list(csv.DictReader(io.StringIO(run(data / name))))
        # Java String ordering uses UTF-16 code units, including supplementary names.
        ordered = sorted(entries, key=lambda item: item[0].encode('utf-16-be'))
        wanted = [{'nameBase64': base64.b64encode(entry.encode()).decode(), 'bytes': str(len(payload)),
                   'crc32': str(zlib.crc32(payload)), 'directory': str(entry.endswith('/')).lower()}
                  for entry, payload in ordered]
        assert rows == wanted, (name, rows, wanted)
        expected[name] = wanted
        checked_entries += len(entries)
        checked_bytes += sum(len(payload) for _, payload in entries)
    for name, reason in invalid.items():
        actual = run(data / name)
        assert actual == f'ERR {reason}\n', (name, actual, reason)
        expected[name] = f'ERR {reason}\n'
    assert run(data / 'missing.zip') == 'ERR invalid-archive\n'
    assert run() == 'usage: Archives <file.zip>\n'
    assert run(data / 'empty.zip', 'extra') == 'usage: Archives <file.zip>\n'
    (data / 'expected.json').write_text(json.dumps(expected, indent=2) + '\n')
    return {'seed': 78, 'valid_archives': len(valid), 'invalid_archives': len(invalid),
            'entries': checked_entries, 'uncompressed_bytes': checked_bytes,
            'error_and_usage_cases': len(invalid) + 3,
            'oracle': 'fixture payload bytes and zlib.crc32; independent of ZIP metadata'}
