;; Conditional assembly and CMS library integration.
;; MACRO-828.md
(ns esa390.macro828-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cards :as cards] [esa390.macros :as macros]
            [esa390.cp :as cp] [esa390.accounts :as accounts] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]]))


(defn- ^{:static true :edit "2026-12-29"} run-lines
  "Expand an independent sequence of macro source lines."
  [& lines] (s/trim (macros/expand (s/join "\n" lines) {})))


(deftest ^{:doc "Preserve card continuations and quoted condition operands."} fixed-fields
  (let [source (s/join "\n" [(format "%-71sX%08d" "         MACRO" 1)])]
    (is (thrown? Exception (cards/preprocess source :fixed))))
  (let [lines ["         MACRO" (format "%-71sX" "         SAMPLE &K=2,")
               "               &P,&Q=3" "         AIF   (&P EQ 'A B' AND &K EQ 7).SHOW   REMARK"
               "         MEXIT" ".SHOW    ANOP" "         DC    F'&Q'    remark"
               "         MEND" "         SAMPLE 'A B',K=7"]]
    (is (= "DC F'3'" (run-lines (cards/preprocess (s/join "\n" lines) :fixed))))))


(deftest ^{:doc "Check nested calls, arrays, globals, positional lists and attributes."} scopes
  (is (= "DC H'7'" (run-lines "MACRO" "INSIDE" "GBLA &V(3)" "&V(2) SETA 7" "MEND"
                              "MACRO" "OUTER" "GBLA &V(3)" "INSIDE" "DC H'&V(2)'" "MEND" "OUTER")))
  (is (= "DC C'A=B, C'" (run-lines "MACRO" "M &P" "DC C&P" "MEND" "M 'A=B, C'")))
  (is (= "DC C'Z:2:4'" (run-lines "MACRO" "M &X,&Y" "&N SETA N'&SYSLIST" "&K SETA K'&Y"
                                 "DC C'&SYSLIST(1,2):&N:&K'" "MEND" "M (X,Z),ABCD")))
  (is (= "DC C'OK'" (run-lines "MACRO" "M &P" "AIF (T'&P EQ 'N' AND &P GT 3).GO" "MEXIT"
                                ".GO ANOP" "DC C'OK'" "MEND" "M 6")))
  (is (= "DC C'YES'" (run-lines "LCLC &A(3)" "&A(1) SETC 'NO','YES'" "&I SETA 1" "DC C'&A(&I+1)'")))
  (is (= "DC H'3'" (run-lines "LCLA &I" ".TOP ANOP" "&I SETA &I+1" "AIF (&I LT 3).TOP" "DC H'&I'")))
  (is (thrown? Exception (run-lines "MACRO" "M &A=0" "MEND" "M A=3,A=4")))
  (is (thrown? Exception (run-lines "ACTR 2" ".TOP ANOP" "AGO .TOP")))
  (is (thrown? Exception (run-lines "LCLC &A(2)" "&A(3) SETC 'BAD'")))
  (is (thrown? Exception (run-lines "COPY MISSING"))))


(deftest ^{:doc "Verify quote handling, subranges, diagnostics and reader records."} characters
  (is (= "DC C'BCBC'" (run-lines "LCLC &A" "&A SETC (2)'ABCD'(2,2)" "DC C'&A'")))
  (is (= "DC C'BC'" (run-lines "MACRO" "M &S" "AIF ('&S'(1,1) NE '''').BAD"
                               "&N SETA K'&S-2" "&T SETC '&S'(2,&N)" "DC C'&T'" ".BAD ANOP" "MEND" "M 'BC'")))
  (is (= "DC C'ABcd'" (run-lines "&A SETC UPPER('ab').LOWER('CD')" "DC C'&A'")))
  (is (= "DC C'C1'" (run-lines "&A SETC C2X('A')" "DC C'&A'")))
  (is (= "DC H'42'" (run-lines "MACRO" "M" "&X AREAD" "AINSERT '&X',BACK" "MEND" "M" "DC H'42'")))
  (is (= ["TEST"] (:punch (macros/expand-report "PUNCH 'TEST'" {} {}))))
  (is (thrown? Exception (run-lines "MNOTE 12,'BAD'")))
  (is (= "DC H'1'" (run-lines "MACRO" "M" "DC H'1'" "MEND" "ALIAS1 OPSYN M" "ALIAS1"))))


(deftest ^{:doc "Resolve library members from the guest without modifying them."} guest-library
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [t (accounts/login h "MAIN") c #(cp/command! h t %)]
         (c "WRITE MTEST MACRO A MACRO\nMTEST &R=14\nBR &R\nMEND")
         (c "WRITE INC COPY A MTEST R=14")
         (c "WRITE CHECK ASSEMBLE A CHECK CSECT\nCOPY INC\nEND")
         (c "ASSEMBLE CHECK (TEXT FREE")
         (is (= ["CHECK TEXT A"] (c "FILELIST CHECK TEXT A"))))))))


(deftest ^{:doc "Check registered external functions, model constants and output collection."} model-terms
  (is (= "DC D'2.5'" (run-lines "MACRO" "M &N" "DC D'&N'" "MEND" "M 2.5")))
  (is (= "DC H'6'" (run-lines "&A SETA 'ABC' INDEX 'B'" "&B SETA 'XYZW' FIND 'W'" "&N SETA &A+&B" "DC H'&N'")))
  (is (= "DC H'3'" (:source (macros/expand-report "&A SETAF NEXT,2\nDC H'&A'" {} {}
                                                 {:functions {"NEXT" #(inc (parse-long %))}}))))
  (is (= "DC C'A'" (:source (macros/expand-report "&C SETCF CAPITAL,a\nDC C'&C'" {} {}
                                                 {:functions {"CAPITAL" s/upper-case}}))))
  (is (= "DC C'XYZ'" (:source (macros/expand-report "DC C'&SYSPARM'" {} {} {:sysparm "XYZ"}))))
  (is (thrown? Exception (run-lines "&N SETAF UNKNOWN,1")))
  (is (= "DC C'1010'" (run-lines "&B SETC X2B('A')" "DC C'&B'")))
  (is (= "DC H'1'" (run-lines "&Y SETB (ISHEX('AF'))" "DC H'&Y'"))))
