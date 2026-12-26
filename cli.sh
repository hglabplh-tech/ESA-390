#!/bin/sh
# ESA390 0.81.9. Place beside vm-admin and the admin directory.
set -eu
base=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
case "${1:-}" in
  --help|-h) set -- HELP ;;
  --state-dir)
    if [ "$#" -ne 2 ] || [ -z "$2" ]; then
      echo 'Usage: sh cli.sh --state-dir DIRECTORY' >&2
      exit 2
    fi
    set -- CONSOLE "$2" ;;
esac
if [ ! -f "$base/vm-admin" ] || [ ! -d "$base/admin" ]; then
  echo 'Place cli.sh in the extracted esa390 directory beside vm-admin and admin/.' >&2
  exit 1
fi
exec sh "$base/vm-admin" "$@"
