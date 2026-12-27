;; system_test.clj — Regression tests for system.
;; MAINTENANCE.md
(ns esa390.system-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp-test :refer [sandbox]]
            [esa390.cp :as cp] [esa390.classic :as d] [esa390.terminal :as t]
            [esa390.channel :as ch] [esa390.parser :as p] [esa390.interpreter :as vm]))


(deftest ^{:doc "Verify terminal address codes and screen operations."} terminal
  (is (= 64 (count t/codes)))
  (let [panel (t/panel "A") typed (t/type-text panel "HARRY")
        sent (t/press typed :enter)]
    (is (= 24 (count (t/display panel))))
    (is (= 80 (count (first (t/display panel)))))
    (is (= 125 (first (:reply sent))))
    (is (= (t/ebcdic "HARRY") (drop 6 (:reply sent))))
    (is (thrown? Exception (t/type-text sent "X")))
    (is (thrown? Exception (t/type-text (assoc panel :cursor 1) "X")))
    (is (= [109] (:reply (t/press typed :clear))))
    (is (= 243 (first (:reply (t/press typed :pf3)))))
    (is (= 3 (count (:reply (t/press (t/write-stream typed [241 195]) :enter)))))
    (is (= "******" (clojure.string/trim (first (t/display (t/type-text (t/write-stream (t/blank) [245 194 29 76 19]) "SECRET"))))))))


(deftest ^{:doc "Exercise CP services from active guest sessions."} services
  (sandbox
   (fn [root]
     (let [path (str root "/data") pack (str root "/disk")
           pw (.toCharArray (str (java.util.UUID/randomUUID)))]
       (d/format! path :fba "TEST01" 128) (d/format! pack :eckd "TEST02" 3)
       (with-open [h (cp/open! root)]
         (cp/register! h "A" :fba path) (cp/register! h "B" :eckd pack)
         (doseq [line ["CREATE USER A 64K" "CREATE USER B 64K" "SET PRIVILEGE A OPERATOR"
                       "ASSIGN DISK A 191 A 2 80 RW" "LINK DISK A 191 B 192 R" "ASSIGN DISK A 193 B 1 1 RW"]]
           (cp/admin! h line))
         (cp/password! h "A" pw)
         (is (thrown? Exception (cp/logon! h "A")))
         (is (thrown? Exception (cp/logon! h "A" (.toCharArray "wrong"))))
         (let [lines (cp/admin! h "QUERY DIRECTORY A")]
           (is (some #{"DISK 191 A RW"} lines))
           (is (not (re-find #"(?i)credential|password|hash|salt" (str lines)))))
         (let [a (cp/logon! h "A" pw) b (accounts/login h "B")
               cmd #(cp/command! h a %) guest #(cp/command! h b %)]
           (is (= ["A" "B" "EPROP" "MAIN" "OPERATOR" "SYSLOG"] (cmd "ADMIN QUERY USERS")))
           (is (thrown? Exception (guest "ADMIN DROP USER A")))
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A") (cmd "WRITE HI TEXT A Hallo Welt")
           (is (thrown? Exception (cmd "CMSFORMAT 191")))
           (guest "ACCESS 192 B")
           (is (= ["HI TEXT B"] (guest "FILELIST B")))
           (is (thrown? Exception (guest "ERASE HI TEXT B")))
           (cmd "RELEASE A")
           (is (thrown? Exception (cmd "TYPE HI TEXT A")))
           (cmd "SPOOL PUNCH TO B") (cmd "SPOOL PUNCH HOLD")
           (cmd "PUNCH Karte 1|Karte 2")
           (is (nil? (guest "READ RDR")))
           (is (thrown? Exception (cmd "PURGE 1")))
           (guest "FREE 1")
           (cmd "SPOOL PRT COPIES 2") (cmd "PRINT Bericht")
           (is (= 2 (:copies (cmd "READ PRT")))) (is (= 1 (:copies (cmd "READ PRT"))))
           (is (nil? (cmd "READ PRT")))
           (cp/io! h a "193" :write 0 1 1 [] [1 2 3])
           (cp/load! h a 128 [99 0 1 0 64 0 0 16 71 0 1 16 64 0 0 16 6 0 2 0 0 0 0 3])
           (cp/load! h a 256 [64 192 0 3 0 0 0 0 0 0 0 0 0 0 0 14
                               6 128 0 1 0 0 0 1 0 0 0 1 1 255 0 3])
           (is (= [99 71 6] (:commands (ch/start! h a "193" 128))))
           (is (= [1 2 3] (cp/peek-memory h a 512 3)))
           (cp/load! h a 256 [128]) (cp/load! h a 272 [1]) (cp/load! h a 144 [5])
           (cp/load! h a 512 [3 2 1]) (ch/start! h a "193" 128)
           (is (= [3 2 1] (:data (cp/io! h a "193" :read 0 1 1))))
           (cp/load! h a 256 [64])
           (is (thrown? Exception (ch/start! h a "193" 128)))
           (let [barrier (java.util.concurrent.CyclicBarrier. 2) original vm/run]
             (with-redefs [vm/run (fn [& args] (.await barrier 3 java.util.concurrent.TimeUnit/SECONDS) (apply original args))]
               (let [fa (cp/submit! h a (p/parse-source "LHI 1,42"))
                     fb (cp/submit! h b (p/parse-source "LHI 1,17"))]
                 (is (= [42 17] (mapv #(get-in (.get %) [:gpr 1]) [fa fb]))))))
           (cp/terminal! h a :text "HI")
           (is (not= (cp/screen h a) (cp/screen h b)))))
       (with-open [h (cp/open! root)]
         (let [b (accounts/login h "B")]
           (cp/command! h b "ACCESS 192 B")
           (is (= "Hallo Welt" (cp/command! h b "TYPE HI TEXT B")))
           (is (= ["Karte 1" "Karte 2"] (:lines (cp/command! h b "READ RDR"))))))))))


(deftest ^{:doc "Submit a reader job and inspect its output."} reader-job
  (sandbox
   (fn [root]
     (let [path (str root "/job")]
       (esa390.dasd/format! path :mvs "TEST01" 2)
       (with-open [h (cp/open! root)]
         (cp/register! h "J" :jcl path)
         (cp/admin! h "CREATE USER X 64K")
         (cp/admin! h "ASSIGN DISK X 200 J 0 1 RW")
         (let [tok (accounts/login h "X") cmd #(cp/command! h tok %)]
           (cmd "SPOOL PUN TO X")
           (cmd "PUNCH //DEMO JOB|//COPY EXEC PGM=IEBGENER|//SYSUT1 DD *|Test|/*|//SYSUT2 DD SYSOUT=*")
           (cmd "DRAIN RDR")
           (is (thrown? Exception (cmd "SUBMIT 200 MVS")))
           (cmd "START RDR")
           (is (= [2] (:printer-ids (cmd "SUBMIT 200 MVS"))))
           (is (nil? (cmd "READ RDR")))
           (is (= "Test" (clojure.string/trim (first (:lines (cmd "READ PRT"))))))))))))


(defn ^{:static true :edit "2026-12-20"} await-screen
  "Wait for the expected screen content."
  [h tok pred]
  (loop [left 250]
    (let [screen (cp/screen h tok)]
      (cond (pred screen) screen
            (zero? left) (throw (ex-info "Panel timeout" {}))
            :else (do (Thread/sleep 10) (recur (dec left)))))))


(deftest ^{:doc "Drive operator actions from a panel."} operator-panel
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw #(.toCharArray (str (java.util.UUID/randomUUID))) a (pw) b (pw)]
         (is (thrown? Exception (cp/logon! h "MAIN")))
         (is (thrown? Exception (cp/logon! h "OPERATOR")))
         (cp/password! h "MAIN" a)
         (cp/password! h "OPERATOR" b)
         (let [m (cp/logon! h "MAIN" a)
               cmd #(cp/command! h m %)]
           (is (= :cms (cmd "QUERY SYSTEM")))
           (is (= 0 (:rc (cmd "CP MSG OPERATOR CREATE USER TEST 64K"))))
           (let [u (accounts/login h "TEST") op (cp/logon! h "OPERATOR" b)]
             (is (= :ok (cp/command! h u "MSG OPERATOR FORCE MAIN")))
             (is (= "TEST" (:from (first (cp/command! h op "RECEIVE MSG")))))
             (is (thrown? Exception (cp/command! h u "CP FORCE MAIN")))
             ;; QUERY NAMES sorts by user ID and retains the address assigned at logon.
             (is (= ["MAIN     - 2000" "OPERATOR - 2002" "TEST     - 2001"] (get-in (cp/execute! h m (slurp "examples/operator.asm")) [:response :result])))
             (is (= "TEST" (get-in (cmd "MSG OPERATOR FORCE USER TEST") [:result :forced])))
             (is (thrown? Exception (cp/screen h u)))
             (is (= 8 (:rc (cmd "CP MSG OPERATOR FORCE TEST"))))
             (is (= "OPERATOR" (:from (first (cmd "RECEIVE MSG")))))
             (is (= "TEST" (:forced (cp/command! h op (do (accounts/login h "TEST") "CP FORCE TEST"))))))
           (let [result (cp/execute! h m (slurp "examples/fortran.asm"))]
             (is (= 10M (first (:fpr result))))
             (is (zero? (get-in result [:gpr 15]))))
           (let [task (cp/launch! h m (slurp "examples/panel.asm"))]
             (await-screen h m #(= 89 (:cursor %)))
             (cp/terminal! h m :text "HARRY")
             (is (= (t/ebcdic "HARRY") (get-in (t/parse-reply (:reply (cp/terminal! h m :press :enter))) [:fields 89])))
             (await-screen h m #(and (not (:locked? %)) (.contains ((t/display %) 2) "HARRY")))
             (cp/terminal! h m :press :pf3)
             (is (:halted? (.get task 5 java.util.concurrent.TimeUnit/SECONDS))))))))))
