#!/bin/sh
# Stage 3. Prefer a local build. Build automatically when both candidates are missing.
set -eu
origin=$PWD
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; export PATH; fi
name=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
test -n "$name"
case "${1:-}" in
  --build) shift; sh build.sh ;;
  --offline|--lein) mode=$1; shift; sh build.sh "$mode" ;;
esac
if [ ! -s "target/$name" ] && [ ! -s "$name" ]; then sh build.sh; fi
file="target/$name"
if [ ! -s "$file" ]; then file="$name"; fi
echo "[3/3] $file"
file="$PWD/$file"
. ./scheme48/auto-env.sh
if [ "${1:-}" = --terminal ]; then
  cd "$origin"
  exec java -jar "$file" "$@"
fi
. ./guestdb-direct/auto-env.sh
if [ "${ESA390_LAN_TLS:-0}" = 1 ]; then
  . ./lan/tls.sh
  trap 'rm -f "$tls_args" "${db_tmp:-}"' EXIT
  cd "$origin"
  java "@$tls_args" -jar "$file" "$@"
elif [ -n "$db_tmp" ]; then
  cd "$origin"
  java -jar "$file" "$@"
else
  cd "$origin"
  exec java -jar "$file" "$@"
fi
