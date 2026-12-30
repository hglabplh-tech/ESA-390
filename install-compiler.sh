#!/bin/sh
# Copy source members only. No assembly, linking or module generation.
set -eu
[ "$#" = 1 ] || { echo 'Usage: sh install-compiler.sh STATE_DIRECTORY' >&2; exit 2; }
state=$(cd "$1" && pwd -P)
cd "$(dirname "$0")"
shasum -a 256 -c guest/CMS.SHA256 >/dev/null
exec java -cp ESA390-0.83.1.jar clojure.main tools/guest/install.clj "$state" guest/compiler guest/cmsbuild
