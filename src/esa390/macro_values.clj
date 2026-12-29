;; Conditional assembly values, string expressions and parameter substitution.
;; MACRO-828.md
(ns esa390.macro-values
  (:require [clojure.string :as s] [esa390.directives :refer [check split-fields]]
            [esa390.expressions :as expr] [esa390.conditions :as conds]))


(defn ^{:static true :edit "2026-12-29"} fields
  "Split arguments without destroying quoted commas, empty parameters or sublists."
  [x] (if (s/blank? x) [] (split-fields x)))


(defn ^{:static true :edit "2026-12-29"} elements
  "Parse a parenthesized sublist as positional parameters."
  [v] (if (and (s/starts-with? v "(") (s/ends-with? v ")"))
        (fields (subs v 1 (dec (count v)))) (if (= "" v) [] [v])))


(defn ^{:static true :edit "2026-12-29"} absolute
  "Interpret numeric self-defining terms before evaluating arithmetic."
  [text]
  (expr/absolute
    (-> text
        (s/replace #"(?i)\bB'([01]+)'" (fn [[_ b]] (str (Long/parseLong b 2))))
        (s/replace #"(?i)\bC'([^']{1,4})'" (fn [[_ c]] (str (reduce #(bit-or (bit-shift-left %1 8) (bit-and %2 255)) 0 (.getBytes c "Cp037"))))))))


(defn ^{:static true :edit "2026-12-29"} close-index
  "Locate a matching parenthesis outside quoted text."
  [x start]
  (loop [i (inc start) d 1 q false]
    (check (< i (count x)) "Missing closing parenthesis" x)
    (let [c (nth x i)]
      (cond (= c \') (recur (inc i) d (not q))
            q (recur (inc i) d q)
            (= c \() (recur (inc i) (inc d) q)
            (= c \)) (if (= d 1) i (recur (inc i) (dec d) q))
            :else (recur (inc i) d q)))))


(defn ^{:static true :edit "2026-12-29"} slice
  "Select one-based character ranges. An asterisk requests the remaining text."
  [v spec]
  (let [[pos length :as terms] (fields spec)
        i (dec (absolute pos)) n (if (= "*" length) (- (count v) i) (absolute length))]
    (check (and (= 2 (count terms)) (<= 0 i (count v)) (<= 0 n)) "Invalid substring" spec)
    (subs v i (min (count v) (+ i n)))))


(defn ^{:static true :edit "2026-12-29"} lookup-value
  "Resolve local and global arrays, positional sublists and macro attributes."
  [ctx key indexes attribute]
  (let [{:keys [locals globals declared params]} ctx
        table (if (contains? @declared key) @globals @locals)
        entry (if (= key "&SYSECT") @(:section ctx) (get table key))
        _ (check (some? entry) "Undefined macro variable" key)
        value (if (map? entry)
                (let [idx (first indexes)]
                  (check (or (and (nil? idx) (= attribute "N"))
                             (and (= 1 (count indexes)) (<= 1 idx (:limit entry)))) "Array bounds" key)
                  (get entry idx (:initial entry)))
                (reduce (fn [x i] (if (zero? i) (get @locals "&SYSLABEL" "")
                                      (get (elements x) (dec i) ""))) entry indexes))]
    (case attribute
      "K" (str (count value))
      "N" (str (if (map? entry) (:high entry 0) (count (elements value))))
      "T" (str "'" (cond (empty? value) "O" (re-matches #"[+-]?\d+" value) "N"
                           (s/starts-with? value "'") "C" :else "U") "'")
      "D" (if (contains? @(:defined ctx) (s/upper-case value)) "1" "0")
      value)))


(defn ^{:static true :edit "2026-12-29"} subst
  "Expand variable symbols, attributes and subscript expressions. Protect inserted quotes in expressions."
  ([ctx text] (subst ctx text false))
  ([ctx text expression?]
   (if-not (s/includes? text "&") text
     (let [m (re-matcher (if expression? #"(?i)&&|(?:([KNTD])')?(&[A-Z@#$][A-Z0-9@#$_]*)"
                                         #"(?i)&&|()(&[A-Z@#$][A-Z0-9@#$_]*)") text)
           out (StringBuilder.)]
       (loop [p 0 q false]
         (if-not (.find m p)
           (str out (subs text p))
           (let [prefix (subs text p (.start m))
                 quoted (if (odd? (count (filter #{\'} prefix))) (not q) q)
                 k (some-> (.group m 2) s/upper-case)
                 attr (when expression? (some-> (.group m 1) s/upper-case))
                 end (.end m)
                 array? (and k (= \( (get text end))
                             (or (map? (get @(:locals ctx) k)) (map? (get @(:globals ctx) k))
                                 ((:params ctx) k)))
                 stop (if array? (inc (close-index text end)) end)
                 idx (when array? (mapv #(absolute (subst ctx %)) (fields (subs text (inc end) (dec stop)))))
                 val (if k (lookup-value ctx k idx attr) "&")
                 val (if (and expression? quoted) (s/replace val "'" "''") val)]
             (.append out prefix)
             (.append out ^String val)
             (check (< (.length out) 1048576) "Macro line limit" k)
             (recur (if (and k (= \. (get text stop))) (inc stop) stop) quoted))))))))


(defn ^{:static true :edit "2026-12-29"} quoted
  "Render an assembly string literal."
  [x] (str "'" (s/replace x "'" "''") "'"))


(defn ^{:static true :edit "2026-12-29"} text-terms
  "Evaluate substrings and common character functions within conditional expressions."
  [text]
  (let [x (s/replace text #"'((?:[^']|'')*)'\(([^()]*,[^()]*)\)"
                     (fn [[_ value spec]] (quoted (slice (s/replace value "''" "'") spec))))]
    (s/replace x #"(?i)\b(UPPER|LOWER|DOUBLE|DEQUOTE|DCLEN|D2X|D2B|X2D|B2D|C2X|X2C|SIGNED|C2D|D2C|C2B|B2C|X2B|B2X|ISBIN|ISHEX|ISDEC|ISSYM|BYTE)\s*\(('(?:[^']|'')*'|[+-]?[0-9]+)\)"
      (fn [[_ op arg]]
        (let [v (if (s/starts-with? arg "'") (s/replace (subs arg 1 (dec (count arg))) "''" "'") arg)]
          (case (s/upper-case op)
            "UPPER" (quoted (s/upper-case v))
            "LOWER" (quoted (s/lower-case v))
            "DOUBLE" (quoted (s/replace (s/replace v "'" "''") "&" "&&"))
            "DEQUOTE" (quoted (s/replace v #"^'|'$" ""))
            "DCLEN" (str (count v))
            "BYTE" (quoted (String. (byte-array [(unchecked-byte (Long/parseLong v))]) "Cp037"))
            "C2D" (str (unchecked-int (reduce #(bit-or (bit-shift-left %1 8) (bit-and %2 255)) 0 (.getBytes v "Cp037"))))
            "D2C" (quoted (String. (.array (.putInt (java.nio.ByteBuffer/allocate 4) (Integer/parseInt v))) "Cp037"))
            "C2B" (quoted (apply str (map #(s/replace (format "%8s" (Integer/toBinaryString (bit-and 255 %))) " " "0") (.getBytes v "Cp037"))))
            "X2B" (quoted (apply str (map #(s/replace (format "%4s" (Integer/toBinaryString (Integer/parseInt (str %) 16))) " " "0") v)))
            ("B2X" "B2C")
            (let [step (if (= "B2C" (s/upper-case op)) 8 4)
                  padded (str (apply str (repeat (mod (- (count v)) step) "0")) v)
                  ns (map #(Integer/parseInt (apply str %) 2) (partition step padded))]
              (quoted (if (= step 4) (apply str (map #(format "%X" %) ns))
                        (String. (byte-array (map unchecked-byte ns)) "Cp037"))))
            "ISBIN" (if (re-matches #"[01]+" v) "1" "0")
            "ISHEX" (if (re-matches #"(?i)[0-9A-F]+" v) "1" "0")
            "ISDEC" (if (re-matches #"[0-9]+" v) "1" "0")
            "ISSYM" (if (re-matches #"(?i)[A-Z@$#][A-Z0-9@$#_]*" v) "1" "0")
            "SIGNED" (quoted (str (Long/parseLong v)))
            "D2X" (quoted (format "%08X" (Integer/parseInt v)))
            "D2B" (quoted (s/replace (format "%32s" (Integer/toBinaryString (Integer/parseInt v))) " " "0"))
            "X2D" (str (unchecked-int (Long/parseLong v 16)))
            "B2D" (str (unchecked-int (Long/parseLong v 2)))
            "C2X" (quoted (.formatHex (.withUpperCase (java.util.HexFormat/of)) (.getBytes v "Cp037")))
            "X2C" (quoted (String. (.parseHex (java.util.HexFormat/of) ^String v) "Cp037"))))))))


(defn ^{:static true :edit "2026-12-29"} character
  "Concatenate and duplicate quoted SETC terms after symbolic substitution."
  [text]
  (let [m (re-matcher #"\s*\.?\s*(?:\(([^()]*)\))?'((?:[^']|'')*)'" text)]
    (loop [p 0 out ""]
      (if (= p (count text)) out
        (do (check (and (.find m p) (= p (.start m))) "Invalid SETC term" text)
            (let [n (if-let [e (.group m 1)] (absolute e) 1)
                  v (s/replace (.group m 2) "''" "'")]
              (check (and (<= 0 n 65535) (<= (+ (count out) (* n (count v))) 65535)) "SETC size" n)
              (recur (.end m) (str out (.repeat ^String v (int n))))))))))


(defn ^{:static true :edit "2026-12-29"} evaluate
  "Compute the requested SET value with a numeric boolean representation."
  [ctx kind raw]
  (let [x (text-terms (subst ctx raw true))
        x (s/replace x #"(?i)'((?:[^']|'')*)'\s+(INDEX|FIND)\s+'((?:[^']|'')*)'"
            (fn [[_ source op pattern]]
              (str (inc (if (= "INDEX" (s/upper-case op)) (.indexOf ^String source ^String pattern)
                          (or (first (keep-indexed (fn [i c] (when ((set pattern) c) i)) source)) -1))))))]
    (case kind "A" (str (absolute x)) "B" (if (conds/test-value x) "1" "0")
          "C" (if (re-matches #"(?i)&[A-Z@#$][A-Z0-9@#$_]*(?:\(.*\))?" raw) x (character x)))))
