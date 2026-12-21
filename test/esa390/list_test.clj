;; list_test.clj — Regression tests for list.
;; MAINTENANCE.md
(ns esa390.list-test
 (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
           [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Check file listing and selection behavior."} listing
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


(deftest ^{:doc "Verify listing access without operator authority."} non-operator-lists
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (cp/password! h "MAIN" (char-array "File list test"))
       (let [main (cp/logon! h "MAIN" (char-array "File list test"))]
         (cp/command! h main "MSG OPERATOR CREATE USER DEV 1M")
         (cp/command! h main "MSG OPERATOR INSTALL CMS DEV ABC")
         (cp/password! h "DEV" (char-array "File list test"))
         (let [tok (cp/logon! h "DEV" (char-array "File list test"))
               c #(cp/command! h tok %)]
           (doseq [m ["A" "B" "C"]] (c (str "WRITE DEMO DATA " m " hello")))
           (doseq [m ["A" "B" "C" "P"]]
             (let [rows (c (str "FILELIST " m))]
               (is (seq rows))
               (doseq [op ["list file" "list files" "listfile" "listfiles" "filelist"]]
                 (is (= rows (c (str op " " m "1")))))
               (is (= 0 (:rc (c (str "FILE LIST " m "1")))))
               (cp/xedit! h tok "QUIT" nil)))
           (is (= ["DEMO DATA A" "DEMO DATA B" "DEMO DATA C"] (c "LISTFILE D%M* DATA *")))
           (is (= (c "LIST FILES") (c "FILELIST * * *")))
           (is (= 0 (:rc (c "FILE LIST"))))
           (is (= (c "LIST FILES") (get-in @(:live h) [tok :editor :lines])))
           (cp/xedit! h tok "QUIT" nil)
           (is (thrown? Exception (c "ERASE FILELIST EXEC P")))
           (is (thrown? Exception (c "WRITE BAD DATA P no")))
           (c "RELEASE B")
           (is (thrown? Exception (c "LIST FILES B1")))
           (is (not-any? #(.endsWith % " B") (c "LIST FILES")))))))))
