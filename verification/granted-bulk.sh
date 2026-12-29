#!/bin/sh
# Exercise separate CLI processes on a temporary lab. See HOST-GRANTS.md.
set -eu
cd "$(dirname "$0")/.."
umask 077
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
state="$temp/lab"
export HOST_TEST_STATE="$state"
jar=ESA390-0.82.5.jar
java -cp "$jar:test:CICS/test" clojure.main -e '
(require (quote [esa390.lab :as lab]) (quote [esa390.cp :as cp]))
(with-open [h (cp/open! (lab/create! (System/getenv "HOST_TEST_STATE")))]
  (cp/admin! h "CREATE USER HGLABPLH 1M")
  (cp/admin! h "INSTALL CMS HGLABPLH AB"))'
mkdir -p "$state/Incoming/HGLABPLH" "$state/Outgoing/HGLABPLH"
printf 'sample' > "$state/Incoming/HGLABPLH/DEMO.EXEC"
printf 'exclude' > "$state/Incoming/OTHER.EXEC"
sh cli.sh HOST "$state" DEFINE HOST UPLOAD SOURCES Incoming
sh cli.sh HOST "$state" DEFINE HOST DOWNLOAD BACKUP Outgoing
sh cli.sh HOST "$state" GRANT HGLABPLH HOST UPLOAD SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST DIR SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST DOWNLOAD BACKUP
sh cli.sh HOST "$state" GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
java -cp "$jar:test:CICS/test" clojure.main -e '
(require (quote [esa390.cp :as cp]) (quote [esa390.accounts :as a]))
(with-open [h (cp/open! (System/getenv "HOST_TEST_STATE"))]
  (let [t (a/login h "HGLABPLH") c #(cp/command! h t %)]
    (c (str "WRITE BULKXFR EXEC A " (slurp "examples/host/BULKXFR.EXEC")))
    (doseq [line ["EXEC BULKXFR UP * EXEC B TEXT SOURCES"
                  "EXEC BULKXFR DOWN * EXEC B TEXT BACKUP"]]
      (let [result (c line)]
        (println line (:output result))
        (assert (= 0 (:rc result)))
        (assert (= "Transferred 1 Skipped 0 Errors 0" (last (:output result))))))
    (assert (= ["DEMO EXEC B"] (c "FILELIST B")))))'
cmp "$state/Incoming/HGLABPLH/DEMO.EXEC" "$state/Outgoing/HGLABPLH/DEMO.EXEC"
test ! -e "$state/Outgoing/DEMO.EXEC"
echo "CLI to CMS private round trip passed"
