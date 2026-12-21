#!/bin/sh
# Run both build stages, stop on the first failure.
set -eu
cd "$(dirname "$0")"
sh build-java.sh
sh build-uberjar.sh "$@"
