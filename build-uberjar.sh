#!/bin/sh
# Compatibility entry point for the portable build.
exec sh "$(dirname "$0")/build.sh" "$@"
