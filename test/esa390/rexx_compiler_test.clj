;; REXXC.md — Prove that the original source is dispensable.
(ns esa390.rexx-compiler-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.es9000 :as es]
            [esa390.accounts :as a] [esa390.cp-test :refer [sandbox]]
            [esa390.rexx.compiler :as rxc]))


(def sample ["/* REXX */" "parse arg who" "say 'Hello,' who" "exit 7"])


(deftest ^{:doc "Execute a TEXT deck without the source EXEC or assembler member."} cms-launcher
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (cp/admin! h "INSTALL CMS MAIN AB")
       (let [t (a/login h "MAIN") c #(cp/command! h t %)]
         (c (str "WRITE DEMO EXEC A " (clojure.string/join "\n" sample)))
         (is (= 0 (:rc (c "REXXC DEMO A HELLOB"))))
         (is (thrown? Exception (c "REXXC DEMO A HELLOB")))
         (c "ASSEMBLE HELLOB")
         (c "ERASE DEMO EXEC A")
         (c "ERASE HELLOB ASSEMBLE A")
         (let [r (c "RUN HELLOB Alice Bob")]
           (is (= 7 (:rc r)))
           (is (= ["Hello, Alice Bob"] (:response r)))))))))


(deftest ^{:doc "Assemble inside the TSO supervisor after dropping the input data set."} tso-launcher
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (a/login h "MAIN")
             _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
             _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
             g (a/login h "MVSG")
             call #(cp/tso! h "MVSG" %1 %2 %3 %4)
             pw (char-array "Temporary12345")]
         (cp/command! h g "IPL 250")
         (call :init g "ADMIN" pw)
         (let [m (atom {:cp h :phase :running})
               c #(es/issue! m % (fn [f] (f pw)))]
           (c "TSO MVSG ADMIN")
           (c "ALLOC FI(SRC) DA(DEMO.EXEC) NEW RECFM(V) LRECL(80)")
           (doseq [line sample] (c (str "APPEND DEMO.EXEC " line)))
           (c "FREE FI(SRC)")
           (is (= "DEMO.ASM\nREADY" (c "REXXC DEMO.EXEC DEMO.ASM")))
           (is (thrown? Exception (c "REXXC DEMO.EXEC DEMO.ASM")))
           (c "WRITE DEMO.EXEC exit -1")
           (c "REXXC DEMO.EXEC NEG.ASM")
           (c "DELETE DEMO.EXEC")
           (is (= "\nRC -1\nREADY" (c "RXRUN NEG.ASM")))
           (is (= "Hello, Alice Bob\nRC 7\nREADY" (c "RXRUN DEMO.ASM Alice Bob")))))))))


(deftest ^{:doc "Check card width, source limits and invalid in-memory descriptors."} descriptor
  (let [code (rxc/assembly (str "say 'Mixed ''case'' ; /* literal */'\n" (apply str (repeat 120 "say 1\n"))))
        invoked (atom false)
        svc (rxc/service (fn [_] (reset! invoked true)) (atom []))]
    (is (every? #(<= (count %) 71) (clojure.string/split-lines code)))
    (is (thrown? Exception (rxc/assembly "/* unfinished")))
    (is (thrown? Exception (rxc/assembly (apply str (repeat 65537 "x")))))
    (doseq [regs [[-1 0] [0 0] [2 0] [1 -1] [1 0]]]
      (is (thrown? Exception (svc {:memory [255] :gpr regs} nil))))
    (is (false? @invoked))))
