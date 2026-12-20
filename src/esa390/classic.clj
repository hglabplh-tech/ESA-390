;; classic.clj — CKD-, ECKD- und FBA-Abbilder.
;; MAINTENANCE.md
(ns esa390.classic
  (:require [clojure.java.io :as io])
  (:import [esa390.dasd ClassicDisk ClassicDisk$Record]))


(defn- ^{:static true :edit "2026-12-20"} ckd?
  "Unterscheidet spurorientierte Geräte von FBA."
  [kind] (case kind (:ckd :eckd) true :fba false))


(defn ^{:static true :edit "2026-12-20"} format!
  "Initialisiert ein Plattenabbild mit Geräteart und Seriennummer."
  [path kind serial units]
  (ClassicDisk/format (.toPath (io/file path)) (ckd? kind) serial (int units)))


(defn ^{:static true :edit "2026-12-20"} mount
  "Öffnet das Abbild mit dem gewählten Schreibschutz."
  ^ClassicDisk [path kind writable?]
  (ClassicDisk. (.toPath (io/file path)) (ckd? kind) writable?))


(defn ^{:static true :edit "2026-12-20"} units
  "Liest die Anzahl der Geräteeinheiten."
  [^ClassicDisk d] (.-units d))


(defn- ^{:static true :edit "2026-12-20"} bytes-of
  "Wandelt die Daten in ein Java-Bytefeld um."
  [v]
  (when-not (and (some? v) (every? #(and (integer? %) (<= -128 % 255)) v))
    (throw (ex-info "Invalid bytes" {})))
  (byte-array (map unchecked-byte v)))


(defn- ^{:static true :edit "2026-12-20"} unsigned
  "Normalisiert Bytes auf 0 bis 255."
  [v] (mapv #(bit-and 255 %) v))


(defn ^{:static true :edit "2026-12-20"} block
  "Liest einen FBA-Block."
  [^ClassicDisk d index] (unsigned (.block d (int index))))


(defn ^{:static true :edit "2026-12-20"} block!
  "Schreibt einen FBA-Block."
  [^ClassicDisk d index data] (.block d (int index) (bytes-of data)))


(defn ^{:static true :edit "2026-12-20"} records
  "Liest die Sätze der ausgewählten Spur."
  [^ClassicDisk d c h]
  (mapv (fn [^ClassicDisk$Record r] {:id (.id r) :key (unsigned (.key r)) :data (unsigned (.data r))})
        (.records d (int c) (int h))))


(defn ^{:static true :edit "2026-12-20"} record!
  "Schreibt den adressierten CKD-Satz."
  [^ClassicDisk d c h r k data]
  (.store d (int c) (int h) (int r) (bytes-of k) (bytes-of data)))


;; Logical ECKD subset. Extent bounds are inclusive relative track numbers.
(defn ^{:static true :edit "2026-12-20"} define-extent
  "Legt die Grenzen des zugelassenen Plattenbereichs fest."
  [tracks first-track last-track access]
  (when-not (and (every? integer? [tracks first-track last-track])
                 (<= 0 first-track last-track) (< last-track tracks) (#{:r :rw} access))
    (throw (ex-info "Bad DEFINE EXTENT" {})))
  {:first first-track :last last-track :access access})


(defn ^{:static true :edit "2026-12-20"} locate-record
  "Positioniert innerhalb des definierten Bereichs."
  [extent c h r op]
  (let [t (+ (* 15 c) h)]
    (when-not (and (every? integer? [c h r]) (<= 0 h 14) (<= 0 r 255)
                   (<= (:first extent) t (:last extent))
                   (or (= op :read) (and (= op :write) (= :rw (:access extent)))))
      (throw (ex-info "LOCATE RECORD outside extent or access denied" {:cchhr [c h r]})))
    [c h r]))
