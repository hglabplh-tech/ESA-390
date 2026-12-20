;; source.clj — OPSYN-Ersetzungen im Quelltext.
;; MAINTENANCE.md
(ns esa390.source (:require [clojure.string :as s] [esa390.directives :as d]))


(defn ^{:static true :edit "2026-12-20"} synonyms
  "Ersetzt Synonyme in der Reihenfolge ihrer OPSYN-Definitionen."
  [source]
  (loop [[line & more] (s/split-lines source) table {} out []]
    (if-not line (s/join "\n" out)
      (let [[_ a b] (re-matches #"(?i)\s*([A-Z@#$][A-Z0-9@#$]*)\s+OPSYN(?:\s+(\w+))?\s*" line)]
        (if a
          (recur more (assoc table (s/upper-case a) (when b (get table (s/upper-case b) (s/upper-case b)))) out)
          (let [[_ prefix first-op tail] (re-matches #"(\s*)(\S+)(.*)" line)
                [_ space op rest] (when tail (re-matches #"(\s+)(\S+)(.*)" tail))
                key1 (some-> first-op s/upper-case) key2 (some-> op s/upper-case)
                emit (fn [key] (or (table key) (throw (ex-info "Deleted operation" {:op key}))))]
            (recur more table
                   (conj out (cond
                               (re-find #"^\s*([;*]|$)" line) line
                               (contains? table key1) (str prefix (emit key1) tail)
                               (contains? table key2) (str prefix first-op space (emit key2) rest)
                               :else line)))))))))
