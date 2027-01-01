#!/bin/sh
# Check offline HOST administration against an isolated, temporary state.
set -eu
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export TEST_STATE="$work/VM State"
java -cp ESA390-0.84.1.jar clojure.main -e '
(require (quote [esa390.lab :as lab]) (quote [esa390.cp :as cp]))
(with-open [h (cp/open! (lab/create! (System/getenv "TEST_STATE")))]
  (cp/admin! h "CREATE USER DEV01 1M"))
(shutdown-agents)'
sh cli.sh --batch - <<END >"$work/result"
HOST "$TEST_STATE" GRANT DEV01 HOST SCHEME48
HOST "$TEST_STATE" QUERY HOST SCHEME48 DEV01
HOST "$TEST_STATE" REVOKE DEV01 HOST SCHEME48
HOST "$TEST_STATE" QUERY HOST SCHEME48 DEV01
END
cat "$work/result"
test "$(grep -c 'HOST SCHEME48 DEV01 TRUSTED' "$work/result")" -eq 2
test "$(grep -c 'HOST SCHEME48 DEV01 DENIED' "$work/result")" -eq 2
