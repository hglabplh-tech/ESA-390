;; install_test.clj — Regression tests for install.
;; MAINTENANCE.md
(ns esa390.install-test
 (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
           [esa390.display :as display] [esa390.subsystem3270 :as t]
           [esa390.cp-test :refer [sandbox]]))


(defn ^{:static true :edit "2026-12-20"} pw
  "Creates the password of the test installation."
  [] (char-array "Demo Password 20"))


(deftest ^{:doc "Inspect the fields on the initial login panel."} login
  (let [p (display/login-panel)
        screen (-> (t/write-stream (t/blank) (:stream p)) (t/type-text "DEV") t/tab (t/type-text "Secret123456"))
        r (t/panel-result p (:reply (t/press screen :enter)))]
    (is (= "DEV" (get-in r [:values :user])))
    (is (= "Secret123456" (get-in r [:values :pass])))
    (is (not (.contains (str (t/display screen)) "Secret")))))


(deftest ^{:doc "Verify guest installation in a fresh directory."} installation
  (sandbox (fn [root]
    (let [dir (lab/create! (str root "/new"))]
      (with-open [h (cp/open! dir)]
        (cp/password! h "MAIN" (pw))
        (let [a (cp/logon! h "MAIN" (pw)) c #(cp/command! h a %)]
          (is (some #{"STAMP XEDIT C"} (c "FILELIST C")))
          (doseq [user ["DEV" "USERB"]]
            (is (= 0 (:rc (c (str "MSG OPERATOR CREATE USER " user " 1M")))))
            (is (= 0 (:rc (c (str "MSG OPERATOR INSTALL CMS " user (if (= user "DEV") " ABC" " AB"))))))
            (cp/set-password! h a user (pw)))
          (c "WRITE SHARED DATA C main")))
      (with-open [h (cp/open! dir)]
        (is (thrown? Exception (cp/logon! h "DEV" (char-array "bad"))))
        (let [t (cp/logon! h "DEV" (pw)) c #(cp/command! h t %)]
          (is (= "main" (c "TYPE SHARED DATA P")))
          (is (thrown? Exception (c "ERASE SHARED DATA P")))
          (is (thrown? Exception (c "WRITE SHARED DATA P modified")))
          (doseq [m ["A" "B" "C"]] (is (= :ok (c (str "WRITE TEST DATA " m " demo")))))
          (is (thrown? Exception (cp/set-password! h t "MAIN" (pw))))
          (is (= 0 (:rc (c "EXEC XEDIT TEST DATA B"))))
          (is (= 0 (:rc (cp/xedit! h t "STAMP.XEDIT" nil))))
          (is (= 0 (:rc (cp/xedit! h t "FILE" nil))))
          (is (= "1: demo" (c "TYPE TEST DATA B"))))
        (let [u (cp/logon! h "USERB" (pw))]
          (is (thrown? Exception (cp/command! h u "FILELIST C")))
          (is (= "main" (cp/command! h u "TYPE SHARED DATA P")))))))))
