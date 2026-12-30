;; het.clj — Session-bound, read-only Hercules tape device 181 .
;; HET.md
(ns esa390.cms.het
  (:require [esa390.host-io :as io] [clojure.string :as s])
  (:import [java.io ByteArrayInputStream ByteArrayOutputStream RandomAccessFile File]
           [java.util Base64] [java.util.zip InflaterInputStream]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Rejects faulty band data before the advancement."
  [condition msg]
  (when-not condition (throw (ex-info msg {}))))


(defn- ^{:static true :edit "2026-12-20"} bunzip
  "Uses the local decoder without shell for BZIP2 and limits output."
  [^bytes raw]
  (check (.canExecute (File. "/usr/bin/bzip2")) "HET BZIP2 requires /usr/bin/bzip2")
  (let [builder (ProcessBuilder. ^java.util.List ["/usr/bin/bzip2" "-dc"])
        _ (.clear (.environment builder))
        proc (.start (.redirectError builder java.lang.ProcessBuilder$Redirect/DISCARD))
        writer (Thread. (fn []
                          (try (with-open [out (.getOutputStream proc)] (.write out raw))
                               (catch java.io.IOException _ nil))))]
    (try
      (.start writer)
      (with-open [in (.getInputStream proc)]
        (let [data (.readNBytes in 2097153)]
          (check (<= (alength data) 2097152) "HET block exceeds 2 MiB")
          (check (zero? (.waitFor proc)) "Invalid HET BZIP2 block")
          data))
      (finally (.destroyForcibly proc) (.join writer)))))


(defn- ^{:static true :edit "2026-12-20"} expand-block
  "Unpacks the entire band block after the last segment with a fixed output limit."
  [method ^bytes raw]
  (case method
    0 raw
    1 (with-open [in (InflaterInputStream. (ByteArrayInputStream. raw))]
        (let [data (.readNBytes in 2097153)]
          (check (<= (alength data) 2097152) "HET block exceeds 2 MiB")
          data))
    2 (bunzip raw)
    (throw (ex-info "Reserved HET compression" {}))))


(defn- ^{:static true :edit "2026-12-21"} record!
  "Decode one physical HET chain before expanding its payload."
  [^RandomAccessFile f state]
  (if-let [b (try (esa390.dasd.Het/read f (:previous state))
                  (catch java.io.IOException e (throw (ex-info (.getMessage e) {} e))))]
    (let [next (assoc state :offset (.next b) :previous (.previous b))]
      (if-let [data (.data b)]
        [(update next :block inc) :data (expand-block (.codec b) data)]
        [(-> next (assoc :block 0) (update :file inc)) :mark nil]))
    [state :eot nil]))


(defn- ^{:static true :edit "2026-12-20"} advance
  "Opens only for the job and positions to the next block or file boundary."
  [{:keys [^File path offset size modified] :as state} op]
  (io/call!
   (fn []
     (check (and (= size (.length path)) (= modified (.lastModified path))) "Tape changed, remount")
     (with-open [f (RandomAccessFile. path "r")]
       (.seek f offset)
       (loop [p state out (ByteArrayOutputStream.)]
         (let [[next kind data :as result] (record! f p)]
           (cond
             (and (= op "FSF") (= kind :data)) (recur next out)
             (= op "EXTRACT")
             (if (= kind :data)
               (do (check (<= (+ (.size out) (alength ^bytes data)) 3145719) "File exceeds CMS binary limit")
                   (.write out ^bytes data 0 (alength ^bytes data))
                   (recur next out))
               (if (pos? (.size out)) [next :data (.toByteArray out)] [next :mark nil]))
             :else result)))))))


(defn ^{:static true :edit "2026-12-20"} mount
  "Check the local tape before inserting, and only the host console can select paths."
  [path]
  (let [state (io/call! (fn []
                          (let [f (.getCanonicalFile (File. ^String path))]
                            (check (and (.isFile f) (pos? (.length f))) "Expected nonempty HET file")
                            {:path f :modified (.lastModified f) :size (.length f)
                             :offset 0 :previous 0 :file 1 :block 0})))]
    (advance state "READ")
    state))


(defn ^{:static true :edit "2026-12-20"} command
  "Returns the following state and response, and the write callback must be successful before the advancement."
  [state line store!]
  (let [[_ op id] (re-matches #"TAPE\s+(READ|EXTRACT|FSF|FSR|REWIND|STATUS|UNLOAD)(?:\s+([A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]))?"
                              (s/upper-case (s/trim line)))]
    (check state "No tape mounted on 181")
    (check (and op (if (= op "EXTRACT") id (or (nil? id) (= op "READ")))) "TAPE READ [name type mode] | FSR | FSF | REWIND | STATUS | UNLOAD")
    (let [[p kind ^bytes data] (case op
                                 "STATUS" [state :ready]
                                 "UNLOAD" [nil :unloaded]
                                 "REWIND" [(assoc state :file 1 :block 0 :offset 0 :previous 0) :bot]
                                 (advance state op))
          read? (and data (#{"READ" "EXTRACT"} op))]
      (when (and read? id)
        (store! id (str "ESABIN1 " (.encodeToString (Base64/getEncoder) data))))
      [p (cond-> (assoc (select-keys p [:file :block :offset]) :device "181" :status kind
                        :rc (case kind :mark 4 :eot 8 0))
           data (assoc :length (alength data))
           (and read? id) (assoc :output id)
           (and read? (nil? id)) (assoc :hex (apply str (map #(format "%02X" (bit-and 255 %)) (take 64 data)))))])))


(defn ^{:static true :edit "2026-12-21"} read-file
  "Read one mounted tape file through its next mark without exposing the host path."
  [state]
  (check state "No tape mounted on 181")
  (advance state "EXTRACT"))


(defn ^{:static true :edit "2026-12-30"} archive
  "Validate a CMSHET1 directory and every payload from BOT without changing the session."
  [state selection]
  (check state "No tape mounted on 181")
  (let [bot (assoc state :file 1 :block 0 :offset 0 :previous 0)
        [start kind ^bytes directory] (read-file bot)
        _ (check (and (= kind :data) (< (alength directory) 131072)) "Invalid CMSHET1 directory")
        [magic & records] (s/split-lines (String. directory "US-ASCII"))
        _ (check (and (= magic "CMSHET1") (<= 1 (count records) 512)) "Expected CMSHET1 archive")
        digest (java.security.MessageDigest/getInstance "SHA-256")]
    (loop [p start rows records seen #{} files {} size 0]
      (if-let [row (first rows)]
        (let [[_ id kind len sha] (re-matches #"([A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8}) (TEXT|BINARY) ([0-9]{1,7}) ([0-9a-f]{64})" row)
              _ (check (and id (not (seen id))) "Invalid or duplicate CMSHET1 member")
              total (+ size (parse-long len))
              _ (check (<= total 16777216) "CMSHET1 expanded size limit")
              [np status ^bytes data] (read-file p)
              _ (check (and (= status :data) (= (parse-long len) (alength data))
                            (= sha (.formatHex (java.util.HexFormat/of) (.digest digest data))))
                       (str "Tape length or digest mismatch for " id))
              payload (if (= kind "TEXT")
                        (let [v (str (.decode (.newDecoder java.nio.charset.StandardCharsets/UTF_8)
                                              (java.nio.ByteBuffer/wrap data)))]
                          (check (not (re-find #"^ESA(?:BIN|TEXT|MOD|IR)1 " v)) "Reserved text envelope")
                          v)
                        (str "ESABIN1 " (.encodeToString (Base64/getEncoder) data)))]
          (recur np (next rows) (conj seen id)
                 (if (or (nil? selection) (= kind selection)) (assoc files id payload) files) total))
        (let [[end mark] (advance p "READ")]
          (check (and (= mark :mark) (= (:offset end) (:size end)) (seq files)) "Missing final tape mark, trailing data or empty selection")
          [end files])))))
