#!/bin/sh
# ALGOL-832.md
set -eu
cd "$(dirname "$0")/.."
job=$(mktemp)
trap 'rm -f "$job"' EXIT
python3 tools/guest/mvs.py guest/algol/INPUT.ALGOL guest/algol/ALGMVS.MODULE "${L210_LIB:-guest/algol/IHIFSAIN.TEXT}" >"$job"
printf '//SYSIN DD *\n 123;\n/*\n//ALGLDD01 DD SYSOUT=*\n' >>"$job"
java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/mvs832.clj "$job"
