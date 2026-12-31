;; See DISCONNECT.md for examples and guest conventions.
(ns esa390.disconnect-test
  "Check disconnected guest lifetimes and independent terminal authentication."
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.es9000 :as es]
            [esa390.accounts :as accounts] [esa390.cp-test :refer [sandbox]]
            [esa390.controller3270 :as ctl] [esa390.terminal-focus-test :as tt]))


(deftest ^{:doc "Reconnect through the same terminal, then detach and reconnect elsewhere before old cleanup."} console
  (sandbox
    (fn [root]
      (let [m (tt/boot! root) h (:cp @m)]
        (try
          (with-open [sock (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
            (.setSoTimeout sock 8000)
            (let [c (tt/socket-terminal sock)
                  wait-for #(tt/poll-until! c (fn [] (tt/contains-screen? c %)) %)
                  send-line (fn [line] ((:type c) line) ((:key c) 10))
                  login (fn [] (wait-for "UserID") ((:type c) "MAIN") ((:key c) 9) (send-line "temporarypass123"))]
              (login) (wait-for "MAIN  CMS READY")
              (let [tok ((tt/tokens h) "MAIN") vm (get @(:live h) tok)]
                (send-line "CP QUERY NAMES")
                (wait-for "MAIN     - 2000")
                (send-line "CP DISCONNECT")
                (wait-for "UserID")
                (is (get-in @(:live h) [tok :disconnected?]))
                (is (thrown? Exception (cp/logon! h "MAIN" (char-array "wrong"))))
                (login) (wait-for "RECONNECTED")
                (is (= tok ((tt/tokens h) "MAIN")))
                (is (identical? (:cpu vm) (get-in @(:live h) [tok :cpu])))
                (is (not= (:lease vm) (get-in @(:live h) [tok :lease])))
                (is (thrown? Exception (cp/logon! h "MAIN" (char-array "temporarypass123"))))
                (send-line "LOGOFF") (wait-for "UserID")
                (is (nil? ((tt/tokens h) "MAIN"))))))
          (let [a (es/guest-machine m) b (es/guest-machine m)
                run (fn [g line] (es/issue! g line #(% (char-array "temporarypass123"))))]
            (try
              (run a "LOGIN WIN2")
              (let [op (accounts/login h "OPERATOR")]
                (is (thrown? Exception (run a "CP FORCE MAIN DISC")))
                (cp/command! h op "CP FORCE WIN2 DISCONNECT")
                (is (= "WIN2  RECONNECTED" (run b "LOGIN WIN2")))
                (es/disconnect! a)
                (is (= "WIN2" (run b "CP QUERY USERID"))))
              (finally (es/disconnect! a) (es/disconnect! b))))
          (finally (es/stop! m)))))))


(deftest ^{:doc "Retain MVS IPL and accept VSE work while both guest consoles are detached."} guests
  (sandbox
    (fn [root]
      (let [m (tt/boot! root) h (:cp @m) main (cp/logon! h "MAIN" (char-array "temporarypass123"))
            run #(cp/command! h main %)]
        (try
          (doseq [line ["CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 4 MAIN"
                        "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN"]]
            (is (zero? (:rc (run (str "MSG OPERATOR " line))))))
          (let [mv (accounts/login h "MVSG") vs (accounts/login h "VSE")]
            (cp/command! h mv "IPL 250")
            (let [ipl (cp/command! h mv "D IPLINFO")]
              (cp/command! h mv "DISC HOLD")
              (cp/command! h vs "DISCONNECT")
              (is (= "MVSG     - DSC" (run "CP QUERY USER MVSG")))
              (is (every? (set (run "CP QUERY NAMES")) ["MAIN     - 2000" "MVSG     - DSC" "VSE      - DSC"]))
              (is (true? (:ready @(get-in @(:live h) [mv :mvs-state]))))
              (run "WRITE CHECK JCL A //CHECK JOB\n//GO EXEC PGM=IEFBR14")
              (let [id (:id (run "SUBMIT CHECK JCL A TO MVSG"))
                    job #(get-in @(get-in @(:live h) [mv :mvs-state]) [:jobs id])]
                (tt/await! #(false? (:active (job))) "Disconnected MVS job timed out")
                (is (= 0 (:rc (job)))))
              (es/issue! (atom (assoc @m :tok main :uid "MAIN" :system :cms)) "VSEDEMO" nil)
              (is (zero? (:rc (run "SUBMIT COPYJOB JCL A TO VSE"))))
              (is (= vs (accounts/login h "VSE")))
              (is (= mv (accounts/login h "MVSG")))
              (is (every? (set (run "CP QUERY NAMES")) ["MVSG     - 2002" "VSE      - 2001"]))
              (is (= ipl (cp/command! h mv "D IPLINFO")))))
          (finally (es/stop! m)))))))


(deftest ^{:doc "Round-trip through disconnected MVS and ISPF on the original CMS socket."} cms-tso-roundtrip
  (sandbox
   (fn [root]
     (let [m (tt/boot! root) h (:cp @m)]
       (try
         (with-open [sock (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
           (.setSoTimeout sock 8000)
           (let [c (tt/socket-terminal sock)
                 wait-for #(tt/poll-until! c (fn [] (tt/contains-screen? c %)) %)
                 send-line (fn [line] ((:type c) line) ((:key c) 10))
                 login (fn [id] ((:type c) id) ((:key c) 9) (send-line "temporarypass123"))]
             (wait-for "UserID")
             (login "MAIN")
             (wait-for "MAIN  CMS READY")
             (let [tok ((tt/tokens h) "MAIN")
                   run #(cp/command! h tok %)]
               (doseq [line ["CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 4 MAIN"]]
                 (is (zero? (:rc (run (str "MSG OPERATOR " line))))))
               (let [mv (accounts/login h "MVSG")
                     state (get-in @(:live h) [mv :mvs-state])]
                 (cp/command! h mv "IPL 250")
                 (cp/tso! h "MVSG" :init mv "SYSADM" (char-array "temporarypass123"))
                 (cp/command! h mv "CP DISCONNECT")
                 (is (get-in @(:live h) [mv :disconnected?]))
                 (run "ACCESS 191 Z")
                 (let [before (get @(:live h) tok)]
                   (doseq [[logout marker] [["LOGOFF" "FIRST-RETURN"] ["TSO LOGOFF" "SECOND-RETURN"]]]
                     (run (str "WRITE CHECK DATA Z " marker))
                     (send-line "TSO MVSG")
                     (wait-for "M V S   /   T S O")
                     (login "SYSADM")
                     (wait-for "MVS/TSO")
                     (send-line "ISPF")
                     (wait-for "ES9000 / MVS")
                     (is (= ["SYSADM"] (vec (vals (:sessions @state)))))
                     (is (get-in @(:live h) [mv :disconnected?]))
                     (send-line "X")
                     (wait-for "READY")
                     (send-line logout)
                     (wait-for "VM/CMS")
                     (is (empty? (:sessions @state)))
                     (send-line "TYPE CHECK DATA Z")
                     (wait-for marker)
                     (is (= tok ((tt/tokens h) "MAIN")))
                     (is (cp/attached? h tok (:lease before))))
                   (is (= tok ((tt/tokens h) "MAIN")))
                   (is (cp/attached? h tok (:lease before)))
                   (is (= (:modes before) (get-in @(:live h) [tok :modes])))
                   (is (empty? (:sessions @state)))
                   (is (and (:ready @state) (get-in @(:live h) [mv :disconnected?]))))))))
         (finally (es/stop! m)))))))
