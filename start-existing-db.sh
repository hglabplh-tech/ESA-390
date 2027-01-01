#!/bin/sh
# Explicit directory, existing ESA390_STATE_DIR, state-dir.txt, or a macOS folder picker.
set -eu
[ "$#" -le 1 ] || exit 2
if [ "$#" -eq 1 ] && [ -z "$1" ]; then echo "Empty state path" >&2; exit 1; fi
state=${1:-${ESA390_STATE_DIR:-}}
if [ -z "$state" ] && [ -f "$HOME/.esa390/state-dir.txt" ]; then
  state=$(cat "$HOME/.esa390/state-dir.txt")
fi
if [ -z "$state" ] && command -v osascript >/dev/null; then
  state=$(osascript -e 'POSIX path of (choose folder with prompt "Choose the existing VM state folder containing cp.edn")')
fi
[ -n "$state" ] && [ -s "$state/cp.edn" ] || { echo 'Existing cp.edn required. VM not started.' >&2; exit 1; }
state=$(cd "$state" && pwd -P)
dir=${ESA390_LAB_DIR:-"$HOME/.esa390/guestlab"}
dir=$(cd "$dir" && pwd -P)
export ESA390_SQL_CONFIG="$dir/five.properties"
test -s "$dir/password" && grep -qx 'LAB.users=MAIN,HGLABPLH,ABBY,S48DEV,TOLL' "$ESA390_SQL_CONFIG" || exit 1
ESA390_DB_LAB=$(cat "$dir/password")
export ESA390_DB_LAB
cd "$(dirname "$0")"
printf 'Existing VM state: %s\n' "$state"
exec sh start.sh --state-dir "$state"
