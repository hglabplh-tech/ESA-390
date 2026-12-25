;; pli_test.clj — PL/I integration tests.
;; PLI.md
(ns esa390.pli-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.pli :as pli] [esa390.dasd :as d] [esa390.vsam :as vs]
            [esa390.cp-test :refer [sandbox]] [esa390.cdevices :as cd]
            [esa390.batch-languages-test :as jobs] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-25"} execute
  "Run a checked unit with the batch device adapter."
  [source files]
  (let [rows (atom []) driver (cd/batch files #(swap! rows conj %))]
    (assert (zero? (.run (esa390.pli.Pli. source) driver
                     (reify java.util.function.BooleanSupplier (getAsBoolean [_] false)))))
    @rows))


(deftest ^{:doc "Exercise a based record, generic overloads, files and both compiler outputs."} cms
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/state")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)
             cmd #(cp/command! host tok %)]
         (cmd (str "WRITE PLDEMO PLI A " (slurp "CMS/PLDEMO.PLI")))
         (is (= 0 (:rc (cmd "PLI PLDEMO A (ASM"))))
         (cmd "ASSEMBLE PLDEMO")
         (is (= ["HARRY 18" "arr 3"] (:response (cmd "RUN PLDEMO"))))
         (cmd "ERASE PLDEMO TEXT A")
         (cmd "ERASE PLDEMO ASSEMBLE A")
         (cmd "PL1 PLDEMO A (TEXT")
         (is (= ["HARRY 18" "arr 3"] (:response (cmd "LOAD PLDEMO (START"))))
         (doseq [id ["PLSTR" "PLLIB"]]
           (cmd (str "WRITE " id " PLI A " (slurp (str "CMS/" id ".PLI")))))
         (cmd "PLI PLSTR A (BOTH")
         (is (= ["HE RLD"] (:response (cmd "RUN PLSTR"))))
         (cmd "WRITE PLBAD PLI A X: PROC OPTIONS(MAIN); PUT SKIP LIST(; END;")
         (is (thrown? Exception (cmd "PLI PLBAD A (BOTH"))))))))


(deftest ^{:doc "Append two keys to a fresh KSDS and scan by key."} vsam
  (sandbox
   (fn [root]
     (let [path (str root "/vsam.vol")]
       (d/format! path :mvs "PLTEST" 2)
       (with-open [v (d/mount path)]
         (vs/define! v {:name "CLIENTS" :org :KSDS :max 80 :keys [4 0]})
         (is (= ["0001One"] (execute (slurp "CMS/PLVSAM.PLI")
                                     {"F" {:volume v :name "CLIENTS" :vsam true :status "OLD"}}))))))))


(deftest ^{:doc "Test sockets on loopback with an ephemeral port."} tcp
  (with-open [server (java.net.ServerSocket. 0 1 (java.net.InetAddress/getByName "127.0.0.1"))]
    (.setSoTimeout server 5000)
    (let [old (System/getProperty "esa390.tcpip.allow")
          peer (future (with-open [sock (.accept server)]
                         (.setSoTimeout sock 5000)
                         (let [msg (String. (.readNBytes (.getInputStream sock) 4) "UTF-8")]
                           (.write (.getOutputStream sock) (.getBytes "PONG" "UTF-8"))
                           msg)))]
      (try
        (System/setProperty "esa390.tcpip.allow" (str "127.0.0.1:" (.getLocalPort server)))
        (is (= ["PONG"] (execute (s/replace (slurp "CMS/PLSOCK.PLI") "5099" (str (.getLocalPort server))) {})))
        (is (= "PING" @peer))
        (finally (if old (System/setProperty "esa390.tcpip.allow" old)
                     (System/clearProperty "esa390.tcpip.allow")))))))


(deftest ^{:doc "Check both job drivers with real object code."} batch
  (jobs/verify-output (jobs/mvs (slurp "CMS/PLMVS.JCL")) "PL/I OK 12")
  (jobs/verify-output (jobs/vse (slurp "CMS/PLVSE.JCL")) "PL/I OK 12"))


(deftest ^{:doc "Check descending loops, string semantics and compile diagnostics."} builtins
  (is (= ["3 xx 9" "2 xx 4" "1 xx 1"]
         (execute (str "T: PROC OPTIONS(MAIN); DCL N FIXED BIN; DO N=3 TO 1 BY -1;"
                       "PUT SKIP LIST(N,REPEAT('x',1),N**2); END; END T;") {})))
  (is (thrown? Exception (pli/compile-source "T:PROC; CALL NOENTRY(1); END;" :cms)))
  (is (thrown? Exception (pli/compile-source "T:PROC; PUT LIST(SQRT()); END;" :cms)))
  (is (thrown? Exception (execute (str "T:PROC; DCL P PTR; DCL N FIXED BIN BASED(P);"
                                      "ALLOC N; FREE N; PUT LIST(N); END;") {}))))
