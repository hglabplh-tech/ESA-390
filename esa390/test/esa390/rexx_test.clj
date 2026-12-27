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


(deftest ^{:doc "Verify recursive calls resume the caller's expression, variables and loop."} internal-routines
  (let [out #(:output (run-rx %))]
    (is (= ["120" "caller"] (out "n='caller'; say fact(5); say n; exit; fact: procedure; arg n; if n<=1 then return 1; return n*fact(n-1)")))
    (is (= ["1 1 3"] (out "say probe(1,,3); exit; probe: procedure; return arg(1,'E') arg(2,'O') arg(3)")))
    (is (= ["3 6"] (out "k=0; say f(3) k; exit; f: procedure expose k; arg n; k=k+n; if n>1 then call f n-1; return arg(1)")))
    (is (= ["1" "3"] (out "do i=1 to 3; if skip(i) then iterate; say i; end; exit; skip: procedure; arg i; return i=2")))
    (is (= ["hello"] (out "z.='hello'; call readz; exit; readz: procedure expose z.1; say z.1; return")))
    (is (= ["720"] (out "call fact 6; say result; exit; fact: procedure; arg n; if n=0 then return 1; call fact n-1; return result*n")))
    (is (= ["55"] (out "say fib(10); exit; fib: procedure; arg n; if n<2 then return n; return fib(n-1)+fib(n-2)")))
    (is (= ["1 1" "2 3" "3 6" "4"] (out "do i=1 to 3; say i total(i); end; say i; exit; total: procedure; arg n; x=0; do i=1 to n; x=x+i; end; return x")))
    (is (= ["1 2" "2 3"] (out "do i=1 to 2; call inner i; say i result; end; exit; inner: procedure; arg i; address cp; return i+1")))
    (is (= ["CMS" "RESULT" "9"] (out "result=4; call change; say address(); say result; say x; exit; change:; address cp; x=9; return")))
    (is (= ["aB 2"] (out "say join('a','B'); exit; join: procedure; parse arg a,b; return a||b arg()")))
    (is (= ["6" "3" "2" "1"] (out "hits.0=0; say count(3); say hits.0; say hits.2; say hits.3; exit; count: procedure expose hits.; arg n; hits.0=hits.0+1; j=hits.0; hits.j=n; if n=1 then return 1; return n+count(n-1)")))
    (is (= ["a" "7 M b"] (out "j=1; z.1='a'; call test; say k m z.1; exit; test: procedure expose j k z.j; say z.j; k=7; m=3; z.j='b'; return")))
    (is (= ["Z.1" "a"] (out "j=1; z.1='a'; call test; say z.1; exit; test: procedure expose z.j j; say z.1; return")))
    (is (= ["X 3"] (out "names='x y'; x=1; call change; say x y; exit; change: procedure expose (names); drop x; y=3; return")))
    (is (= 42 (:rc (run-rx "say a(); exit 1; a: procedure; call b; return 0; b: procedure; exit 42"))))
    (is (thrown-with-msg? Exception #"no data" (run-rx "say empty(); exit; empty: procedure; return")))
    (is (thrown-with-msg? Exception #"nesting limit" (run-rx "say recurse(); exit; recurse: procedure; return recurse()")))))


(deftest ^{:doc "Check IBM-style single-byte built-ins, omitted arguments and numeric settings."} builtins-81
  (doseq [[source expected]
          [["abbrev('PRINT','PR',2)" "1"] ["centre('ABC',8,'-')" "--ABC---"]
           ["center('The blue sky',7)" "e blue "] ["compare('AB','AB.', '.')" "0"]
           ["copies('ab',3)" "ababab"] ["delstr('ABCD',2,2)" "AD"]
           ["delword('one  two  three',2,1)" "one  three"] ["find('a b c','b c')" "2"]
           ["index('ABCABC','BC',4)" "5"] ["insert('x','AB',4,3,'.')" "AB..x.."]
           ["justify('The blue sky',9,'+')" "The++blue"] ["lastpos('ab','abcab')" "4"]
           ["overlay('AB','12345',2,3,'!')" "1AB!5"] ["verify('abc1','abc')" "4"]
           ["verify('abc1','bc','M',3)" "3"] ["wordindex(' a  xyz',2)" "5"]
           ["wordlength(' a  xyz',2)" "3"] ["wordpos('a b','a b a b',2)" "3"]
           ["c2x(xrange('FE'x,'01'x))" "FEFF0001"] ["length(xrange())" "256"]
           ["c2x(bitand('F0'x,'CC'x))" "C0"] ["c2x(bitor('F0'x,'CC'x))" "FC"]
           ["c2x(bitxor('F0'x,'CC'x))" "3C"] ["c2x(bitxor('00FF'x,,'FF'x))" "FF00"]
           ["strip('..abc..',,'.')" "abc"] ["substr('abc',2,5,'-')" "bc---"]
           ["translate('ABC','x','AB','!')" "x!C"] ["translate('ABC','xy','AA')" "xBC"]
           ["subword(' one   two  three',1,2)" "one   two"] ["space('a b',2,'_')" "a__b"]
           ["datatype('ABC','U') datatype('1.0','W') datatype('01','B')" "1 1 1"]
           ["abs(-15) sign(-4) max(1,2,7) min(1,2,-5)" "15 -1 7 -5"]
           ["trunc(-3.149,2)" "-3.14"] ["format(' - 12.73',,4)" "-12.7300"] ["format(12.345,4,2)" "  12.35"]
           ["format('12345.73',,,2,2)" "1.234573E+04"] ["format('12345.73',,3,,0)" "1.235E+4"]
           ["format('1234567e5',,3,0)" "123456700000.000"]
           ["random(1,6,12345)=random(1,6,12345)" "1"]
           ["digits() fuzz() form()" "9 0 SCIENTIFIC"]
           ["d2x(-1,4) x2d('FF',2) c2x(d2c(-127,2)) c2d('A',1)" "FFFF -1 FF81 -63"]
           ["b2x('') x2b('')" " "]]]
    (is (= [expected] (:output (run-rx (str "say " source)))) source))
  (is (= ["6 1 ENGINEERING" "0.333333" "3" "6"]
         (:output (run-rx "numeric digits 6; numeric fuzz 1; numeric form engineering; parse numeric d f m; say d f m; say 1/3; say inner(); say digits(); exit; inner: procedure; numeric digits 3; return digits()"))))
  (doseq [bad ["length()" "copies('a',1,2)" "copies('X',-1)" "random(4,3)" "word('a',0)" "strip('a','X')" "x2b('FF F')"]]
    (is (thrown? Exception (run-rx (str "say " bad))) bad)))


(deftest ^{:doc "Round-trip the entire Cp037 byte range including distinct NEL and LF bytes."} all-octets
  (is (= [(apply str (map #(format "%02X" %) (range 256))) "1525"]
         (:output (run-rx "say c2x(xrange()); say c2x('1525'x)")))))


(deftest ^{:doc "Share CMS variables between EXECs and restore only LASTING values after LOGOFF."} cms-pools
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 128)
         (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (cmd "WRITE INIT EXEC A /* REXX */
x=value('k','one','GLOBAL')
x=value('n','two','SESSION')
x=value('k','three','LASTING demo')
say userid()")
           (cmd "WRITE READV EXEC A /* REXX */
say value('k',,'GLOBAL')
say value('n',,'GLOBAL')
say value('k',,'GLOBAL demo')")
           (is (= ["USER"] (:output (cmd "EXEC INIT"))))
           (is (= "one" (cmd "GLOBALV GET K")))
           (is (= ["one" "two" "three"] (:output (cmd "EXEC READV"))))
           (cmd "LOGOFF")
           (is (= ["" "" "three"] (:output (cp/command! h (accounts/login h "USER") "EXEC READV"))))))))))


(deftest ^{:doc "Check quoted names, indirect lookup, empty values, DROP and invalid variable names."} symbol-classification
  (is (= ["LIT" "VAR" "VAR" "LIT" "VAR" "LIT" "BAD"]
         (:output (run-rx (slurp "CMS/SYMBOL.EXEC")))))
  (is (= ["BAD BAD BAD" "VAR VAR LIT" "LIT"]
         (:output (run-rx "say symbol('') symbol('A B') symbol('A-B')
                           i = 1
                           a.i = ''
                           say symbol('a.i') symbol('A.1') symbol('A.2')
                           drop a.i
                           say symbol('A.1')")))))
