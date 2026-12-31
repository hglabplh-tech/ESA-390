"""Reproduce the guest ALGOL F source set from the two original L210 archives."""
import argparse
import gzip
import hashlib
from pathlib import Path
import re
import subprocess
import tarfile

HERE = Path(__file__).resolve().parent
ARCHIVES = {
    'compressFileName.tar.gz': ('44c3ded0c3e4e881751ab059455e502bc8fdf9531de3dd89e06f3e44f4ba64fc', 'MAC', 4),
    'compressFileName2.tar.gz': ('287beaafefc9720328fd77dea56147e1fadd10b43d097d7c59d3e96da51ae7e9', 'ASM', 36),
}


def digest(data):
    """Match the exact input bytes before decoding any nested members."""
    return hashlib.sha256(data).hexdigest()


def members():
    """Only read ordinary deck files. Ignore directory and AppleDouble records."""
    decks = {}
    for filename, (expected, kind, count) in ARCHIVES.items():
        archive = HERE / filename
        if digest(archive.read_bytes()) != expected:
            raise ValueError('Archive differs: ' + filename)
        suffix, target = ('mac.gz', 'MACRO') if kind == 'MAC' else ('asm', 'ASSEMBLE')
        first = len(decks)
        with tarfile.open(archive, 'r:gz') as package:
            for info in package:
                if not info.isfile() or Path(info.name).name.startswith('._'):
                    continue
                m = re.fullmatch(r'RLIBRARY\.L210\.' + kind + r'/([A-Z0-9]{1,8})\.' + re.escape(suffix), info.name)
                if not m:
                    raise ValueError(info.name)
                name = m[1] + '.' + target
                if name in decks:
                    raise ValueError('Duplicate ' + name)
                data = package.extractfile(info).read()
                decks[name] = gzip.decompress(data) if kind == 'MAC' else data
        if len(decks) - first != count:
            raise ValueError('Incomplete ' + kind)
    return decks


def main():
    """Patch a new staging directory and compare every byte with the CMS install set."""
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('destination', type=Path, help='New directory, never an existing disk or source tree')
    out = args.parse_args().destination.resolve()
    decks = members()
    out.mkdir(parents=True, exist_ok=False)
    for name, data in decks.items():
        if data != (HERE / 'original' / name).read_bytes():
            raise ValueError('Changed original ' + name)
        (out / name).write_bytes(data)
    subprocess.run(['patch', '-p1', '-F', '0', '-i', str(HERE / 'guest.patch')],
                   cwd=out, stdin=subprocess.DEVNULL, check=True)
    for name in decks:
        if (out / name).read_bytes() != (HERE.parent / 'cmsbuild' / name).read_bytes():
            raise ValueError('Guest mismatch ' + name)
    print('L210 verified: 36 assembler members and 4 macros reproduced exactly.')


if __name__ == '__main__':
    main()
