#!/bin/sh
# Offline VM administration. See DISK-BACKUP.md and MIGRATION.md.
set -eu
base=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec sh "$base/vm-admin" "$@"
