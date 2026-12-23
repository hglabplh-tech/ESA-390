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
icon="$PWD/icons/es9000.icns"
cd "$origin"
if [ "$(uname -s)" = Darwin ] && [ -r "$icon" ]; then
    exec java "-Xdock:name=ES/9000" "-Xdock:icon=$icon" -Desa390.dock.configured=true -jar "$file" "$@"
fi
exec java -jar "$file" "$@"
