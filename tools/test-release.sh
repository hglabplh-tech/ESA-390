#!/bin/sh
# Run all Clojure test namespaces against the distributable JAR. See BUILD.md.
set -eu
cd "$(dirname "$0")/.."
# Keep the builder, desktop probe and tests on the same Java installation.
if [ -n "${JAVA_HOME:-}" ]; then
    [ -x "$JAVA_HOME/bin/java" ] || { echo "Invalid JAVA_HOME: $JAVA_HOME" >&2; exit 2; }
    PATH="$JAVA_HOME/bin:$PATH"
    export PATH
fi
: "${HEADLESS:=true}"
case "$HEADLESS" in
    true|false) ;;
    *) echo "HEADLESS must be true or false" >&2; exit 2 ;;
esac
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
# Only these teaching namespaces are absent from the release JAR. Newer
# timestamps on extracted sources can otherwise cause Clojure to reload
# a protocol while its compiled proxy still implements the original class.
support=$(mktemp -d)
trap 'rm -rf "$support"' EXIT
mkdir -p "$support/esa390"
for module in Instructions channel emit guest vtoc; do
    cp "src/esa390/$module.clj" "$support/esa390/"
done
desktop_status=0
if [ "$HEADLESS" = false ]; then
    java -Djava.awt.headless=false -cp "$jar" clojure.main tools/desktop-probe.clj || desktop_status=$?
    if [ "$desktop_status" -ne 0 ]; then
        echo "Desktop verification BLOCKED. Running the headless suite in a clean JVM." >&2
        HEADLESS=true
    fi
fi
# A suite failure takes precedence over a blocked desktop check.
java -Djava.awt.headless="$HEADLESS" -cp "$jar:$support:test:CICS/test" clojure.main -e "(let [names (quote ($tests))] (apply require names) (let [r (apply (resolve (quote clojure.test/run-tests)) names)] (shutdown-agents) (System/exit (if (zero? (+ (:fail r) (:error r))) 0 1))))"
if [ "$desktop_status" -ne 0 ]; then
    echo "INCOMPLETE: graphical verification was requested and could not run." >&2
    exit 2
fi
