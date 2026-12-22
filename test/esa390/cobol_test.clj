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


(deftest ^{:doc "Check group storage, nested table indexing, byte overlays and condition names."} structured-data
  (is (= [0 ["ABC12XYZ34" "MNO56" "WAIT" "READY"]]
         (run-source (slurp "CMS/COBTABLE.COBOL") [])))
  (let [base "IDENTIFICATION DIVISION. PROGRAM-ID. T. DATA DIVISION. WORKING-STORAGE SECTION. "
        decl "01 G. 05 R OCCURS 2 TIMES. 10 C PIC 9 OCCURS 3 TIMES. 88 HIGH-VALUE VALUE 7 THRU 9. 01 V REDEFINES G PIC X(6). "
        proc "PROCEDURE DIVISION. "]
    (is (= [0 ["000070" "YES" "000090"]]
           (run-source (str base decl proc "MOVE 7 TO C(2,2). DISPLAY V. IF HIGH-VALUE(2,2) DISPLAY 'YES'. MOVE '000090' TO V. DISPLAY G. STOP RUN.") [])))
    (is (thrown? Exception (run-source (str base decl proc "MOVE 5 TO C(3,1). STOP RUN.") [])))
    (is (thrown? Exception (Cobol72/compile (str base decl proc "DISPLAY C(2). STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "01 N PIC XX. 01 V REDEFINES N PIC XXX. " proc "STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "01 N PIC XX. 01 V REDEFINES N PIC XX VALUE 'AB'. " proc "STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "01 N PIC 9. 05 BAD PIC X. " proc "STOP RUN."))))
    (is (= [0 ["N"]]
           (run-source (str base "77 F PIC X VALUE 'N'. 88 YES VALUE 'Y'. " proc "IF NOT YES DISPLAY F. STOP RUN.") [])))))


(deftest ^{:doc "Exercise structured COBOL declarations through actual CMS LOAD and RUN."} cms-structured-data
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
           (cmd (str "WRITE COBTABLE COBOL A " (slurp "CMS/COBTABLE.COBOL")))
           (is (= 0 (:rc (cmd "COBOL COBTABLE"))))
           (is (= :cobol (:type (cmd "LOAD COBTABLE"))))
           (is (= ["ABC12XYZ34" "MNO56" "WAIT" "READY"] (:response (cmd "START"))))
           (is (= ["ABC12XYZ34" "MNO56" "WAIT" "READY"] (:response (cmd "RUN COBTABLE"))))))))))

; /^(deftest .*cms-numeric/i


(deftest ^{:doc "Check binary and packed decimal raw bytes, signed scale, arithmetic and edited pictures."} numeric-storage
  (is (= [0 ["TOTAL=    39.00" "DEBIT=   1.00CR" "ROUNDTRIP=-00100"]]
         (run-source (slurp "CMS/COBNUM.COBOL") [])))
  (let [base "IDENTIFICATION DIVISION. PROGRAM-ID. T. DATA DIVISION. WORKING-STORAGE SECTION. "
        decl "01 N PIC S9(4) COMP VALUE -1234. 01 N-BYTES REDEFINES N PIC XX. 01 P PIC S9(3)V99 COMP-3 VALUE -12.34. 01 P-BYTES REDEFINES P PIC XXX. 01 U PIC 9(4) COMP-3 VALUE 9876. 01 U-BYTES REDEFINES U PIC XXX. "
        proc "PROCEDURE DIVISION. "
        [_ output] (run-source (str base decl proc "DISPLAY N-BYTES. DISPLAY P-BYTES. DISPLAY U-BYTES. ADD 1 TO N. DISPLAY N. ADD 0.34 TO P. DISPLAY P. STOP RUN.") [])]
    (is (= [251 46] (mapv int (nth output 0))))
    (is (= [1 35 77] (mapv int (nth output 1))))
    (is (= [9 135 111] (mapv int (nth output 2))))
    (is (= ["-1233" "-01200"] (subvec output 3)))
    (is (thrown? Exception (run-source (str base decl proc "MOVE 'XYZ' TO P-BYTES. DISPLAY P. STOP RUN.") [])))
    (is (thrown? Exception (Cobol72/compile (str base "77 X PIC S9(19) COMP. " proc "STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "77 X PIC XXX COMP-3. " proc "STOP RUN."))))
    (is (thrown? Exception (Cobol72/compile (str base "77 X PIC ZZZ9 COMP-3. " proc "STOP RUN."))))
    (is (= [0 ["$  12.34" "****12.34" "+012.34" "012.34DB"]]
           (run-source (str base "77 A PIC $ZZZ9.99. 77 B PIC **,**9.99. 77 C PIC +999.99. 77 D PIC 999.99DB. " proc
                            "MOVE 12.34 TO A B C. MOVE -12.34 TO D. DISPLAY A. DISPLAY B. DISPLAY C. DISPLAY D. STOP RUN.") [])))))


(deftest ^{:doc "Run mixed COMP and COMP-3 computation from a real CMS minidisk."} cms-numeric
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
           (cmd (str "WRITE COBNUM COBOL A " (slurp "CMS/COBNUM.COBOL")))
           (is (= 0 (:rc (cmd "COBOL COBNUM"))))
           (is (= ["TOTAL=    39.00" "DEBIT=   1.00CR" "ROUNDTRIP=-00100"]
                  (:response (cmd "RUN COBNUM"))))))))))


(deftest ^{:doc "Check fullword/doubleword big-endian layout and pure zero suppression."} numeric-widths
  (let [base "IDENTIFICATION DIVISION. PROGRAM-ID. T. DATA DIVISION. WORKING-STORAGE SECTION. "
        decl "01 N PIC 9(9) BINARY VALUE 16909060. 01 NB REDEFINES N PIC X(4). 01 D PIC S9(18) COMP VALUE -1. 01 DBYTES REDEFINES D PIC X(8). 77 Z PIC ZZZ.ZZ. 77 STARS PIC ***.**. "
        [_ out] (run-source (str base decl "PROCEDURE DIVISION. DISPLAY NB. DISPLAY DBYTES. DISPLAY Z. DISPLAY STARS. STOP RUN.") [])]
    (is (= [1 2 3 4] (mapv int (nth out 0))))
    (is (= (vec (repeat 8 255)) (mapv int (nth out 1))))
    (is (= ["      " "***.**"] (subvec out 2)))))


(deftest ^{:doc "Check nested COPY expansion, by-reference and by-content argument binding and return code."} call-and-copy
  (let [books {"COBARGS" (slurp "CMS/COBARGS.COPY") "COBITEM" (slurp "CMS/COBITEM.COPY")}
        resolver (reify java.util.function.Function (apply [_ n] (get books n)))
        subdeck (Cobol72/compile (slurp "CMS/COBSUB.COBOL") resolver)
        deck (Cobol72/compile (slurp "CMS/COBCALL.COBOL") resolver)
        lines (atom [])
        io (reify Cobol72$Devices
             (input [_] nil)
             (print [_ line] (swap! lines conj line))
             (program [_ name] (when (= name "COBSUB") subdeck)))]
    (is (not (clojure.string/includes? deck "COPY COBARGS")))
    (is (= 0 (Cobol72/run deck io)))
    (is (= ["CALL=1" "RC=7" "REF=+0001375/+0002" "CALL=2" "CONTENT=+0001375/+0002"] @lines))
    (reset! lines [])
    (is (= 0 (Cobol72/run deck io)))
    (is (= ["CALL=1" "RC=7" "REF=+0001375/+0002" "CALL=2" "CONTENT=+0001375/+0002"] @lines))
    (is (thrown? Exception (Cobol72/compile (slurp "CMS/COBCALL.COBOL"))))
    (is (thrown? Exception (Cobol72/compile (slurp "CMS/COBCALL.COBOL")
                           (reify java.util.function.Function (apply [_ n] (str "COPY " n "."))))))
    (is (thrown? Exception (Cobol72/run subdeck io)))
    (let [base "IDENTIFICATION DIVISION. PROGRAM-ID. T. DATA DIVISION. WORKING-STORAGE SECTION. 77 X PIC XX. PROCEDURE DIVISION. "]
      (is (thrown? Exception (Cobol72/run (Cobol72/compile (str base "CALL 'COBSUB' USING X. STOP RUN.")) io)))
      (is (thrown? Exception (Cobol72/run (Cobol72/compile (str base "CALL 'COBSUB'. STOP RUN.")) io)))
      (is (thrown? Exception (Cobol72/run (Cobol72/compile (str base "CALL 'MISSING'. STOP RUN.")) io)))
      (is (thrown? Exception (Cobol72/run (Cobol72/compile (str base "CALL 'T'. STOP RUN.")) io))))
    (is (= [0 ["COPY COBARGS."]]
           (run-source "IDENTIFICATION DIVISION. PROGRAM-ID. T. PROCEDURE DIVISION. DISPLAY 'COPY COBARGS.'. STOP RUN." [])))))


(deftest ^{:doc "Verify actual CMS COPY members and independently compiled CALL TEXT decks."} cms-call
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
           (doseq [[n t] [["COBARGS" "COPY"] ["COBITEM" "COPY"] ["COBCALL" "COBOL"] ["COBSUB" "COBOL"]]]
             (cmd (str "WRITE " n " " t " A " (slurp (str "CMS/" n "." t)))))
           (is (= 0 (:rc (cmd "COBOL COBSUB"))))
           (is (= 0 (:rc (cmd "COBOL COBCALL"))))
           (cmd "ERASE COBARGS COPY A") (cmd "ERASE COBITEM COPY A")
           (is (= :cobol (:type (cmd "LOAD COBCALL"))))
           (let [expected ["CALL=1" "RC=7" "REF=+0001375/+0002" "CALL=2" "CONTENT=+0001375/+0002"]]
             (is (= expected (:response (cmd "START"))))
             (is (= expected (:response (cmd "RUN COBCALL")))))))))))


(deftest ^{:doc "Validate nested linkage forwarding, argument aliasing, EXIT PROGRAM and run-unit STOP RUN."} call-control
  (let [header "IDENTIFICATION DIVISION. PROGRAM-ID. "
        main (Cobol72/compile (str header "MAIN. DATA DIVISION. WORKING-STORAGE SECTION. 77 N PIC 99 VALUE 1. PROCEDURE DIVISION. CALL 'OUTER' USING N N. DISPLAY N. STOP RUN."))
        outer (Cobol72/compile (str header "OUTER. DATA DIVISION. LINKAGE SECTION. 01 A PIC 99. 01 B PIC 99. PROCEDURE DIVISION USING A B. ADD 1 TO A. CALL 'INNER' USING B. DISPLAY A. EXIT PROGRAM."))
        inner (Cobol72/compile (str header "INNER. DATA DIVISION. LINKAGE SECTION. 01 X PIC 99. PROCEDURE DIVISION USING X. ADD 5 TO X. EXIT PROGRAM."))
        stop (Cobol72/compile (str header "OUTER. DATA DIVISION. LINKAGE SECTION. 01 A PIC 99. 01 B PIC 99. PROCEDURE DIVISION USING A B. MOVE 8 TO RETURN-CODE. STOP RUN."))
        lines (atom [])
        decks (atom {"OUTER" outer "INNER" inner})
        io (reify Cobol72$Devices (input [_] nil) (print [_ line] (swap! lines conj line)) (program [_ name] (get @decks name)))]
    (is (= 0 (Cobol72/run main io)))
    (is (= ["07" "07"] @lines))
    (reset! lines [])
    (reset! decks {"OUTER" stop})
    (is (= 8 (Cobol72/run main io)))
    (is (empty? @lines))))
