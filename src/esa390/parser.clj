;; parser.clj — Decomposition of assembler lines.
;; MAINTENANCE.md
(ns esa390.parser
  (:require [esa390.directives :as dir] [clojure.string :as str]
            [esa390.formats :as f]
            [esa390.opcodes :as op]))


(def ^{:static true :edit "2026-12-20"} aliases
  "Defines aliases for assembly line breakdown."
  {
   :B [:BC 15]
   :BE [:BC 8]
   :BER [:BCR 8]
   :BH [:BC 2]
   :BHE [:BC 10]
   :BHER [:BCR 10]
   :BHR [:BCR 2]
   :BL [:BC 4]
   :BLE [:BC 12]
   :BLER [:BCR 12]
   :BLH [:BC 6]
   :BLHR [:BCR 6]
   :BLR [:BCR 4]
   :BM [:BC 4]
   :BMR [:BCR 4]
   :BNE [:BC 7]
   :BNER [:BCR 7]
   :BNH [:BC 13]
   :BNHE [:BC 4]
   :BNHER [:BCR 4]
   :BNHR [:BCR 13]
   :BNL [:BC 11]
   :BNLE [:BC 2]
   :BNLER [:BCR 2]
   :BNLH [:BC 9]
   :BNLHR [:BCR 9]
   :BNLR [:BCR 11]
   :BNM [:BC 11]
   :BNMR [:BCR 11]
   :BNO [:BC 14]
   :BNOR [:BCR 14]
   :BNP [:BC 13]
   :BNPR [:BCR 13]
   :BNZ [:BC 7]
   :BNZR [:BCR 7]
   :BO [:BC 1]
   :BOR [:BCR 1]
   :BP [:BC 2]
   :BPR [:BCR 2]
   :BR [:BCR 15]
   :BZ [:BC 8]
   :BZR [:BCR 8]
   :J [:BRC 15]
   :JAS [:BRAS]
   :JC [:BRC]
   :JCT [:BRCT]
   :JE [:BRC 8]
   :JH [:BRC 2]
   :JHE [:BRC 10]
   :JL [:BRC 4]
   :JLE [:BRC 12]
   :JLH [:BRC 6]
   :JM [:BRC 4]
   :JNE [:BRC 7]
   :JNH [:BRC 13]
   :JNHE [:BRC 4]
   :JNL [:BRC 11]
   :JNLE [:BRC 2]
   :JNLH [:BRC 9]
   :JNM [:BRC 11]
   :JNO [:BRC 14]
   :JNOP [:BRC 0]
   :JNP [:BRC 13]
   :JNZ [:BRC 7]
   :JO [:BRC 1]
   :JP [:BRC 2]
   :JXH [:BRXH]
   :JXLE [:BRXLE]
   :JZ [:BRC 8]
   :NOP [:BC 0]
   :NOPR [:BCR 0]})


(defn- ^{:static true :edit "2026-12-20"} number
  "Read the numerical operand."
  [s]
  (cond
    (re-matches #"C'.'" s) (bit-and 255 (first (.getBytes (subs s 2 3) (esa390.CodePage/name))))
    (re-matches #"B'[01]+'" s) (Long/parseLong (subs s 2 (dec (count s))) 2)
    (re-matches #"X'[0-9A-F]+'" s) (Long/parseLong (subs s 2 (dec (count s))) 16)
    (re-matches #"0X[0-9A-F]+" s) (Long/parseLong (subs s 2) 16)
    (re-matches #"[0-9]+[-+][0-9]+" s)
    (let [[_ a op b] (re-matches #"(\d+)([-+])(\d+)" s)]
      ((if (= op "+") + -) (parse-long a) (parse-long b)))
    (re-matches #"[+-]?[0-9]+" s) (Long/parseLong s)
    :else (throw (ex-info "Zahl erwartet" {:token s}))))


(defn- ^{:static true :edit "2026-12-20"} scalar
  "Interprets a single operand value."
  [k s]
  (cond
    (and (= k :r) (re-matches #"R[0-9]+" s)) (number (subs s 1))
    (and (#{:rel16 :rel32} k) (str/starts-with? s "*"))
    (let [n (if (= s "*") 0
                (if (re-matches #"\*[+-].+" s)
                  (* (if (= \- (second s)) -1 1) (number (subs s 2)))
                  (throw (ex-info "Relatives Ziel erwartet" {:token s}))))]
      (when (odd? n) (throw (ex-info "Ungerader Sprungabstand" {:bytes n})))
      (quot n 2))
    :else (number s)))


(defn- ^{:static true :edit "2026-12-20"} address
  "Decomposes the memory addressing."
  [kind s]
  (let [[_ disp inner] (re-matches #"([^(),]+)(?:\(([^()]*)\))?" s)
        xs (when inner (mapv str/trim (str/split inner #"," -1)))
        [a b] xs
        fields (case kind
                 :db (case (count xs) 0 ["0"] 1 [a] nil)
                 :dxb (case (count xs) 0 ["0" "0"] 1 ["0" a]
                            2 [(if (empty? a) "0" a) b] nil)
                 (:dl4b :dl8b :drb) (case (count xs) 1 [a "0"] 2 [a b] nil))]
    (when-not (and disp fields)
      (throw (ex-info "Ungültige Speicherangabe" {:kind kind :token s})))
    (mapv scalar (f/parts kind) (into [(str/trim disp)] fields))))


(defn- ^{:static true :edit "2026-12-20"} machine-line
  "A free HLASM line -> [Mnemonic Format Opcode & Operands]."
  [line]
  (let [s (-> line (str/replace #";.*$" "") str/trim str/upper-case)
        [name args] (str/split s #"\s+" 2)
        [m mask] (get aliases (keyword name) [(keyword name)])
        fmt (f/formats m)
        ks (f/columns fmt)
        tokens (if args (dir/split-fields args) [])
        ts (if mask (into [(str mask)] tokens) tokens)]
    (when-not fmt (throw (ex-info "Unbekannter Befehl" {:line line})))
    (when-not (= (count ks) (count ts))
      (throw (ex-info "Falsche Operandenzahl" {:line line :expected ks})))
    (with-meta
      (into [m fmt (op/opcodes m)]
          (f/operands fmt (mapv (fn [k x] (if (f/parts k) (address k x) (scalar k x)))
                                ks ts)))
      {:mnemonic (keyword name)})))


(defn- ^{:static true :edit "2026-12-20"} op-key
  "Normalizes the command word to the instruction catalog key."
  [x] (when x (keyword (str/upper-case x))))


(defn- ^{:static true :edit "2026-12-20"} known?
  "Check the Mnemonic against the command catalog."
  [m] (or (dir/directives m) (op/opcodes m) (aliases m)))


(defn ^{:static true :edit "2026-12-20"} parse-line
  "Transfers a command line to the intermediate representation."
  [line]
  (let [s (str/trim line)
        [a b c] (str/split s #"\s+" 3)
        labelled (and b (not (and (nil? c) (known? (op-key a)) (= :END (op-key b)))) (known? (op-key b))
                      (or (and c (#{"END" "COM" "PUNCH" "ENTRY"} (str/upper-case a)) (not (str/starts-with? line " "))) (not (known? (op-key a))) (and (not (dir/directives (op-key a))) (dir/directives (op-key b)))))
        label (when labelled (op-key a))
        op (op-key (if labelled b a))
        args (if labelled c (second (str/split s #"\s+" 2)))]
    (if (dir/directives op)
      (dir/parse label op args)
      (let [ir (machine-line (if labelled (str b " " c) s))]
        (if label (vary-meta ir assoc :label label) ir)))))


(defn ^{:static true :edit "2026-12-20"} source-row
  "Determines label, operation and operands of a source line."
  [line]
  (let [s (str/trim line)
        [a b c] (str/split s #"\s+" 3)
        labelled (and b (not (and (nil? c) (known? (op-key a)) (= :END (op-key b)))) (known? (op-key b))
                      (or (and c (#{"END" "COM" "PUNCH" "ENTRY"} (str/upper-case a)) (not (str/starts-with? line " "))) (not (known? (op-key a))) (and (not (dir/directives (op-key a))) (dir/directives (op-key b)))))
        op (op-key (if labelled b a))
        args (if labelled c (second (str/split s #"\s+" 2)))]
    (if (or (dir/directives op) (not (known? op)) (nil? args))
      (parse-line line)
      (let [tokens (dir/split-fields args)]
        (if (some #(str/starts-with? % "=") tokens)
          {:op op :label (when labelled (op-key a)) :operands tokens}
          (try (parse-line line)
               (catch clojure.lang.ExceptionInfo err
                 (if (some #(re-find #"(?i)[A-Z@#$*]" %) tokens)
                   {:op op :label (when labelled (op-key a)) :operands tokens}
                   (throw err)))))))))


(defn ^{:static true :edit "2026-12-20"} parse-source
  "Forms the sequence of analyzed source lines."
  [source]
  (->> (str/split-lines source)
       (remove #(re-find #"^\s*(?:$|[;*])" %))
       (mapv source-row)))
