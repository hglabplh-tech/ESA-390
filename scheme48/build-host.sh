#!/bin/sh
# Build the upstream VM and ordinary image in a new, private work tree.
set -eu
cd "$(dirname "$0")/.."
dest=${1:-"$PWD/s48ref"}
case "$dest" in
  /*) ;;
  *) dest="$PWD/$dest" ;;
esac
case "$dest" in *[!A-Za-z0-9_./-]*) echo 'Use a plain path without spaces for upstream make' >&2; exit 2;; esac
for tool in cc make tar shasum python3; do
  command -v "$tool" >/dev/null || { echo "Missing tool $tool" >&2; exit 2; }
done
archive=scheme48/scheme48-1.9.3.tgz
python3 scheme48/verify.py "$archive"
sh scheme48/reference.sh "$archive" "$dest"
printf 'Start your local session with\npython3 scheme48/session.py "%s/scheme48vm" "%s/scheme48.image"\n' "$dest" "$dest"
