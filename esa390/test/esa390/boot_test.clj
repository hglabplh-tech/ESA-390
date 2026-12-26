;; boot_test.clj — Regression tests for boot.
;; MAINTENANCE.md
(ns esa390.boot-test
  (:require [clojure.test :refer :all] [esa390.es9000 :as es] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.classic :as d] [esa390.ipl :as ipl]
            [esa390.cms.script :as script] [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Start the VM from a clean lab directory."} startup
  (sandbox
   (fn [root]
     (let [m (es/machine root) pw (.toCharArray (str (java.util.UUID/randomUUID)))
           cmd #(es/issue! m % (fn [f] (f pw))) file (str root "/249.ckd")]
       (try
         (is (thrown? Exception (cmd "IPL 249")))
         (cmd "POWER ON")
         (is (thrown? Exception (cmd "LOAD 123")))
         (cmd "IPL 249")
         (is (= 1024 (get-in @m [:boot :entry])))
         (cmd "PASSWORD MAIN") (cmd "LOGIN MAIN")
         (is (= ["SUM = 9" "MAIN"] (:output (cmd "EXEC TOTAL 2 3 4"))))
         (is (= 4 (:rc (cmd "EXEC2 TOTAL -6 1 1"))))
         (is (= ["SUM = 15" "MAIN"] (:output (cmd "REXX COUNT 5"))))
         (is (= 0 (:rc (cmd "CICSDEMO SAVE"))))
         (is (= 0 (:rc (cmd "CICSDEMO AREA"))))
         (is (thrown-with-msg? Exception #"Missing BAD TEXT" (cmd "LOAD BAD")))
         (let [h (:cp @m) path (str root "/scripts")]
           (d/format! path :fba "SCR001" 64)
           (cp/register! h "SCR" :fba path)
           (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 60 RW")
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "WRITE HELLO EXEC A &TRACE OFF\n&TYPE HELLO &1\n&EXIT 0")
           (is (= ["HELLO WORLD"] (:output (cmd "EXEC HELLO WORLD")))))
         (cmd "LOGOFF") (cmd "SYSTEM RESET") (cmd "LOAD 249")
         (is (= "MAIN  CMS READY" (cmd "LOGIN MAIN")))
         (is (= 14 (:rc (cmd "CICSDEMO SAVE"))))
         (ipl/build! file)
         (is (= 3 (:steps (ipl/load! file))))
         (with-open [v (d/mount file :ckd true)]
           (d/record! v 0 0 1 (t/ebcdic "IPL1") (assoc ipl/record1 8 255)))
         (is (thrown? Exception (ipl/load! file)))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Exercise script execution through the guest language interface."} languages
  (let [exec #(script/execute :exec2 % [] identity)]
    (is (= ["4"] (:output (exec "&I = 0\n&LOOP 1 4\n&I = &I + 1\n&TYPE &I"))))
    (is (= ["6"] (:output (exec "&I = 1\n&LOOP -END WHILE &I < 6\n-END &I = &I + 1\n&TYPE &I"))))
    (is (= 9 (:rc (script/execute :exec2 "&ERROR &EXIT &RETCODE\nFAIL\n&EXIT 0" [] (constantly {:rc 9})))))
    (is (= 6 (:rc (exec "&I = 2 * 9 / 3\n&EXIT &I"))))
    (is (= 1 (:rc (script/execute :rexx "n = 2\nif n > 1 then exit 1\nexit 0" [] identity))))))


(deftest ^{:doc "Check editable and protected 3270 panel fields."} field-api
  (let [panel (t/build-panel [{:row 1 :col 2 :width 20 :text "TITLE"}
                              {:id :name :row 3 :col 2 :width 12 :input true :cursor true}
                              {:id :pin :row 4 :col 2 :width 8 :input true :hidden true :numeric true}])
        screen (-> (t/blank) (t/write-stream (:stream panel)) (t/type-text "HARRY") t/tab (t/type-text "1234"))
        result (t/panel-result panel (:reply (t/press screen :pf12)))]
    (is (= {:name "HARRY" :pin "1234"} (:values result)))
    (is (= :pf12 (:key result)))
    (is (not (.contains ((t/display screen) 3) "1234")))))
