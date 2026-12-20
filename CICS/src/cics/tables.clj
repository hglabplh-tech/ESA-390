;; tables.clj — binäre CICS-Tabellen und Feldpositionen.
;; CICS/COMMANDS.md
(ns cics.tables
  (:require [esa390.assets :as assets] [clojure.edn :as edn] [clojure.string :as str]
            [esa390.assembly :as asm] [esa390.cc :as cc] [esa390.terminal :as t]))


(def ^{:static true :edit "2026-12-20"} layout
  "Liest die zusammen mit den DSECTs generierten Feldoffsets aus CICS/layout.edn."
   (edn/read-string (assets/text "CICS/layout.edn")))


(defn ^{:static true :edit "2026-12-20"} width
  "Summiert die im Layout angegebenen Feldbreiten. Siehe CICS/COMMANDS.md."
  [table] (reduce + (map #(nth % 2) (layout table))))


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab. Siehe CICS/COMMANDS.md."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} text
  "Dekodiert Cp037 und entfernt Randabstände. Siehe CICS/COMMANDS.md."
  [bytes] (str/trim (String. (byte-array (map unchecked-byte bytes)) "Cp037")))


(defn ^{:static true :edit "2026-12-20"} pack
  "Schreibt Zahlen als Vollworte und füllt Zeichenfelder rechts mit EBCDIC-Leerzeichen. Siehe CICS/COMMANDS.md."
  [table row]
  (vec (mapcat (fn [[k _ n kind]]
                 (if (= kind :f) (cc/octets (get row k 0))
                   (let [v (get row k "") data (if (string? v) (t/ebcdic v) v)]
                     (check (<= (count data) n) (str "Too long " table k))
                     (take n (concat data (repeat 64)))))) (layout table))))


(defn ^{:static true :edit "2026-12-20"} unpack
  "Liest benannte Felder ab dem angegebenen Byteoffset nach Layout. Siehe CICS/COMMANDS.md."
  [table bytes offset]
  (into {} (for [[k p n kind] (layout table)
                 :let [v (subvec bytes (+ offset p) (+ offset p n))]]
             [k (if (= kind :f) (cc/number-of v) (text v))])))


(def ^{:static true :edit "2026-12-20"} static
  "Datenbindung static für binäre CICS-Tabellen und Feldpositionen."
   [:SIT :PCT :PPT :TCT :SNT :RCT :FCT :TST :DCT])


(defn ^{:static true :edit "2026-12-20"} load-tables
  "Liest und prüft die statischen Tabellen des Regionsprogramms. Siehe CICS/COMMANDS.md."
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
  "Sucht eine aktive Zeile über das erste Schlüsselfeld und weist fehlende oder gesperrte Einträge ab. Siehe CICS/COMMANDS.md."
  [tables table id]
  (let [k (ffirst (layout table))]
    (check (some #(when (and (= id (k %)) (= 1 (:enable %))) %) (tables table))
           (str "Unknown or disabled " table " " id))))
