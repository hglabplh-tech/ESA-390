(ns esa390.rexx-conditions-test
  (:require [esa390.es9000 :as es] [clojure.test :refer :all] [esa390.rexx.runtime :as rx]
            [esa390.cms.script :as script] [esa390.rexx.compiler :as compiler]
            [esa390.cp :as cp] [esa390.accounts :as a] [esa390.cp-test :refer [sandbox]]))

(defn- run-lines
  "Return only SAY records. Simulate a command error or a negative host failure."
  [text]
  (:output (script/execute :rexx text [] #(hash-map :rc (case % "BAD" 8 "UNKNOWN" -3 0)))))

(deftest signal-transfer
  (is (= ["SIGNAL NOVALUE X 3 OFF"] (run-lines "/* REXX */\nsignal on novalue\nsay x\nexit 9\nnovalue: say condition() condition('C') condition('D') sigl condition('S')")))
  (is (= ["ERROR BAD 8 3"] (run-lines "signal on error name fail\ndo i=1 to 4\n'BAD'\nend\nexit 9\nfail: say condition('C') condition('D') rc sigl")))
  (is (= ["FAILURE -3"] (run-lines "signal on failure; 'UNKNOWN'; exit 9; failure: say condition('C') rc")))
  (is (= ["ERROR -3"] (run-lines "signal on error; 'UNKNOWN'; exit 9; error: say condition('C') rc")))
  (is (= ["SYNTAX 42"] (run-lines "signal on syntax; x=1/0;exit 9;syntax: say condition('C') rc")))
  (is (= ["41"] (run-lines "signal on syntax; x='abc'+2;exit 9;syntax: say rc")))
  (is (= ["X" "OK"] (run-lines "signal on novalue; signal off novalue; say x; signal value 'DONE';exit 9;done: say 'OK'")))
  (is (= ["A.Z"] (run-lines "signal on novalue; say a.z; exit 9;novalue: say condition('D')")))
  (is (= ["foo"] (run-lines "signal on novalue; a.='foo'; say a.z; exit;novalue: say 'bad'")))
  (binding [rx/*io* {:read-file (constantly nil)}]
    (is (= ["NOTREADY NO DATA A"] (run-lines "signal on notready; x=linein('NO DATA A');exit 9;notready: say condition('C') condition('D')"))))
  (binding [rx/*io* {:halt-requested? (let [calls (atom 0)] #(= 2 (swap! calls inc)))}]
    (is (= ["HALT"] (run-lines "signal on halt; exit 9; halt: say condition('C')")))))

(deftest call-and-resume
  (is (= ["CALL DELAY 8" "NEXT" "CALL DELAY 8"]
         (run-lines "call on error name handler; 'BAD'; say 'NEXT'; 'BAD'; exit;handler: say condition() condition('S') rc; 'BAD'; return")))
  (is (= ["OK"] (run-lines "call on failure; call off failure; 'UNKNOWN'; say 'OK'; exit; failure: say 'bad'")))
  (is (= ["LOCAL" "X"] (run-lines "call p;say x;exit;p: procedure;signal on novalue name local;say x;local: say 'LOCAL';return")))
  (is (= ["OK"] (run-lines "/*%INCLUDE UNKNOWN */ say 'OK'"))))

(deftest expansion
  (let [resolver (fn [dd n] (case n "A" "/*%include LIB(B) */" "B" (when (= dd "LIB") "say 42") "C" "/*%include C */" nil))]
    (is (= "say 42\n exit" (compiler/expand "/*%INCLUDE A */ exit" resolver) ) "inline split")
    (is (= "say '/*%include C */'" (compiler/expand "say '/*%include C */'" resolver)))
    (is (thrown? Exception (compiler/expand "/*%include C */" resolver)))
    (is (thrown? Exception (compiler/expand "/*%include MISSING */" resolver)))))

(deftest cms-compiled
  (sandbox (fn [root]
    (with-open [h (cp/open! root)]
      (cp/admin! h "INSTALL CMS MAIN AB")
      (let [tok (a/login h "MAIN") c #(cp/command! h tok %)]
        (c "WRITE TCOND EXEC A /* REXX */\nsignal on novalue\nsay absent\nexit 9\n/*%INCLUDE HANDLER */")
        (c "WRITE HANDLER COPY A novalue: say condition('D'); exit 0")
        (c "WRITE HANDLER REXXINCL A novalue: exit 7")
        (is (= 0 (:rc (c "REXXC TCOND A TCOM"))))
        (c "ASSEMBLE TCOM")
        (c "ERASE HANDLER COPY A")
        (is (= ["ABSENT"] (:response (c "RUN TCOM")))))))))

(deftest mvs-include
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (a/login h "MAIN")
             _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
             _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
             g (a/login h "MVSG")
             call #(cp/tso! h "MVSG" %1 %2 %3 %4)
             pw (char-array "Temporary12345")]
         (cp/command! h g "IPL 250")
         (call :init g "ADMIN" pw)
         (let [m (atom {:cp h :phase :running})
               c #(es/issue! m % (fn [f] (f pw)))]
           (c "TSO MVSG ADMIN")
           (c "ALLOC FI(SRC) DA(DEMO.EXEC) NEW RECFM(V) LRECL(80)")
           (c "APPEND DEMO.EXEC /*%INCLUDE HANDLER */")
           (c "FREE FI(SRC)")
           (c "ALLOC FI(INC) DA(DEMO.HANDLER) NEW RECFM(V) LRECL(80)")
           (c "APPEND DEMO.HANDLER signal on syntax")
           (c "APPEND DEMO.HANDLER say 2/0")
           (c "APPEND DEMO.HANDLER syntax: say condition('C') rc")
           (c "APPEND DEMO.HANDLER exit 0")
           (c "FREE FI(INC)")
           (is (= "DEMO.ASM\nREADY" (c "REXXC DEMO.EXEC DEMO.ASM")))
           (is (= "SYNTAX 42\nRC 0\nREADY" (c "RXRUN DEMO.ASM")))))))))

(deftest guest-examples
  (sandbox (fn [root]
    (with-open [h (cp/open! root)]
      (cp/admin! h "INSTALL CMS MAIN AB")
      (let [tok (a/login h "MAIN") c #(cp/command! h tok %)]
        (doseq [member ["SIGNALS.EXEC" "SIGINC.EXEC" "SIGBODY.COPY"]]
          (cp/write-member! h tok (str (clojure.string/replace member "." " ") " A") (slurp (str "CMS/" member))))
        (let [result (c "SIGNALS") text (clojure.string/join "\n" (:output result))]
          (println text)
          (is (= 0 (:rc result)))
          (doseq [line ["CALL ERROR RC=8" "SIGNAL FAILURE RC=-3" "SIGNAL NOVALUE" "SIGNAL SYNTAX RC=42" "SIGNAL NOTREADY" "quotient = 42 / divisor"]]
            (is (clojure.string/includes? text line))))
        (binding [rx/*io* {:halt-requested? (let [n (atom 0)] #(= 100 (swap! n inc)))}]
          (is (some #(clojure.string/includes? % "SIGNAL HALT") (:output (c "SIGNALS HALT")))))
        (c "REXXC SIGINC A SIGRUN")
        (c "ASSEMBLE SIGRUN")
        (is (= ["NOVALUE MISSINGVAR line=4"] (:response (c "RUN SIGRUN")))))))))

(deftest physical-lines
  (is (= ["5"] (run-lines "/* header\ncontinued */\nsignal on novalue\n\nsay missing\nnovalue: say sigl"))))

(deftest more-conditions
  (is (= ["BAD"] (run-lines "signal on novalue;parse var bad a;exit;novalue: say condition('D')")))
  (is (= ["FAILURE" "AFTER"] (run-lines "call on failure; 'UNKNOWN'; say 'AFTER'; exit; failure: say condition('C');return")))
  (is (= ["43"] (run-lines "signal on syntax; say nofunction();exit;syntax: say rc")))
  (is (= ["OFF" "ON"] (run-lines "signal on novalue; say never;novalue: say condition('S');signal on novalue;say condition('S')")))
  (binding [rx/*io* {:read-file (constantly nil) :write-file (fn [& _] (throw (java.io.IOException. "Read only")))}]
    (is (= ["NOTREADY" "AFTER"] (run-lines "call on notready; x=lineout('TEST DATA A','X'); say 'AFTER';exit;notready: say condition('C');return"))))
  (binding [rx/*io* {:halt-requested? (let [n (atom 0)] #(= 2 (swap! n inc)))}]
    (is (= ["HALT" "AFTER"] (run-lines "call on halt; nop; say 'AFTER';exit;halt: say condition('C');return")))))
