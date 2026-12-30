#!/bin/sh
# Run in a freshly configured host reference tree after rebuild.sh.
set -eu
tmp=$(mktemp)
trap 'rm -f "$tmp"' EXIT
while read -r name type path; do
  [ "$type" = C ] || continue
  defs=-DHAVE_CONFIG_H
  case $name in S48V*|S48O*) defs="$defs -D__COMPILING_SCHEME48_ITSELF__";; esac
  case $path in *-32.c) echo "$path SKIP 32-bit unit on reference host"; continue;; esac
  if gcc -std=c90 -pedantic-errors -fsyntax-only $defs -Ic -Ic/net -Ic/bibop -DDEFAULT_IMAGE_NAME='"scheme48.image"' -DS48_HOST_ARCHITECTURE='"reference"' "c/$path" >"$tmp" 2>&1; then
    echo "$path OK"
  else
    echo "$path FAIL $(grep 'error:' "$tmp"|head -1)"
  fi
done < "$1/S48MAP.DATA"
