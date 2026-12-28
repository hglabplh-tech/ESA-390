;; See SVC202.md for the CMS list API and supported languages.
(ns esa390.svc202-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.lab :as lab] [esa390.classic :as d] [esa390.accounts :as a]
            [esa390.cp-test :refer [sandbox]] [esa390.rexx.runtime :as rx]
            [esa390.subsystem3270 :as t] [esa390.controller3270 :as wire]))


(deftest ^{:doc "An empty poll reply ends the session. Partial records still fail."} terminal-eof
  (let [poll (fn [bytes]
               (wire/exchange (java.io.DataInputStream. (java.io.ByteArrayInputStream. (byte-array bytes)))
                              (java.io.DataOutputStream. (java.io.ByteArrayOutputStream.)) nil))]
    (is (:esa390.controller3270/closed (try (poll []) (catch Exception e (ex-data e)))))
    (is (nil? (poll [0 0 0 0])))
    (doseq [bytes [[0] [0 0 0 2 0] [0 0 0 2 1 0 0 0 0 0 2 0]]]
      (is (thrown? java.io.EOFException (poll bytes))))))


(deftest ^{:doc "Exercise the CMS assembler, binary loader, ListControl and EXEC."} guest-202
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 1024)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 1020 RW")
         (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (lab/install-list-examples! h token)
           (cmd "ASSEMBLE LSTCALL")
           (let [result (cmd "LOAD LSTCALL (START")]
             (is (= 7 (get-in result [:gpr 4])))
             (is (= 7 (get-in result [:gpr 15])))
             (is (= ["Returning 7"] (:response result))))
           (let [source (cmd "TYPE LSTCALL ASSEMBLE A")
                 missing (s/replace source "CL8'EXEC'" "CL8'BADNAME'")
                 result (cp/execute! h token missing)]
             (is (= -3 (get-in result [:gpr 15])))
             (is (= -3 (get-in result [:gpr 4])))
             (is (= 0 (get-in (cp/execute! h token (s/replace missing "AL4(ERROR)" "AL4(1)")) [:gpr 4]))))
           (cmd "ASSEMBLE LSTASM")
           (binding [rx/*io* {:panel-driver (fn [screen term _]
                                              (is (s/includes? (str (t/display (screen))) "Ada Lovelace"))
                                              (term :press :enter))}]
             (let [r (cmd "RUN LSTASM")]
               (is (= 0 (:rc r)))
               (is (= ["Selected row 1"] (:response r)))))))))))
