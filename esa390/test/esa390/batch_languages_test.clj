;; See RELEASE-0.79.0.md for examples and guest conventions.
(ns esa390.batch-languages-test
  "Run the packaged language examples through both station drivers."
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp-test :refer [sandbox]] [esa390.dasd :as d]
            [esa390.mvs.station :as m] [esa390.vse.batch :as v]))


(defn ^{:static true :edit "2026-12-24"} mvs
  "Execute a real MVS job against a scratch SYSRES and capture its spool."
  [text]
  (sandbox (fn [root]
             (let [p (str root "/sysres") lines (atom [])]
               (d/format! p :mvs "MVSTST" 2)
               (assoc (#'m/run-job {:mvs {:path p :serial "MVSTST"} :storage 1048576 :config {}}
                                    "JCL" text #(swap! lines conj (s/trimr %)) (constantly false))
                      :lines @lines)))))


(defn ^{:static true :edit "2026-12-24"} vse
  "Execute VSE source members and link phases on a scratch DOS volume."
  [text]
  (sandbox (fn [root]
             (let [p (str root "/vse")]
               (d/format! p :vse "D001" 2)
               (v/execute {:vse {:address "160" :serial "D001"} :storage 1048576 :cics {:owner "VSE"}}
                          p text (fn [id ft] (slurp (str "CMS/" id "." ft))))))))


(defn ^{:static true :edit "2026-12-24"} verify-output
  "Require successful termination and a matching output record."
  [result expected]
  (is (= 0 (:rc result)) (str (:lines result)))
  (is (some #(s/includes? % expected) (:lines result)) (str (:lines result))))


(deftest ^{:doc "Check COBOL compilation, file assignment, subprograms and missing objects."} cobol
  (verify-output (mvs (slurp "CMS/COBMVS.JCL")) "TOTAL=0015")
  (verify-output (vse (slurp "CMS/COBVSE.JCL")) "TOTAL=0015")
  (verify-output (vse "// JOB LINK\n// EXEC COBOL,SOURCE=COBCALL\n// EXEC COBOL,SOURCE=COBSUB\n// EXEC LNKEDT,PHASE=MAIN\n// EXEC MAIN\n/&") "RC=7")
  (let [job (str "//COPY JOB\n//C EXEC PGM=IGYCRCTL\n//SYSIN DD *\n" (slurp "CMS/COBFILE.COBOL")
                 "\n/*\n//GO EXEC PGM=COBRUN\n//INDD DD *\nTEST123\n/*\n//OUTDD DD SYSOUT=*")]
    (verify-output (mvs job) "TEST123"))
  (is (thrown? Exception (mvs "//BAD JOB\n//X EXEC PGM=COBRUN"))))


(deftest ^{:doc "Keep the original C90 batch and transaction paths operational."} c90
  (verify-output (mvs "//CTEST JOB\n//C EXEC PGM=CC\n//SYSIN DD *\nint main(void){printf(\"C90 OK\\n\");return 0;}\n/*\n//GO EXEC PGM=CRUN") "C90 OK")
  (verify-output (vse "// JOB TEST\n// EXEC CC,SOURCE=C90BATCH\n// EXEC LNKEDT,PHASE=C90BATCH\n// EXEC C90BATCH\n/&") "C90 OK")
  (verify-output (mvs (slurp "MVS/CICSMVS.JCL")) "Hello from CICS")
  (verify-output (vse (slurp "VSE/CICSVSE.JCL")) "Hello from CICS"))


(deftest ^{:doc "Round trip a queue record through CICSCBL on both guests."} CBTX
  (verify-output (mvs (slurp "CMS/CBTXM.JCL")) "COBOL OK")
  (verify-output (vse (slurp "CMS/CBTXV.JCL")) "COBOL OK"))


(deftest ^{:doc "Check linked FORTRAN computation and reject a missing main."} f77
  (verify-output (mvs (slurp "CMS/F77M.JCL")) "10.00")
  (verify-output (vse (slurp "CMS/F77V.JCL")) "10.00")
  (is (thrown? Exception (mvs "//BAD JOB\n//GO EXEC PGM=FORTRUN"))))


(deftest ^{:doc "Round trip a queue record through CICSF77 on both guests."} FTTX
  (verify-output (mvs (slurp "CMS/FTTXM.JCL")) "F77 OK")
  (verify-output (vse (slurp "CMS/FTTXV.JCL")) "F77 OK"))
