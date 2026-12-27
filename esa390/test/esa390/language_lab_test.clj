;; Language interoperability checks. See LANGUAGE-LAB.md.
(ns esa390.language-lab-test
  (:require [clojure.test :refer :all] [esa390.batch-languages-test :as batch]
            [esa390.cp-test :refer [sandbox]] [esa390.cp :as cp]
            [esa390.lab :as lab] [esa390.rexx.runtime :as rx]
            [esa390.jcl :as jcl]))


(def ^{:doc "Each row selects one source, two decks and a single expected spool record."} samples
  [["UNDEMO" "C" "UNION 42"]
   ["NODEDEMO" "C" "NODE 42"]
   ["PTRDEMO" "C" "TYPED 42"]
   ["RAWDEMO" "C" "BYTE 42"]
   ["VOIDDEMO" "C" "VOID OK"]
   ["SECDEMO" "COBOL" "SECTION 09"]
   ["RECDEMO" "COBOL" "RECORD 042AB/042CD"]
   ["LEVELS" "COBOL" "LEVELS 042EVAREED"]])


(deftest ^{:doc "Run each program on both batch drivers and check actual spool output."} batch-labs
  (doseq [[i [name _ expected]] (map-indexed vector samples)
          [system run] [["M" batch/mvs] ["V" batch/vse]]]
    (testing (str name " " system)
      (let [r (run (slurp (str "CMS/LAB" i system ".JCL")))]
        (is (= 0 (:rc r)) (pr-str (:lines r)))
        (is (= [expected] (filter #{expected "BAD"} (:lines r))) (pr-str (:lines r)))))))


(deftest ^{:doc "Compile guest sources on an isolated CMS disk and compare output including return status."} cms-labs
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/state")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)
             issue #(cp/interactive! host tok %)]
         (issue "WRITE LABIN DATA A 042AB")
         (issue "FILEDEF SYSIN DISK LABIN DATA A")
         (doseq [[n ext expected] samples]
           (testing n
             (issue (str "WRITE " n " " ext " A " (slurp (str "CMS/" n "." ext))))
             (issue (str (if (= ext "C") "CC " "COBOL ") n " A"))
             (let [r (issue (if (= ext "C") (str "CRUN " n " A") (str "RUN " n)))]
               (is (= 0 (:rc r)))
               (is (= [expected "RC 0"] (rx/program-lines r true)))))))))))


(deftest ^{:doc "Preserve input case and prevent unclosed SYSIN from absorbing another EXEC."} phase-input
  (is (= ["Mixed"] (get-in (jcl/parse :vse "// JOB A\n// EXEC DEMO\nMixed\n/*\n/&") [:steps 0 :files "SYSIN" :data])))
  (is (thrown? Exception (jcl/parse :vse "// JOB A\n// EXEC DEMO\nMixed\n// EXEC NEXT\n/&"))))


(deftest ^{:doc "Reject incomplete objects, duplicate fields and incompatible fixed file descriptions."} invalid-layouts
  (doseq [bad ["struct Node { struct Node next; };"
               "union Bad { int x; int x; };"
               "struct Unknown value;"
               "union A { int x; }; struct A wrong;"]]
    (is (thrown? IllegalArgumentException (esa390.c.GuestC. (str bad " int main(void){return 0;}")))))
  (is (thrown? IllegalArgumentException
               (esa390.cobol.Cobol72/compile
                (clojure.string/replace (slurp "CMS/RECDEMO.COBOL") "05 INITIALS PIC X(2)" "05 INITIALS PIC X(1)")))))
