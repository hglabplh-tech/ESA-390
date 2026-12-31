;; parse.clj — REXX templates and variable assignment.
;; MAINTENANCE.md
(ns esa390.rexx.parse
  (:require [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} quoted?
  "Recognizes a sign constant."
  [x] (#{\' \"} (first x)))


(defn ^{:static true :edit "2026-12-20"} unquote-text
  "Remove the outer quotes."
  [x]
  (let [q (str (first x))] (s/replace (subs x 1 (dec (count x))) (str q q) q)))


(defn ^{:static true :edit "2026-12-24"} decode-bytes
  "Preserve the distinction between EBCDIC NEL (15) and LF (25) on Java runtimes."
  [^bytes data]
  (let [chars (.toCharArray (String. data (esa390.CodePage/name)))]
    (dotimes [i (alength data)] (when (= 21 (aget data i)) (aset-char chars i (char 133))))
    (String. chars)))


(defn ^{:static true :edit "2026-12-24"} encode-bytes
  "Encode NEL and LF reversibly, including values from bit functions."
  [^String text]
  (let [data (.getBytes text (esa390.CodePage/name))]
    (when (= (alength data) (.length text))
      (dotimes [i (alength data)]
        (case (int (.charAt text i)) 133 (aset-byte data i (byte 21)) 10 (aset-byte data i (byte 37)) nil)))
    data))


(defn- ^{:static true :edit "2026-12-20"} byte-literal
  "Decodes X and B constants before expression evaluation and PARSE in the CMS character set."
  [text]
  (let [binary? (#{\b \B} (last text))
        digits (s/replace (unquote-text (subs text 0 (dec (count text)))) " " "")
        width (if binary? 8 2)
        padded (str (apply str (repeat (mod (- (count digits)) width) "0")) digits)
        data (byte-array (map #(unchecked-byte (Integer/parseInt (apply str %) (if binary? 2 16)))
                              (partition width padded)))]
    (str "'" (s/replace (decode-bytes data) "'" "''") "'")))


(defn ^{:static true :edit "2026-12-20"} tokens
  "Keeps distances for direct chaining and disconnects operators after the longest hit."
  [line]
  (let [m (re-matcher #"(?:'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\")(?:[xXbB](?![A-Za-z0-9_.]))?|[A-Za-z0-9_@$#.!?]+|\*\*|&&|\|\||[\\^~¬](?:==|<<|>>|[=<>])?|==|<>|><|>>=?|<<=?|>=|<=|//|\S" line)
        term? #(and % (or (quoted? %) (re-matches #"[A-Z0-9_@$#.!?]+" %)))]
    (loop [end 0 out []]
      (if (.find m)
        (let [raw (.group m)
              x (cond (quoted? raw) (do (check (> (count raw) 1) "Unclosed quote")
                                        (if (= (first raw) (last raw)) raw (byte-literal raw)))
                      (#{\^ \~ \¬} (first raw)) (str "\\" (subs raw 1))
                      :else (s/upper-case raw))
              prev (peek out)
              glue (and (= end (.start m))
                        (or (and (or (term? prev) (= prev ")")) (term? x))
                            (and (or (quoted? prev) (= prev ")")) (= x "("))))]
          (if (and glue (#{"FIELD." "MODIFIED."} prev) (quoted? x)
                   (re-matches #"(?i)[A-Z][A-Z0-9_]{0,30}" (unquote-text x)))
            (recur (.end m) (conj (pop out) (str prev "'" (s/upper-case (unquote-text x)) "'")))
            (recur (.end m) (cond-> out glue (conj "||") true (conj x)))))
        out))))


(defn ^{:static true :edit "2026-12-20"} variable?
  "Check the variable name."
  [v] (and v (re-matches #"[A-Z_@$#!?][A-Z0-9_@$#!?.]*" v)))


(defn ^{:static true :edit "2026-12-20"} resolve-name
  "Dissolves compound names and stem indices."
  [vars id]
  (let [[base & tail] (s/split id #"\." -1)]
    (if tail (str base "." (s/join "." (map #(get @vars % %) tail))) id)))


(defn ^{:static true :edit "2026-12-20"} value
  "Read the variable value."
  [vars id]
  (let [key (resolve-name vars id) i (.indexOf key ".")]
    (get @vars key (if (neg? i) key (get @vars (subs key 0 (inc i)) key)))))


(defn ^{:static true :edit "2026-12-20"} assign
  "Writes the partial result into the target variable."
  [vars id x]
  (when-not (= id ".")
    (check (variable? id) (str "Invalid variable " id))
    (let [k (resolve-name vars id)]
      (swap! vars (fn [m]
                    (let [m (if (and (s/ends-with? k ".") (= 1 (count (filter #{\.} k))))
                              (into {} (remove #(s/starts-with? (key %) k) m)) m)]
                      (if (nil? x) (dissoc m k) (assoc m k (str x)))))))))


(defn- ^{:static true :edit "2026-12-20"} distribute
  "Distribute a piece of text to the goals."
  [vars text targets]
  (loop [v text ts (seq targets)]
    (when ts
      (if (next ts)
        (let [[_ word remain] (re-matches #"(?s) *([^ ]*)(?: (.*))?" v)]
          (assign vars (first ts) word) (recur (or remain "") (next ts)))
        (assign vars (first ts) v)))))


(defn- ^{:static true :edit "2026-12-20"} pattern-token
  "Recognizes the next pattern boundary."
  [vars ts]
  (let [[t & tail] ts sign (#{"+" "-" "="} t)
        [a b c & more :as rest] (if sign tail ts)
        paren (= "(" a)
        x (if paren (do (check (and (variable? b) (= ")" c)) "Malformed variable pattern") (value vars b)) a)
        pos? (or sign (and (not paren) (re-matches #"\d+" a)))]
    (if pos?
      [(if (#{"+" "-"} sign) :relative :absolute)
       (* (if (= sign "-") -1 1) (Integer/parseInt x)) (if paren more (next rest))]
      (do (check (or paren (quoted? a)) (str "Invalid PARSE pattern " a))
          [:literal (if paren x (unquote-text a)) (if paren more (next rest))]))))


(defn ^{:static true :edit "2026-12-20"} template!
  "Processes the template with the positions determined."
  [vars input ts caseless]
  (let [n (count input) clamp #(min n (max 0 %))]
    (loop [ts (seq ts) start 0 previous 0]
      (let [[names tail] (split-with #(or (= "." %) (variable? %)) ts)]
        (if-not (seq tail)
          (distribute vars (subs input start) names)
          (let [[mode arg more] (pattern-token vars tail)
                literal (= mode :literal)
                p (case mode
                    :literal (if (empty? arg) n (or (if caseless
                                   (first (filter #(.regionMatches ^String input true % arg 0 (count arg))
                                                  (range start (inc n))))
                                   (s/index-of input arg start)) n))
                    :absolute (clamp (dec arg))
                    :relative (clamp (+ previous arg)))
                from (if (= mode :relative) previous start)
                end (if (and (not literal) (<= p from)) n p)]
            (distribute vars (subs input from end) names)
            (recur more (if literal (clamp (+ p (count arg))) p) p)))))))


(defn ^{:static true :edit "2026-12-20"} parse!
  "Determines input source and capitalization before applying the PARSE template."
  [{:keys [vars arguments source-id pull numeric] :as ctx} evaluate tokens]
  (let [[opts rest] (split-with #{"UPPER" "LOWER" "CASELESS"} tokens)
        opts (set opts) [kind & tail] rest
        _ (check (not (and (opts "UPPER") (opts "LOWER"))) "Conflicting case options")
        [read-source ts]
        (case kind
          "ARG" [#(or (get arguments %) "") tail]
          "VAR" [(fn [i] (if (zero? i) (evaluate [(first tail)]) "")) (next tail)]
          "VALUE" (let [[expr more] (split-with #(not= "WITH" %) tail)
                        _ (check (seq more) "PARSE VALUE requires WITH") v (evaluate expr)]
                    [(fn [i] (if (zero? i) v "")) (next more)])
          ("PULL" "EXTERNAL" "LINEIN") [(fn [i] (if (zero? i) (pull (= kind "PULL")) "")) tail]
          ("SOURCE" "VERSION" "NUMERIC" "AUTHOR")
          (let [v (case kind "SOURCE" source-id "VERSION" "REXX-ESA 0.14 19 Dec 2026"
                        "NUMERIC" (if numeric (s/join " " ((juxt :digits :fuzz :form) @numeric)) "9 0 SCIENTIFIC") "AUTHOR" "ESA390")]
            [(fn [i] (if (zero? i) v "")) tail])
          (throw (ex-info "Unknown PARSE source" {:source kind})))]
    (loop [xs ts i 0]
      (let [[one more] (split-with #(not= "," %) xs)
            raw (read-source i)
            input (cond (opts "UPPER") (s/upper-case raw) (opts "LOWER") (s/lower-case raw) :else raw)]
        (template! vars input one (opts "CASELESS"))
        (when (seq more) (recur (next more) (inc i)))))))


(defn ^{:static true :edit "2026-12-21"} stem-name
  "Normalize a simple stem prefix before it can replace any result."
  [x]
  (let [id (s/upper-case (str x))]
    (check (re-matches #"[A-Z_@$#!?][A-Z0-9_@$#!?]*\.?" id) "Invalid result stem")
    (if (s/ends-with? id ".") id (str id "."))))


(defn ^{:static true :edit "2026-12-21"} collect!
  "Replace numbered lines or append to an active trap, preserving named tails."
  [vars stem lines append?]
  (let [prefix (stem-name stem)
        n (if append? (Long/parseLong (get @vars (str prefix 0) "0")) 0)]
    (when-not append?
      (swap! vars #(into {} (remove (fn [[k _]] (and (s/starts-with? k prefix)
                                                       (re-matches #"\d+" (subs k (count prefix))))) %))))
    (doseq [[i line] (map-indexed vector lines)] (assign vars (str prefix (+ n i 1)) line))
    (assign vars (str prefix 0) (+ n (count lines)))))
