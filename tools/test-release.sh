#!/bin/sh
# Run all Clojure test namespaces against the distributable JAR. See BUILD.md.
set -eu
cd "$(dirname "$0")/.."
name=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
jar="$name"
[ ! -f "target/$name" ] || jar="target/$name"
# Some extractors reset source timestamps. Clojure may then evaluate a
# protocol twice, leaving compiled proxies bound to a different interface.
if [ ! -f "$jar" ] || [ -n "$(find src CICS/src java -type f \( -name '*.clj' -o -name '*.java' \) -newer "$jar" -print -quit)" ]; then
    sh build.sh --offline
    jar="target/$name"
fi
tests=$(find test CICS/test -name '*test.clj' -print | sort | xargs sed -n 's/^(ns \([^ )]*\).*/\1/p')
: "${HEADLESS:=true}"
exec java -Djava.awt.headless="$HEADLESS" -cp "$jar:src:CICS/src:test:CICS/test" clojure.main -e "(let [names (quote ($tests))] (apply require names) (let [r (apply (resolve (quote clojure.test/run-tests)) names)] (shutdown-agents) (System/exit (if (zero? (+ (:fail r) (:error r))) 0 1))))"
