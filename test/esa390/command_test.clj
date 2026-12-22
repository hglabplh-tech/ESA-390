;; See COMMAND-LINES.md in the project root.
(ns esa390.command-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp-test :refer [sandbox]] [esa390.accounts :as accounts]
            [esa390.lab :as lab] [esa390.cp :as cp] [esa390.es9000 :as es]
            [esa390.rights :as rights]))


(deftest ^{:doc "Check CMS ownership, explicit prefixes and REXX return codes."} local-cms
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/data")))]
       (let [m (accounts/login h "MAIN") admin #(cp/command! h m (str "MSG OPERATOR " %))]
         (admin "CREATE USER DEV 1M")
         (admin "INSTALL CMS DEV ABC")
         (let [d (accounts/login h "DEV") c #(cp/command! h d %)
               exec (fn [code] (c (str "WRITE TEST EXEC A /* REXX */\n" code)) (c "EXEC TEST"))]
           (with-redefs [rights/authorize! (fn [& _] (throw (AssertionError. "Unexpected CP authorization")))]
             (is (= "DEV" (c "CMS USERID")))
             (doseq [line ["CMS CP QUERY USERS" "CMS QUERY USERS" "CP CP QUERY USERS"
                           "CP CMS USERID" "MVS QUERY USERS" "UNKNOWN"]]
               (is (thrown-with-msg? Exception #"Unknown command" (c line)) line))
             (doseq [stmt ["address CMS 'CP QUERY USERS'" "address CP 'CMS USERID'"
                           "address COMMAND 'CMS QUERY USERS'" "address COMMAND 'CP CP QUERY USERS'"
                           "address COMMAND 'NOEXIST'" "address CMS\n'QUERY USERS'"]]
               (is (= -3 (:rc (exec (str stmt "\nexit rc")))) stmt))
             (is (= "DEV" (c "QUERY USERID")))
             (is (thrown-with-msg? Exception #"CMS" (c "XXBOGUS")))
             (is (thrown-with-msg? Exception #"CMS" (c "CMS FORCE MAIN")))
             (is (thrown-with-msg? Exception #"CP" (c "CP TYPE TEST EXEC A")))
             (is (= :ok (c "WRITE T DATA A beta\nAlpha")))
             (c "SORT T DATA A O DATA B")
             (is (= "Alpha\nbeta" (c "TYPE O DATA B")))
             (is (= 4 (:rc (c "COMPARE T DATA A O DATA B"))))
             (is (= "191" (c "GETFMADR A")))
             (c "FILEDEF INPUT DISK T DATA A")
             (is (= "T DATA A" (c "QUERY FILEDEF INPUT")))
             (is (nil? (cp/command! h m "QUERY FILEDEF INPUT")))
             (is (= 2 (c "COUNT T DATA A")))
             (c "ACCESS 191 R1 (RR)")
             (is (= "beta\nAlpha" (c "TYPE T DATA R")))
             (is (thrown-with-msg? Exception #"Read-only" (c "RENAME T DATA R NO DATA R")))
             (is (thrown-with-msg? Exception #"Read-only" (c "ERASE T DATA R")))
             (c "RELEASE R")
             (is (= "ALPHA" (c "PIPE < T DATA A | upper | sort | take 1 | console")))
             (is (= "A!B" (c "PIPE (SEP !) literal 'a!b' ! xlate upper ! console")))
             (is (= "2" (c "PIPE < T DATA A | count lines | console")))
             (is (= "Al" (c "PIPE < T DATA A | locate /Alpha/ | chop 2 | console")))
             (is (= "BETA" (c "PIPE < T DATA A | find beta | xlate upper | console")))
             (is (= "XY" (c "PIPE literal 'a|b' | change /a|b/XY/ | console")))
             (is (= "Alpha:1" (c "PIPE < T DATA A | sort | take 1 | spec 1-* 1 /:/ next NUMBER next | console")))
             (is (= "beta" (c "PIPE < T DATA A | sort | take last 1 | console")))
             (is (= "DEV" (c "PIPE CMS USERID | upper | console")))
             (is (= "DEV" (c "PIPE CP QUERY USERID | upper | console")))
             (is (= ["2" "ALPHA" "0"] (:output (exec "address CMS 'PIPE < T DATA A | upper | sort | stem r.'\nsay r.0\nsay r.1\nsay rc\nexit rc"))))
             (is (= :ok (c "PIPE literal extra | > PIPEOUT DATA A")))
             (is (= :ok (c "PIPE literal second | >> PIPEOUT DATA A")))
             (is (= "extra\nsecond" (c "TYPE PIPEOUT DATA A")))
             (is (thrown? Exception (c "PIPE LITERAL x | > PIPEOUT DATA A")))
             (is (thrown? Exception (c "PIPE LITERAL x | CONSOLE | UPPER")))
             (is (= "DEV" (:owner (c "SENDFILE T DATA A TO DEV"))))
             (is (thrown? Exception (c "READCARD WRONG DATA P")))
             (c "READCARD BACK DATA C")
             (is (= "beta\nAlpha" (c "TYPE BACK DATA C")))
             (is (= ["2" "Alpha"] (:output (exec "address COMMAND 'CMS EXECIO * DISKR INPUT (STEM r. FINIS'\nsay r.0\nsay r.2\nexit rc"))))
             (is (thrown-with-msg? Exception #"Read-only" (c "WRITE NO DATA P hello")))
             (is (thrown? Exception (c "MOVEFILE FILELIST EXEC P NEW EXEC A")))
             (is (seq (c "TYPE FILELIST EXEC P")))
             (is (empty? (c "FILELIST NEW EXEC A")))
             (let [r (exec "address command 'CMS TYPE O DATA B'\naddress command 'CP QUERY USERID'\naddress CMS 'USERID'\naddress CP 'QUERY USERID'\naddress command 'USERID'\nexit rc")]
               (is (= 0 (:rc r)))
               (is (= ["Alpha\nbeta" "DEV" "DEV" "DEV" "DEV"] (:output r))))
             (is (= -3 (:rc (exec "address CMS 'FORCE MAIN'\nexit rc"))))
             (is (= -3 (:rc (exec "address CP 'WRITE BAD DATA A foo'\nexit rc"))))
             (is (= 8 (:rc (exec "address CMS 'WRITE BAD DATA P no'\nexit rc"))))
             (is (= -3 (:rc (exec "address command 'UNKNOWN'\nexit rc")))))
           (is (= 8 (:rc (exec "address COMMAND 'CP FORCE MAIN'\nexit rc"))))
           (is (= 8 (:rc (exec "address CMS 'PIPE CP FORCE MAIN | upper | stem r.'\nexit rc"))))
           (is (= "MAIN" (cp/command! h m "USERID")))
           (is (thrown? Exception (c "CP QUERY USERS")))
           (is (= 8 (:rc (exec "address COMMAND 'Q USERS'\nexit rc"))))
           (is (= 8 (:rc (exec "'QUERY USERS'\nexit rc"))))
           (c "WRITE FORCE EXEC A /* REXX */\nexit 42")
           (is (= 42 (:rc (c "FORCE MAIN"))))
           (is (= 42 (:rc (c "CMS FORCE MAIN"))))
           (is (= 42 (:rc (exec "address COMMAND 'FORCE MAIN'\nexit rc"))))
           (is (thrown-with-msg? Exception #"CP authorization" (c "CP FORCE MAIN")))
           (c "SET IMPCP OFF")
           (is (thrown? Exception (c "QUERY USERS")))
           (is (= "DEV" (c "CP QUERY USERID")))
           (is (= :ok (c "LOGOFF")))))))))


(deftest ^{:doc "Separate MVS console commands from TSO account operations."} tso-lines
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (accounts/login h "MAIN")
             _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
             _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
             owner (accounts/login h "MVSG") sys #(cp/command! h owner %)
             _ (sys "IPL 250")
             pw (char-array "Temporary12345")
             _ (cp/tso! h "MVSG" :init owner "ADMIN" pw)
             m (atom {:cp h :phase :running}) run #(es/issue! m % (fn [f] (f pw)))]
         (is (= :quiesced (sys "QUIESCE")))
         (is (thrown-with-msg? Exception #"quiesced" (sys "S IEFBR14")))
         (is (= :ready (sys "RESET RESUME")))
         (is (thrown-with-msg? Exception #"CP authorization" (sys "FORCE USER MAIN")))
         (is (thrown-with-msg? Exception #"CP authorization" (sys "QUERY USERS")))
         (is (thrown-with-msg? Exception #"numeric-job-id" (sys "MVS FORCE USER MAIN")))
         (is (= "MVSG" (:user (cp/command! h main "GRANT MVSG QUERY USERS"))))
         (is (some #{"MAIN"} (sys "QUERY USERS")))
         (doseq [line ["MVS QUERY USERS" "MVS CP QUERY USERS" "CP DISPLAY IPLINFO" "CMS USERID"]]
           (is (thrown-with-msg? Exception #"Unknown command" (sys line)) line))
         (is (= "MAIN" (cp/command! h main "QUERY USERID")))
         (sys "SET CPU=2")
         (is (= 2 (:cpus (sys "D CPU"))))
         (is (= "MVS001" (:serial (sys "MVS DISPLAY IPLINFO"))))
         (is (thrown-with-msg? Exception #"MVS" (sys "WRITE X DATA A notCMS")))
         (is (thrown-with-msg? Exception #"MVS" (sys "UNKNOWN")))
         (run "TSO MVSG ADMIN")
         (run "ADDUSER DEV") (run "LOGOFF") (run "TSO MVSG DEV")
         (with-redefs [rights/authorize! (fn [& _] (throw (AssertionError. "Unexpected CP authority")))]
           (is (s/includes? (run "CP QUERY USERID") "MVSG"))
           (is (s/includes? (run "MVS USERID") "DEV"))
           (is (thrown? Exception (run "CP QUERY USERS")))
           (is (thrown-with-msg? Exception #"not authorized" (run "QUERY USERS")))
           (is (thrown-with-msg? Exception #"TSO QUERY" (run "MVS QUERY USERS")))
           (is (thrown? Exception (run "DELUSER ADMIN")))
           (is (thrown-with-msg? Exception #"TSO" (run "UNKNOWN")))
           (run "ALLOC FI(OUT) DA(TEST.DATA) NEW RECFM(V) LRECL(80)")
           (run "ALLOC CMD.EXEC V 132")
           (run "WRITE CMD.EXEC /* REXX */")
           (doseq [stmt ["address MVS 'USERID'" "address CP 'QUERY USERID'" "address command 'CP QUERY SYSTEM'"
                         "address command 'MVS USERID'" "rows.0=2" "rows.1='Hello'" "rows.2='Two'"
                         "address MVS 'EXECIO * DISKW OUT (STEM rows. FINIS'" "exit rc"]]
             (run (str "APPEND CMD.EXEC " stmt)))
           (let [v (run "EXEC CMD")]
             (is (s/includes? v "DEV\nMVSG\nMVS\nDEV"))
             (is (s/includes? v "RC 0")))
           (run "ALLOC ROUTE.EXEC V 132")
           (run "WRITE ROUTE.EXEC /* REXX */")
           (doseq [stmt ["address MVS 'QUERY USERS'" "say 'LOCAL='rc"
                         "address COMMAND 'QUERY USERS'" "say 'AUTO='rc"
                         "address COMMAND 'MVS QUERY USERS'" "say 'PREFIX='rc"
                         "address CP 'LISTDS'" "exit rc"]]
             (run (str "APPEND ROUTE.EXEC " stmt)))
           (let [out (run "EXEC ROUTE")]
             (doseq [expected ["LOCAL=-3" "AUTO=8" "PREFIX=-3" "RC -3"]]
               (is (s/includes? out expected) out)))
           (is (s/includes? (run "BROWSE TEST.DATA") "Hello\nTwo"))
           (run "SEND DEV CaseSensitive")
           (is (s/includes? (run "LISTBC") "CaseSensitive"))
           (is (s/includes? (run "RECEIVE") "CaseSensitive"))
           (run "XMIT DEV DATASET(TEST.DATA)")
           (is (s/includes? (run "RECEIVE") "Hello"))
           (let [mapping [:users "MVSG" :disks "250" :mode]]
             (swap! (:state h) assoc-in mapping "R")
             (try (is (s/includes? (run "BROWSE TEST.DATA") "Hello"))
                  (is (thrown-with-msg? Exception #"Read-only" (run "WRITE TEST.DATA broken")))
                  (is (thrown-with-msg? Exception #"Read-only" (run "DELETE TEST.DATA")))
                  (finally (swap! (:state h) assoc-in mapping "RW"))))
           (run "FREE FI(OUT)")
           (run "ALLOC FILE(OUT) DATASET(TEST.DATA) SHR")
           (is (s/includes? (run "EXEC CMD") "RC 8"))
           (run "COPY TEST.DATA BACK.DATA")
           (run "RENAME BACK.DATA SAFE.DATA")
           (is (s/includes? (run "BROWSE SAFE.DATA") "Hello"))
           (is (s/includes? (run "LISTALC") "OUT"))
           (run "LOGOFF") (run "TSO MVSG DEV")
           (is (not (s/includes? (run "LISTALC") "OUT")))))))))


(deftest ^{:doc "Verify direct and operator-mediated MAIN requests."} main-routing
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [m (accounts/login h "MAIN") issue #(cp/command! h m %)
             policy (issue "Q RIGHTS")]
         (is (false? (:full policy)))
         (is (some #{"QUERY USERS"} (:direct policy)))
         (is (some #{"CREATE USER"} (:via-operator policy)))
         (is (thrown-with-msg? Exception #"CP authorization"
                               (rights/authorize! @(:state h) "MAIN" "CREATE USER DEV 1M" "DIRECT")))
         (is (some #{"MAIN"} (issue "QUERY USERS")))
         (is (empty? (issue "RECEIVE MSG")))
         (is (= :ok (issue "create user dev 1M")))
         (is (= ["OPERATOR"] (mapv :from (issue "RECEIVE MSG"))))
         (is (thrown-with-msg? Exception #"User exists" (issue "CP CREATE USER DEV 1M")))
         (is (= 1 (count (issue "RECEIVE MSG"))))
         (let [dev (accounts/login h "DEV") run #(cp/command! h dev %)]
           (is (thrown-with-msg? Exception #"CP authorization" (run "Q USERS")))
           (is (empty? (run "RECEIVE MSG")))
           (is (= "DEV" (:user (issue "ADMIN GRANT DEV QUERY USERS"))))
           (is (some #{"MAIN"} (run "Q USERS")))
           (is (= {:forced "DEV"} (issue "FORCE DEV")))
           (is (= 2 (count (issue "RECEIVE MSG"))))))))))
