#!/bin/sh
# Exercise offline grants, live OPERATOR commands and restart. See CLI.md.
set -eu
cd "$(dirname "$0")/.."
umask 077
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
state="$temp/state directory"
export TEST_STATE="$state"
jar=ESA390-0.84.5.jar
java -cp "$jar" clojure.main -e '
(require (quote [esa390.lab :as lab]) (quote [esa390.cp :as cp]))
(with-open [h (cp/open! (lab/create! (System/getenv "TEST_STATE")))]
  (cp/admin! h "CREATE USER HGLABPLH 1M")
  (cp/admin! h "INSTALL CMS HGLABPLH AB"))
(shutdown-agents)'
mkdir -p "$state/HiddenName/HGLABPLH"
sh cli.sh --batch - <<END
HOST "$state" DEFINE HOST UPLOAD SRC HiddenName
HOST "$state" GRANT HGLABPLH HOST DIR SRC
HOST "$state" GRANT HGLABPLH QUERY HOST
NEWDISK "$state" HGLABPLH 194 LAB194 4
DISKS "$state" HGLABPLH
END
java -cp "$jar:test" clojure.main - <<'CLJ'
(require '[esa390.cp :as cp] '[esa390.accounts :as a])
(with-open [h (cp/open! (System/getenv "TEST_STATE"))]
  (let [m (a/login h "MAIN") t (a/login h "HGLABPLH")
        main #(cp/command! h m (str "CP MSG OPERATOR " %)) guest #(cp/command! h t %)]
    (assert (= "HOST ENABLED\nUPLOAD SRC DIR" (guest "CP QUERY HOST")))
    (assert (= 0 (:rc (main "REVOKE HGLABPLH QUERY HOST"))))
    (assert (try (guest "CP QUERY HOST") false (catch Exception _ true)))
    (assert (= 0 (:rc (main "GRANT HGLABPLH QUERY HOST"))))
    (assert (= "HOST ENABLED\nUPLOAD SRC DIR" (guest "CP QUERY HOST")))
    (assert (= 0 (:rc (main "CLI NEWDISK HGLABPLH 196 LAB196"))))
    (assert (= 8 (:rc (main "CLI NEWDISK HGLABPLH 196 SECOND"))))
    (assert (= 8 (:rc (main "CLI FORMAT FBA BAD 4096 image"))))
    (assert (= 8 (:rc (main "CLI NEWDISK HGLABPLH 198 ../BAD"))))
    (assert (= 8 (:rc (main "CLI NEWDISK HGLABPLH 198 LAB194"))))
    (assert (= 8 (:rc (main "CLI NEWDISK UNKNOWN 198 LAB198"))))
    (assert (= 8 (:rc (main "CLI NEWDISK HGLABPLH 198 LAB198 0"))))
    (assert (= 0 (:rc (main "GRANT HGLABPLH MSG OPERATOR"))))
    (assert (= 8 (:rc (guest "CP MSG OPERATOR CLI NEWDISK HGLABPLH 198 LAB198"))))
    (guest "ACCESS 194 E")
    (guest "ACCESS 196 F")
    (guest "WRITE FILE DATA F saved")))
(shutdown-agents)
CLJ
sh cli.sh HOST "$state" REVOKE HGLABPLH QUERY HOST
java -cp "$jar:test" clojure.main - <<'CLJ'
(require '[esa390.cp :as cp] '[esa390.accounts :as a])
(with-open [h (cp/open! (System/getenv "TEST_STATE"))]
  (let [t (a/login h "HGLABPLH") guest #(cp/command! h t %)]
    (assert (try (guest "CP QUERY HOST") false (catch Exception _ true)))
    (guest "ACCESS 196 F")
    (assert (= "saved" (guest "TYPE FILE DATA F")))))
(shutdown-agents)
CLJ
echo 'Offline and live permissions, disk allocation and restart passed'
