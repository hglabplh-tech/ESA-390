#!/bin/sh
# Start only an existing host. The operator chooses the listener after IPL.
set -eu
[ "$#" = 1 ] && [ -s "$1/cp.edn" ] || { echo 'Usage: sh start-lan.sh /path/to/existing-state' >&2; exit 2; }
export ESA390_LAN_TLS=1
exec sh "$(dirname "$0")/start.sh" --state-dir "$1"
