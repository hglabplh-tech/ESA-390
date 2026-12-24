;; core_test.clj — Regression tests for core.
;; MAINTENANCE.md
(ns esa390.core-test
  (:require [esa390.batch-languages-test] [esa390.fortran-test] [esa390.release65-test] [esa390.command-test] [esa390.execio-test] [esa390.release51-test] [esa390.eprop-test] [esa390.rights-test] [esa390.extensions-test] [esa390.state-test] [esa390.desktop-test] [esa390.windows-test] [esa390.terminal-focus-test] [esa390.host-io-test] [esa390.cics-install-test] [esa390.list-test] [esa390.install-test] [esa390.tso-test] [esa390.ispf-test] [esa390.mvs-test] [esa390.vse-test] [esa390.transfer-test] [esa390.stream-test] [esa390.panel-test] [esa390.xedit-test] [esa390.module-test] [esa390.rexx-test] [esa390.boot-test] [cics.region-test] [esa390.system-test] [esa390.cp-test] [esa390.dasd-test] [clojure.test :refer :all] [clojure.edn :as edn]
            [clojure.java.io :as io] [clojure.string :as str]
            [esa390.dispatch :as j] [esa390.interpreter :as vm] [esa390.handlers :as h] [esa390.parser :as p] [esa390.object-deck :as d]
            [esa390.opcodes :as op] [esa390.formats :as f]))


(defn ^{:static true :edit "2026-12-20"} assemble
  "Coded a test instruction."
  [s] (d/encode (p/parse-line s)))


(deftest ^{:doc "Compare instruction encodings with the reference examples."} reference
  (let [examples (mapcat #(edn/read-string (slurp (io/resource %))) ["examples.edn" "additional.edn"])]
    (is (= 432 (count examples) (count op/opcodes)))
    (is (= (set (keys op/opcodes)) (set (keys f/formats))
           (set (map #(first (p/parse-line (first %))) examples))))
    (doseq [[s h] examples]
      (is (= h (str/replace (d/hex (assemble s)) " " "")) s))))


(deftest ^{:doc "Encode signed immediates and boundary operands."} special-values
  (doseq [[s h] [["ahi r3,-1" "A7 3A FF FF"] ["LHI 0,-32768" "A7 08 80 00"]
                 ["BRC 15,*-6" "A7 F4 FF FD"] ["LARL 14,*-2" "C0 E0 FF FF FF FF"]
                 ["BR 14" "07 FE"] ["L R3,4095(R5,R12)" "58 35 CF FF"]
                 ["MVC 0(256,12),0(13)" "D2 FF C0 00 D0 00"]
                 ["AP 1(16,12),2(1,13)" "FA F0 C0 01 D0 02"]
                 ["MVI 0(12),X'FF'" "92 FF C0 00"]]]
    (is (= h (d/hex (assemble s)))))
  (is (= "00000111 11111110" (d/binary (assemble "BR R14"))))
  (doseq [s ["LR 16,0" "ST 2,4096(,1)" "MVC 0(0,1),2(3)" "LR 1" "J *+3"
             "LHI 3,32768" "AP 0(17,2),0(1,3)" "L 1,1(2,3,4)" "BAD 3"]]
    (is (thrown? clojure.lang.ExceptionInfo (assemble s))))
  (is (thrown? clojure.lang.ExceptionInfo (d/encode [:LR :RR 0 1 2]))))


(deftest ^{:doc "Check object card splitting and record layout."} cards
  (let [rows (conj (vec (repeat 27 (p/parse-line "LR 1,2")))
                   (p/parse-line "MVC 256(10,12),512(13)"))
        [esd x y end :as cards] (d/deck "DEMO" rows)]
    (is (= [80 80 80 80] (mapv count cards)))
    (is (= [0 0 60] (subvec esd 29 32)))
    (is (= [0 56] (subvec x 10 12)))
    (is (= [0 0 56] (subvec y 5 8)))
    (is (= [0 4] (subvec y 10 12)))
    (is (= (d/machine-code rows) (concat (subvec x 16 72) (subvec y 16 20))))
    (is (= "END" (String. (d/raw (subvec end 1 4)) "Cp037")))))


(defn ^{:static true :edit "2026-12-20"} -main
  "Performs the registered tests."
  [& _]
  (let [{:keys [fail error]} (run-tests 'esa390.batch-languages-test 'esa390.fortran-test 'esa390.release65-test 'esa390.command-test 'esa390.execio-test 'esa390.release51-test 'esa390.eprop-test 'esa390.rights-test 'esa390.extensions-test 'esa390.state-test 'esa390.desktop-test 'esa390.windows-test 'esa390.terminal-focus-test 'esa390.host-io-test 'esa390.cics-install-test 'esa390.list-test 'esa390.install-test 'esa390.tso-test 'esa390.ispf-test 'esa390.mvs-test 'esa390.vse-test 'esa390.transfer-test 'esa390.stream-test 'esa390.panel-test 'esa390.xedit-test 'esa390.module-test 'esa390.rexx-test 'esa390.boot-test 'cics.region-test 'esa390.core-test 'esa390.dasd-test 'esa390.cp-test 'esa390.system-test)]
    (shutdown-agents)
    (when (pos? (+ fail error)) (System/exit 1))))


(defn ^{:static true :edit "2026-12-20"} alias-source
  "Creates a line for the jump alias."
  [[m [base mask]]]
  (str (name m) " " (case base
                      :BCR "14" :BC "0(12)" :BRC (if mask "*+2" "15,*+2")
                      (:BRCT :BRAS) "2,*+2" (:BRXH :BRXLE) "2,4,*+2")))


(deftest ^{:doc "Verify dispatch coverage for reference instructions."} dispatch-coverage
  (let [src (concat (mapcat #(map first (edn/read-string (slurp (io/resource %))))
                            ["examples.edn" "additional.edn"])
                    (map alias-source p/aliases))
        rows (mapv p/parse-line src)
        ops (set (map vm/mnemonic rows))]
    (is (= ops (set (keys j/jump-table))))
    (is (= 503 (count (set (vals j/jump-table)))))
    (is (= 284 (count j/esa93)))
    (doseq [row rows]
      (let [m (vm/mnemonic row)
            handler (get j/jump-table m)
            calls (atom [])]
        (is (= (str "op-" (str/lower-case (name m))) (str (:name (meta handler)))))
        (with-redefs-fn {handler (fn [cpu ir] (swap! calls conj ir) cpu)}
          #(vm/execute (assoc (vm/initial-state) :operator-check (constantly true)) row))
        (is (= [row] @calls))
        (is (#{2 4 6} (count (d/encode row))))))
    (let [dry (fn [table] (zipmap (keys table) (repeat (constantly nil))))]
      (is (= 503 (:steps (vm/run rows {:cpu {:operator-check (constantly true)} :table (dry j/jump-table)}))))
    (is (= 284 (:steps (vm/run (filterv #(contains? j/esa93 (vm/mnemonic %)) rows)
                                {:cpu {:operator-check (constantly true)} :table (dry j/esa93)})))))))


(deftest ^{:doc "Step a parsed register program through control flow."} control
  (let [pg (p/parse-source "LR 1,2\nAR 1,2\nBR 14")
        seen (atom [])]
    (is (= 1 (:pc (vm/step pg (vm/initial-state)))))
    (with-redefs [h/op-lr (fn [cpu _] (assoc cpu :next-pc 2 :tag 9))
                  h/op-br (fn [cpu _] (assoc cpu :halted? true))]
      (let [end (vm/run pg {:trace (fn [_ ir _] (swap! seen conj (vm/mnemonic ir)))})]
        (is (= [:LR :BR] @seen))
        (is (= 9 (:tag end)))
        (is (:halted? end))))
    (is (thrown? clojure.lang.ExceptionInfo (vm/run pg {:max-steps 1})))
    (is (thrown? clojure.lang.ExceptionInfo (vm/run [[:BAD :RR 0 1 2]])))
    (is (thrown? clojure.lang.ExceptionInfo (vm/run (p/parse-source "LHI 1,5") {:table j/esa93})))
    (is (= :BCR (:last-op (vm/run [[:BCR :RR-mask 7 15 0]]))))))

(require '[esa390.PSW :as psw] '[esa390.emit :as emit])


(deftest ^{:doc "Compare reset PSW state and emitted machine instructions."} psw-and-emission
  (is (= psw/reset-psw @(:psw (vm/initial-state))))
  (is (thrown? Exception (psw/load-ipl (repeat 8 0))))
  (doseq [cc (range 4) mask (range 16)]
    (let [p (psw/load-ipl [0 8 (* cc 16) 0 128 0 1 0])]
      (is (= [cc 1 256] (mapv p [:cc :amode31 :ia])))
      (is (= (pos? (bit-and mask ([8 4 2 1] cc)))
             (psw/matches? {:psw p} mask)))))
  (let [src (slurp "examples/cc.asm")
        data (vec (emit/emit "CCDEMO" src))]
    (is (= data (vec (emit/emit "CCDEMO" (p/parse-source src)))))
    (is (= 240 (count data)))
    (is (= "19 23 47 70 C0 0C 18 42 07 FE 07 00 18 43 07 FE"
           (d/hex (map #(bit-and 255 %) (subvec data 96 112)))))))

(require '[esa390.Instructions :as ins] '[esa390.directives :as dir]
         '[esa390.assembly :as asm])


(deftest ^{:doc "Check the instruction catalog against the expected inventory."} catalog-test
  (is (= 503 (count ins/instructions) (count ins/by-key)))
  (is (= (set (keys j/jump-table)) (set (keys ins/by-key))))
  (doseq [[s k fmt] ins/instructions]
    (let [{:keys [variant base opcode]} (ins/lookup s)]
      (is (= s (name k)))
      (is (= variant (esa390.formats/formats base)))
      (is (= opcode (esa390.opcodes/opcodes base)))
      (is (= fmt (keyword (first (re-find #"^([A-Z]+)" (name variant))))))))
  (is (= 54 (count (set (vals dir/directives)))))
  (is (= 10 (:id (p/parse-line "TABLE DSECT")))))


(deftest ^{:doc "Assemble the mixed instruction and data field example."} mixed-source
  (let [src (slurp "examples/fields.asm")
        {:keys [symbols bytes bases dsects instructions]} (asm/assemble src)]
    (is (= {:RECORD 16} dsects))
    (is (= [0 4 0 4 12 18 21 24] (mapv symbols [:ID :TEXT :BEGIN :MSG :NUM :PRICE :FLAGS :BUF])))
    (is (empty? bases))
    (is (= 2 (count instructions)))
    (is (= "18 35 07 FE C8 81 93 93 96 5A 40 40 00 00 00 2A FF FE 12 34 5C F0 0F 00 00 00 00 00 00 00 00 00" (d/hex bytes)))
    (is (= bytes (mapv #(bit-and % 255) (take 32 (drop 96 (emit/emit "DEMO" src)))))))
  (is (= [193 107 94 125 130] (:bytes (asm/assemble "DC C'A,;''b' ; Ende"))))
  (is (= [255 255 255 254 18 61 241 210]
         (:bytes (asm/assemble "DC F'-2',P'-123',Z'-12'"))))
  (is (= [1 1 0 0 2] (:bytes (asm/assemble "DC 2C'Hi'\nDS F"
      {:data-hooks {:C (constantly [1]) [:DS :F] (constantly [2])}}))) "alignment")
  (is (= :ok (:custom (asm/assemble "COPY TEST" {:directive-hooks {:COPY (fn [st _] (assoc st :custom :ok))}}))))
  (is (= [7 254 7 0 0 0] (:bytes (asm/assemble "BR 14\nCNOP 0,4\nORG 6"))))
  (doseq [src ["DC X'GG'" "DC H'32768'" "DC C'abc" "DS BAD" "DC F" "COPY TEST"
               "END\nBR 14" "X DS F\nX DS H" "A DSECT\nLR 2,3"]]
    (is (thrown? Exception (asm/assemble src)))))

(require '[esa390.floating-point :as fp])


(deftest ^{:doc "Compare hexadecimal floating-point encodings with known bytes."} hfp
  (doseq [[k x expected] [[:E "1" "41 10 00 00"] [:E "-2.5" "C1 28 00 00"]
                          [:D "0.5" "40 80 00 00 00 00 00 00"]
                          [:L "1" "41 10 00 00 00 00 00 00 33 00 00 00 00 00 00 00"]
                          [:E "0" "00 00 00 00"]]]
    (is (= expected (d/hex (fp/encode k x))))
    (is (== (bigdec x) (fp/decode (d/raw (fp/encode k x))))))
  (doseq [k [:E :D :L] i (range -64 64)]
    (let [x (fp/decode (into [(+ 64 i) 16] (repeat 2 0)))]
      (is (== x (fp/decode (fp/encode k x))))))
  (doseq [x ["1E100" "1E-100" "NaN"]] (is (thrown? Exception (fp/encode :E x))))
  (let [b (:bytes (asm/assemble (slurp "examples/float_macro.asm")))]
    (is (= 1.5 (fp/read-number b 0 :E)))
    (is (= -2.5 (fp/read-number b 8 :D))))
  (is (= [1 2 3 4] (:bytes (asm/assemble "DC E'1'" {:data-hooks {:E (constantly [1 2 3 4])}})))))


(deftest ^{:doc "Check host example linkage through the object deck."} deck-linkage
  (let [src (slurp "examples/host.asm") a (asm/assemble src)
        cards (mapv vec (partition 80 (map #(bit-and 255 %) (emit/emit "DEMO" src))))]
    (is (= [0 4 8 40] (:locations a)))
    (is (= [16 0 12] (last (first (:instructions a)))))
    (is (= [32 36] (mapv :offset (:relocations a))))
    (is (= ["ESD" "ESD" "ESD" "TXT" "RLD" "END"]
           (mapv #(String. (d/raw (subvec % 1 4)) "Cp037") cards)))
    (is (= [0 1 0 1 12 0 0 32 0 2 0 1 28 0 0 36] (subvec (cards 4) 16 32)))
    (is (= [0 0 0 24] (subvec (:bytes a) 32 36))))
  (is (= 2 (count (filter #(= "RLD" (String. (d/raw (take 3 (rest %))) "Cp037"))
                           (partition 80 (emit/emit "T" "T CSECT\nDC 8A(T)"))))))
  (is (= [0 0 0 8] (:bytes (asm/assemble "DC A(8)"))))
  (is (= [1 2] (:bytes (asm/assemble "COPY DATA" {:copies {"DATA" "DC X'0102'"}}))))
  (is (= [7 254] (:bytes (asm/assemble "MACRO\nRET\nBR 14\nMEND\nRET")))))


(deftest ^{:doc "Resolve symbolic addresses into encoded operands."} symbolic-operands
  (is (= [88 16 48 4] (:bytes (asm/assemble "REC DSECT\nDS F\nFLD DS F\nMAIN CSECT\nUSING REC,3\nL 1,FLD"))))
  (is (= [167 244 0 3] (subvec (:bytes (asm/assemble "J FIN\nLR 1,2\nFIN BR 14")) 0 4)))
  (is (= 12 (count (:bytes (asm/assemble "USING *,12\nL 1,=F'5'\nL 2,=F'5'")))))
  (is (= 20 (count (:bytes (asm/assemble "USING *,12\nL 1,=F'5'\nLTORG\nL 2,=F'5'")))))
  (is (= [210 2 192 6 192 9] (subvec (:bytes (asm/assemble "USING *,12\nMVC DEST,SRC\nDEST DS CL3\nSRC DC C'abc'")) 0 6)))
  (doseq [src ["USING *,12\nDROP 12\nL 1,V\nV DS F" "DC A(MISSING)" "ENTRY MISSING"
               "USING *,12\nL 1,V\nDS 4096C\nV DS F" "MACRO\nHELLO"]]
    (is (thrown? Exception (asm/assemble src)))))


(deftest ^{:doc "Assemble channel command words and control directives."} host-controls
  (let [a (asm/assemble "READ CCW0 X'02',BUF,X'20',80\nWRITE CCW1 1,BUF,0,80\nBUF DS CL80")]
    (is (= [2 0 0 16 32 0 0 80 1 0 0 80 0 0 0 16] (subvec (:bytes a) 0 16)))
    (is (= [1 12] (mapv :offset (:relocations a)))))
  (is (= {12 0} (:bases (asm/assemble "USING *,12\nPUSH USING\nDROP 12\nPOP USING"))))
  (is (= -2.5 (vm/read-floating {:memory (fp/encode :D "-2.5")} 0 :D)))
  (is (= :custom (vm/read-floating {:read-hfp (constantly :custom)} 0 :D)))
  (is (thrown? Exception (asm/assemble "POP USING")))
  (is (thrown? Exception (asm/assemble "MNOTE 8,'Abbruch'"))))


(deftest ^{:doc "Track macro globals across successive expansions."} global-invocations
  (let [src "MACRO\nCOUNTUP\nGBLA &N\n&N SETA &N+1\nDC H'&N'\nMEND\nCOUNTUP\nCOUNTUP"]
    (is (= [0 1 0 2] (:bytes (asm/assemble src))))
    (is (= [0 1 0 2] (:bytes (asm/assemble src))))))

(require '[esa390.expressions :as expr])


(defn ^{:static true :edit "2026-12-20"} cards-of
  "Extracts the object maps of a test source."
  [src]
  (mapv vec (partition 80 (map #(bit-and 255 %) (emit/emit "MAIN" src)))))


(deftest ^{:doc "Check relocation dictionary entries for multiple sections."} sections-and-rld
  (let [src (slurp "examples/multi.asm")
        a (asm/assemble src) parts (:sections a) cards (cards-of src)]
    (is (= [:MAIN :DATA] (mapv :section parts)))
    (is (= [12 16] (mapv #(count (:bytes %)) parts)))
    (is (= 16 (get-in a [:symbols :LIMIT])))
    (is (= [24 53 7 254] (subvec (:bytes a) 0 4)))
    (is (= 7 (count cards)))
    (is (= [0 2 0 1 12 0 0 4] (subvec (cards 4) 16 24)))
    (is (= [0 1 0 2 12 0 0 0] (subvec (cards 5) 16 24))))
  (is (= [0 0 0 4] (subvec (:bytes (asm/assemble "A1 DS F\nA2 DC A(A2-A1)")) 4)))
  (is (= [0 2 0 1 14 0 0 0] (subvec ((cards-of "EXTRN OUT\nDC A(4-OUT)") 3) 16 24)))
  (is (= 44 (nth ((cards-of "AREA DXD 2F\nDC Q(AREA)") 3) 20)))
  (is (= 2 (nth (last (cards-of "MAIN CSECT\nDC F'0'\nNEXT CSECT\nHERE BR 14\nEND HERE")) 15)))
  (is (= 7 (expr/absolute "1+2*3")))
  (is (= -4 (expr/absolute "-(5+3)/2")))
  (is (thrown? Exception (expr/absolute "1+2abc"))))


(deftest ^{:doc "Verify signed rounding behavior for each tested mode."} rounding
  (doseq [[mode pos neg] [[1 1 1] [4 0 0] [5 0 0] [6 1 0] [7 0 1]]]
    (let [x (str "1.000000476837158203125R" mode)]
      (is (= pos (last (fp/encode :EH x))))
      (is (= neg (last (fp/encode :EH (str "-" x))))))))


(deftest ^{:doc "Expand nested macro expressions and substitutions."} macro-complex
  (is (= [0 14] (:bytes (asm/assemble
   "MACRO\nCALC &N\nLCLA &K\n&K SETA 2+3*&N\n&OK SETB (&K EQ 14 AND NOT 0)\nAIF (&OK).GOOD\nMEXIT\n.GOOD ANOP\nDC H'&K'\nMEND\nCALC 4"))))
  (is (= [0 2] (:bytes (asm/assemble
   "MACRO\nSEL &N\nAGO (&N).A,.B\n.A ANOP\nDC H'1'\nMEXIT\n.B ANOP\nDC H'2'\nMEND\nSEL 2"))))
  (is (= [0 1 0 2 0 0 0 0 0 3] (:bytes (asm/assemble
   "MAIN CSECT\nDC H'1'\nDATA LOCTR\nDC H'3'\nMAIN LOCTR\nDC H'2'")))))


(deftest ^{:doc "Resolve address constants across control sections."} cross-section
  (let [a (asm/assemble "ONE CSECT\nDC A(FIELD+2)\nTWO CSECT\nDS F\nFIELD DS F")]
    (is (= [0 0 0 6] (:bytes a)))
    (is (= :TWO (get-in a [:relocations 0 :target]))))
  (is (thrown? Exception (asm/assemble "MAIN CSECT\nDC Q(MAIN)"))))


(defn ^{:static true :edit "2026-12-20"} execute-cc
  "Performs the test operation with prepared registers."
  [line a b & [extra]]
  (vm/execute (merge (vm/initial-state) {:gpr (assoc (vec (repeat 16 0)) 1 a 2 b)} extra)
              (p/parse-line line)))


(deftest ^{:doc "Ensure CPU instances retain independent PSW state."} live-psw
  (let [cpu (vm/initial-state) other (vm/initial-state) a (:psw cpu)]
    (is (instance? clojure.lang.Atom a))
    (swap! a assoc :ia 1234)
    (is (identical? a (:psw (vm/execute cpu (p/parse-line "CHI 1,1")))))
    (is (= [1234 1] (mapv @a [:ia :cc])))
    (is (= 0 (psw/cc other)))
    (is (thrown? Exception (psw/set-cc! cpu 4))))
  (doseq [[op a b cc] [["CR" 2 2 0] ["CR" 0xffffffff 1 1] ["CLR" -1 1 2]
                       ["AR" 2147483647 1 3] ["SR" -2147483648 1 3]
                       ["ALR" -1 1 2] ["ALR" -1 2 3] ["SLR" 1 1 2]
                       ["LTR" 0 -7 1] ["LPR" 0 -2147483648 3]
                       ["XR" 5 5 0] ["NR" 3 2 1] ["OR" 1 4 1]]]
    (is (= cc (psw/cc (execute-cc (str op " 1,2") a b))) op))
  (is (= -2147483648 (get-in (execute-cc "AR 1,2" 2147483647 1) [:gpr 1])))
  (is (= 3 (psw/cc (execute-cc "SPM 1" 0x3f000000 0))))
  (is (= 2 (psw/cc (execute-cc "ALCR 1,2" -1 0 {:cc 2}))))
  (is (= 1 (psw/cc (execute-cc "SRA 1,3" -8 0))))
  (is (= 3 (psw/cc (execute-cc "SLA 1,1" 0x40000000 0)))))


(deftest ^{:doc "Compare storage operands and observe the resulting condition codes."} compare-storage
  (doseq [[line expected] [["C 1,0" 2] ["CL 1,0" 1] ["CH 1,0" 2]
                           ["CLI 0,255" 0] ["CLC 0(2),2" 2] ["TM 0,3" 3]
                           ["TM 1,3" 1] ["TM 2,255" 0] ["XC 0(4),0" 0]
                           ["CP 4(1),5(1)" 1] ["AP 4(1),5(1)" 2]]]
    (is (= expected (psw/cc (execute-cc line 0 0 {:memory [255 1 0 0 0x1d 0x2c]}))) line)))


(deftest ^{:doc "Execute conditional branches for taken and untaken cases."} actual-branches
  (doseq [[a branch taken] [[1 "BNE" true] [0 "BNE" false] [0 "BE" true]
                             [-1 "BL" true] [1 "BH" true]]]
    (let [history (atom [])
          end (vm/run (p/parse-source (str "LHI 1," a "\nCHI 1,0\n" branch " 16\nLHI 2,9\nLR 3,2"))
                      {:trace (fn [before _ after] (swap! history conj [before after]))})]
      (is (= (if taken 0 9) (get-in end [:gpr 3])))
      (is (= (if taken 4 5) (:steps end)))
      (is (= 0 (psw/cc (ffirst @history))))
      (is (= (psw/cc end) (psw/cc (second (second @history)))))))
  (is (= 2 (:steps (vm/run (p/parse-source "CR 1,2\nJE 4\nLHI 2,9")))))
  (is (thrown? Exception (vm/run (p/parse-source "B 1")))))


(deftest ^{:doc "Check condition codes for extended operations."} extended-cc
  (let [cpu (assoc (vm/initial-state) :memory [1 2 1 3]
                   :gpr (assoc (vec (repeat 16 0)) 1 2 2 2 3 2))
        end (vm/execute cpu (p/parse-line "CLCL 0,2"))]
    (is (= 1 (psw/cc end)))
    (is (= [1 1 3 1] (subvec (:gpr end) 0 4))))
  (is (= [0 0 0 7] (:memory (execute-cc "CS 1,2,0" 0 7 {:memory [0 0 0 0]}))))
  (is (= 1 (psw/cc (execute-cc "CS 1,2,0" 1 7 {:memory [0 0 0 0]}))))
  (is (= 2 (psw/cc (execute-cc "TRT 0(2),2" 0 0 {:memory [0 1 0 8]}))))
  (is (= 1 (psw/cc (execute-cc "CDR 0,2" 0 0 {:fpr [-1 0 2]}))))
  (is (= 2 (psw/cc (execute-cc "LPDR 0,2" 0 0 {:fpr [0 0 -2]})))))

(require '[esa390.svc :as svc])


(deftest ^{:doc "Verify SVC dispatch coverage and service effects."} supervisor-calls
  (is (= (set (range 256)) (set (keys svc/catalog)) (set (keys svc/jump-table))))
  (is (= 256 (count (set (vals svc/jump-table)))))
  (is (= [:WTO :WTOR] (:names (svc/catalog 35))))
  (is (= [:DYNALLOC] (:names (svc/catalog 99))))
  (doseq [n (range 256)]
    (let [ir (p/parse-line (str "SVC " n))
          cpu (vm/initial-state)
          before (psw/snapshot cpu)
          end (vm/execute cpu ir)]
      (is (= [10 n] (d/encode ir)))
      (is (= n (get-in end [:last-svc :code])))
      (is (true? (get-in end [:last-svc :stub?])))
      (is (= before (psw/snapshot end)))
      (is (= (:gpr cpu) (:gpr end)))
      (is (= 1 (:pc end)))))
  (let [pg (p/parse-source "SVC 35")
        guest (svc/install (vm/initial-state) 35 (fn [cpu ir] (assoc cpu :received ir)))
        other (vm/initial-state)]
    (is (= (first pg) (:received (vm/run pg {:cpu guest}))))
    (is (nil? (:received (vm/run pg {:cpu other}))))
    (is (thrown? clojure.lang.ExceptionInfo (vm/run pg {:cpu {:strict-svc? true}})))
    (is (thrown? clojure.lang.ExceptionInfo (svc/install other 256 identity)))
    (is (thrown? clojure.lang.ExceptionInfo (svc/install other -1 identity)))
    (is (= :halt (with-redefs [svc/svc-035 (fn [cpu _] (assoc cpu :reason :halt :halted? true))]
                   (:reason (vm/run pg)))))))

(require '[esa390.cms :as cms])


(defn ^{:static true :edit "2026-12-20"} cms-put
  "Writes test data to the guest memory."
  [cpu a data]
  (update cpu :memory #(reduce-kv (fn [m i x] (assoc m (+ a i) x)) % (vec data))))


(defn ^{:static true :edit "2026-12-20"} cms-base
  "Creates the CMS test CPU."
  []
  (-> (vm/initial-state) cms/install
      (assoc :memory (vec (repeat 512 0)))
      (assoc-in [:gpr 1] 256)
      (cms-put 256 (concat (.getBytes "STATE   TEST    " "Cp037") (repeat 8 255)))))


(defn ^{:static true :edit "2026-12-20"} cms-call
  "Runs a CMS-SVC and delivers the logged call."
  [cpu n] (:last-svc (vm/execute cpu (p/parse-line (str "SVC " n)))))


(deftest ^{:doc "Inspect CMS service linkage and preserved CPU state."} cms-linkage
  (let [cpu (cms-base) before (psw/snapshot cpu)
        result (vm/run (p/parse-source "SVC 202") {:cpu cpu})]
    (is (= ["STATE" "TEST"] (get-in result [:last-svc :args :tokens])))
    (is (= :vm-cms (get-in result [:last-svc :profile])))
    (is (= before (psw/snapshot result)))
    (is (= (:gpr cpu) (:gpr result)))
    (is (= (:memory cpu) (:memory result)))
    (is (= :opaque (:status (cms-call cpu 204))))
    (is (= :unmapped (:status (cms-call cpu 99))))
    (is (= [:DYNALLOC] (:names (cms-call (vm/initial-state) 99))))
    (is (= 256 (count cms/jump-table)))
    (is (= :subcom (get-in (cms-call (assoc-in cpu [:gpr 1] 0x02000100) 202) [:args :kind])))
    (is (thrown? Exception (cms-call (assoc cpu :strict-svc? true) 202)))
    (is (thrown? Exception (cms-call (assoc cpu :cms-scan-limit 2) 202)))
    (is (thrown? Exception (cms-call (assoc-in cpu [:gpr 1] 511) 202)))
    (is (thrown? Exception (cms-call (assoc-in cpu [:gpr 1] 0x06000100) 202)))
    (is (thrown? Exception (cms-call (assoc cpu :locations [16777216]) 202)))
    (is (= 7 (get-in (cms-call (svc/install cpu 202 (fn [c _] (assoc-in c [:last-svc :custom] 7))) 202) [:custom])))))


(deftest ^{:doc "Decode the extended CMS parameter frame."} cms-extended-frame
  (let [cpu (-> (cms-base) (assoc-in [:gpr 1] 0x0b000100) (assoc-in [:gpr 0] 32)
                (cms-put 32 [0 0 1 0 0 0 1 8 0 0 1 12])
                (assoc-in [:gpr 13] 96) (cms-put 192 [11 7 0 0 0xf0])
                (assoc-in [:gpr 2] 400))
        entry (cms/program-entry cpu)]
    (is (= "TEST" (get-in (cms-call cpu 202) [:args :eplist :arguments])))
    (is (= "TEST" (get-in entry [:eplist :arguments])))
    (is (= [400 31 true 7] (mapv entry [:scblock :caller-amode :cmscall? :useuflg])))
    (is (thrown? Exception (cms-call (cms-put cpu 43 [1]) 202)))
    (is (nil? (:scblock (cms/program-entry (cms-put cpu 196 [128])))))))


(deftest ^{:doc "Check OS-style input to the CMS service decoder."} cms-os-input
  (let [cpu (-> (cms-base) (assoc-in [:gpr 0] 1) (assoc-in [:gpr 1] 16)
                (cms-put 16 [0 0 0 42]))]
    (is (= 42 (get-in (cms-call cpu 1) [:args :ecbs 0 :value])))
    (is (= 42 (get-in (cms-call cpu 2) [:args :old-value])))
    (is (= :freemain (get-in (cms-call cpu 10) [:args :operation])))
    (is (= {:operation :getmain :subpool 4 :length 64}
           (:args (cms-call (-> cpu (assoc-in [:gpr 0] 0x04000040) (assoc-in [:gpr 1] -1)) 10))))
    (is (= "STATE   " (get-in (cms-call (assoc-in cpu [:gpr 0] 256) 9) [:args :name])))
    (doseq [n (keys cms/profiles)] (is (:stub? (cms-call (cms-base) n))))))


(deftest ^{:doc "Inspect registers and memory after machine operations."} machine-effects
  (let [run (fn [lines bytes] (vm/run (mapv p/parse-line lines) {:cpu {:memory (vec bytes)}}))
        cpu (run ["LHI 1,4" "LHI 2,0" "AR 2,1" "BCT 1,8" "MHI 2,3" "SLL 2,1"
                  "STM 1,2,0" "LM 3,4,0" "CVD 4,8" "CVB 5,8" "STH 5,16" "IC 6,17"] (repeat 32 0))]
    (is (= [0 60 0 60 60 60] (subvec (:gpr cpu) 1 7)))
    (is (= [6 12] (subvec (:memory cpu) 14 16)))
    (is (= [1 1 1 1 1] (:memory (run ["MVC 1(4,0),0"] [1 0 0 0 0]))))
    (is (= [0x12 0x3c 0xf1 0xf2 0xc3]
           (subvec (:memory (run ["PACK 3(2,0),0(3,0)" "UNPK 5(3,0),3(2,0)"] [241 242 195 0 0 0 0 0])) 3)))
    (is (== 6.0 (get-in (run ["LHI 1,3" "CDFBR 2,1" "ADR 2,2" "STD 2,0" "LD 4,0"] (repeat 8 0)) [:fpr 4])))
    (let [c (run ["EDMK 0(4,0),4(0)"] [64 32 32 32 18 60])]
      (is (= [64 241 242 243 18 60] (:memory c)))
      (is (= 1 (get-in c [:gpr 1])))
      (is (= 2 (:cc @(:psw c)))))
    (is (thrown? clojure.lang.ExceptionInfo (run ["SSCH 0(0)"] (repeat 8 0))))
    (let [seen (atom false)]
      (is (thrown-with-msg? Exception #"Privileged operation"
             (vm/run [(p/parse-line "SSCH 0(0)")]
                     {:cpu {:machine-handler (fn [c _] (reset! seen true) c)}})))
      (is (false? @seen)))
    (is (= :SSCH (:seen (vm/run [(p/parse-line "SSCH 0(0)")]
                              {:cpu {:operator-check (constantly true) :machine-handler (fn [c ir] (assoc c :seen (first ir)))}}))))))


(deftest ^{:doc "Compare exact hexadecimal floating-point execution results."} hfp-exact
  (let [run (fn [ops mem] (vm/run (mapv p/parse-line ops) {:cpu {:memory mem}}))
        c (run ["LD 0,0" "SD 0,8" "STD 0,16"]
               [65 32 0 0 0 0 0 1 65 32 0 0 0 0 0 0 0 0 0 0 0 0 0 0])]
    (is (= [52 16 0 0 0 0 0 0] (subvec (:memory c) 16)))
    (is (= 2 (:cc @(:psw c))))
    (is (= [64 85 85 85 85 85 85 85]
           (subvec (:memory (run ["LD 2,0" "DD 2,8" "STD 2,0"]
                                [65 16 0 0 0 0 0 0 65 48 0 0 0 0 0 0])) 0 8)))))
