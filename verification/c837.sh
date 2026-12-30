#!/bin/sh
# C90-837.md
set -eu
cd "$(dirname "$0")/.."
jar=${ESA_C_JAR:-ESA390-0.83.7.jar}
for suite in compiler835 numbers835 compiler837; do
  java -XX:-UsePerfData -cp "$jar:test:CICS/test" clojure.main "verification/$suite.clj"
done
