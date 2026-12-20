;; dasd.clj — logische Datensätze auf ESADASD-Volumes.
;; MAINTENANCE.md
(ns esa390.dasd
  (:require [clojure.string] [clojure.java.io :as io])
  (:import [esa390.dasd Volume Volume$SystemType Volume$Entry]
           [java.nio.charset Charset] [java.nio CharBuffer]))


(defn ^{:static true :edit "2026-12-20"} format!
  "Formatiert den Datenträger für MVS oder VSE."
  [path system serial cylinders]
  (Volume/format (.toPath (io/file path)) (case system :mvs Volume$SystemType/MVS
                                              :vse Volume$SystemType/VSE)
                 serial (Math/toIntExact (long cylinders))))


(defn ^{:static true :edit "2026-12-20"} mount
  "Öffnet das Volume als schließbare Java-Ressource."
  ^Volume [path] (Volume. (.toPath (io/file path))))


(defn ^{:static true :edit "2026-12-20"} label
  "Liest die Datenträgerkennung."
  [^Volume v]
  {:serial (.-serial v) :system (if (= Volume$SystemType/MVS (.-type v)) :mvs :vse)
   :cylinders (.-cylinders v) :heads Volume/HEADS :track-bytes Volume/TRACK})


(defn- ^{:static true :edit "2026-12-20"} entry
  "Überträgt einen Verzeichniseintrag in eine Clojure-Map."
  [^Volume$Entry e]
  {:name (.name e) :track (.track e) :tracks (.tracks e) :lrecl (.lrecl e) :count (.count e)})


(defn ^{:static true :edit "2026-12-20"} directory
  "Liest das Dateiverzeichnis des Volumes."
  [^Volume v] (mapv entry (.directory v)))


(defn ^{:static true :edit "2026-12-20"} info
  "Liefert die Metadaten einer Datei."
  [^Volume v name] (entry (.info v name)))


(defn ^{:static true :edit "2026-12-20"} create!
  "Reserviert die zusammenhängenden Spuren einer Datei."
  [^Volume v name {:keys [track tracks lrecl] :or {track -1 tracks 1 lrecl 80}}]
  (entry (.create v name (int track) (int tracks) (int lrecl))))


(defn ^{:static true :edit "2026-12-20"} delete!
  "Entfernt den Dateieintrag."
  [^Volume v name] (.delete v name))


(defn ^{:static true :edit "2026-12-20"} records
  "Liest die gespeicherten Sätze."
  [^Volume v name]
  (locking v (mapv #(.record v name %) (range (:count (info v name))))))


(defn ^{:static true :edit "2026-12-20"} store!
  "Ersetzt die Sätze oder hängt sie an."
  [^Volume v name rows append?] (entry (.store v name (vec rows) append?)))


(defn ^{:static true :edit "2026-12-20"} encode
  "Codiert einen Textsatz für die Ablage."
  [s n]
  (let [buf (.encode (.newEncoder (Charset/forName "Cp037")) (CharBuffer/wrap ^String s))
        out (byte-array n (byte 64))]
    (when (> (.remaining buf) n) (throw (ex-info "Record too long" {:lrecl n})))
    (.get buf out 0 (.remaining buf)) out))


(defn ^{:static true :edit "2026-12-20"} write-lines!
  "Schreibt Textzeilen als Plattensätze."
  [v name lines]
  (let [n (:lrecl (info v name))] (store! v name (mapv #(encode % n) lines) false)))


(defn ^{:static true :edit "2026-12-20"} lines
  "Dekodiert die Dateisätze zu Zeilen."
  [v name]
  (mapv #(clojure.string/replace (String. ^bytes % "Cp037") #" +$" "") (records v name)))


(defn ^{:static true :edit "2026-12-20"} copy!
  "Überträgt Sätze zwischen zwei Dateizuordnungen."
  [src src-name dest dest-name]
  (store! dest dest-name (records src src-name) false))
