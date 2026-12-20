;; module_test.clj — Regressionstests für module.
;; MAINTENANCE.md
(ns esa390.module-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [clojure.edn :as edn] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.classic :as d] [esa390.emit :as emit]
            [esa390.cms.decode :as dec] [esa390.cms.module :as m] [esa390.object-deck :as deck]
            [esa390.parser :as p]))


(deftest inverse
  (doseq [[source _] (mapcat #(edn/read-string (slurp %)) ["test/examples.edn" "test/additional.edn"])]
    (let [data (deck/encode (p/parse-line source))]
      (is (= data (deck/encode (dec/decode data))) source))))


(deftest module-cms
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [path (str root "/data")]
         (d/format! path :fba "SCR001" 128)
         (cp/register! h "SCR" :fba path)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [tok (accounts/login h "USER") cmd #(cp/command! h tok %)
               import! #(cp/import-text! h tok %1 (emit/emit %1 %2))]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (is (thrown? Exception (cmd "START")))
           (cmd "WRITE ANSWER ASSEMBLE A MAIN CSECT\n LA 2,42\n SR 15,15\n BR 14\n END MAIN")
           (is (= ["TEST TEXT A" "TEST IR A"] (:output (cmd "ASSEMBLE ANSWER ASSEMBLE A (BOTH OUTPUT TEST A)"))))
           (is (= 42 (get-in (cmd "LOAD TEST (IR START") [:gpr 2])))
           (cmd "GENMOD IRMOD")
           (is (= 42 (get-in (cmd "IRMOD") [:gpr 2])))
           (is (= ["ANSWER IR A"] (:output (cmd "ASSEMBLE ANSWER (INTERPRETER"))))
           (is (thrown? Exception (cmd "ASSEMBLE ANSWER (UNKNOWN")))
           (cmd "ASSEMBLE ANSWER (TXT OUTPUT ALIAS")
           (is (= 42 (get-in (cmd "LOAD ALIAS (START") [:gpr 2])))
           (is (= 0 (:rc (cmd "ASSEMBLE ANSWER"))))
           (is (= 0 (:entry (cmd "LOAD ANSWER"))))
           (is (= 42 (get-in (cmd "START *") [:gpr 2])))
           (is (= 0 (:rc (cmd "GENMOD KEEP"))))
           (is (= 0 (:rc (cmd "MODUL ANSWER"))))
           (cmd "ERASE ANSWER TEXT A")
           (is (thrown? Exception (cmd "LOAD ANSWER")))
           (is (thrown? Exception (cp/import-text! h tok "BAD" (byte-array 79))))
           (is (= :ok (cmd "START PRT")))
           (import! "DOT" (slurp "examples/fortran.asm"))
           (is (== 10 (get-in (cmd "LOAD DOT (START") [:fpr 0])))
           (import! "FIRST" "FIRST CSECT\n USING FIRST,12\n L 3,PTR\n L 2,0(3)\n SR 15,15\n BR 14\nPTR DC V(OTHER)\n END FIRST")
           (import! "OTHER" "OTHER CSECT\nVALUE DC F'1234'\n END OTHER")
           (is (thrown? Exception (cmd "LOAD FIRST")))
           (is (= 16 (get-in (cmd "LOAD FIRST OTHER") [:symbols "OTHER"])))
           (is (= 1234 (get-in (cmd "START FIRST") [:gpr 2])))
           (cmd "GENMOD BOTH")
           (cmd "LOGOFF"))
         (let [tok (accounts/login h "USER") cmd #(cp/command! h tok %)]
           (is (= 42 (get-in (cmd "ANSWER") [:gpr 2])))
           (is (= 42 (get-in (cmd "RUN KEEP") [:gpr 2])))
           (is (= 0 (:rc (cmd "LOADMOD BOTH"))))
           (is (= 1234 (get-in (cmd "START") [:gpr 2])))))))))


(deftest het-cms
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (d/format! (str root "/t") :fba "SCR001" 128)
       (cp/register! h "SCR" :fba (str root "/t"))
       (cp/admin! h "CREATE USER USER 64K")
       (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
       (let [tok (accounts/login h "USER") cmd #(cp/command! h tok %)]
         (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
         (cp/mount-het! h tok "examples/demo.het")
         (is (= "41424344" (:hex (cmd "TAPE READ"))))
         (is (= 4 (:rc (cmd "TAPE READ"))))
         (is (= 100 (:length (cmd "TAPE READ ZZ BIN A"))))
         (is (.startsWith (cmd "TYPE ZZ BIN A") "ESABIN1 Wlpa"))
         (cmd "TAPE REWIND")
         (is (thrown? Exception (cmd "TAPE READ ZZ BIN A")))
         (is (zero? (:offset (cmd "TAPE STATUS"))))
         (is (= 2 (:file (cmd "TAPE FSF"))))
         (is (= 100 (:length (cmd "TAPE FSR"))))
         (cmd "TAPE FSF")
         (when (.canExecute (java.io.File. "/usr/bin/bzip2"))
           (is (= 128 (:length (cmd "TAPE READ"))))
           (cmd "TAPE READ") (cmd "TAPE READ")
           (is (= :eot (:status (cmd "TAPE READ")))))
         (cmd "TAPE UNLOAD")
         (is (thrown? Exception (cmd "TAPE STATUS"))))))))
