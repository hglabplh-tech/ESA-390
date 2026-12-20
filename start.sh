#!/bin/sh
# Prefer the packaged AOT build. Forward console options to either launch path.
set -eu
cd "$(dirname "$0")"
for path in ESA390-0.32.0.jar target/ESA390-0.32.0.jar; do
  if [ -f "$path" ]; then exec java -jar "$path" "$@"; fi
done
if command -v clojure >/dev/null 2>&1; then
  sh build-java.sh
  exec clojure -M -m esa390.es9000 "$@"
fi
exec lein run -m esa390.es9000 "$@"
