#!/bin/sh
# Integrated guest build. Only the test harness creates a temporary VM.
set -eu
cd "$(dirname "$0")/.."
jar=${ESA_C_JAR:-ESA390-0.83.7.jar}
test -f "$jar"
(cd scheme48/deck && shasum -a 256 -c ../UPSTREAM.sha256)
java -XX:-UsePerfData -cp "$jar:test:CICS/test" clojure.main scheme48/test.clj scheme48/deck
