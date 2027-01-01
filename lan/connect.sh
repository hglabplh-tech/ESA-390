#!/bin/sh
set -eu
cd "$(dirname "$0")"
. ./tls.sh
java "@$tls_args" -jar ESA3270.jar "${1:?Server name or address required}" "${2:-3270}"
