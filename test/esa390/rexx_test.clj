;; rexx_test.clj — Regression tests for rexx.
;; MAINTENANCE.md
(ns esa390.rexx-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as t]))


(defn ^{:static true :edit "2026-12-20"} run-rx
  "Run REXX with the test adapter."
  [src] (script/execute :rexx src [] identity))


(deftest ^{:doc "Exercise REXX templates with queued and external input."} parse-features
  (let [lines (atom ["external" "stream"])]
    (binding [rx/*io* {:arguments ["First last" "foo"] :input #(let [v (first @lines)] (swap! lines next) v)}]
      (let [r (run-rx "parse upper arg first surname, second
                       queue 'mIxEd'
                       push 'before'
                       parse pull a
                       pull b
                       parse external ext
                       parse linein ln
                       parse source os how file .
                       parse version ver .
                       parse numeric digits fuzz form
                       sep = ':'
                       parse value 'Name:Value' with x (sep) y
                       parse caseless var x pre 'AM' post
                       parse lower var y lowered
                       tab. = 'missing'
                       i = 3
                       tab.i = first
                       interpret \"tab.4 = tab.i || '!'\" 
                       say tab.3 tab.4 tab.5
                       say a b ext ln
                       say os how file ver digits fuzz form
                       say first surname second pre post lowered")]
        (is (= ["FIRST FIRST! missing" "before MIXED external stream" "CMS COMMAND INLINE REXX-ESA 9 0 SCIENTIFIC"
                "FIRST LAST FOO N e value"] (:output r))))))
  (is (= ["[abc][ def:4567:zzz ]" "[  abc  def][:45][67:zzz ]" "[  abc  def][4567:zzz ][:4567:zzz ]"
          "[  abc  def][4567:zzz ][4567:zzz ]" "[  abc][  def:4567:zzz ][bc  def:4567:zzz ]"
          "[  abc  def:4567:zzz ][  abc  def:4567:zzz ]" "[  abc  def:4567:zzz ][]" "[4567][zzz ]"
          "[  a][bc  def:4567:zzz ][abc  def:4567:zzz ]" "A B C" "255 -1 15 FFFF"]
         (:output (run-rx (slurp "CMS/TEMPLATE.EXEC")))))
  (is (= ["C1 A 193 A 00001111 FF 15" "CP" "CMS"]
         (:output (run-rx "say c2x('A') x2c('C1') c2d('A') d2c(193) x2b('0F') b2x('11111111') x2d('1F',1) + 16
                           address cp; say address(); address; say address()")))))


(deftest ^{:doc "Check REXX file operations and PROFILE execution."} files-and-profile
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128) (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K") (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (is (= :rexx (:language (cmd "QUERY PROFILE"))))
           (binding [rx/*io* {:input (constantly "Glab")}]
             (is (= "Hello, Glab" (second (:output (cmd "HELLO.EXEC"))))))
           (is (some #(.contains % "Hello, Glab") (t/display (cp/screen h a))))
           (is (= ["0001 Anna" "0002 Max"] (:output (cmd "EXEC RECORDS"))))
           (cmd "WRITE IO EXEC A /* REXX */
            f = 'USER DATA A'
            call lineout f, '  ABC'
            call lineout f, 'DEF'
            call lineout f
            say lines(f)
            say linein(f)
            say linein(f)
            say lines(f)
            call charout f, 'Z', 2
            say charin(f,1,3)
            say stream(f,'C','CLOSE')
            address value 'CP'
            'QUERY USERID'
            exit rc")
           (is (= ["2" "  ABC" "DEF" "0" " ZA" "READY" "USER"] (:output (cmd "EXEC IO"))))
           (cmd "WRITE PROFILE EXEC A /* REXX */\nsay 'STARTED'\naddress CMS 'SET SMSG ON'")
           (cmd "LOGOFF"))
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (is (= ["STARTED"] (:output (cmd "QUERY PROFILE"))))
           (is (true? (cmd "QUERY SMSG")))
           (cmd "WRITE PROFILE EXEC A &TRACE OFF\n&TYPE EXEC2 START\n&EXIT 3")
           (cmd "LOGOFF"))
         (is (= {:language :exec2 :rc 3 :output ["EXEC2 START"]}
                (cp/command! h (accounts/login h "USER") "QUERY PROFILE"))))))))


(deftest ^{:doc "Exercise CMS diagnostic services from scripts."} cms-diagnose
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [path (str root "/data")]
         (d/format! path :fba "SCR001" 128)
         (cp/register! host "SCR" :fba path)
         (cp/admin! host "CREATE USER USER 64K")
         (cp/admin! host "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [tok (accounts/login host "USER")
               cmd #(cp/command! host tok %)
               rx (fn [expr] (cmd (str "WRITE VERIFY EXEC A /* REXX */\nsay " expr))
                    (first (:output (cmd "EXEC VERIFY"))))]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (is (= ["USER USER RC 0 CC 0" "STORAGE 65536" "CPU 0000000000000000"]
                  (:output (cmd "EXEC DIAGDEMO"))))
           (is (= "USER" (rx "diag(08,'QUERY USERID')")))
           (is (= "        0 1     US" (rx "diagrc(8,'QUERY USERID',2)")))
           (is (= "        1 0     " (rx "diagrc(8,'query userid')")))
           (is (= "" (rx "diag(8,'SET SMSG ON',0)")))
           (is (false? (cmd "QUERY SMSG")))
           (is (= "8" (rx "strip(left(diagrc('008','FORCE USER MAIN'),9))")))
           (is (= "USER" (rx "strip(substr(diag(0),17,8))")))
           (is (= "32 64 6" (rx "length(diag('C')) length(diag(270)) length(diag('8C'))")))
           (is (= "USER" (rx "diag(8,?,'QUERY USERID')")))
           (is (= "13 02 03" (rx "length(diag(24,-1)) c2x(right(diag(210,191),1)) c2x(right(diag(24,777),1))")))
           (cmd "SMSG SYSLOG LOG 1")
           (is (= "4104" (rx "length(diag(14,'RNSB','00C'))")))
           (is (= "1" (rx "left(diag(14,'RNSB','00C'),1)")))
           (is (= "0" (rx "left(diag(14,'RSF','00C'),1)")))
           (cmd "SET EMSG TEXT")
           (is (= "Test" (rx "diag('5C','ABC Test',4)")))
           (is (thrown? Exception (rx "diag('FFF')")))
           (is (thrown? Exception (rx "diag(8,'QUERY USERID',-1)")))))))))


(deftest ^{:doc "Compare expression results with Regina conventions."} regina-expressions
  (is (= ["ab a b ab" "C1 15" "64 5 1" "1 0 1 1 1" "1 0 1"]
         (:output (run-rx "v='b'; say 'a'v 'a' v 'a'||v
           say c2x('11000001'b) c2x('15'x)
           say 2**3**2 11%2 11//2
           say ('01'=1) ('01'==1) ('01'\\==1) (2><1) ('b'>>'a')
           say (1&&0) (1&&1) (^0)"))))
  (is (thrown? Exception (run-rx "say 1 & 2")))
  (is (thrown? Exception (run-rx "say 'unfinished"))))


(deftest ^{:doc "Distinguish nested comments from quoted comment markers."} nested-comments
  (is (= ["AB" "/*fine*/"] (:output (run-rx "say 'A' || /* outer /* inner */ tail */ 'B'; say '/*fine*/'"))))
  (is (thrown? Exception (run-rx "say 1 /* open")))
  (is (thrown? Exception (run-rx "if 2 then say 1"))))

(deftest ^{:doc "Check block selection, delayed conditions and controlled repetition."} structured-control
  (let [sample "IF RC = 0 THEN DO
    SAY 'File written successfully'
    SAY 'Processing continues'
END
ELSE DO
    SAY 'Error writing file'
    SAY 'RC =' RC
END"
        output #(:output (run-rx %))]
    (is (= ["File written successfully" "Processing continues"] (output sample)))
    (is (= ["Error writing file" "RC = 8"] (output (str "rc=8\n" sample))))
    (is (= ["2" "odd" "4"] (output "i=2; do while i<5; if i=3 then do; say 'odd'; end; else do; say i; end; i=i+1; end")))
    (is (= ["5" "3" "1"] (output "do i=5 to 0 by -2 for 3 while i>0; say i; end i")))
    (is (= ["1" "2"] (output "do i=1 for 2; say i; end")))
    (is (= ["1"] (output "x=0; do until x=1; x=x+1; end; say x")))
    (is (= ["ok"] (output "if 1; then; do; if 0 then say 'bad'; else say 'ok'; end; else do; say 'bad'; end")))
    (is (= ["1" "3"] (output "do i=1 to 5; if i=2 then iterate; if i=4 then leave; say i; end")))
    (is (= ["3"] (output "x=0; do 3; x=x+1; end; do while 0; say 'bad'; end; say x")))
    (is (thrown? Exception (run-rx "if 0 then do; say 'missing'")))
    (is (thrown? Exception (run-rx "do i=1 to 2; end j")))))
