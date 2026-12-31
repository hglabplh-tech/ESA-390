#!/bin/sh
# C90-835.md
set -eu
cd "$(dirname "$0")/.."
jar=${ESA_C_JAR:-ESA390-0.83.8.jar}
for suite in compiler835 numbers835; do
  java -cp "$jar:test:CICS/test" clojure.main "verification/$suite.clj"
done
if [ "$#" = 0 ]; then
  echo "Scheme 48 tests skipped. Supply the extracted scheme48-1.9.3 directory."
  exit 0
fi
test -f "$1/c/scheme48vm-32.c"
for suite in scheme835 scheme-cms835; do
  java -cp "$jar:test:CICS/test" clojure.main "verification/$suite.clj" "$1"
done
