;; rights_test.clj — Rechteprüfung über CP, Operatornachrichten und Neustart.
(ns esa390.rights-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.rights :as rights]))


(deftest live-grants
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
           (is (= 1048576 (:storage (dev "QUERY USER BATCH"))))
           (is (thrown? Exception (dev "QUERY USER MAIN")))
           (is (= 8 (:rc (dev "MSG OPERATOR QUERY USER BATCH"))))
           (is (true? (:full (cp/command! host m "GRANT DEV ALL"))))
           (is (some #{"SYSLOG"} (dev "QUERY USERS")))
           (is (false? (:full (cp/command! host m "REVOKE DEV ALL"))))
           (is (empty? (:grants (dev "QUERY RIGHTS"))))
           (is (thrown? Exception (dev "QUERY USERS")))))))))


(deftest disk-scope
  (let [db (rights/change {:users {"DEV" {} "A" {} "B" {}}}
                          "GRANT" "DEV" ["LINK" "DISK" "A" "B" "VIA" "DIRECT"])]
    (is (= "LINK DISK" (rights/authorize! db "DEV" "LINK DISK A 191 B 192 R" "DIRECT")))
    (is (thrown? Exception (rights/authorize! db "DEV" "LINK DISK A 191 C 192 R" "DIRECT")))
    (is (thrown? Exception (rights/authorize! db "DEV" "LINK DISK A 191 B 192 R" "MSG")))))
