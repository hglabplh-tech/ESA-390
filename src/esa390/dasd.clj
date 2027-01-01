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
                                              :vse Volume$SystemType/VSE :os Volume$SystemType/OS)
                 serial (Math/toIntExact (long cylinders))))


(defn ^{:static true :edit "2026-12-20"} mount
  "Opens the volume as a lockable Java resource."
  (^Volume [path] (mount path true))
  (^Volume [path writable?] (Volume. (.toPath (io/file path)) (boolean writable?))))


(defn ^{:static true :edit "2026-12-20"} label
  "Read the data carrier identifier."
  [^Volume v]
  {:serial (.-serial v) :system (keyword (clojure.string/lower-case (str (.-type v))))
   :cylinders (.-cylinders v) :heads Volume/HEADS :track-bytes Volume/TRACK})


(defn- ^{:static true :edit "2026-12-20"} entry
  "Transfers a directory entry to a clojure map."
  [^Volume$Entry e]
  {:name (.name e) :track (.track e) :tracks (.tracks e) :lrecl (.lrecl e) :count (.count e) :recfm (if (.variable e) "V" "F")})


(defn ^{:static true :edit "2026-12-20"} directory
  "Read the volume's file directory."
  [^Volume v] (mapv entry (.directory v)))


(def ^:dynamic *access* nil)

(defn ^{:static true :edit "2026-12-20"} info
  "Provides the metadata of a file."
  [^Volume v name] (when *access* (*access* name "READ")) (entry (.info v name)))


(defn ^{:static true :edit "2026-12-20"} create!
  "Reserves the contiguous tracks of a file."
  [^Volume v name {:keys [track tracks lrecl recfm] :or {recfm "F" track -1 tracks 1 lrecl 80}}]
  (when-not (#{"F" "V"} recfm) (throw (ex-info "RECFM F or V" {})))
  (when *access* (*access* name "ALTER"))
  (entry (.create v name (int track) (int tracks) (int lrecl) (= recfm "V"))))


(defn ^{:static true :edit "2026-12-20"} delete!
  "Removes the file entry."
  [^Volume v name] (when *access* (*access* name "ALTER")) (.delete v name))


(defn ^{:static true :edit "2026-12-20"} records
  "Read the stored records."
  [^Volume v name]
  (locking v (mapv #(.record v name %) (range (:count (info v name))))))


(defn ^{:static true :edit "2026-12-20"} store!
  "Replace the records or attach them."
  [^Volume v name rows append?] (when *access* (*access* name "UPDATE")) (entry (.store v name (vec rows) append?)))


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
  (let [{:keys [lrecl recfm]} (info v name)]
    (store! v name (mapv #(encode % (if (= "V" recfm) (min lrecl (count %)) lrecl)) lines) false)))


(defn ^{:static true :edit "2026-12-20"} lines
  "Decodes the filesets to lines."
  [v name]
  (let [variable (= "V" (:recfm (info v name)))]
    (mapv #(let [s (String. ^bytes % "Cp037")] (if variable s (clojure.string/replace s #" +$" ""))) (records v name))))


(defn ^{:static true :edit "2026-12-20"} copy!
  "Transfers records between two file associations."
  [src src-name dest dest-name]
  (store! dest dest-name (records src src-name) false))
