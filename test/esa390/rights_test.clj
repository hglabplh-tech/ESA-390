;; See PRIVILEGES.md in the project root.
;; rights_test.clj — Rights checking via CP, operator messages and restart.
(ns esa390.rights-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.rights :as rights]))


(deftest ^{:doc "Apply and revoke permissions during active sessions."} live-grants
  (sandbox
   (fn [root]
     (let [pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! root)]
         (doseq [uid ["DEV" "TEST" "BATCH"]] (cp/admin! host (str "CREATE USER " uid " 1M")))
         (doseq [uid ["MAIN" "DEV" "TEST" "BATCH"]] (cp/password! host uid pw))
         (let [m (cp/logon! host "MAIN" pw) d (cp/logon! host "DEV" pw)
               t (cp/logon! host "TEST" pw) b (cp/logon! host "BATCH" pw)
               main #(cp/command! host m (str "CP MSG OPERATOR " %))
               dev #(cp/command! host d %)]
           (is (thrown? Exception (dev "MSG OPERATOR QUERY USERS")))
           (is (= 0 (:rc (main "GRANT DEV MSG OPERATOR"))))
           (is (= 8 (:rc (dev "MSG OPERATOR QUERY USERS"))))
           (is (= 0 (:rc (main "GRANT DEV QUERY USERS VIA MSG"))))
           (is (= 0 (:rc (dev "CP MSG OPERATOR QUERY USERS"))))
           (is (= "OPERATOR" (:from (first (dev "RECEIVE MSG")))))
           (is (thrown? Exception (dev "ADMIN QUERY USERS")))
           (is (thrown? Exception (dev "CP QUERY USERS")))
           (is (= 0 (:rc (main "GRANT DEV FORCE USER TEST VIA MSG"))))
           (is (= 8 (:rc (dev "MSG OPERATOR FORCE BATCH"))))
           (is (thrown? Exception (dev "FORCE TEST")))
           (is (= "TEST" (get-in (dev "MSG OPERATOR FORCE USER TEST") [:result :forced])))
           (is (not (get @(:live host) t)))
           (is (= "BATCH" (cp/command! host b "QUERY USERID")))
           (is (= 8 (:rc (dev "MSG OPERATOR GRANT DEV ALL"))))
           (is (= 8 (:rc (dev "MSG OPERATOR SET PRIVILEGE DEV OPERATOR"))))
           (is (= 0 (:rc (main "GRANT DEV PASSWORD TEST VIA MSG"))))
           (is (thrown? Exception (cp/set-password! host d "TEST" pw)))
           (is (= :ok (cp/set-password! host d "TEST" pw "MSG")))
           (is (thrown? Exception (cp/set-password! host d "MAIN" pw "MSG")))
           (is (= 0 (:rc (main "GRANT DEV SYSLOG ALL"))))
           (is (= "SYSLOG" (:from (dev "SMSG SYSLOG ALL 3"))))
           (is (= 0 (:rc (main "REVOKE DEV SYSLOG ALL"))))
           (is (thrown? Exception (dev "SMSG SYSLOG ALL")))
           (is (= 0 (:rc (main "REVOKE DEV QUERY USERS VIA MSG"))))
           (is (= 8 (:rc (dev "MSG OPERATOR QUERY USERS"))))
           (is (= 0 (:rc (main "GRANT DEV QUERY USER BATCH VIA DIRECT"))))
           (is (= 8 (:rc (main "GRANT DEV UNKNOWN ACTION"))))
           (is (= 8 (:rc (main "GRANT SYSLOG ALL"))))
           (is (false? (:full (dev "QUERY RIGHTS"))))))
       (with-open [host (cp/open! root)]
         (let [m (cp/logon! host "MAIN" pw) d (cp/logon! host "DEV" pw)
               dev #(cp/command! host d %)]
           (is (= "BATCH NOT LOGGED ON" (dev "QUERY USER BATCH") (dev "QUERY USERS BATCH")))
           (is (thrown? Exception (dev "QUERY DIRECTORY BATCH")))
           (is (thrown? Exception (dev "QUERY USER MAIN")))
           (is (= 8 (:rc (dev "MSG OPERATOR QUERY USER BATCH"))))
           (is (true? (:full (cp/command! host m "GRANT DEV ALL"))))
           (is (some #{"SYSLOG"} (dev "QUERY USERS")))
           (is (false? (:full (cp/command! host m "REVOKE DEV ALL"))))
           (is (empty? (:grants (dev "QUERY RIGHTS"))))
           (is (thrown? Exception (dev "QUERY USERS")))))))))


(deftest ^{:doc "Check both endpoints of a delegated disk link."} disk-scope
  (let [db (rights/change {:users {"DEV" {} "A" {} "B" {}}}
                          "GRANT" "DEV" ["LINK" "DISK" "A" "B" "VIA" "DIRECT"])]
    (is (= "LINK DISK" (rights/authorize! db "DEV" "LINK DISK A 191 B 192 R" "DIRECT")))
    (is (thrown? Exception (rights/authorize! db "DEV" "LINK DISK A 191 C 192 R" "DIRECT")))
    (is (thrown? Exception (rights/authorize! db "DEV" "LINK DISK A 191 B 192 R" "MSG")))))


(deftest ^{:doc "Verify operator replies with and without a connected screen."} operator-service-with-and-without-screen
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/admin! host "CREATE USER DEV 1M")
             _ (doseq [id ["MAIN" "DEV" "OPERATOR"]] (cp/password! host id pw))
             main (cp/logon! host "MAIN" pw)
             dev (cp/logon! host "DEV" pw)
             command #(cp/command! host main %)
             screen (atom [])]
         (is (= {:rc 0 :result "OPERATOR"} (command "MSG OPERATOR QUERY USERID")))
         (is (= :ok (:result (command "CP MSG OPERATOR CREATE USER DEMO 1M"))))
         (is (get-in @(:state host) [:users "DEMO"]))
         (is (= 8 (:rc (command "MSG OPERATOR CREATE USER DEMO 1M"))))
         (is (= 3 (count (command "RECEIVE MSG"))))
         (let [op (cp/logon! host "OPERATOR" pw)]
           (cp/attach-display! host op (fn [m] (swap! screen conj m) :ok))
           (is (= "DEV" (get-in (command "MSG OPERATOR FORCE USER DEV") [:result :forced])))
           (is (nil? (get @(:live host) dev)))
           (is (empty? @screen))
           (let [again (cp/logon! host "DEV" pw)]
             (cp/command! host again "MSG OPERATOR DROP USER DEMO")
             (is (get-in @(:state host) [:users "DEMO"]))
             (is (= "DROP USER DEMO" (:text (first (cp/command! host op "RECEIVE MSG"))))))
           (cp/command! host op "LOGOFF")
           (is (= :ok (:result (command "MSG OPERATOR DROP USER DEMO"))))
           (is (nil? (get-in @(:state host) [:users "DEMO"])))))))))
