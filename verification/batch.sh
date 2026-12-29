#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sh cli.sh --batch examples/host/check.batch
printf '%s\n' '# test' '"RELEASE"' | sh cli.sh --batch -
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
rc=0
printf 'RELEASE\nINVALID\nVERSION\n' | sh cli.sh --batch - >"$tmp/log" 2>&1 || rc=$?
test "$rc" = 8
grep 'Line 2 stopped' "$tmp/log" >/dev/null
if grep 'Line 3' "$tmp/log"; then exit 1; fi
rc=0
printf 'RELEASE\nHOST "unclosed\n' | sh cli.sh --batch - >"$tmp/log" 2>&1 || rc=$?
test "$rc" = 8
grep 'Invalid quoting on line 2' "$tmp/log" >/dev/null
if grep 'Line 1' "$tmp/log"; then exit 1; fi
echo 'Batch checks passed'
