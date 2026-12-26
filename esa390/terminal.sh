#!/bin/sh
# A terminal does not open a local VM or create a CP state directory.
set -eu
exec sh "$(dirname "$0")/start.sh" --terminal "${1:-127.0.0.1}" "${2:-3270}"
