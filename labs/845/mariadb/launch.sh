#!/bin/sh
# Use a new lab state unless the caller explicitly supplies a directory.
set -eu
dir=${ESA390_LAB_DIR:-"$HOME/.esa390/guestlab"}
export ESA390_SQL_CONFIG="$dir/guest.properties"
ESA390_DB_LAB=$(cat "$dir/password")
export ESA390_DB_LAB
exec sh start.sh --state-dir "${1:-$(mktemp -d)}"
