;; parse.clj — REXX-Schablonen und Variablenzuweisung.
;; MAINTENANCE.md
(ns esa390.rexx.parse
  (:require [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} quoted?
  "Erkennt eine Zeichenkonstante."
  [x] (#{\' \"} (first x)))


(defn ^{:static true :edit "2026-12-20"} unquote-text
  "Entfernt die äußeren Anführungszeichen."
  [x]
  (let [q (str (first x))] (s/replace (subs x 1 (dec (count x))) (str q q) q)))


(defn ^{:static true :edit "2026-12-20"} tokens
  "Zerlegt die PARSE-Schablone."
  [line]
  (let [ts (re-seq #"'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[A-Za-z0-9_@$#.!?]+|\|\||==|<>|>=|<=|\\=|//|\S" line)]
    (mapv (fn [x] (if (quoted? x) (do (check (> (count x) 1) "Unclosed quote") x) (s/upper-case x))) ts)))


(defn ^{:static true :edit "2026-12-20"} variable?
  "Prüft den Variablennamen."
  [v] (and v (re-matches #"[A-Z_@$#!?][A-Z0-9_@$#!?.]*" v)))


(defn ^{:static true :edit "2026-12-20"} resolve-name
  "Löst zusammengesetzte Namen und Stem-Indizes auf."
  [vars id]
  (let [[base & tail] (s/split id #"\." -1)]
    (if tail (str base "." (s/join "." (map #(get @vars % %) tail))) id)))


(defn ^{:static true :edit "2026-12-20"} value
  "Liest den Variablenwert."
  [vars id]
  (let [key (resolve-name vars id) i (.indexOf key ".")]
    (get @vars key (if (neg? i) key (get @vars (subs key 0 (inc i)) key)))))


(defn ^{:static true :edit "2026-12-20"} assign
  "Schreibt das Teilresultat in die Zielvariable."
  [vars id x]
  (when-not (= id ".")
    (check (variable? id) (str "Invalid variable " id))
    (let [k (resolve-name vars id)]
      (swap! vars (fn [m]
                    (let [m (if (and (s/ends-with? k ".") (= 1 (count (filter #{\.} k))))
                              (into {} (remove #(s/starts-with? (key %) k) m)) m)]
                      (if (nil? x) (dissoc m k) (assoc m k (str x)))))))))


(defn- ^{:static true :edit "2026-12-20"} distribute
  "Verteilt ein Textstück auf die Ziele."
  [vars text targets]
  (loop [v text ts (seq targets)]
    (when ts
      (if (next ts)
        (let [[_ word remain] (re-matches #"(?s) *([^ ]*)(?: (.*))?" v)]
          (assign vars (first ts) word) (recur (or remain "") (next ts)))
        (assign vars (first ts) v)))))


(defn- ^{:static true :edit "2026-12-20"} pattern-token
  "Erkennt die nächste Mustergrenze."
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
  "Verarbeitet die Schablone mit den ermittelten Positionen."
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
  "Bestimmt Eingabequelle und Großschreibung vor Anwendung der PARSE-Schablone."
  [{:keys [vars arguments source-id pull] :as ctx} evaluate tokens]
  (let [[opts rest] (split-with #{"UPPER" "LOWER" "CASELESS"} tokens)
        opts (set opts) [kind & tail] rest
        _ (check (not (and (opts "UPPER") (opts "LOWER"))) "Conflicting case options")
        [read-source ts]
        (case kind
          "ARG" [#(get arguments % "") tail]
          "VAR" [(fn [i] (if (zero? i) (value vars (first tail)) "")) (next tail)]
          "VALUE" (let [[expr more] (split-with #(not= "WITH" %) tail)
                        _ (check (seq more) "PARSE VALUE requires WITH") v (evaluate expr)]
                    [(fn [i] (if (zero? i) v "")) (next more)])
          ("PULL" "EXTERNAL" "LINEIN") [(fn [i] (if (zero? i) (pull (= kind "PULL")) "")) tail]
          ("SOURCE" "VERSION" "NUMERIC" "AUTHOR")
          (let [v (case kind "SOURCE" source-id "VERSION" "REXX-ESA 0.14 19 Dec 2026"
                        "NUMERIC" "9 0 SCIENTIFIC" "AUTHOR" "ESA390")]
            [(fn [i] (if (zero? i) v "")) tail])
          (throw (ex-info "Unknown PARSE source" {:source kind})))]
    (loop [xs ts i 0]
      (let [[one more] (split-with #(not= "," %) xs)
            raw (read-source i)
            input (cond (opts "UPPER") (s/upper-case raw) (opts "LOWER") (s/lower-case raw) :else raw)]
        (template! vars input one (opts "CASELESS"))
        (when (seq more) (recur (next more) (inc i)))))))
