#!/bin/sh
# The same offline Java builder serves all operating systems.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; export PATH; fi
if [ "${1:-}" = --lein ]; then exec lein uberjar; fi
exec java Build.java "$@"
