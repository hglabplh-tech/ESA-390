;; panel_test.clj — Regressionstests für panel.
;; MAINTENANCE.md
(ns esa390.panel-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.rexx.runtime :as rx]))


(deftest macros-and-panels
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128) (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K") (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %) xe #(cp/xedit! h a % nil)
               run (fn [line f] (binding [rx/*io* {:panel-driver f}] (cmd line)))]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "WRITE AUTO XEDIT A 'input New'\nexit rc")
           (cmd "WRITE TEST DATA A Old")
           (cmd "WRITE SHOW XEDIT A address '3270'\n'field CODE 3 4 5 hidden,cursor'\n'display'\nexit rc")
           (cmd "XEDIT TEST DATA A")
           (is (= "191 A: AUTO SHOW" (:message (xe "QUERY MACROS"))))
           (is (= "Old" (cmd "TYPE TEST DATA A")))
           (is (= 0 (:rc (xe "AUTO.XEDIT"))))
           (is (= 0 (:rc (xe "SAVE"))))
           (is (= "Old\nNew" (cmd "TYPE TEST DATA A")))
           (let [r (run "SHOW.XEDIT" (fn [screen term _]
                                       (term :text "abc")
                                       (is (not (.contains (nth (t/display (screen)) 2) "abc")))
                                       (term :press :pf3)))]
             (is (= 0 (:rc r)))
             (is (= "PF3" (get-in r [:variables "AID"])))
             (is (= "abc" (get-in r [:variables "FIELD.CODE"])))
             (is (= "1" (get-in r [:variables "MODIFIED.CODE"])))
             (is (re-find #"XEDIT" (first (t/display (cp/screen h a))))))
           (xe "QUIT")
           (let [r (run "EXEC RXPANEL"
                        (fn [screen term _]
                          (is (= 341 (:cursor (screen))))
                          (is (thrown? Exception (term :move -2) (term :text "X")))
                          (term :move 2) (term :text "Harry") (term :tab)
                          (is (thrown? Exception (term :text "A")))
                          (term :text "123") (term :press :enter)))]
             (is (= ["Name: Harry" "Extension: 123"] (:output r)))
             (is (= "ENTER" (get-in r [:variables "PANEL.KEY"])))
             (is (= "7" (get-in r [:variables "PANEL.ROW"]))))
           (doseq [aid [:clear :pa1 :pf24]]
             (let [r (run "EXEC RXPANEL" (fn [_ term _] (term :press aid)))]
               (is (= 0 (:rc r))) (is (empty? (:output r)))))
           (is (= -3 (:rc (cmd "AUTO.XEDIT"))))))))))
