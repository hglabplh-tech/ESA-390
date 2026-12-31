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
cd "$origin"
exec java -jar "$file" "$@"
