;; xedit_test.clj — Regression tests for xedit.
;; MAINTENANCE.md
(ns esa390.xedit-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.xedit.core :as x] [esa390.xedit.panel :as p]))


(deftest ^{:doc "Preserve record boundaries during prefix editing."} records-and-prefix
  (doseq [v ["" "\n" "abc" "abc\n" "a\n\n" "  hi  \n\nend"]]
    (is (= v (x/contents (x/init "A B A" v)))))
  (let [e (x/init "X DATA A" "a\nb\nc\nd\ne")
        run #(x/contents (p/prefix e %))]
    (is (= "a\nd\ne" (run [[2 "DDDD"] [3 "DDDD"]])))
    (is (= "a\nb\nc\nd\ne\nb\nc" (run [[2 "CCCC"] [3 "CCCC"] [5 "A"]])))
    (is (= "b\nc\na\nd\ne" (run [[2 "MM"] [3 "MM"] [1 "B"]])))
    (is (= "a\nc\ne" (run [[2 "D"] [4 "D"]])))
    (is (= "a\nb\nb\nb\nc\nd\ne" (run [[2 "R2"]])))
    (is (= "a\nd\ne" (run [[2 "D2"]])))
    (is (thrown? Exception (run [[2 "MM"] [4 "MM"] [3 "A"]])))))


(deftest ^{:doc "Edit and save a CMS member through XEDIT."} cms-xedit
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128) (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K") (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %) xe #(cp/xedit! h a % nil)
               buf #(get-in @(:live h) [a :editor]) data #(x/contents (buf))
               key! #(cp/editor-key! h a %)
               type! (fn [at v] (cp/terminal! h a :move (- at (:cursor (cp/screen h a))))
                       (cp/terminal! h a :text v))]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "XEDIT WTEST DATA A (WIDTH 120")
           (is (= "WIDTH 120" (:message (xe "QUERY WIDTH"))))
           (is (= "LRECL 80" (:message (xe "QUERY LRECL"))))
           (xe "SET RECF V") (xe "SET LR 120")
           (is (= "RECFM V" (:message (xe "QUERY RECFM"))))
           (is (= "LRECL 120" (:message (xe "QUERY LRECL"))))
           (xe "QQUIT")
           (doseq [m ["PROFILE" "STAMP"]] (cmd (str "WRITE " m " XEDIT A " (slurp (str "CMS/" m ".XEDIT")))))
           (cmd (str "WRITE BUILD EXEC A " (slurp "CMS/BUILD.EXEC")))
           (cmd "WRITE DEMO DATA A Alpha\nBeta\nGamma\nDelta")
           (is (= 0 (:rc (cmd "XEDIT DEMO DATA A"))))
           (is (re-find #"Alpha" ((t/display (cp/screen h a)) 2)))
           (type! 161 "CC") (key! :enter)
           (is (= {1 "CC"} (:pending (buf))))
           (type! 241 "CC") (type! 401 "A") (key! :enter)
           (is (= "Alpha\nBeta\nGamma\nDelta\nAlpha\nBeta" (data)))
           (type! 161 "DDDD") (type! 241 "DDDD") (key! :enter)
           (is (= "Gamma\nDelta\nAlpha\nBeta" (data)))
           (xe "SET INSERT OFF") (type! 167 "Theta") (key! :enter)
           (is (= "Theta\nDelta\nAlpha\nBeta" (data)))
           (xe "UNDO") (is (= "Gamma\nDelta\nAlpha\nBeta" (data)))
           (xe "REDO") (xe "TOP") (xe "/delta/") (is (= 2 (:pos (buf))))
           (is (= 0 (:rc (key! 9))))
           (is (= "Theta\n2: Delta\nAlpha\nBeta" (data)))
           (is (= 12 (:rc (key! 3))))
           (xe "TOP") (xe "C/a/X/ * G")
           (is (= "ThetX\n2: DeltX\nXlphX\nBetX" (data)))
           (xe "UNDO") (xe "SAVE") (is (= (data) (cmd "TYPE DEMO DATA A")))
           (xe "X NEW DATA A") (xe "I Sample") (xe "FILE")
           (is (= "Sample" (cmd "TYPE NEW DATA A")))
           (is (= "DEMO DATA A" (:id (buf))))
           (xe "QUIT") (is (not (cp/editing? h a)))
           (is (= ["5"] (:output (cmd "EXEC BUILD"))))
           (is (= "Theta\n2: Delta\nAlpha\nBeta\nAdded by REXX" (cmd "TYPE DEMO DATA A")))
           (cmd "X DEMO DATA A") (xe "I TEST") (cmd "WRITE DEMO DATA A external")
           (is (= 12 (:rc (xe "FILE")))) (is (cp/editing? h a))
           (is (= "external" (cmd "TYPE DEMO DATA A")))
           (xe "QQUIT") (is (= -3 (:rc (xe "TOP"))))))))))


(deftest ^{:doc "Scroll the editor panel across a multi-record buffer."} panel-scrolling
  (let [e (x/init "FILE DATA A" (apply str (repeat 90 "x")))
        screen (p/render e)
        pos #(assoc screen :cursor %)
        apply-key #(first (p/receive e (p/edit-key (pos 168) %)))]
    (is (= 1766 (:cursor (p/edit-key (pos 168) :home))))
    (is (= (str "x" (apply str (repeat 72 " ")) (apply str (repeat 17 "x")))
           (x/current (apply-key :erase))))
    (is (= "abc" (x/current (first (p/receive (x/init "X D A" "abbc")
                         (p/edit-key (assoc (p/render (x/init "X D A" "abbc")) :cursor 168) :delete))))))
    (is (= "TOP" (second (p/receive e (t/type-text (p/edit-key screen :home) "TOP")))))
    (is (= 24 (count (t/display screen))))))


(deftest ^{:doc "Check CMS creation defaults, rejected options, overflow and disk round trips."} record-options
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128)
         (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %) xe #(cp/xedit! h a % nil)]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (cmd "XEDIT WTEST DATA A (WIDTH 120")
           (is (= "WIDTH 120" (:message (xe "QUERY WIDTH"))))
           (is (= "LRECL 80" (:message (xe "QUERY LRECL"))))
           (xe "SET RECF V") (xe "SET LR 120")
           (is (= "RECFM V" (:message (xe "QUERY RECFM"))))
           (is (= "LRECL 120" (:message (xe "QUERY LRECL"))))
           (xe "QQUIT")
           (doseq [[name opts fmt n] [["VAR" " (recfm=v120" "V" 120]
                                      ["FIX" " (RECFM F LRECL 132 NOPROF)" "F" 132]
                                      ["PLAIN" "" "F" 80]
                                      ["SHORT" " (LRECL=4 RECFM=V" "V" 4]]]
             (let [open (str "XEDIT " name " DATA A")]
               (cmd (str open opts))
               (is (= (str "RECFM " fmt) (:message (xe "QUERY RECFM"))))
               (is (= (str "LRECL " n) (:message (xe "QUERY LRECL"))))
               (xe (str "I " (apply str (repeat n "a"))))
               (is (zero? (:rc (xe "FILE"))))
               (cmd open)
               (is (= (str "LRECL " n) (:message (xe "Q LRECL"))))
               (is (= (str "RECFM " fmt) (:message (xe "Q RECFM"))))
               (xe (str "I " (apply str (repeat (inc n) "b"))))
               (is (= 12 (:rc (xe "SAVE"))))
               (xe "QQUIT")))
           (doseq [spec ["VAR DATA A (RECFM=F80" "NEW DATA A (RECFM=V0" "NEW DATA A (RECFM=X"
                         "NEW DATA A (LRECL 65536" "NEW DATA A (RECFM=F80 LRECL 40"]]
             (is (thrown? Exception (cmd (str "XEDIT " spec))))
             (is (not (cp/editing? h a))))))))))
