#!/bin/sh
# Exercise launcher decisions with a disposable Java stand-in. See BUILD.md.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# Use an isolated fixture. The test must never rebuild the caller's archive.
mkdir -p "$tmp/java home/bin" "$tmp/project/tools" "$tmp/project/src/esa390"
cp tools/test-release.sh "$tmp/project/tools/"
cd "$tmp/project"
mkdir -p CICS/src CICS/test test java
for module in Instructions channel emit guest vtoc; do
    touch "src/esa390/$module.clj"
done
printf '  :uberjar-name "fixture.jar"\n' > project.clj
touch fixture.jar
export JAVA_HOME="$tmp/java home" RECORD="$tmp/calls"
cat > "$JAVA_HOME/bin/java" <<'STUB'
#!/bin/sh
case "$*" in
    *desktop-probe.clj*) echo probe >> "$RECORD"; exit "$PROBE" ;;
    *clojure.test/run-tests*) echo "$1" >> "$RECORD"; exit "$SUITE" ;;
    *) exit 99 ;;
esac
STUB
chmod +x "$JAVA_HOME/bin/java"
check_runner() {
    : > "$RECORD"
    result=0
    HEADLESS="$1" PROBE="$2" SUITE="$3" sh tools/test-release.sh >"$tmp/output" 2>&1 || result=$?
    if [ "$result" != "$4" ] || [ "$(paste -sd, "$RECORD")" != "$5" ]; then
        cat "$tmp/output" "$RECORD" >&2
        echo "Unexpected status $result or call order for $*" >&2
        exit 1
    fi
}
check_runner true 0 0 0 "-Djava.awt.headless=true"
check_runner false 0 0 0 "probe,-Djava.awt.headless=false"
check_runner false 2 0 2 "probe,-Djava.awt.headless=true"
check_runner false 2 1 1 "probe,-Djava.awt.headless=true"
check_runner false 0 1 1 "probe,-Djava.awt.headless=false"
check_runner invalid 0 0 2 ""
echo "6 launcher checks passed"
