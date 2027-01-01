#!/bin/sh
# Install a fresh application directory without opening any VM state.
set -eu
if [ "$#" -ne 1 ]; then echo 'Usage: sh install837.sh /absolute/path/to/new-directory' >&2; exit 2; fi
case "$1" in /*) dest=$1 ;; *) echo 'Use an absolute destination' >&2; exit 2 ;; esac
cd "$(dirname "$0")"
test ! -e "$dest" && test ! -L "$dest" || { echo 'Destination already exists' >&2; exit 1; }
shasum -a 256 -c SHA256SUMS >/dev/null
mkdir "$dest"
# Copy only release members, never local states, disks or build output.
python3 - "$dest" <<'PY'
from pathlib import Path
import shutil,sys
dest=Path(sys.argv[1])
files=[line[66:] for line in Path('SHA256SUMS').read_text().splitlines()]
for path in files+['SHA256SUMS']:
    p=Path(path)
    if p.is_absolute() or '..' in p.parts or p.is_symlink(): raise ValueError(path)
    target=dest/p
    target.parent.mkdir(parents=True,exist_ok=True)
    with p.open('rb') as source, target.open('xb') as output:
        shutil.copyfileobj(source,output)
    shutil.copymode(p,target)
PY
cd "$dest"
shasum -a 256 -c SHA256SUMS >/dev/null
sh cli.sh RELEASE | grep -Fx 0.84.1
printf 'Installed in %s\n' "$dest"
