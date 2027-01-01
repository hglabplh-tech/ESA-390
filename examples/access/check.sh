#!/bin/sh
# Run from a complete distribution using scratch VM states.
set -eu
cd "$(dirname "$0")/../.."
jar=target/ESA390-0.84.5.jar
test -f "$jar" || sh build.sh --build
case "${1:-local}" in
  local) set -- feedback more org cms compiled duplicates key batchkey region ;;
  sql)
    # This profile is intentionally fixed to a disposable server.
    : "${ESA390_DB_LAB:?Set the password for the lab-only testapp account}"
    export ESA390_SQL_CONFIG="$PWD/examples/access/lab.properties"
    set -- sql ;;
  *) echo "Usage: sh examples/access/check.sh [local|sql]" >&2; exit 2 ;;
esac
for name do
  java -Djava.awt.headless=true -cp "$jar:test:CICS/test:." clojure.main "examples/access/$name.clj"
done
