;; See IO-SYSLOG.md in the project root.
;; host_io_test.clj — FIFO, parallel guest accesses and separate readers.
(ns esa390.host-io-test
  (:require [clojure.test :refer :all] [esa390.host-io :as hio] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.lab :as lab]))


(deftest ^{:doc "Verify FIFO ordering and recovery after failed requests."} fifo-and-errors
  (let [gate (promise) trace (atom [])
        first-job (hio/submit! #(do @gate (swap! trace conj :first)))
        second-job (hio/submit! #(swap! trace conj :second))]
    (try (is (not (.isDone second-job))) (finally (deliver gate true)))
    (.get first-job)
    (is (= [:first :second] (.get second-job)))
    (let [thread #(Thread/currentThread)
          a (hio/call! thread) b (hio/call! thread)
          c (hio/call! (fn [] (hio/call! thread)))]
      (is (= 3 (count (set [a b c]))))
      (is (every? #(.startsWith (.getName %) "ESA390-IO-") [a b c]))
      (when (>= (.feature (Runtime/version)) 21)
        (is (:virtual (hio/status)))))
    (is (thrown? java.io.IOException (hio/call! #(throw (java.io.IOException. "expected")))))
    (is (= 42 (hio/call! (constantly 42))))))


(deftest ^{:doc "Keep reader queues separate across users."} isolated-readers
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/data")) pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! dir)]
         (cp/admin! host "CREATE USER DEV 1M")
         (cp/admin! host "INSTALL CMS DEV AB")
         (is (thrown? Exception (cp/password! host "SYSLOG" pw)))
         (is (thrown? Exception (cp/admin! host "DROP USER SYSLOG")))
         (doseq [user ["MAIN" "DEV"]] (cp/password! host user pw))
         (let [m (cp/logon! host "MAIN" pw) d (cp/logon! host "DEV" pw)
               run (fn [tok name]
                     (future
                       (dotimes [n 3]
                         (cp/command! host tok (str "WRITE DEMO DATA B " name n)))
                       (cp/command! host tok "TYPE DEMO DATA B")))
               a (run m "main") b (run d "dev")]
           (is (= "main2" @a))
           (is (= "dev2" @b))
           (is (pos? (:completed (cp/command! host m "QUERY IO"))))
           (is (thrown? Exception (cp/command! host d "SMSG SYSLOG ALL")))
           (is (thrown? Exception (cp/command! host d "QUERY dont-store-this")))
           (is (= "SYSLOG" (:from (cp/command! host d "CP SMSG SYSLOG ERRORS 10"))))
           (let [lines (:lines (cp/command! host d "READ RDR L"))]
             (is (some #(re-find #"ERROR DEV QUERY" %) lines))
             (is (not-any? #(re-find #"MAIN|dont-store|temporary-passphrase" %) lines)))
           (is (empty? (cp/command! host m "QUERY RDR")))
           (cp/command! host m "SMSG SYSLOG GET ALL 100")))
       (with-open [host (cp/open! dir)]
         (let [tok (cp/logon! host "MAIN" pw)
               lines (:lines (cp/command! host tok "READ RDR L"))]
           (is (some #(.contains % "DEV LOGON") lines))
           (is (some #(.contains % "CP-START") lines))
           (is (every? #(<= (count %) 80) lines))))))))
