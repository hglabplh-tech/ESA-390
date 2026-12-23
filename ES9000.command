#!/bin/sh
# Launch the prebuilt ESA/390 application from Finder without rebuilding.
set -eu
cd "$(dirname "$0")"
if [ "$(uname -s)" = Darwin ] && [ -z "${JAVA_HOME:-}" ]; then
    JAVA_HOME=$(/usr/libexec/java_home -v 21)
    export JAVA_HOME
fi
exec sh ./start.sh "$@"
