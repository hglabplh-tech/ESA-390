#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
LAB=$(mktemp -d)
export LAB
trap 'rm -rf "$LAB"' EXIT
j() { java -Xmx1500m -cp ESA390-0.84.1.jar:test:CICS/test clojure.main "$@"; }
j -e '(require (quote esa390.lab)) (esa390.lab/create! (System/getenv "LAB"))'
hash=$(shasum "$LAB"/MAIN-193-*.fba)
sh install-compiler.sh "$LAB"
echo "$hash" | shasum -c -
sh install-compiler.sh "$LAB"
j verification/rebuild831.clj
