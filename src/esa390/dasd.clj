;; dasd.clj — logical data sets on ESADASD volumes.
;; MAINTENANCE.md
(ns esa390.dasd
  (:require [clojure.string] [clojure.java.io :as io])
  (:import [esa390.dasd Volume Volume$SystemType Volume$Entry]
           [java.nio.charset Charset] [java.nio CharBuffer]))


(defn ^{:static true :edit "2026-12-20"} format!
  "Formats the data carrier for MVS or VSE."
  [path system serial cylinders]
  (Volume/format (.toPath (io/file path)) (case system :mvs Volume$SystemType/MVS
                                              :vse Volume$SystemType/VSE)
                 serial (Math/toIntExact (long cylinders))))


(defn ^{:static true :edit "2026-12-20"} mount
  "Opens the volume as a lockable Java resource."
  ^Volume [path] (Volume. (.toPath (io/file path))))


(defn ^{:static true :edit "2026-12-20"} label
  "Read the data carrier identifier."
  [^Volume v]
  {:serial (.-serial v) :system (if (= Volume$SystemType/MVS (.-type v)) :mvs :vse)
   :cylinders (.-cylinders v) :heads Volume/HEADS :track-bytes Volume/TRACK})


(defn- ^{:static true :edit "2026-12-20"} entry
  "Transfers a directory entry to a clojure map."
  [^Volume$Entry e]
  {:name (.name e) :track (.track e) :tracks (.tracks e) :lrecl (.lrecl e) :count (.count e)})


(defn ^{:static true :edit "2026-12-20"} directory
  "Read the volume's file directory."
  [^Volume v] (mapv entry (.directory v)))


(defn ^{:static true :edit "2026-12-20"} info
  "Provides the metadata of a file."
  [^Volume v name] (entry (.info v name)))


(defn ^{:static true :edit "2026-12-20"} create!
  "Reserves the contiguous tracks of a file."
  [^Volume v name {:keys [track tracks lrecl] :or {track -1 tracks 1 lrecl 80}}]
  (entry (.create v name (int track) (int tracks) (int lrecl))))


(defn ^{:static true :edit "2026-12-20"} delete!
  "Removes the file entry."
  [^Volume v name] (.delete v name))


(defn ^{:static true :edit "2026-12-20"} records
  "Read the stored records."
  [^Volume v name]
  (locking v (mapv #(.record v name %) (range (:count (info v name))))))


(defn ^{:static true :edit "2026-12-20"} store!
  "Replace the records or attach them."
  [^Volume v name rows append?] (entry (.store v name (vec rows) append?)))


(defn ^{:static true :edit "2026-12-20"} encode
  "Coded a text set for the filing."
  [s n]
  (let [buf (.encode (.newEncoder (Charset/forName "Cp037")) (CharBuffer/wrap ^String s))
        out (byte-array n (byte 64))]
    (when (> (.remaining buf) n) (throw (ex-info "Record too long" {:lrecl n})))
    (.get buf out 0 (.remaining buf)) out))


(defn ^{:static true :edit "2026-12-20"} write-lines!
  "Writes lines of text as disk sets."
  [v name lines]
  (let [n (:lrecl (info v name))] (store! v name (mapv #(encode % n) lines) false)))


(defn ^{:static true :edit "2026-12-20"} lines
  "Decodes the filesets to lines."
  [v name]
  (mapv #(clojure.string/replace (String. ^bytes % "Cp037") #" +$" "") (records v name)))


(defn ^{:static true :edit "2026-12-20"} copy!
  "Transfers records between two file associations."
  [src src-name dest dest-name]
  (store! dest dest-name (records src src-name) false))
