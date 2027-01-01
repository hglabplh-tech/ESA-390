#!/bin/sh
# Install guestdb-direct/ immediately below the emulator project root.
set -eu
umask 077
state=${1:-${ESA390_STATE_DIR:-}}
[ -n "$state" ] && [ -s "$state/cp.edn" ] || { echo 'Pass the existing VM state folder containing cp.edn'; exit 2; }
state=$(cd "$state" && pwd -P)
dir="$HOME/.esa390/esawork-direct"
test -s "$dir/work.properties"
ESA390_DB_WORK=$(cat "$dir/work")
export ESA390_DB_WORK
cfg=${ESA390_SQL_CONFIG:-$HOME/.esa390/guestlab/five.properties}
if [ -n "${ESA390_SQL_CONFIG:-}" ] && [ ! -r "$cfg" ]; then echo "Unreadable SQL configuration"; exit 1; fi
tmp=$(mktemp "$dir/session.XXXXXX")
trap 'rm -f "$tmp"' EXIT
if [ -f "$cfg" ]; then
  if grep -Eq '^[[:space:]]*WORK[.]' "$cfg"; then echo 'Alias collision'; exit 1; fi
  cat "$cfg" >"$tmp"
  echo >>"$tmp"
  if [ "$cfg" = "$HOME/.esa390/guestlab/five.properties" ]; then
    ESA390_DB_LAB=$(cat "$HOME/.esa390/guestlab/password")
    export ESA390_DB_LAB
  fi
fi
cat "$dir/work.properties" >>"$tmp"
export ESA390_SQL_CONFIG="$tmp"
ESA390_MARIA_URL=$(cat "$dir/url")
ESA390_MARIA_SECRET=$(cat "$dir/ddl")
export ESA390_MARIA_URL ESA390_MARIA_SECRET ESA390_MARIA_USER=esa_ddl ESA390_MARIA_ADMIN=MAIN
cd "$(dirname "$0")/.."
sh start.sh --state-dir "$state"
