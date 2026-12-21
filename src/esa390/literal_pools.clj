;; literal_pools.clj — Literals and LTORG.
;; MAINTENANCE.md
(ns esa390.literal-pools
  (:require [esa390.directives :as d] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} emit-pool
  "Outputs the pre-marked literals at the collection point."
  [rows pending]
  (if (empty? pending) rows
    (into (conj rows (d/parse nil :DS "0D"))
          (sort-by (comp - :align first :data) pending))))


(defn ^{:static true :edit "2026-12-20"} expand
  "Replaces literal references with symbols and inserts the pools."
  [rows]
  (loop [[row & more] rows out [] pool [] names {} id 0]
    (cond
      (nil? row) (emit-pool out pool)
      (#{:LTORG :END} (:directive row))
      (let [end? (= :END (:directive row))
            prefix (if end? out (conj out row))]
        (recur more (cond-> (emit-pool prefix pool) end? (conj row)) [] {} id))
      (:operands row)
      (let [[args pending lookup counter]
            (reduce
             (fn [[args p m i] x]
               (if-not (s/starts-with? x "=") [(conj args x) p m i]
                 (if-let [name (get m x)] [(conj args name) p m i]
                   (let [name (str "@@LIT" i)
                         entry (d/parse (keyword name) :DC (subs x 1))]
                     (d/check (= 1 (count (:data entry))) "Ein Literal erwartet" x)
                     [(conj args name) (conj p (assoc entry :literal x)) (assoc m x name) (inc i)]))))
             [[] pool names id] (:operands row))]
        (recur more (conj out (assoc row :operands args)) pending lookup counter))
      :else (recur more (conj out row) pool names id))))
