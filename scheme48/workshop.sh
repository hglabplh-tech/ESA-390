#!/bin/sh
# Use a copy of the workshop files for local development.
set -eu
cd "$(dirname "$0")/.."
ref=${S48_HOME:-"$PWD/s48ref"}
vm="$ref/scheme48vm"
image="$ref/scheme48.image"
work=${S48_WORK:-"$PWD/scheme48/workshop"}
test -x "$vm" && test -r "$image" || { echo 'Build Scheme 48 first. Use absolute S48_HOME paths.' >&2; exit 1; }
case "${1:-repl}" in
  repl) cd "$work"; exec "$vm" -i "$image" ;;
  test) cd "$work"; exec "$vm" -i "$image" <test.in ;;
  resume) cd "$work"; exec "$vm" -i "$PWD/work.image" ;;
  cms) exec python3 scheme48/session.py "$vm" "$work/work.image" ;;
  *) echo 'Usage: sh scheme48/workshop.sh [repl|test|resume|cms]' >&2; exit 2 ;;
esac
