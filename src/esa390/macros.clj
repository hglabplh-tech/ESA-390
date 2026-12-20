;; macros.clj — Makroparameter und Textersetzung.
;; MAINTENANCE.md
(ns esa390.macros
  (:require [esa390.conditions :as conds] [esa390.expressions :as expr] [clojure.string :as s] [esa390.directives :as d]))


(defn- ^{:static true :edit "2026-12-20"} words
  "Tokenisiert die Makrozeile."
  [line] (s/split (s/trim line) #"\s+" 3))


(defn- ^{:static true :edit "2026-12-20"} fields
  "Trennt die Felder des Makroaufrufs."
  [x] (if (s/blank? x) [] (d/split-fields x)))


(defn- ^{:static true :edit "2026-12-20"} subst
  "Ersetzt formale Parameter durch aktuelle Werte."
  [env line]
  (s/replace line #"(?i)&[A-Z@#$][A-Z0-9@#$]*\.?"
             #(let [k (s/upper-case (s/replace % #"\.$" ""))]
                (or (get env k) (throw (ex-info "Makrovariable fehlt" {:name k}))))))


(defn- ^{:static true :edit "2026-12-20"} prototype
  "Liest den Makroprototyp."
  [header body]
  (let [[a b c] (words header) labelled (s/starts-with? a "&")
        params (fields (if labelled c (second (s/split (s/trim header) #"\s+" 2))))]
    [(s/upper-case (if labelled b a))
     {:label (when labelled (s/upper-case a)) :body body
      :params (mapv #(let [[k v] (s/split % #"=" 2)] [(s/upper-case k) v]) params)}]))


(defn- ^{:static true :edit "2026-12-20"} arguments
  "Ordnet Positions- und Schlüsselparameter zu."
  [params args]
  (let [positional (map first (filter #(nil? (second %)) params))]
    (loop [env (into {} params) keys positional [x & xs] args]
      (if-not x (update-vals env #(or % ""))
        (let [[a v] (s/split x #"=" 2)
              k (if v (str "&" (s/upper-case a)) (first keys))]
          (d/check (contains? env k) "Unbekannter Makroparameter" x)
          (recur (assoc env k (or v a)) (if v keys (next keys)) xs))))))


(defn- ^{:static true :edit "2026-12-20"} body-lines
  "Ermittelt die zu expandierenden Rumpfzeilen."
  [body initial globals]
  (let [targets (into {} (keep-indexed (fn [i x] (let [a (first (words x))]
                                                   (when (s/starts-with? a ".") [(s/upper-case a) i]))) body))]
    (loop [pc 0 env initial out [] budget 10000]
      (d/check (pos? budget) "Makro-Schrittgrenze" pc)
      (if (>= pc (count body)) out
        (let [line (nth body pc) [a b c] (words line)
              seq? (s/starts-with? a ".")
              raw (if seq? (second (s/split (s/trim line) #"\s+" 2)) line)
              [op arg] (s/split (s/trim raw) #"\s+" 2)
              op (s/upper-case op)
              set-op (s/upper-case (or b ""))
              jump (fn [x] (or (targets (s/upper-case x)) (throw (ex-info "Sprungziel fehlt" {:target x}))))
              [next-pc bindings result]
              (cond
                (= op "MEXIT") [(count body) env out]
                (= op "ANOP") [(inc pc) env out]
                (= op "AGO") [(conds/branch (subst env arg) jump (inc pc)) env out]
                (= op "AIF")
                (let [[_ expression dest] (re-matches #"\((.*)\)\s*(\.\w+)" (subst env arg))]
                  (d/check dest "Invalid AIF" arg)
                  [(if (conds/test-value expression) (jump dest) (inc pc)) env out])
                (#{"GBLA" "GBLB" "GBLC"} op)
                (let [ks (mapv s/upper-case (fields arg))
                      values (merge (zipmap ks (repeat (if (= op "GBLC") "" "0")))
                                    (select-keys @globals ks))]
                  (swap! globals merge values)
                  [(inc pc) (merge env values) out])
                (#{"LCLA" "LCLB" "LCLC"} op)
                [(inc pc) (merge env (zipmap (map s/upper-case (fields arg)) (repeat (if (= op "LCLC") "" "0")))) out]
                (#{"SETA" "SETB" "SETC"} set-op)
                (let [v (subst env c)
                      value (case set-op
                              "SETC" (s/replace v #"^'|'$" "")
                              "SETB" (if (conds/test-value v) "1" "0")
                              "SETA" (str (expr/absolute v)))]
                  (when (contains? @globals (s/upper-case a))
                    (swap! globals assoc (s/upper-case a) value))
                  [(inc pc) (assoc env (s/upper-case a) value) out])
                :else [(inc pc) env (conj out (subst env raw))])]
          (recur next-pc bindings result (dec budget)))))))


(defn ^{:static true :edit "2026-12-20"} expand
  "Ersetzt Makroaufrufe vor der Assemblierung."
  [source copies]
  (let [globals (atom {})]
   (loop [[line & more] (s/split-lines source) defs {} out [] budget 10000]
    (d/check (pos? budget) "Zu viele Makroaufrufe" budget)
    (if-not line (s/join "\n" out)
      (let [[a b c] (words line) op (s/upper-case a)
            labelled (and b (not (defs op)) (defs (s/upper-case b)))
            macro (or (defs op) labelled)]
        (cond
          (re-find #"^\s*(?:$|[;*])" line) (recur more defs out budget)
          (= op "MACRO")
          (let [[parts tail] (split-with #(not= "MEND" (s/upper-case (first (words %)))) more)]
            (d/check (and (seq parts) (seq tail)) "MEND oder Prototyp fehlt" line)
            (recur (rest tail) (conj defs (prototype (first parts) (vec (remove #(re-find #"^\s*($|[;*])" %) (rest parts))))) out budget))
          (and (= op "COPY") (get copies (s/upper-case b)))
          (recur (concat (s/split-lines (get copies (s/upper-case b))) more) defs out (dec budget))
          macro
          (let [args (fields (if labelled c (second (s/split (s/trim line) #"\s+" 2))))
                env (assoc (arguments (:params macro) args)
                           "&SYSNDX" (format "%04d" (- 10001 budget))
                           "&SYSLIST" (s/join "," args)
                           "&SYSMAC" (if labelled (s/upper-case b) op))
                _ (d/check (or (not labelled) (:label macro)) "Makro akzeptiert kein Label" line)
                env (cond-> env (:label macro) (assoc (:label macro) (if labelled a "")))]
            (recur (concat (body-lines (:body macro) env globals) more) defs out (dec budget)))
          :else (recur more defs (conj out line) budget)))))))
