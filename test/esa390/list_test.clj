;; list_test.clj — Regressionstests für list.
;; MAINTENANCE.md
(ns esa390.list-test
 (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
           [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]))


(deftest listing
 (sandbox
  (fn [root]
   (with-open [h (cp/open! (lab/create! (str root "/new")))]
    (cp/password! h "MAIN" (char-array "File list test"))
    (let [a (cp/logon! h "MAIN" (char-array "File list test"))
          c #(cp/command! h a %) x #(cp/xedit! h a % nil)
          prefix (fn [cmd] (cp/terminal! h a :move (- 161 (:cursor (cp/screen h a))))
                    (cp/terminal! h a :text cmd) (cp/editor-key! h a :enter))]
      (c "WRITE FIRST DATA B alpha")
      (is (= 0 (:rc (c "FILE LIST B"))))
      (is (.contains (first (t/display (cp/screen h a))) "FILE LIST B"))
      (is (= 0 (:rc (prefix "COPY * (NEW DATA A)"))))
      (is (= "alpha" (c "TYPE NEW DATA A")))
      (is (pos? (:rc (x "PFX 1 COPY * (NEW DATA A)"))))
      (is (= 0 (:rc (x "PFX 1 X *"))))
      (is (= "FIRST DATA B" (get-in @(:live h) [a :editor :id])))
      (c "WRITE CMD EXEC A /* REXX */\naddress CP 'QUERY USERID'\naddress COMMAND 'CMS QUERY SYSTEM'\naddress COMMAND 'XEDIT REPLACE beta'\nexit rc")
      (is (= 0 (:rc (c "EXEC CMD"))))
      (x "FILE")
      (is (= "beta" (c "TYPE FIRST DATA B")))
      (is (= 0 (:rc (prefix "ERASE *"))))
      (is (= [] (c "FILELIST B")))
      (x "QUIT") (is (not (cp/editing? h a))))))))
