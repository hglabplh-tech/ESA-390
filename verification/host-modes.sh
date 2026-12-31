#!/bin/sh
# Exercise real shell quoting, restart and alias correction. See HOST-MODES.md.
set -eu
cd "$(dirname "$0")/.."
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
export MODE_LAB="$temp/Test State"
jar=ESA390-0.83.8.jar
test "$(sh cli.sh RELEASE)" = 0.83.8
java -cp "$jar" clojure.main -e '
(require (quote [esa390.lab :as lab]) (quote [esa390.cp :as cp]))
(with-open [h (cp/open! (lab/create! (System/getenv "MODE_LAB")))]
  (cp/admin! h "CREATE USER HGLABPLH 1M")
  (cp/admin! h "INSTALL CMS HGLABPLH AB"))
(shutdown-agents)'
mkdir -p "$MODE_LAB/Old" "$MODE_LAB/My Sources" "$MODE_LAB/Output"
for i in $(seq 1 30); do echo Demo >"$MODE_LAB/My Sources/F$i.TXT"; done
sh cli.sh --batch - <<END
HOST "$MODE_LAB" DEFINE HOST UPLOAD SOURCES Old
HOST "$MODE_LAB" DEFINE HOST DOWNLOAD OUT Output
HOST "$MODE_LAB" GRANT HGLABPLH HOST UPLOAD SOURCES
HOST "$MODE_LAB" GRANT HGLABPLH HOST DIR SOURCES
HOST "$MODE_LAB" GRANT HGLABPLH HOST DOWNLOAD OUT
HOST "$MODE_LAB" DEFINE HOST UPLOAD SOURCES "My Sources" SHARED
HOST "$MODE_LAB" SET HOST DOWNLOAD OUT SHARED
HOST "$MODE_LAB" QUERY HOST
END
java -cp "$jar:test" clojure.main - <<'CLJ'
(require '[esa390.cp :as cp] '[esa390.accounts :as a])
(with-open [h (cp/open! (System/getenv "MODE_LAB"))]
  (let [t (a/login h "HGLABPLH") c #(cp/command! h t %)
        m (a/login h "MAIN") op #(cp/command! h m (str "CP MSG OPERATOR " %))]
    (c "WRITE MODES EXEC A /* REXX */\naddress HOST\n'USE UPLOAD SOURCES'\nsay rc\n'DIR * (STEM F.'\nsay f.0\n'UPLOAD DATA TXT B TEXT F1.TXT'\nsay rc\n'USE DOWNLOAD OUT'\nsay rc\n'DOWNLOAD DATA TXT B TEXT BACK.TXT'\nsay rc\nexit 0")
    (let [r (:output (c "EXEC MODES"))] (println r) (assert (= ["0" "30" "0" "0" "0"] r)))
    (assert (= 0 (:rc (op "DEFINE HOST DOWNLOAD OUT Old PRIVATE"))))
    (assert (= 0 (:rc (op "SET HOST UPLOAD SOURCES PRIVATE"))))))
(shutdown-agents)
CLJ
cmp "$MODE_LAB/My Sources/F1.TXT" "$MODE_LAB/Output/BACK.TXT"
sh cli.sh HOST "$MODE_LAB" QUERY HOST >"$temp/after"
grep 'UPLOAD SOURCES .*My Sources.*PRIVATE' "$temp/after"
grep 'DOWNLOAD OUT .*Old.*PRIVATE' "$temp/after"
echo '30-file shared directory, redirected aliases and persisted modes passed'
