;; sections.clj — CSECT and DSECT processing.
;; MAINTENANCE.md
(ns esa390.sections
  (:require [esa390.relocations :as rel] [esa390.directives :as d] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} counters
  "Manages the counters of the sections."
  [rows]
  (let [main (or (:label (first (filter #(#{:START :CSECT :RSECT} (:directive %)) rows))) :main)
        [order groups _]
        (reduce (fn [[order groups k] r]
                  (if (= :LOCTR (:directive r))
                    (let [n (:label r)]
                      (d/check n "LOCTR requires a name" r)
                      (if (contains? groups n) [order groups n]
                        [(conj order n) (assoc groups n [(d/parse n :DS "0D")]) n]))
                    [order (update groups k conj r) k]))
                [[main] {main []} main] rows)]
    (mapcat groups order)))


(defn ^{:static true :edit "2026-12-20"} split
  "Separates the source text at section changes."
  [rows]
  (let [[order groups _ end]
        (reduce (fn [[order groups k end] r]
                  (d/check (nil? end) "Input after END" r)
                  (cond
                    (= :END (:directive r)) [order groups k r]
                    (#{:CSECT :RSECT :START} (:directive r))
                    (let [n (or (:label r) :DEFAULT)]
                      (cond
                        (contains? groups n) [order (update groups n conj r) n]
                        (nil? k) [[n] {n (conj (get groups nil []) r)} n]
                        :else [(conj order n) (assoc groups n [r]) n]))
                    :else [order (update groups k (fnil conj []) r) k]))
                [[] {} nil nil] rows)
        names (if (seq order) order [nil])]
    (mapv (fn [n] {:name n :rows (vec (counters (groups n))) :end end}) names)))


(defn ^{:static true :edit "2026-12-20"} dummy
  "Calculates the field offsets of the DSECT."
  [st {:keys [label args directive]}]
  (d/check (and label (not (contains? (:externals st) label))) "Duplicate or missing dummy name" label)
  (let [[length alignment]
        (reduce (fn [[size a] x]
                  (let [{:keys [align repeat length type]} (d/data-spec x)]
                    [(+ size (mod (- size) align) (* repeat (or length (d/widths type 1)))) (max a align)]))
                [0 1] args)]
    (d/check (<= 0 length 0xffffff) "Invalid external dummy length" args)
    (-> st (assoc-in [:externals label] directive)
        (assoc-in [:dummy-info label] {:length length :alignment alignment}))))


(defn ^{:static true :edit "2026-12-20"} assemble
  "Link the results of the individual assembler sections."
  [parts build]
  (let [names (set (keep :name parts))
        raw (mapv (fn [{:keys [name rows]}] (build rows (disj names name))) parts)
        exported (reduce (fn [m p]
                           (reduce (fn [a [sym dom]]
                                     (if (and (= dom :code) (not= sym (:section p))
                                              (not (.startsWith (name sym) "@@LIT")))
                                       (do (d/check (not (contains? a sym)) "Duplicate symbol" sym)
                                           (assoc a sym [(:section p) (get-in p [:symbols sym])]))
                                       a)) m (:domains p))) {} raw)
        sections (mapv #(dissoc (rel/patch (assoc % :exports exported)) :exports) raw)
        target (first (:args (:end (first parts))))
        owners (if (and target (not (re-matches #"\d+" target)))
                 (filter #(contains? (:symbols %) (keyword (s/upper-case target))) sections)
                 [(first sections)])
        _ (d/check (= 1 (count owners)) "Ambiguous or missing entry" target)
        owner (first owners)
        entry (cond (nil? target) 0 (re-matches #"\d+" target) (Long/parseLong target)
                    :else (get-in owner [:symbols (keyword (s/upper-case target))]))]
    (d/check (and (even? entry) (or (zero? entry) (< 0 entry (count (:bytes owner))))) "Invalid END address" target)
    (cond-> (assoc (first sections) :entry entry :entry-section (:section owner)
                   :ended (boolean (:end (first parts))))
      (> (count parts) 1) (assoc :sections sections))))
