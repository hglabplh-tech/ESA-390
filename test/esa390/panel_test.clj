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


(defn- ^{:static true :edit "2026-12-27"} run-list
  "Drive actual 3270 streams with scripted AIDs and optional edits at cell offsets."
  [source steps]
  (let [pending (atom steps) screens (atom [])
        io (fn [panel fields]
             (let [[k offset text] (first @pending)
                   term (t/write-stream (t/blank) (:stream panel))]
               (assert k "Unexpected redisplay")
               (swap! pending next)
               (swap! screens conj [(:cursor term) (:text (first fields))])
               (:reply (t/press (if offset (t/type-text (assoc term :cursor offset) text) term) k))))]
    (binding [rx/*io* {:panel-io io :read-file {"LSTTEST PANEL A" (slurp "CMS/LSTTEST.PANEL")}}]
      (let [r (script/execute :rexx source [] nil)]
        (is (empty? @pending))
        (is (= 0 (:rc r)))
        [(:output r) @screens]))))


(deftest ^{:doc "Check manual and automatic paging, cursor offsets, marks and template persistence."} list-dialogs
  (let [[out screens] (run-list (slurp "CMS/LSTDEMO.EXEC")
                                [[:pf7] [:pf8] [:pf8] [:pf8] [:pf7] [:enter]])]
    (is (= ["Selected 16 Example record 16"] out))
    (is (= 321 (ffirst screens)))
    (is (= ["1-15" "1-15" "16-30" "31-35" "31-35" "16-30"]
           (mapv #(re-find #"\d+-\d+" (second %)) screens))))
  (is (= ["S 16 USER16 Example customer 16" "B 17 USER17 Example customer 17"]
         (first (run-list (slurp "CMS/LSTCOL.EXEC") [[:pf8] [:enter 241 "sb"]]))))
  (let [[out screens] (run-list (slurp "CMS/LSTTEST.EXEC") [[:pf8 95 "ABC"] [:enter]])]
    (is (= [481 321] (mapv first screens)))
    (is (= ["Reference: ABC" "S 16 Customer 16"] out)))
  (is (= [] (first (run-list (slurp "CMS/LSTDEMO.EXEC") [[:pf3]]))))
  (let [src "row=4; a.0=0; call ListInit 'Empty',4,18; call ListDisplay 'A.'; say ListSelect() listsel.0"]
    (is (= ["0 0"] (first (run-list src [[:enter]])))))
  (let [src "a.0=34; call ListInit 'Jump',4,18; call ListCursor 99; call ListDisplay 'A.'; say ListSelect() listtop"]
    (is (= ["34 31"] (first (run-list src [[:enter]]))))))


(deftest ^{:doc "Load the hybrid template from a formatted CMS disk and select on page two."} list-cms
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 128)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [token (accounts/login h "USER") cmd #(cp/command! h token %)
               keys (atom [:pf8 :enter])]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (doseq [ft ["PANEL" "EXEC"]]
             (cmd (str "WRITE LSTTEST " ft " A " (slurp (str "CMS/LSTTEST." ft)))))
           (binding [rx/*io* {:panel-driver (fn [_ term _]
                                              (let [k (first @keys)]
                                                (swap! keys next)
                                                (term :press k)))}]
             (let [r (cmd "EXEC LSTTEST")]
               (is (= 0 (:rc r)))
               (is (= "16" (get-in r [:variables "LISTSEL.1"])))
               (is (empty? @keys))))))))))


(deftest ^{:doc "Inspect actual SFE attributes, page labels and selection on the last page."} styled-lists
  (let [steps (atom [:pf8 :pf8 :enter])
        io (fn [panel fields]
             (let [screen (t/write-stream (t/blank) (:stream panel))
                   k (first @steps)
                   page (first (filter #(= "LISTPAGE" (:id %)) fields))]
               (is (= 244 (get (t/style screen 95) 65)))
               (doseq [pos [244 255]]
                 (is (= 245 (get (t/style screen pos) 66)))
                 (is (= 244 (get (t/style screen pos) 65))))
               (is (= 252 (get (t/style screen 324) 66)))
               (is (= (if (= k :enter) 6 16) (count (:inputs panel))))
               (doseq [[id pos] (:inputs panel) :when (.startsWith id "SEL")]
                 (is (= 244 (get (t/style screen pos) 65)))
                 (is (= 255 (get (t/style screen pos) 66))))
               (is (= (get {3 "Rows 1 to 15 of 35" 2 "Rows 16 to 30 of 35" 1 "Rows 31 to 35 of 35"}
                           (count @steps)) (:text page)))
               (swap! steps next)
               (:reply (t/press screen k))))]
    (binding [rx/*io* {:panel-io io :read-file {"LSTTEST PANEL A" (slurp "CMS/LSTTEST.PANEL")}}]
      (is (= "S 31 Customer 31"
             (last (:output (script/execute :rexx (slurp "CMS/LSTTEST.EXEC") [] nil))))))))


(deftest ^{:doc "Compare embedded hooks and dynamic layouts through a real CMS disk."} panel-controls
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 128)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [token (accounts/login h "USER") cmd #(cp/command! h token %)
               play (fn [name steps]
                      (let [pending (atom steps) screens (atom [])]
                        (binding [rx/*io* {:panel-driver
                                           (fn [screen term _]
                                             (swap! screens conj (t/display (screen)))
                                             (let [k (first @pending)]
                                               (assert k)
                                               (swap! pending next)
                                               (term :press k)))}]
                          (let [result (cmd (str "EXEC " name))]
                            (is (= 0 (:rc result)))
                            (is (empty? @pending))
                            [@screens (:output result)]))))]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (doseq [[name ft] [["LSTPANEL" "PANEL"] ["LSTPANEL" "EXEC"] ["LSTDYN" "EXEC"]]]
             (cmd (str "WRITE " name " " ft " A " (slurp (str "CMS/" name "." ft)))))
           (let [steps [:pf8 :pf8 :pf7 :enter]
                 [screens out :as a] (play "LSTPANEL" steps)]
             (is (= a (play "LSTDYN" steps)))
             (is (= "S 16 Customer 16" (last out)))
             (is (re-find #"Account +Customer name" (nth (first screens) 3)))
             (is (re-find #"35 customers available" (nth (first screens) 19))))
           (is (empty? (second (play "LSTPANEL" [:pf3]))))))))))
