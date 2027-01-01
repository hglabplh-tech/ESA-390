#!/bin/sh
# Optional host equivalent of EXEC DBALL.
set -eu
cd "$(dirname "$0")"
for name in database tables indexes; do mariadb "$@" <"sql/$name.sql"; done
sh verify.sh "$@"
