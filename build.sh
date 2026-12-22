#!/bin/sh
# Run both build stages, stop on the first failure.
set -eu
cd "$(dirname "$0")"
sh build-java.sh
ESA390_JAVA_READY=1 sh build-uberjar.sh "$@"
