;; tso_test.clj — 3270 registration, rights and persistent profiles.
;; MVS/TSO.md
(ns esa390.tso-test
  (:require [clojure.test :refer :all] [esa390.accounts :as accounts] [esa390.cp :as cp]
            [esa390.display :as display] [esa390.subsystem3270 :as t] [esa390.cp-test :refer [sandbox]]))


(deftest ^{:doc "Inspect the TSO login panel for the requested guest."} login-screen
  (let [p (display/tso-panel "MVSG")
        screen (-> (t/write-stream (t/blank) (:stream p)) (t/type-text "DEV") t/tab (t/type-text "Secret123456"))
        r (t/panel-result p (:reply (t/press screen :enter)))]
    (is (= "DEV" (get-in r [:values :user])))
    (is (= "Secret123456" (get-in r [:values :pass])))
    (is (not (.contains (str (t/display screen)) "Secret")))))


(deftest ^{:doc "Verify TSO profile handling across account sessions."} profiles
  (sandbox
   (fn [root]
     (let [pw (char-array "Temporary12345")]
       (with-open [h (cp/open! root)]
         (let [main (accounts/login h "MAIN")
               _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
               _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
               g (accounts/login h "MVSG")
               call #(cp/tso! h "MVSG" %1 %2 %3 %4)]
           (cp/command! h g "IPL 250")
           (is (thrown? Exception (call :init main "ADMIN" pw)))
           (is (= :ok (call :init g "ADMIN" pw)))
           (is (thrown? Exception (call :init g "AGAIN" pw)))
           (is (thrown? Exception (call :login nil "ADMIN" (char-array "wrong"))))
           (let [a (:token (call :login nil "ADMIN" pw)) admin #(call :command a % nil)]
             (is (= :ok (call :command a "ADDUSER DEV" pw)))
             (is (thrown? Exception (admin "ALTUSER ADMIN NOSPECIAL")))
             (is (not (.contains (str (admin "LISTUSER *")) "credential")))
             (let [d (:token (call :login nil "DEV" pw)) dev #(call :command d % nil)]
               (is (thrown? Exception (dev "ALTUSER DEV SPECIAL")))
               (is (thrown? Exception (dev "CP QUERY USERS")))
               (is (= "DEV" (:id (dev "PROFILE"))))
               (is (= :ok (admin "ALTUSER DEV REVOKE")))
               (is (thrown? Exception (dev "PROFILE")))
               (is (thrown? Exception (call :login nil "DEV" pw)))
               (admin "ALTUSER DEV RESUME")
               (is (thrown? Exception (dev "PROFILE")))
               (is (= "DEV" (:id (call :login nil "DEV" pw))))
               (admin "DELUSER DEV")
               (is (thrown? Exception (call :login nil "DEV" pw)))))))
       (with-open [h (cp/open! root)]
         (cp/command! h (accounts/login h "MVSG") "IPL 250")
         (is (= "ADMIN" (:id (cp/tso! h "MVSG" :login nil "ADMIN" pw)))))))))
