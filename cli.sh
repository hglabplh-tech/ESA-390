#!/bin/sh
# Offline VM administration. See DISK-BACKUP.md and MIGRATION.md.
set -eu
base=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
case "${1:-HELP}" in
  --batch) shift; set -- BATCH "$@" ;;
  --gui) shift; set -- GUI "$@" ;;
  --console) shift; set -- CONSOLE "$@" ;;
  --help|-h) set -- HELP ;;
esac
exec sh "$base/vm-admin" "$@"
