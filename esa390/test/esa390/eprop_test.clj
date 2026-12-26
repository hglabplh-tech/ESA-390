;; See EPROP.md in the project root.
;; eprop_test.clj — Receiving desk, broadcast, EXEC selection and separate privileges.
(ns esa390.eprop-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.rights :as rights] [esa390.cp-test :refer [sandbox]]))


(deftest ^{:doc "Exercise EPROP requests and delegated privilege checks."} eprop-flow
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/lab")) pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! dir)]
         (doseq [id ["DEV" "TEST"]] (cp/admin! host (str "CREATE USER " id " 1M")))
         (doseq [id ["DEV" "TEST" "MAIN" "OPERATOR" "EPROP"]] (cp/password! host id pw))
         (let [[d t m o ep] (mapv #(cp/logon! host % pw) ["DEV" "TEST" "MAIN" "OPERATOR" "EPROP"])
               dev #(cp/command! host d %) admin #(cp/command! host m (str "MSG OPERATOR " %))
               service #(cp/command! host ep %)]
           (doseq [token [d t m o ep]] (is (false? (cp/command! host token "QUERY SMSG"))))
           (is (thrown? Exception (cp/command! host m "SMSG OPERATOR FORCE TEST")))
           (is (thrown? Exception (cp/command! host o "SMSG OPERATOR FORCE TEST")))
           (is (= 8 (:rc (admin "GRANT DEV SMSG OPERATOR"))))
           (is (= 8 (:rc (admin "GRANT DEV FORCE USER TEST VIA SMSG"))))
           (is (thrown? Exception (dev "MSG ALL Denied")))
           (is (= 5 (:delivered (cp/command! host o "MSG ALL Shutdown in 5 minutes"))))
           (doseq [token [d t m o ep]]
             (let [rows (cp/command! host token "RECEIVE MSG")]
               (is (= ["Shutdown in 5 minutes"] (mapv :text (filter :all rows))))
               (is (= (if (= token m) 2 0) (count (remove :all rows))))))
           (is (= 5 (get-in (admin "MSG ALL Second notice") [:result :delivered])))
           (is (= "Second notice" (:text (first (dev "RECEIVE MSG")))))
           (is (= 0 (:rc (service "MSG OPERATOR QUERY USERS"))))
           (is (thrown? Exception (dev "SMSG EPROP ONLINE")))
           (service "Z SMSG ON")
           (is (true? (service "QUERY SMSG")))
           (is (thrown? Exception (dev "SMSG EPROP ONLINE")))
           (doseq [rule ["SMSG EPROP" "EXEC EPROP ONLINE" "EXEC EPROP OFFUSER"]]
             (is (zero? (:rc (admin (str "GRANT DEV " rule))))))
           (is (= 8 (:rc (dev "SMSG EPROP ONLINE"))))
           (is (= 0 (:rc (admin "GRANT DEV QUERY NAMES VIA EPROP"))))
           (service "CP DISC")
           (is (true? (get-in @(:live host) [ep :disconnected?])))
           (is (= 0 (:rc (dev "SMSG EPROP EXEC ONLINE"))))
           (is (= ep (cp/logon! host "EPROP" pw)))
           (is (true? (service "QUERY SMSG")))
           (is (empty? (dev "RECEIVE SMSG")))
           (is (= :ok (service "WRITE WHO EXEC A /* REXX */\naddress CP 'MSG OPERATOR QUERY USERID'\nexit rc")))
           (is (zero? (:rc (admin "GRANT DEV EXEC EPROP WHO"))))
           (is (zero? (:rc (admin "GRANT DEV QUERY USERID VIA EPROP"))))
           (dev "Z ON")
           (is (zero? (:rc (dev "SMSG EPROP WHO"))))
           (is (.contains (:text (first (dev "RECEIVE SMSG"))) "OPERATOR"))
           (is (= :ok (service "WRITE WHO EXEC A /* REXX */\naddress CP 'MSG OPERATOR GRANT DEV ALL'\nexit rc")))
           (is (= 8 (:rc (dev "SMSG EPROP WHO"))))
           (is (false? (:full (dev "QUERY RIGHTS"))))
           (dev "RECEIVE SMSG")
           (is (= 0 (:rc (dev "CP SMSG EPROP ONLINE"))))
           (is (.contains (:text (first (dev "RECEIVE SMSG"))) "EPROP"))
           (is (thrown? Exception (dev "QUERY NAMES")))
           (is (= 0 (:rc (admin "GRANT DEV FORCE USER TEST VIA EPROP"))))
           (is (= 8 (:rc (dev "SMSG EPROP OFFUSER MAIN"))))
           (is (thrown? Exception (dev "FORCE TEST")))
           (is (= 0 (:rc (dev "SMSG EPROP OFFUSER TEST"))))
           (is (nil? (get @(:live host) t)))
           (is (= 0 (:rc (admin "REVOKE DEV EXEC EPROP ONLINE"))))
           (is (thrown? Exception (dev "SMSG EPROP ONLINE")))
           (service "SET SMSG OFF")
           (is (thrown? Exception (dev "SMSG EPROP OFFUSER TEST")))
           (dev "Z OFF")
           (is (false? (dev "QUERY SMSG")))))
       (with-open [host (cp/open! dir)]
         (let [ep (cp/logon! host "EPROP" pw)]
           (is (false? (cp/command! host ep "QUERY SMSG")))
           (is (some #{"ONLINE EXEC A"} (cp/command! host ep "FILELIST A")))))))))


(deftest ^{:doc "Verify retirement of obsolete operator SMSG grants."} migration
  (let [old {:users {"X" {:grants #{["SMSG OPERATOR" [] "ANY"] ["QUERY USERS" [] "SMSG"]
                                     ["QUERY NAMES" [] "MSG"]}}}}]
    (is (= #{["QUERY NAMES" [] "MSG"]} (get-in (rights/retire-smsg old) [:users "X" :grants])))))
