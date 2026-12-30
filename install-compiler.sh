#!/bin/sh
# Copy source members only. No assembly, linking or module generation.
set -eu
upgrade=no
if [ "${1:-}" = --upgrade-831 ]; then upgrade=yes; shift; fi
[ "$#" = 1 ] || { echo 'Usage: sh install-compiler.sh [--upgrade-831] STATE_DIRECTORY' >&2; exit 2; }
state=$(cd "$1" && pwd -P)
cd "$(dirname "$0")"
shasum -a 256 -c guest/CMS.SHA256 >/dev/null
exec java -Desa390.upgrade831="$upgrade" -cp ESA390-0.83.7.jar clojure.main tools/guest/install.clj "$state" guest/compiler guest/cmsbuild
