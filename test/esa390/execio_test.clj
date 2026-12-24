;; See EXECIO.md for examples and guest conventions.
(ns esa390.execio-test
  (:require [clojure.test :refer :all]
            [esa390.cp-test :refer [sandbox]]
            [esa390.accounts :as accounts]
            [esa390.lab :as lab]
            [esa390.cp :as cp]
            [esa390.rexx.files :as files]))


(deftest ^{:doc "Check CMS records, CP replies and spool routing in a private session."} cms-transfers
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/data")))]
       (let [m (accounts/login h "MAIN") admin #(cp/command! h m (str "MSG OPERATOR " %))]
         (admin "CREATE USER DEV 1M")
         (admin "INSTALL CMS DEV ABC")
         (let [d (accounts/login h "DEV")
               c #(cp/command! h d %)
               run (fn [body]
                     (c (str "WRITE IO EXEC A /* REXX */\naddress CMS\n" body "\nexit rc"))
                     (c "EXEC IO"))
               out #(:output (run %))]
           (is (= 0 (:rc (run "'EXECIO 1 DISKW T DATA A (STRING abc Def'"))))
           (is (= 0 (:rc (run "v='Two'\n'EXECIO 1 DISKW T DATA A (VAR v FINIS'"))))
           (is (= "abc Def\nTwo" (c "TYPE T DATA A")))
           (is (= ["Two" "abc Def"] (out "'EXECIO 1 DISKR T DATA (SKIP'\n'EXECIO 1 DISKR T DATA (VAR v FINIS'\nsay v\n'EXECIO 1 DISKR T DATA (VAR v'\nsay v")))
           (is (= ["2" "abc Def" "1 1"] (out "'EXECIO * DISKR T DATA (ZONE 5 * FIND /Def/ STEM r.'\nsay r.0\nsay r.1\nsay r.2")))
           (is (= ["Two" "1 2"] (out "'EXECIO * DISKR T DATA A 2 (LOCATE /wo/ STEM r.'\nsay r.1\nsay r.2")))
           (is (= 3 (:rc (run "'EXECIO * DISKR T DATA (FIND /def/ STEM r.'"))))
           (is (= ["DEV"] (out "'EXECIO * CP (STEM r. STRING QUERY USERID'\nsay r.1")))
           (is (= ["Two" "abc Def"] (out "'EXECIO * DISKR T DATA (LIFO'\nparse pull a\nparse pull b\nsay a\nsay b")))
           (is (= ["abc Def" "Two"] (out "'EXECIO * DISKR T DATA (FIFO'\nparse pull a\nparse pull b\nsay a\nsay b")))
           (is (= 0 (:rc (run "'EXECIO 1 DISKW FIX DATA A 1 F 5 (STRING Ab'"))))
           (is (= "Ab   " (c "TYPE FIX DATA A")))
           (is (= {:recfm "F" :lrecl 5} (select-keys (cp/stored-member h d "FIX DATA A") [:recfm :lrecl])))
           (is (= 8 (:rc (run "'EXECIO 1 DISKW FIX DATA A (STRING abcdef'"))))
           (is (= 0 (:rc (run "'EXECIO 1 DISKW FIX DATA A (TRUNC STRING abcdef'"))))
           (is (= "Ab   \nabcde" (c "TYPE FIX DATA A")))
           (is (= 0 (:rc (run "'EXECIO 1 DISKW V DATA A (RECFM V LRECL 5 TRUNC 3 STRING abcdef'"))))
           (is (= "abc" (c "TYPE V DATA A")))
           (is (= 8 (:rc (run "'EXECIO 1 DISKW V DATA A (BOGUS STRING bad'"))))
           (is (= "abc" (c "TYPE V DATA A")))
           (c "SPOOL PUN TO DEV")
           (is (= 0 (:rc (run "'EXECIO * DISKR T DATA (STEM x.'\n'EXECIO * PUNCH (STEM x. FINIS'"))))
           (is (= ["abc Def"] (out "'EXECIO 1 CARD (VAR v'\nsay v")))
           (is (= ["Two"] (out "'EXECIO 1 CARD (VAR v FINIS'\nsay v")))
           (is (= 0 (:rc (run "'EXECIO 1 PRINT (STRING A|B'"))))
           (is (= ["A|B"] (:lines (c "READ PRT"))))))))))


(deftest ^{:doc "Reject incompatible options before stack consumption and check short reads."} validation
  (let [q (atom ["keep"]) ctx {:queue q :positions (atom {}) :read-file (constantly "A\nB")}]
    (doseq [line ["1 DISKR T D (FIFO LIFO" "1 DISKR T D (ZONE 5 1 FIND /X/"
                  "1 DISKR T D (FIND /X" "1 DISKR T D (STEM x. VAR v"
                  "1 DISKW T D (RECFM X" "* DISKW T D (VAR x" "1 DISKR T D (MISSPELLED"]]
      (is (thrown? Exception (files/execio ctx (str "EXECIO " line)))))
    (is (= 0 (files/execio ctx "EXECIO 0 DISKR NONE DATA (FINIS")))
    (is (= 2 (files/execio ctx "EXECIO 3 DISKR T D (SKIP FINIS")))
    (is (= ["keep"] @q))))
