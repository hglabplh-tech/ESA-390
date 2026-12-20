;; rexx_test.clj — Regressionstests für rexx.
;; MAINTENANCE.md
(ns esa390.rexx-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as t]))


(defn ^{:static true :edit "2026-12-20"} run-rx
  "Führt REXX mit dem Testadapter aus."
  [src] (script/execute :rexx src [] identity))


(deftest parse-features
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


(deftest files-and-profile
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
