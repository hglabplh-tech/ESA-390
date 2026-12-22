;; Guest FORTRAN regression tests. See FORTRAN.md.
(ns esa390.fortran-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.accounts :as accounts]
            [esa390.classic :as d] [esa390.rexx.runtime :as rx])
  (:import [esa390.fortran Fortran77 Fortran77$Devices]))


(defn ^{:static true :edit "2026-12-22"} run-source
  "Run a source string without granting file or terminal access."
  [src]
  (let [lines (atom [])
        rc (Fortran77/run (Fortran77/compile src)
             (reify Fortran77$Devices
               (input [_] nil)
               (print [_ line] (swap! lines conj line))
               (read [_ id] (throw (Exception. id)))
               (write [_ id data] (throw (Exception. id)))))]
    [rc @lines]))


(deftest ^{:doc "Check arithmetic, implicit typing, functions, arrays, DO and formatting."} language
  (is (= [0 ["DOT =  10.00"]] (run-source (slurp "CMS/DOT77.FORTRAN"))))
  (is (= [0 ["7 512 -4 3"]] (run-source "      PRINT *,1+2*3,2**3**2,-2**2,7/2\n      END")))
  (is (= [0 ["1 4 9"]] (run-source "      INTEGER A(3)\n      DO 5 I=1,3\n    5 A(I)=I**2\n      PRINT *, (A(I),I=1,3)\n      END")))
  (is (= [0 ["12"]] (run-source "      INTEGER F\n      PRINT *,F(4)\n      END\n      INTEGER FUNCTION F(N)\n      F=3*N\n      END")))
  (is (= [0 ["12"]] (run-source "      INTEGER I\n      I=10+\n     1 2\n      PRINT *,I\n      END")))
  (is (= [0 ["5.0"]] (run-source "      PRINT *, SQRT(25.0)\n      END")))
  (is (= [7 []] (run-source "      STOP 7\n      END")))
  (is (thrown? Exception (run-source "      INTEGER I(2)\n      I(3)=0\n      END")))
  (is (thrown? Exception (run-source "      PRINT *,1"))))


(deftest ^{:doc "Compile on an actual CMS disk, load, start, run and verify disk files."} cms-fortran
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [file (str root "/data")]
         (d/format! file :fba "SCR001" 256)
         (cp/register! h "SCR" :fba file)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 240 RW")
         (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
           (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
           (doseq [n ["DOT77" "DEMO77" "ENTRY77" "IO77" "FMT77"]]
             (cmd (str "WRITE " n " FORTRAN A " (slurp (str "CMS/" n ".FORTRAN"))))
             (is (= 0 (:rc (cmd (str "FORTVS " n " A"))))))
           (is (= :fortran (:type (cmd "LOAD DOT77"))))
           (is (= ["DOT =  10.00"] (:response (cmd "START"))))
           (is (= ["DOT =  10.00"] (:response (cmd "LOAD DOT77 (START"))))
           (is (= ["SUM 55"] (:response (cmd "RUN DEMO77"))))
           (is (= ["3 6 5 12"] (:response (cmd "RUN ENTRY77"))))
           (is (= ["12 34 1" "42 2.5"] (:response (cmd "RUN IO77"))))
           (is (= ["12 34 1" "42 2.5"] (:response (cmd "RUN IO77"))))
           (is (re-find #"^ESA390 F77U 1 D 8" (cmd "TYPE DIRECT DATA A")))
           (is (= "1\n4\n9\n16\n25" (cmd "TYPE SQUARES DATA A")))
           (cmd "WRITE PROMPT FORTRAN A       PROGRAM P\n      READ *,I\n      PRINT *,I+1\n      END")
           (cmd "WRITE FIRST FORTRAN A       PROGRAM P\n      CALL SECOND\n      END")
           (cmd "WRITE SECOND FORTRAN A       SUBROUTINE SECOND\n      PRINT *,'LINKED'\n      END")
           (cmd "FORTVS FIRST")
           (cmd "FORTVS SECOND")
           (is (= ["LINKED"] (:response (cmd "LOAD FIRST SECOND (START"))))
           (cmd "CMS FORT77 PROMPT")
           (binding [rx/*io* {:input (constantly "41")}]
             (is (= ["42"] (:response (cmd "RUN PROMPT")))))))))))


(deftest ^{:doc "Check complex, shared and aliased values, local functions and branch forms."} more-language
  (doseq [[source line]
          [["COMPLEX Z\nZ=(3.0,4.0)\nPRINT *,ABS(Z),AIMAG(CONJG(Z))" "5.0 -4.0"]
           ["INTEGER I,J\nEQUIVALENCE (I,J)\nI=9\nPRINT *,J" "9"]
           ["INTEGER X\nCOMMON /BLK/ X\nCALL SETX\nPRINT *,X\nEND\nSUBROUTINE SETX\nINTEGER K\nCOMMON /BLK/ K\nK=12" "12"]
           ["F(X)=X*X+1.0\nPRINT *,F(3.0)" "10.0"]
           ["INTEGER A(0:1,2)\nDATA A /1,2,3,4/\nPRINT *,A(1,2),A(0,2)" "4 3"]
           ["CHARACTER*6 S\nS='abcdef'\nS(2:3)='XY'\nPRINT *,S" "aXYdef"]
           ["INTEGER N\nDATA N /-10/\nPRINT *,N" "-10"]
           ["PRINT *, MOD(7,3),MAX(2,7,3)" "1 7"]]]
    (is (= [0 [line]] (run-source (str "      " (.replace source "\n" "\n      ") "\n      END"))) source))
  (is (= [0 ["OK"]] (run-source "      ASSIGN 20 TO I\n      GO TO I\n      STOP 8\n   20 PRINT *,'OK'\n      END"))))


(deftest ^{:doc "Check internal formatted transfers, connection queries and element arguments."} transfers
  (is (= [0 ["42"]] (run-source "      CHARACTER*5 BUF\n      WRITE(BUF,'(I5)') 42\n      READ(BUF,'(I5)') I\n      PRINT *,I\n      END")))
  (is (= [0 ["T"]] (run-source "      LOGICAL L\n      INQUIRE(UNIT=6,OPENED=L)\n      PRINT *,L\n      END")))
  (is (= [0 ["5"]] (run-source "      INTEGER A(2)\n      CALL INC(A(2))\n      PRINT *,A(2)\n      END\n      SUBROUTINE INC(I)\n      I=5\n      END")))
  (is (thrown? Exception (Fortran77/compile "      X=\n      END")))
  (is (thrown? Exception (Fortran77/compile "      PRINT *,SIN(1\n      END"))))


(deftest ^{:doc "Check alternate ENTRY, format controls, record reversion and direct formatted disk I/O."} entry-format-records
  (is (= [0 ["3 6 5 12"]] (run-source (slurp "CMS/ENTRY77.FORTRAN"))))
  (is (= [0 ["ID: 007  +12" "   2.50" "  1  2" "  3  4" "  5"]]
         (run-source (slurp "CMS/FMT77.FORTRAN"))))
  (is (= [0 ["102 12"]]
         (run-source "      CHARACTER*3 S\n      S='1 2'\n      READ(S,'(BZ,I3)') I\n      READ(S,'(BN,I3)') J\n      PRINT *,I,J\n      END")))
  (is (= [0 ["XY  A"]]
         (run-source "      WRITE(6,'(T5,A,TL5,A)') 'A','XY'\n      END")))
  (is (thrown? Exception (Fortran77/compile "      PRINT 10,1\n   10 FORMAT(Q3)\n      END")))
  (let [files (atom {}) lines (atom [])
        io (reify Fortran77$Devices
             (input [_] nil) (print [_ row] (swap! lines conj row))
             (read [_ id] (@files id))
             (write [_ id data] (swap! files assoc id data)))
        source "      OPEN(10,FILE='TEXT DATA A',ACCESS='DIRECT',\n     1 FORM='FORMATTED',RECL=6)\n      WRITE(10,'(I6)',REC=3) 17\n      CLOSE(10)\n      OPEN(10,FILE='TEXT DATA A',ACCESS='DIRECT',\n     1 FORM='FORMATTED',RECL=6,STATUS='OLD')\n      READ(10,'(I6)',REC=3) I\n      PRINT *,I\n      END"]
    (is (zero? (Fortran77/run (Fortran77/compile source) io)))
    (is (= ["17"] @lines))
    (is (= "      \n      \n    17" (@files "TEXT DATA A")))))
