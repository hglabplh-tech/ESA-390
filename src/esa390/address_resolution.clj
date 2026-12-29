;; address_resolution.clj — Symbol resolution and base register selection.
;; MAINTENANCE.md
(ns esa390.address-resolution
  (:require [esa390.expressions :as expr] [clojure.string :as s] [esa390.parser :as p]
            [esa390.formats :as f] [esa390.directives :as d]
            [esa390.object-deck :as obj]))


(defn ^{:static true :edit "2026-12-20"} expression
  "Solve an expression in the symbol context."
  [st x]
  (let [[v m] (expr/evaluate st x)]
    (d/check (or (empty? m) (= [1] (vec (vals m)))) "Not simply relocatable" x)
    [v (first (keys m)) (keyword (re-find #"[A-Z@#$][A-Z0-9@#$_]*" (s/upper-case x)))]))


(defn- ^{:static true :edit "2026-12-20"} choose-base
  "Selects an accessible base with permissible displacement."
  [st target domain]
  (if (nil? domain) [target 0]
    (or (first (sort-by (fn [[disp reg]] [disp (- reg)])
                        (for [[r base] (:bases st)
                              :let [off (- target base)]
                              :when (and (pos? r) (= domain (get-in st [:base-domains r]))
                                         (<= 0 off 4095))] [off r])))
        (throw (ex-info "Keine passende USING-Basis" {:target target :domain domain})))))


(defn- ^{:static true :edit "2026-12-20"} operand
  "Puts symbol values into an operand."
  [st kind x]
  (let [x (s/replace x #"(?i)\bL'([A-Z@#$][A-Z0-9@#$_]*)"
                     (fn [[_ sym]] (str (or (get-in st [:lengths (keyword (s/upper-case sym))])
                                           (throw (ex-info "Unknown length" {:symbol sym}))))))
        ;; Resolve absolute EQU fields inside addresses before scalar parsing.
        x (if-let [[_ prefix fields] (and (f/parts kind) (re-matches #"([^()]+)\(([^()]*)\)" x))]
            (str prefix "("
                 (s/join "," (for [field (s/split fields #"," -1)
                                   :let [token (s/trim field) k (keyword (s/upper-case token))]]
                               (if (re-matches #"[A-Z@#$][A-Z0-9@#$_]*[-+].+" token)
                                 (str (first (expression st token)))
                                 (if (and (contains? (:symbols st) k) (nil? (get-in st [:domains k])))
                                 (str (get-in st [:symbols k])) token)))) ")") x)
        x (if (and (not (f/parts kind)) (re-matches #"(?i)[A-Z0-9@#$_]+[-+].+" x))
            (let [[n dom] (expression st x)] (d/check (nil? dom) "Absolute operand required" x) (str n)) x)
        [_ expr inner] (re-matches #"(?i)((?:[A-Z@#$][A-Z0-9@#$_]*|\*)(?:[+*/-][A-Z0-9@#$_]+)*)(?:\((.*)\))?" x)]
    (if (or (nil? expr) (and (= kind :r) (re-matches #"(?i)R\d+" x))) x
      (let [[target domain key] (expression st expr)]
        (cond
          (#{:rel16 :rel32} kind)
          (let [diff (- target (:offset st))]
            (d/check (and (= domain :code) (even? diff)) "Relatives Ziel ungültig" x)
            (str (quot diff 2)))
          (f/parts kind)
          (let [[disp reg] (choose-base st target domain)
                length (or inner (get-in st [:lengths key]) 1)]
            (if (and (nil? domain) inner)
              (str disp "(" inner ")")
              (do (d/check (not (and inner (s/includes? inner ","))) "Symbol mit expliziter Basis" x)
            (case kind
              :db (do (d/check (nil? inner) "Überzähliges Feld" x) (str disp "(" reg ")"))
              :dxb (str disp "(" inner "," reg ")")
              (:dl4b :dl8b) (str disp "(" length "," reg ")")
              :drb (do (d/check inner "Register fehlt" x) (str disp "(" inner "," reg ")"))))))
          :else (do (d/check (nil? domain) "Absoluter Operand erwartet" x) (str target)))))))


(defn ^{:static true :edit "2026-12-20"} instruction
  "Resolves the address fields of the instruction."
  [st {:keys [op operands label]}]
  (let [[base mask] (get p/aliases op [op])
        kinds (cond-> (f/columns (f/formats base)) mask rest)]
    (d/check (= (count kinds) (count operands)) "Operandenzahl" op)
    (vary-meta (p/parse-line (str (name op) " " (s/join "," (map #(operand st %1 %2) kinds operands))))
               assoc :label label)))


(defn ^{:static true :edit "2026-12-20"} size
  "Determines the space requirement in bytes."
  [op]
  (let [base (first (get p/aliases op [op]))
        fmt (f/formats base)]
    (case fmt
      (:E :I :RR :RR-single :RR-mask) 2
      (:RIL :RIL-branch :RXE :RXF :RSE :RSL :SS :SS2 :SS3 :SS4 :SS5 :SS-src :SSE) 6
      4)))


(defn ^{:static true :edit "2026-12-20"} patch
  "Replaces still open address fields after the icon resolution."
  [st]
  (reduce (fn [state {:keys [offset index row bases base-domains]}]
            (let [resolved (update-vals bases
                             (fn [[source at delta]]
                               (let [[n dom] (expression (assoc st :offset at :dummy nil) source)]
                                 [(+ n delta) (or dom :code)])))
                  ir (try (instruction (assoc st :offset offset :dummy nil :bases (update-vals resolved first)
                                         :base-domains (update-vals resolved second)) row)
                          (catch clojure.lang.ExceptionInfo e
                            (throw (ex-info (.getMessage e) (assoc (ex-data e) :row row) e))))
                  bs (obj/encode ir)]
              (d/check (= (size (:op row)) (count bs)) "Befehlslänge" row)
              (-> state (assoc-in [:instructions index] ir)
                  (update :bytes #(reduce-kv (fn [v i b] (assoc v (+ offset i) b)) % bs)))))
          st (:fixups st)))
