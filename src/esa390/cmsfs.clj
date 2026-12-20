;; cmsfs.clj — CMS-Dateisystem und persistente Plattenbelegung.
;; MAINTENANCE.md
(ns esa390.cmsfs
  "Local small FBA file system, two alternating generations."
  (:require [esa390.classic :as d] [clojure.edn :as edn] [clojure.string :as s])
  (:import [java.nio ByteBuffer] [java.util.zip CRC32]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [ok msg] (when-not ok (throw (ex-info msg {}))))


(defn ^{:static true :edit "2026-12-20"} transcode
  "Konvertiert Text zwischen den angegebenen Zeichensätzen."
  [s charset]
  (try
    (let [cs (java.nio.charset.Charset/forName charset)
          enc (.encode (.newEncoder cs) (java.nio.CharBuffer/wrap ^String s))
          bs (byte-array (.remaining enc))]
      (.get enc bs)
      (check (= s (String. bs cs)) (str "Non-reversible conversion to " charset))
      bs)
    (catch java.nio.charset.CharacterCodingException _
      (throw (ex-info (str "Character not representable in " charset ". No file written") {})))))


(defn ^{:static true :edit "2026-12-20"} encoded-member
  "Erzeugt die gespeicherte Darstellung einer CMS-Datei."
  [s charset]
  (check (#{"Cp037" "Cp273"} charset) "Invalid host encoding")
  {:cpfs-codepage charset
   :payload (.encodeToString (java.util.Base64/getEncoder) (transcode s charset))})


(defn ^{:static true :edit "2026-12-20"} member-bytes
  "Liest den binären Dateiinhalt."
  [member]
  (.decode (java.util.Base64/getDecoder) ^String (:payload member)))


(defn ^{:static true :edit "2026-12-20"} member-text
  "Dekodiert den gespeicherten Dateiinhalt."
  [member]
  (if (map? member)
    (let [charset (:cpfs-codepage member)]
      (check (#{"Cp037" "Cp273"} charset) "Invalid CPFS encoding")
      (String. ^bytes (member-bytes member) ^String charset))
    member))


(defn- ^{:static true :edit "2026-12-20"} replacement
  "Ersetzt einen Dateieintrag unter Beibehaltung seiner Zuordnung."
  [old v]
  (cond (and (map? v) (contains? v :transfer)) (:transfer v)
        (and (map? old) (string? v)) (encoded-member v (:cpfs-codepage old))
        :else v))


(def ^{:static true :edit "2026-12-20"} magic
  "Verweist auf 0x43504653."
   0x43504653)


(defn- ^{:static true :edit "2026-12-20"} crc
  "Berechnet die Prüfsumme der gespeicherten Daten."
  [b] (let [c (CRC32.)] (.update c ^bytes b) (.getValue c)))


(defn- ^{:static true :edit "2026-12-20"} read-slot
  "Prüft und liest einen Speicherplatz des Dateisystems."
  [v p capacity]
  (let [b (ByteBuffer/wrap (.block ^esa390.dasd.ClassicDisk v (int p)))]
    (when (= magic (.getInt b))
      (let [gen (.getLong b) n (.getInt b) sum (.getLong b)]
        (when (<= 1 n capacity)
          (let [buf (byte-array n)]
            (doseq [i (range (quot (+ n 511) 512))]
              (System/arraycopy (.block ^esa390.dasd.ClassicDisk v (int (+ p i 1))) 0 buf (* i 512) (min 512 (- n (* i 512)))))
            (when (= sum (crc buf)) [gen (edn/read-string (String. buf "UTF-8"))])))))))


(defn- ^{:static true :edit "2026-12-20"} save
  "Schreibt einen neuen konsistenten Dateisystemstand."
  [v p cap generation files]
  (let [b (.getBytes (binding [*print-length* nil *print-level* nil] (pr-str files)) "UTF-8")
        n (alength b)]
    (check (<= n cap) "CMS minidisk full")
    (doseq [i (range (quot (+ n 511) 512))]
      (let [data (byte-array 512)]
        (System/arraycopy b (* i 512) data 0 (min 512 (- n (* i 512))))
        (.block ^esa390.dasd.ClassicDisk v (int (+ p i 1)) data)))
    (.block ^esa390.dasd.ClassicDisk v (int p)
            (.array (doto (ByteBuffer/allocate 512) (.putInt magic) (.putLong generation) (.putInt n) (.putLong (crc b)))))))


(defn ^{:static true :edit "2026-12-20"} operate
  "Führt die gewählte Dateisystemoperation innerhalb des Minidisk-Ausschnitts aus."
  [{:keys [kind start length mode path]} op filename text]
  (let [write? (#{:init :write :erase} op) stride (quot length 2)
        cap (min 4194304 (* 512 (dec stride)))]
    (check (and (= kind :fba) (>= start 2) (>= length 4)) "CPFS requires FBA minidisk after label, at least four blocks")
    (check (or (not write?) (= mode "RW")) "Read-only")
    (when filename (check (re-matches #"[A-Z0-9$#@]{1,8} [A-Z0-9$#@]{1,8}" filename) "Invalid file ID"))
    (with-open [v (d/mount path :fba (boolean write?))]
      (if (= op :init)
        (do (check (every? #(every? zero? (d/block v %)) (range start (+ start length))) "Requires blank minidisk")
            (save v start cap 0 {}) :ok)
        (let [[gen fs] (last (sort-by first (keep #(read-slot v % cap) [start (+ start stride)])))]
          (check fs "No readable CPFS generation")
          (case op
            :list (vec (sort (keys fs)))
            (:read :stored) (let [member (or (fs filename) (throw (ex-info "File not found" {})))]
                              (if (= op :read) (member-text member) member))
            (:write :erase) (do (save v (+ start (* stride (mod (inc gen) 2))) cap (inc gen)
                                       (if (= op :write) (assoc fs filename (replacement (fs filename) text)) (dissoc fs filename))) :ok)))))))
