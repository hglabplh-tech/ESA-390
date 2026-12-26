;; pli19_test.clj — PL/I dispatch, activation and guest integration tests.
;; PLI.md
(ns esa390.pli19-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]] [esa390.pli18-test :as old]
            [clojure.string :as str] [esa390.cdevices :as cd]))


(defn- ^{:static true :edit "2026-12-25"} unit
  "Run a complete MAIN body through the existing guest test driver."
  [body]
  (#'old/unit body))


(deftest ^{:doc "Check post-test loops, early transfers, array bounds and editing."} control
  (is (= ["TOTAL 007.50"] (#'old/run-unit (slurp "CMS/PLLOOP.PLI") {})))
  (is (= ["4 8"] (unit "DCL I FIXED BIN INIT(0); DCL N FIXED BIN INIT(0);
    DO UNTIL(I>=4); I=I+1; IF I=2 THEN ITERATE; N=N+I; END;
    DO WHILE(I>0); IF N=8 THEN LEAVE; I=I-1; END; PUT LIST(I,N);")))
  (is (= ["ABCDEF"] (unit "DCL S CHAR(10) VAR INIT('AB'); S=S||'CDEF'; PUT LIST(S);")))
  (is (thrown? IllegalArgumentException (unit "DCL A(2) FIXED BIN; A(3)=0;")))
  (is (thrown? IllegalArgumentException (unit "DCL I FIXED BIN; DO I=1 TO 4 BY 0; END;"))))


(deftest ^{:doc "Exercise result checks, activation rules and ON handlers."} contracts
  (is (= ["caught"] (unit "DCL V FIXED BIN(7);ON OVERFLOW PUT LIST('caught');V=200;")))
  (is (= ["abc 9"] (unit "PUT LIST(F(),ALT()); F:PROC RETURNS(CHAR(3)); RETURN('abcdef');
      ALT:ENTRY() RETURNS(FIXED BIN); RETURN(9); END F;")))
  (is (= ["1"] (unit "DCL I FIXED BIN INIT(1);CALL SETX(I);PUT LIST(I);
      SETX:PROC(X) OPTIONS(BYVALUE); DCL X FIXED BIN; X=2; END SETX;")))
  (is (thrown-with-msg? ArithmeticException #"overflow" (unit "PUT LIST(F());F:PROC RETURNS(FIXED BIN(7));RETURN(200);END F;")))
  (doseq [body [
                "PUT LIST(F());F:PROC RETURNS(CHAR(2));END F;"
                "PUT LIST(F());F:PROC RETURNS(POINTER);RETURN(3);END F;"
                "CALL F();F:PROC;CALL F();END F;"
                "CALL F(1);F:PROC(X) OPTIONS(BYADDR);DCL X FIXED BIN;END F;"
                "CALL F();F:PROC RECURSIVE;CALL F();END F;"]]
    (is (thrown? IllegalArgumentException (unit body)) body)))


(deftest ^{:doc "Check typed overloads and concurrent use of one translation."} dispatch
  (let [p (esa390.pli.Pli. (slurp "CMS/PLPROC.PLI"))
        jobs (doall (repeatedly 4 #(future
                                    (let [out (atom [])]
                                      (.run p (cd/batch {} (fn [line] (swap! out conj line)))
                                            (reify java.util.function.BooleanSupplier
                                              (getAsBoolean [_] false)))
                                      @out))))]
    (doseq [job jobs] (is (= ["INT DEC F24 F53 VAR8 OTHER" "5 120 25"] @job))))
  (is (= ["1 2 3"] (unit "DCL I FIXED DEC(9,2); DCL J FIXED DEC(9,3);
      DCL G GENERIC(A WHEN(FIXED DEC(9,2)),B WHEN(FIXED DEC(9,3)),C WHEN(*,*));
      PUT LIST(G(I),G(J),G(I,J)); A:PROC(X);RETURN(1);END A;
      B:PROC(X);RETURN(2);END B; C:PROC(X,Y);RETURN(3);END C;")))
  (is (thrown-with-msg? IllegalArgumentException #"ambiguous"
        (esa390.pli.Pli. "T:PROC; DCL I FIXED BIN(31);
         DCL G GENERIC(A WHEN(*,FIXED BIN(31)),B WHEN(FIXED BIN(31),*));
         CALL G(I,I); A:PROC(X,Y);END A; B:PROC(X,Y);END B; END T;"))))


(deftest ^{:doc "Compile, assemble, start and link programs on a fresh CMS disk."} guest
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             cmd #(cp/command! h tok %)
             run (fn [command] (let [r (cmd command)] (is (= 0 (:rc r)) command) (:response r)))]
         (run "PLI PLPROC A (ASM")
         (cmd "ASSEMBLE PLPROC")
         (cmd "LOAD PLPROC")
         (is (= ["INT DEC F24 F53 VAR8 OTHER" "5 120 25"] (run "START") (run "RUN PLPROC")))
         (run "PLI PLMAIN A (OBJECT")
         (run "PLI PLUS A (OBJECT")
         (cmd "ERASE PLMAIN PLI A")
         (run "PLILINK PLTEST PLMAIN PLUS")
         (is (= ["42"] (run "RUN PLTEST")))
         (run "PLI PLMIX A (TEXT")
         (is (= ["42 42" "FORTRAN OK" "TOTAL=0015"] (run "RUN PLMIX")))
         (cmd "CC PLFROMC A")
         (is (= ["42"] (run "CRUN PLFROMC A")))
         (run "PLI PLUS A (CALLABLE")
         (let [prefix (first (str/split (slurp "CMS/CALLASM.ASSEMBLE") #"\* R2 = caller"))
               source (str (str/replace prefix "CSTUB" "PLSTUB")
                           "         DS 0F\nARG1     DC F'45'\nARG2     DC F'-3'\n"
                           "PLIST    DC A(ARG1)\n         DC A(ARG2+2147483648)\nSAVE     DS 18F\n"
                           (cmd "TYPE PLUS PLICALL A") "\n         END CALLASM")]
           (cmd (str "WRITE PLSMOKE ASSEMBLE A " source))
           (cmd "ASSEMBLE PLSMOKE")
           (run "LOAD PLSMOKE (START")))))))


(deftest ^{:doc "Check lexical visibility, preserved state, pointer dispatch and strings."} practical
  (is (= ["1 2 3"] (unit "PUT LIST(NEXT(),NEXT(),NEXT());
      NEXT:PROC RETURNS(FIXED BIN); DCL I FIXED BIN STATIC INIT(0);
      I=I+1;RETURN(I); END NEXT;")))
  (is (= ["42"] (unit "PUT LIST(OUTER(40)); OUTER:PROC(X) RETURNS(FIXED BIN);
      DCL X FIXED BIN; RETURN(INNER()); INNER:PROC RETURNS(FIXED BIN);
      RETURN(X+2); END INNER; END OUTER;")))
  (is (= ["P C S"] (unit "DCL V PTR; DCL T CHAR(8); DCL S CHAR(3);
      DCL G GENERIC(P WHEN(PTR),C WHEN(CHAR(*)),SHORT WHEN(CHAR(3)));
      PUT LIST(G(V),G(T),G(S)); P:PROC(X);RETURN('P');END P;
      C:PROC(X);RETURN('C');END C; SHORT:PROC(X);RETURN('S');END SHORT;")))
  (is (= ["ABC 3 2 cba"] (unit "DCL T CHAR(12) VAR INIT('  abc  ');
      T=TRIM(T); PUT LIST(UPPER(T),LENGTH(T),INDEX(T,'b'),REVERSE(T));")))
  (is (= ["zero"] (unit "DCL I FIXED BIN;ON ZERODIVIDE PUT LIST('zero');I=10/0;")))
  (is (thrown-with-msg? IllegalArgumentException #"no matching"
        (esa390.pli.Pli. "T:PROC; DCL G GENERIC(F WHEN(PTR));
                          CALL G('bad'); F:PROC(X); END F; END T;"))))
