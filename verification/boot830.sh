#!/bin/sh
set -eu
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
jar=ESA390-0.83.7.jar
run() { java -cp "$jar:test:CICS/test" clojure.main "$@"; }
run tools/guest/boot.clj "$d/MIXED.fba" guest/boot/START.ASSEMBLE guest/boot/SERVICE.C
run tools/guest/boot.clj "$d/CARDS.fba" guest/boot/DEVICES.ASSEMBLE
run tools/guest/boot.clj "$d/NATIVE.fba" guest/boot/DEVICES.C
run tools/guest/boot.clj "$d/SHELL.fba" guest/boot/CONSOLE.ASSEMBLE guest/boot/SHELL.C
run verification/boot830.clj "$d"
run verification/console830.clj "$d"
