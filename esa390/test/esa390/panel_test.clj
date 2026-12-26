;; panel_test.clj — Regression tests for panel.
;; MAINTENANCE.md
(ns esa390.panel-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.rexx.runtime :as rx] [esa390.cms.script :as script]))


(deftest ^{:doc "Exercise editor macros and panel interactions."} macros-and-panels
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


(deftest ^{:doc "Check transient EXEC loading and NOTE delivery."} transient-and-note
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128)
         (cp/register! host "SCR" :fba file)
         (cp/admin! host "CREATE USER USER 64K")
         (cp/admin! host "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login host "USER") cmd #(cp/command! host a %)
               note (fn [key] (binding [rx/*io* {:panel-driver (fn [_ term _]
                                                (term :text "USER") (term :tab)
                                                (term :text "Hello") (term :press key))}]
                                (cmd "NOTE")))]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "WRITE TEMP EXEC A /* REXX */\nexit 7")
           (cmd "EXECLOAD TEMP EXEC A (TRANSIENT")
           (cmd "ERASE TEMP EXEC A")
           (is (= ["TEMP EXEC A"] (cmd "EXECLIST")))
           (is (= 7 (:rc (cmd "TEMP"))))
           (cmd "EXECDROP TEMP")
           (is (empty? (cmd "EXECLIST")))
           (is (thrown? Exception (cmd "EXEC TEMP")))
           (is (= 0 (:rc (note :pf3))))
           (is (empty? (cmd "RECEIVE NOTE")))
           (is (= 0 (:rc (note :enter))))
           (is (= "Hello" (:text (first (cmd "RECEIVE NOTE")))))
           (cmd "XEDIT TEST DATA A")
           (let [received (atom nil)]
             (cp/attach-display! host a (fn [msg] (reset! received msg) :ok))
           (cp/interactive! host a "CP MSG USER Direct")
           (is (= "Direct" (:text @received))))
           (is (cp/editing? host a))))))))


(deftest ^{:doc "Check literal panel IDs with a conflicting variable and optional numbered results."} literal-panel-fields
  (let [source (str "address panel\nname='CITY'\n'FIELD NAME 3 3 20 CURSOR Ada'\n"
                    "'FIELD CITY 3 30 20 - Berlin'\n'SET RETURN DATA ANSWER.'\n'SHOW'\n"
                    "say field.'name'\nsay field.name\nsay answer.0\nsay answer.1\n"
                    "'SET RETURN DATA OFF'\n'SHOW'\nsay field.'NAME'\nsay modified.'NAME'")
        io (fn [panel _] (:reply (-> (t/blank) (t/write-stream (:stream panel))
                                      (t/type-text "Eve") (t/press :enter))))]
    (binding [rx/*io* {:panel-io io}]
      (is (= ["Eve" "Berlin" "2" "Berlin" "Eve" "1"]
             (:output (script/execute :rexx source [] nil)))))))
