;; tables.clj — binary CICS tables and field positions.
;; CICS/COMMANDS.md
(ns cics.tables
  (:require [esa390.assets :as assets] [clojure.edn :as edn] [clojure.string :as str]
            [esa390.assembly :as asm] [esa390.cc :as cc] [esa390.terminal :as t]))


(def ^{:static true :edit "2026-12-20"} layout
  "Read the field offsets generated together with the DSECTs from CICS/layout.edn."
   (edn/read-string (assets/text "CICS/layout.edn")))


(defn ^{:static true :edit "2026-12-20"} width
  "Summing the field widths specified in the layout."
  [table] (reduce + (map #(nth % 2) (layout table))))


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} text
  "Decodes Cp037 and removes edge distances. See CICS/COMMANDS.md."
  [bytes] (str/trim (String. (byte-array (map unchecked-byte bytes)) "Cp037")))


(defn ^{:static true :edit "2026-12-20"} pack
  "Writes numbers as full words and fills character fields on the right with EBCDIC spaces."
  [table row]
  (vec (mapcat (fn [[k _ n kind]]
                 (if (= kind :f) (cc/octets (get row k 0))
                   (let [v (get row k "") data (if (string? v) (t/ebcdic v) v)]
                     (check (<= (count data) n) (str "Too long " table k))
                     (take n (concat data (repeat 64)))))) (layout table))))


(defn ^{:static true :edit "2026-12-20"} unpack
  "Read named fields from the specified byteoffset by layout."
  [table bytes offset]
  (into {} (for [[k p n kind] (layout table)
                 :let [v (subvec bytes (+ offset p) (+ offset p n))]]
             [k (if (= kind :f) (cc/number-of v) (text v))])))


(def ^{:static true :edit "2026-12-20"} static
  "Defines static for binary CICS tables and field positions."
   [:SIT :PCT :PPT :TCT :SNT :RCT :FCT :TST :DCT])


(defn ^{:static true :edit "2026-12-20"} load-tables
  "Read and check the static tables of the regional programme."
  [source]
  (let [{:keys [symbols bytes]} (asm/assemble source)
        addresses (mapv #(symbols (keyword (str (name %) "BASE"))) static)]
    (into {} (for [[table offset end] (map vector static addresses (conj (subvec addresses 1) (count bytes)))
                   :let [n (cc/number-of (subvec bytes offset (+ offset 4))) size (width table)
                         _ (check (= end (+ offset 4 (* size n))) (str "Bad length " table))
                         rows (mapv #(unpack table bytes (+ offset 4 (* size %))) (range n))
                         key-field (ffirst (layout table))]]
               (do (check (= n (count (distinct (if (= table :RCT) rows (map key-field rows)))))
                          (str "Duplicate " table))
                   [table rows])))))


(defn ^{:static true :edit "2026-12-20"} entry
  "Searches an active row over the first key field and rejects missing or blocked entries."
  [tables table id]
  (let [k (ffirst (layout table))]
    (check (some #(when (and (= id (k %)) (= 1 (:enable %))) %) (tables table))
           (str "Unknown or disabled " table " " id))))
