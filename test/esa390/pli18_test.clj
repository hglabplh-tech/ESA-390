;; pli18_test.clj — Numeric, storage, panel and VSAM integration.
;; PLI.md
(ns esa390.pli18-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]] [esa390.dasd :as d] [esa390.vsam :as vs]
            [esa390.cdevices :as cd] [esa390.rexx.runtime :as rx]))


(defn- ^{:static true :edit "2026-12-25"} run-unit
  "Run a PL/I unit with assigned DDs and return captured lines."
  [text files]
  (let [out (atom []) driver (cd/batch files #(swap! out conj %))]
    (.run (esa390.pli.Pli. text) driver
          (reify java.util.function.BooleanSupplier (getAsBoolean [_] false)))
    @out))


(defn- ^{:static true :edit "2026-12-25"} unit
  "Run a statement sequence with no external devices."
  [text]
  (run-unit (str "T:PROC OPTIONS(MAIN);" text " END T;") {}))


(deftest ^{:doc "Check typed arithmetic, signed packed bytes, editing and diagnostics."} numeric
  (is (= ["12345678901234567890123456789.03" "12345D 3     123.45CR" "16777216 16777217"
          "0.3333333333333333333333333333333333"] (run-unit (slurp "CMS/PLNUM.PLI") {})))
  (is (= ["0.3 0.01 0.125"] (unit "PUT LIST(.1+.2,1E-2,2**(-3));")))
  (is (= ["-123.45 00123D"] (unit "DCL N FIXED DEC(5,2); N=-1.23; PUT LIST(UNPACKED('12345D',2),PACKEDHEX(N));")))
  (is (= ["0012L 12.30"] (unit "PUT LIST(PIC(-123,'(4)9T'),PIC(12.3,'99.99'));")))
  (is (= ["9223372036854775807"] (unit "DCL V FIXED BIN(63); V=9223372036854775807; PUT LIST(V);")))
  (doseq [stmt ["DCL N FIXED BIN(7); N=128;" "DCL D DEC(3,2); D=10;"
                "DCL N FLOAT BIN(24);N=1E40;" "DCL N FLOAT BIN(24);N=1E-80;"
                "PUT LIST(1/0);" "PUT LIST(SQRT(-1));" "PUT LIST(UNPACKED('1A2C',1));"]]
    (is (thrown? Exception (unit stmt)) stmt)))


(deftest ^{:doc "Enforce explicit lifetimes, aliases and generation order."} storage
  (is (= ["8" "42 4" "2 99.99" "1 12.34" "0"] (run-unit (slurp "CMS/PLMEM.PLI") {})))
  (doseq [stmt ["DCL P PTR; DCL N FIXED BASED(P); ALLOC N; FREE N; FREE N;"
                "DCL P PTR; DCL Q PTR; DCL N FIXED BASED(P); ALLOC N; Q=P; FREE N; PUT LIST(Q->N);"
                "DCL N FIXED CONTROLLED; PUT LIST(N);"
                "DCL I FIXED; DCL P PTR; DCL N FIXED BASED(P); P=ADDR(I); FREE N;"]]
    (is (thrown? Exception (unit stmt)) stmt)))


(deftest ^{:doc "Exercise a mounted KSDS and enforce read-only assignments."} keyed
  (sandbox
   (fn [root]
     (let [path (str root "/vsam.vol")]
       (d/format! path :mvs "PLTEST" 2)
       (with-open [v (d/mount path)]
         (vs/define! v {:name "CLIENTS" :org :KSDS :max 80 :keys [4 0]})
         (let [dd {"F" {:volume v :name "CLIENTS" :vsam true :status "OLD"}}
               source (slurp "CMS/PLKEY.PLI")]
           (is (= ["0002Bob" "0002 0002Ben" "0002Ben"] (run-unit source dd)))
           (is (thrown? Exception (run-unit source (assoc-in dd ["F" :status] "SHR"))))
           (is (thrown? Exception (run-unit "T:PROC; DCL F FILE UPDATE; OPEN FILE(F); REWRITE FILE(F) KEY('0002') FROM('9999Bad'); END;" dd)))
           (with-open [h (vs/open v "CLIENTS")]
             (is (= 1 (count (vs/scan h))))
             (is (= "0002Ben" (.stripTrailing (vs/text (vs/fetch h "0002"))))))))))))


(deftest ^{:doc "Use actual 3270 AID replies with a blank middle field in source and stream panels."} panels
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/state")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)
             cmd #(cp/command! host tok %)]
         (cmd (str "WRITE PLPANEL PLI A " (slurp "CMS/PLPANEL.PLI")))
         (cmd "PLI PLPANEL A (BOTH")
         (doseq [compiled? [false true]]
           (when compiled? (cmd "PANELC PAIR A AS PAIR A") (cmd "ERASE PAIR PANEL A"))
           (binding [rx/*io* {:panel-driver (fn [_ send _]
                                              (send :text "Ada") (send :tab) (send :tab)
                                              (send :text "Berlin") (send :press :enter))}]
             (is (= ["ENTER 3" "FIRST=Ada" "LAST=" "CITY=Berlin" "Berlin"]
                    (:response (cmd "RUN PLPANEL")))))))))))


(deftest ^{:doc "Check radix tiers, extended real functions and adjustable precision."} floating
  (is (= ["1234567890123456789012345678901234"]
         (unit "DCL V FLOAT DEC(34); V=1234567890123456789012345678901234; PUT LIST(V);")))
  (is (= ["1.414213562373095048801688724209698 1 0 3"]
         (unit "DCL V FLOAT DEC(34); V=SQRT(2); PUT LIST(V,SIND(90),COSD(90),ROUND(LOG10(1000),8));")))
  (is (= ["2.718281828459045235360287471352662 1"]
         (unit "DCL V FLOAT DEC(34); V=EXP(1); PUT LIST(V,ROUND(LOG(V),30));")))
  (is (= ["1 1.000000000000000000000000000001"]
         (unit "DCL A FLOAT HEX(6); DCL B FLOAT DEC(34); A=1+1E-30; B=1+1E-30; PUT LIST(A,B);")))
  (is (= ["123.45 5 2 3"]
         (unit "DCL P FIXED INIT(5); DCL S FIXED INIT(2); DCL V DEC(P,S); V=123.456; PUT LIST(V,PRECISION(V),SCALE(V),STORAGE(V));")))
  (is (= ["1.5 0.125"] (unit "DCL V FIXED BIN(15,3); V=1.6; PUT LIST(V,2**(-3));")))
  (is (thrown? Exception (unit "PUT LIST(LOG(0));")))
  (is (thrown? Exception (unit "PUT LIST(TAND(90));"))))


(deftest ^{:doc "Check picture statements, input decoding and explicit heap limits."} editing
  (is (= ["0012.34CR" "AB-42" "1.25E+03"]
         (unit (str "PUT SKIP EDIT(-12.34)(P'(4)9.99CR');"
                    "PUT EDIT('AB42')(P'AA-99');"
                    "PUT EDIT(1250)(P'9.99E+99');"))))
  (is (= ["123"] (unit "DCL V PIC '99T'; V='12C'; PUT LIST(V+0);")))
  (is (= ["1250"] (unit "DCL V PIC '9.99E+99'; V='1.25E+03'; PUT LIST(V+0);")))
  (is (thrown? Exception (unit "PUT LIST(PIC(1000,'999'));")))
  (is (thrown? Exception (unit "DCL N CHAR(65536) CTL; DCL I FIXED; DO I=1 TO 65; ALLOC N; END;"))))
