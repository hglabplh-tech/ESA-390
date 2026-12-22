;; COBOL.md — compile, load, terminal and decimal arithmetic regression tests.
(ns esa390.cobol-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.accounts :as accounts]
            [esa390.classic :as d] [esa390.rexx.runtime :as rx])
  (:import [esa390.cobol Cobol72 Cobol72$Devices]))


(defn ^{:static true :edit "2026-12-22"} run-source
  "Run a checked COBOL deck with independent working storage and terminal records."
  [src inputs]
  (let [lines (atom []) in (atom inputs)
        rc (Cobol72/run (Cobol72/compile src)
             (reify Cobol72$Devices
               (input [_] (let [v (first @in)] (swap! in rest) v))
               (print [_ line] (swap! lines conj line))))]
    [rc @lines]))


(deftest ^{:doc "Check fixed source cards, decimal pictures, MOVE, paragraphs, input and compile-time rejection."} language
  (is (= [0 ["TOTAL=0015"]] (run-source (slurp "CMS/COBDEMO.COBOL") [])))
  (is (= [0 ["NAME?" "QUANTITY?" "ADA          CENTS=0000375"]]
         (run-source (slurp "CMS/COBREAD.COBOL") ["ADA" "3"])))
  (let [base "IDENTIFICATION DIVISION. PROGRAM-ID. TEST. DATA DIVISION. WORKING-STORAGE SECTION. 77 N PIC S9(3)V99 VALUE -1.25. 77 A PIC X(3). PROCEDURE DIVISION. "]
    (is (= [0 ["+00250XY "]] (run-source (str base "MULTIPLY -2 BY N. MOVE 'XY' TO A. DISPLAY N A. STOP RUN.") [])))
    (is (= [0 ["OK"]] (run-source (str base "GO TO TARGET. DISPLAY 'BAD'. TARGET. DISPLAY 'OK'. STOP RUN.") [])))
    (is (thrown? Exception (Cobol72/compile (str base "MOVE 1 TO UNKNOWN. STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "PERFORM MISSING. STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "OPEN INPUT F. STOP RUN."))))))


(deftest ^{:doc "Compile on a real CMS minidisk and run via the standard LOAD, START and RUN commands."} cms-cobol
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 256)
         (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 240 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd (str "WRITE COBDEMO COBOL A " (slurp "CMS/COBDEMO.COBOL")))
           (is (= 0 (:rc (cmd "COBOL COBDEMO A"))))
           (is (= :cobol (:type (cmd "LOAD COBDEMO"))))
           (is (= ["TOTAL=0015"] (:response (cmd "START"))))
           (is (= ["TOTAL=0015"] (:response (cmd "LOAD COBDEMO (START"))))
           (is (= ["TOTAL=0015"] (:response (cmd "RUN COBDEMO"))))
           (cmd (str "WRITE COBREAD COBOL A " (slurp "CMS/COBREAD.COBOL")))
           (is (= 0 (:rc (cmd "FCOBOL COBREAD A"))))
           (let [input (atom ["ADA" "3"])]
             (binding [rx/*io* {:input #(let [v (first @input)] (swap! input rest) v)}]
               (is (= ["NAME?" "QUANTITY?" "ADA          CENTS=0000375"] (:response (cmd "RUN COBREAD"))))))))))))


(deftest ^{:doc "Copy sequential records through actual CMS FILEDEF bindings and verify errors and restart."} sequential-files
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 256)
         (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 240 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "WRITE INPUT DATA A FIRST\nSECOND")
           (cmd "FILEDEF INDD DISK INPUT DATA A")
           (cmd "FILEDEF OUTDD DISK OUTPUT DATA A")
           (cmd (str "WRITE COBFILE COBOL A " (slurp "CMS/COBFILE.COBOL")))
           (is (= 0 (:rc (cmd "COBOL COBFILE"))))
           (is (= ["COPIED=002"] (:response (cmd "RUN COBFILE"))))
           (is (= ["FIRST" "SECOND"] (mapv clojure.string/trimr (clojure.string/split-lines (cmd "TYPE OUTPUT DATA A")))))
           (is (= ["COPIED=002"] (:response (cmd "RUN COBFILE"))))
           (cmd "FILEDEF INDD DISK MISSING DATA A")
           (is (= ["FILE STATUS=35/  "] (:response (cmd "RUN COBFILE"))))
           (cmd "FILEDEF INDD DISK INPUT DATA A")
           (cmd "FILEDEF OUTDD DISK OUTPUT DATA Z")
           (is (= ["FILE STATUS=00/30"] (:response (cmd "RUN COBFILE"))))
           (is (= ["FIRST" "SECOND"] (mapv clojure.string/trimr (clojure.string/split-lines (cmd "TYPE OUTPUT DATA A")))))))))))


(deftest ^{:doc "Check compile-time file contracts and runtime status for wrong open modes."} file-errors
  (let [src (slurp "CMS/COBFILE.COBOL")]
    (is (thrown? Exception (Cobol72/compile (.replace src "FD IN-FILE." "FD BAD."))))
    (is (thrown? Exception (Cobol72/compile (.replace src "PIC XX." "PIC X."))))
    (is (thrown? Exception (Cobol72/compile (.replace src "12 CHARACTERS" "13 CHARACTERS"))))
    (is (thrown? Exception (Cobol72/compile (.replace src "ORGANIZATION IS SEQUENTIAL" "ORGANIZATION IS INDEXED")))))
  (let [src "IDENTIFICATION DIVISION. PROGRAM-ID. T. ENVIRONMENT DIVISION. INPUT-OUTPUT SECTION. FILE-CONTROL. SELECT F ASSIGN TO 'INPUT DATA A' FILE STATUS FS. DATA DIVISION. FILE SECTION. FD F. 01 REC PIC X(12). WORKING-STORAGE SECTION. 77 FS PIC XX. PROCEDURE DIVISION. READ F. DISPLAY FS. WRITE REC. DISPLAY FS. CLOSE F. DISPLAY FS. STOP RUN."]
    (is (= [0 ["47" "48" "42"]] (run-source src [])))))
