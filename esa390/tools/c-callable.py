"""Produce a callable C payload for the SVC 254 ABI in C-ASSEMBLER.md."""
from pathlib import Path
import argparse

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("source", type=Path)
args = parser.parse_args()
data = args.source.read_bytes()
data.decode("utf-8")
if not 1 <= len(data) <= 65536:
    parser.error("C source must be 1..65536 bytes")
print(f"CENTRY   DC F'-{len(data)}'")
hexdata = data.hex().upper()
for offset in range(0, len(hexdata), 52):
    print(f"         DC X'{hexdata[offset:offset+52]}'")
