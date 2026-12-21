;; classic.clj — CKD, ECKD and FBA images.
;; MAINTENANCE.md
(ns esa390.classic
  (:require [clojure.java.io :as io])
  (:import [esa390.dasd ClassicDisk ClassicDisk$Record]))


(defn- ^{:static true :edit "2026-12-20"} ckd?
  "Differentiates track-oriented devices from FBA."
  [kind] (case kind (:ckd :eckd) true :fba false))


(defn ^{:static true :edit "2026-12-20"} format!
  "Initializes a disk image with device type and serial number."
  [path kind serial units]
  (ClassicDisk/format (.toPath (io/file path)) (ckd? kind) serial (int units)))


(defn ^{:static true :edit "2026-12-20"} mount
  "Opens the image with the selected write protection."
  ^ClassicDisk [path kind writable?]
  (ClassicDisk. (.toPath (io/file path)) (ckd? kind) writable?))


(defn ^{:static true :edit "2026-12-20"} units
  "Read the number of unit units."
  [^ClassicDisk d] (.-units d))


(defn- ^{:static true :edit "2026-12-20"} bytes-of
  "Converts the data into a Java byte field."
  [v]
  (when-not (and (some? v) (every? #(and (integer? %) (<= -128 % 255)) v))
    (throw (ex-info "Invalid bytes" {})))
  (byte-array (map unchecked-byte v)))


(defn- ^{:static true :edit "2026-12-20"} unsigned
  "Normalizes bytes to 0 to 255."
  [v] (mapv #(bit-and 255 %) v))


(defn ^{:static true :edit "2026-12-20"} block
  "Read an FBA block."
  [^ClassicDisk d index] (unsigned (.block d (int index))))


(defn ^{:static true :edit "2026-12-20"} block!
  "Writes an FBA block."
  [^ClassicDisk d index data] (.block d (int index) (bytes-of data)))


(defn ^{:static true :edit "2026-12-20"} records
  "Read the records of the selected track."
  [^ClassicDisk d c h]
  (mapv (fn [^ClassicDisk$Record r] {:id (.id r) :key (unsigned (.key r)) :data (unsigned (.data r))})
        (.records d (int c) (int h))))


(defn ^{:static true :edit "2026-12-20"} record!
  "Write the addressed CKD set."
  [^ClassicDisk d c h r k data]
  (.store d (int c) (int h) (int r) (bytes-of k) (bytes-of data)))


;; Logical ECKD subset. Extent bounds are inclusive relative track numbers.
(defn ^{:static true :edit "2026-12-20"} define-extent
  "Sets the limits of the permitted disk range."
  [tracks first-track last-track access]
  (when-not (and (every? integer? [tracks first-track last-track])
                 (<= 0 first-track last-track) (< last-track tracks) (#{:r :rw} access))
    (throw (ex-info "Bad DEFINE EXTENT" {})))
  {:first first-track :last last-track :access access})


(defn ^{:static true :edit "2026-12-20"} locate-record
  "Positioned within the defined range."
  [extent c h r op]
  (let [t (+ (* 15 c) h)]
    (when-not (and (every? integer? [c h r]) (<= 0 h 14) (<= 0 r 255)
                   (<= (:first extent) t (:last extent))
                   (or (= op :read) (and (= op :write) (= :rw (:access extent)))))
      (throw (ex-info "LOCATE RECORD outside extent or access denied" {:cchhr [c h r]})))
    [c h r]))
