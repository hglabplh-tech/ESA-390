;; cmsfs.clj — CMS file system and persistent disk allocation.
;; MAINTENANCE.md
(ns esa390.cmsfs
  "Local small FBA file system, two alternating generations."
  (:require [esa390.classic :as d] [clojure.edn :as edn] [clojure.string :as s])
  (:import [java.nio ByteBuffer] [java.util.zip CRC32]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok msg] (when-not ok (throw (ex-info msg {}))))


(defn ^{:static true :edit "2026-12-20"} transcode
  "Converts text between the specified character sets."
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
  "Creates the saved representation of a CMS file."
  [s charset]
  (check (#{"Cp037" "Cp273" "Cp1141" "Cp1047" "UTF-8"} charset) "Invalid host encoding")
  {:cpfs-codepage charset
   :payload (.encodeToString (java.util.Base64/getEncoder) (transcode s charset))})


(defn ^{:static true :edit "2026-12-20"} member-bytes
  "Read the binary file content."
  [member]
  (.decode (java.util.Base64/getDecoder) ^String (:payload member)))


(defn ^{:static true :edit "2026-12-20"} member-text
  "Decodes the stored file content."
  [member]
  (if (map? member)
    (let [charset (:cpfs-codepage member)]
      (check (#{"Cp037" "Cp273" "Cp1141" "Cp1047" "UTF-8"} charset) "Invalid CPFS encoding")
      (if (= charset "UTF-8")
        (str (.decode (.newDecoder java.nio.charset.StandardCharsets/UTF_8)
                      (ByteBuffer/wrap (member-bytes member))))
        (String. ^bytes (member-bytes member) ^String charset)))
    member))


(defn ^{:static true :edit "2026-12-24"} guest-text
  "Round-trip through actual EBCDIC bytes before exposing UTF-8 data to CMS.
   Reject lossy conversions before opening a buffer or committing a disk generation."
  [text]
  (let [page (esa390.CodePage/name)]
    (String. ^bytes (transcode text page) ^String page)))


(defn- ^{:static true :edit "2026-12-24"} save-text
  "Keep storage encoding independent of the current single-byte terminal page."
  [text charset]
  (encoded-member (if (= charset "UTF-8") (guest-text text) text) charset))


(defn- ^{:static true :edit "2026-12-20"} replacement
  "Replaces a file entry while maintaining its assignment."
  [old v]
  (cond (and (map? v) (contains? v :transfer)) (:transfer v)
        (and (map? v) (contains? v :guest-text))
        (merge (when (map? old) old)
               (save-text (:guest-text v) (or (:cpfs-codepage old) (esa390.CodePage/name))))
        (and (map? v) (:editor-data v))
        (let [attrs (:attrs v)
              charset (or (:cpfs-codepage old) (:storage-encoding attrs) (esa390.CodePage/name))]
          (merge (save-text (:editor-data v) charset) (select-keys attrs [:recfm :lrecl])))
        (and (map? old) (string? v)) (merge old (save-text v (:cpfs-codepage old)))
        :else v))


(def ^{:static true :edit "2026-12-20"} magic
  "Alias for 0x43504653."
   0x43504653)


(defn- ^{:static true :edit "2026-12-20"} crc
  "Calculates the checksum of the stored data."
  [b] (let [c (CRC32.)] (.update c ^bytes b) (.getValue c)))


(defn- ^{:static true :edit "2026-12-20"} read-slot
  "Checks and reads a storage space of the file system."
  [v p capacity]
  (let [b (ByteBuffer/wrap (.block ^esa390.dasd.ClassicDisk v (int p)))]
    (when (= magic (.getInt b))
      (let [gen (.getLong b) n (.getInt b) sum (.getLong b)]
        (when (<= 1 n capacity)
          (let [buf (byte-array n)]
            (doseq [i (range (quot (+ n 511) 512))]
              (System/arraycopy (.block ^esa390.dasd.ClassicDisk v (int (+ p i 1))) 0 buf (* i 512) (min 512 (- n (* i 512)))))
            (when (= sum (crc buf)) [gen (edn/read-string (String. buf "UTF-8"))])))))))


(defn- ^{:static true :edit "2026-12-26"} directory-bytes
  "Use the same serialized size for preflight and commit."
  [files]
  (.getBytes (binding [*print-length* nil *print-level* nil *print-meta* true] (pr-str files)) "UTF-8"))


(defn- ^{:static true :edit "2026-12-20"} save
  "Writes a new consistent file system status."
  [v p cap generation files]
  (let [b (directory-bytes files)
        n (alength b)]
    (check (<= n cap) "CMS minidisk full")
    (doseq [i (range (quot (+ n 511) 512))]
      (let [data (byte-array 512)]
        (System/arraycopy b (* i 512) data 0 (min 512 (- n (* i 512))))
        (.block ^esa390.dasd.ClassicDisk v (int (+ p i 1)) data)))
    (.block ^esa390.dasd.ClassicDisk v (int p)
            (.array (doto (ByteBuffer/allocate 512) (.putInt magic) (.putLong generation) (.putInt n) (.putLong (crc b)))))))


(defn ^{:static true :edit "2026-12-20"} operate
  "Runs the selected file system operation within the minidisk section."
  [{:keys [kind start length mode path]} op filename text]
  (let [write? (#{:init :write :erase :rename :apply-dates :tape-install} op) stride (quot length 2)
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
            (:check-dates :apply-dates)
            ;; Bit 0 marks an estimated creation time, bit 1 an estimated update.
            (let [now (System/currentTimeMillis)
                  changes (into {} (for [id (keys fs)
                                         :let [[c u flags] (get-in (meta fs) [:dates id])]
                                         :when (or (nil? c) (nil? u))]
                                     [id [(or c now) (or u now)
                                          (bit-or (or flags 0) (if c 0 1) (if u 0 2))]]))
                  updated (vary-meta fs update :dates merge changes)
                  apply? (= op :apply-dates)]
              (when (seq changes)
                (if apply?
                  (save v (+ start (* stride (mod (inc gen) 2))) cap (inc gen) updated)
                  (check (<= (alength ^bytes (directory-bytes updated)) cap) "CMS minidisk full")))
              [(count fs) (count changes)])
            (:tape-install :tape-check)
            (let [now (System/currentTimeMillis)
                  _ (check (= mode "RW") "Read-only")
                  _ (doseq [id (keys text)]
                      (check (and (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8}" id)
                                  (not (contains? fs id))) (str "Invalid or existing tape target " id)))
                  updated (vary-meta (into fs text) update :dates merge
                                     (zipmap (keys text) (repeat [now now])))
                  used (alength ^bytes (directory-bytes updated))]
              (check (<= used cap) "CMS minidisk full")
              (when (= op :tape-install)
                (save v (+ start (* stride (mod (inc gen) 2))) cap (inc gen) updated))
              {:rc 0 :members (count text) :free (- cap used) :committed (= op :tape-install)})
            :snapshot fs
            :list (vec (sort (keys fs)))
            :dates (:dates (meta fs) {})
            ;; Snapshot FILELIST attributes and times in one disk read, including legacy files.
            :directory-info
            (into {} (for [[id member] fs
                           :let [[created changed flags] (get-in (meta fs) [:dates id])]]
                       [id [created changed flags (or (:recfm member) "F") (or (:lrecl member) 80)]]))
            (:read :stored) (let [member (or (fs filename) (throw (ex-info "File not found" {})))]
                              (if (= op :stored) member
                                (let [text (member-text member)]
                                  (if (and (map? member) (not= (esa390.CodePage/name) (:cpfs-codepage member)))
                                    (guest-text text) text))))
            :rename (do (check (and (fs filename) (not (fs text))
                                    (re-matches #"[A-Z0-9$#@]{1,8} [A-Z0-9$#@]{1,8}" text)) "Invalid rename, missing source or existing target")
                        (save v (+ start (* stride (mod (inc gen) 2))) cap (inc gen)
                              (vary-meta (assoc (dissoc fs filename) text (fs filename))
                                         update :dates (fn [dates] (assoc (dissoc dates filename) text (get dates filename))))) :ok)
            (:write :erase) (do (save v (+ start (* stride (mod (inc gen) 2))) cap (inc gen)
                                       (if (= op :write)
                                         (let [now (System/currentTimeMillis)
                                               [created _ flags] (if (contains? fs filename) (get-in (meta fs) [:dates filename]) [now now])]
                                           (vary-meta (assoc fs filename (replacement (fs filename) text))
                                                      assoc-in [:dates filename] (if (odd? (or flags 0)) [created now 1] [created now])))
                                         (vary-meta (dissoc fs filename) update :dates dissoc filename))) :ok)))))))
