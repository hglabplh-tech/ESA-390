;; See C-DEVICES.md for guest record conventions and the private SVC ABI.
(ns esa390.cdevices
  (:require [esa390.rexx.panel :as rp] [esa390.rexx.parse :as parse] [esa390.subsystem3270 :as t]
            [esa390.panel-stream :as ps] [esa390.cms.script :as script] [esa390.rexx.runtime :as rx] [clojure.string :as s] [esa390.cc :as cc] [esa390.dasd :as d]
            [esa390.jcl :as jcl] [esa390.vsam :as vs] [esa390.mvs.storage :as storage])
  (:import [esa390.c GuestC Heap Streams$Device]
           [java.io ByteArrayOutputStream]))


(defn ^{:static true :edit "2026-12-21"} check
  "Reject a request before the backing device changes."
  [x msg] (when-not x (throw (ex-info msg {}))) x)


(defn ^{:static true :edit "2026-12-21"} raw
  "Encode one-byte guest stream characters."
  [^String text] (.getBytes text "ISO-8859-1"))


(defn ^{:static true :edit "2026-12-21"} text
  "Decode stream characters without invoking the platform charset."
  [^bytes data] (String. data "ISO-8859-1"))


(defn ^{:static true :edit "2026-12-21"} lines
  "Convert a text stream to logical records, preserving empty records but not a phantom final line."
  [data]
  (let [t (text data)]
    (if (empty? t) [] (s/split (s/replace-first t #"\r?\n$" "") #"\r?\n" -1))))


(defn ^{:static true :edit "2026-12-21"} join-records
  "Concatenate fixed binary records or newline-terminate each decoded text record."
  [rows binary?]
  (let [out (ByteArrayOutputStream.)]
    (doseq [^bytes row rows]
      (check (<= (+ (.size out) (alength row)) 4194304) "Input too large")
      (.writeBytes out (if binary? row (raw (str (s/trimr (String. row "Cp037")) "\n")))))
    (.toByteArray out)))


(defn ^{:static true :edit "2026-12-21"} records
  "Require complete binary records and enforce the logical length of each text record."
  [^bytes data binary? length variable?]
  (if binary?
    (do (check (and (pos? length) (zero? (mod (alength data) length))) "Partial binary record")
        (mapv #(java.util.Arrays/copyOfRange data (int %) (int (+ % length))) (range 0 (alength data) length)))
    (mapv #(do (check (<= (count %) length) "Record too long")
               (d/encode % (if variable? (count %) length))) (lines data))))


(defn ^{:static true :edit "2026-12-21"} writable?
  "Identify every mode that can modify a stream, including update modes."
  [mode] (or (not (s/starts-with? mode "r")) (s/includes? mode "+")))


(defn ^{:static true :edit "2026-12-21"} show-panel
  "Decode an editable guest panel and collect visible input in C row-major order."
  [source driver]
  (let [fields (:fields (ps/parse-source source))
        screen (t/build-panel fields)
        reply (t/panel-result screen (driver screen fields))]
    (rp/filled fields (:values reply) false)))


(defn ^{:static true :edit "2026-12-21"} local-exec
  "Run a linked EXEC without granting a batch job access to a CP session."
  [source emit io]
  (binding [rx/*io* (merge {:input (constantly nil) :say emit} io)]
    (script/execute :rexx source [] (constantly {:rc -3}))))


(defn- ^{:static true :edit "2026-12-21"} strings
  "Copy a counted REXX stem while keeping its exit code separate from all data."
  [{:keys [rc variables]} stem]
  (if (empty? stem) [rc]
    (let [prefix (parse/stem-name stem)
          n (parse-long (get variables (str prefix 0) ""))]
      (check (and n (<= 0 n 4096)) "Invalid stem count")
      (into [rc] (for [i (range 1 (inc n))] (get variables (str prefix i) ""))))))


(defn ^{:static true :edit "2026-12-21"} device
  "Bind standard streams and spool names to a guest. Delegate private filenames to its resolver."
  [{:keys [emit input reader publish resolve panel exec mvs cics]}]
  (reify Streams$Device
    (cics [_ index data key] ((check cics "No CICS task") index data key))
    (invoke [_ op member stem]
      (try
        (let [id (s/upper-case member)]
          (when-not (= op "system") (check (re-matches #"[A-Z0-9@$#]{1,8}" id) "Invalid member"))
          (into-array String (map str (case op
                                        "system" [(if mvs 0 8)]
                                        "panel" (into [0] ((check panel "Panel unavailable") id))
                                        "rexx" (strings ((check exec "EXEC unavailable") id) stem)))))
        (catch Exception _ (into-array String ["8"]))))
    (transfer [_ name mode data]
      (let [bin (s/includes? mode "b") write? (writable? mode)
            name (get {"RDR" "READER" "PUN" "PUNCH" "PRT" "PRINTER"} name name)]
        (case name
          ("STDOUT" "STDERR" "CONSOLE" "TERM3270" "STDIN")
          (cond data (do (doseq [row (lines data)] (emit row)) (byte-array 0))
                (and (s/starts-with? mode "r") input) (input)
                :else (byte-array 0))
          "READER" (do (check (and reader (not write?)) "Reader is input only")
                       (join-records (map #(d/encode % 80) (reader)) bin))
          ("PUNCH" "PRINTER")
          (let [width (if (= name "PUNCH") 80 132)]
            (check (and write? (not (s/includes? mode "+")) publish) "Output device unavailable")
            (when (and data (pos? (alength ^bytes data)))
              (let [rows (if bin (mapv #(String. ^bytes % "Cp037") (records data true width false)) (lines data))]
                (check (every? #(<= (count %) width) rows) "Spool record too long")
                (publish name rows)))
            (byte-array 0))
          (resolve name mode data))))))


(defn ^{:static true :edit "2026-12-21"} dataset
  "Resolve a checked sequential DD or a VSAM scan/append stream on an already mounted volume."
  [{:keys [volume name status vsam spool dummy] :as dd} mode data emit]
  (check dd "Unknown DD")
  (when (or (= status "MOD") (s/starts-with? mode "a"))
    (check (not (s/includes? mode "+")) "Use separate DD read and append streams"))
  (when (writable? mode)
    (check (and (not= status "SHR") (or volume spool dummy)) "Read-only DD"))
  (let [bin (s/includes? mode "b")
        append? (or (s/starts-with? mode "a") (= status "MOD"))
        len (or (when volume (:lrecl (d/info volume name))) (:lrecl dd) (if spool 132 80))]
    (cond
      vsam
      (with-open [h (vs/open volume name)]
        (when (writable? mode) (check (#{"a" "ab"} mode) "VSAM permits scan or append"))
        (cond data (let [spec (.-spec h)
                         org (str (.org spec))
                         step (if (= org "LDS") 4096 1)
                         first-address (if (#{"KSDS" "ESDS"} org) 0
                                         (if-let [row (last (vs/scan h))]
                                           (+ step (:address row)) (if (= org "LDS") 0 1)))
                         rows (records data bin (.max spec) (not= (.average spec) (.max spec)))]
                     (doseq [[i row] (map-indexed vector rows)]
                       (vs/put! h (+ first-address (* step i)) row))
                     nil)
              append? (byte-array 0)
              :else (join-records (map #(byte-array (map unchecked-byte (:data %))) (vs/scan h)) bin)))
      data
      (let [rows (records data bin len (or spool (and volume (= "V" (:recfm (d/info volume name))))))]
        (doseq [row (:spool (jcl/output! (cond-> dd append? (assoc :status "MOD")) rows))] (emit row))
        (when-not (or append? spool) (byte-array 0)))
      (or (s/starts-with? mode "w") append?) (byte-array 0)
      :else (join-records (jcl/input dd) bin))))


(defn ^{:static true :edit "2026-12-21"} batch
  "Restrict batch access to assigned DDs, SYSIN and the job output collector."
  [files emit & [mvs lookup]]
  (device {:emit emit :mvs mvs :exec #(local-exec (lookup %) emit {})
           :input #(if-let [dd (files "SYSIN")] (dataset dd "r" nil emit) (byte-array 0))
           :reader #(map (fn [b] (String. ^bytes b "Cp037")) (jcl/input (files "SYSIN")))
           :publish (fn [n rows]
                      (if-let [dd (files (if (= n "PUNCH") "SYSPUNCH" "SYSPRINT"))]
                        (dataset dd "w" (raw (s/join "\n" rows)) emit)
                        (do (check (= n "PRINTER") "Assign SYSPUNCH") (doseq [row rows] (emit row)))))
           :resolve (fn [n m b]
                      (let [[_ dd] (re-matches #"DD:([A-Z0-9@$#]{1,8})" n)]
                        (dataset (or (files dd) (when (= dd "SYSPRINT") {:spool true})) m b emit)))}))


(defn ^{:static true :edit "2026-12-21"} storage-service
  "Allocate aligned storage below (4) or above (120) the line. Release with 5 or 120 and zero length."
  [cpu [_ _ _ code]]
  (let [p (cc/reg cpu 1) n (cc/reg cpu 0) above (= code 120)
        limit (count (:memory cpu)) start (max 8 (* 8 (quot (+ 7 (or (last (:program-locations cpu)) 4096)) 8)))
        free (or (:free cpu) (atom (sorted-map start (- limit start))))
        busy (or (:allocated cpu) (atom {}))
        state (assoc cpu :free free :allocated busy)
        ok (cc/put-r state 15 0)]
    (locking free
      (if (or (= code 5) (and above (zero? n)))
        (if-let [len (and (or (not above) (>= p Heap/LINE)) (@busy p))]
          (do (swap! busy dissoc p) (swap! free storage/release p len) ok)
          (cc/put-r state 15 8))
        (let [size (* 8 (quot (+ n 7) 8))
              [a len addr] (first (for [[base length] @free
                                        :let [pos (if above (max Heap/LINE base) base)]
                                        :when (and (pos? n) (<= (+ pos size) (min (+ base length) (if above limit Heap/LINE))))]
                                    [base length pos]))]
          (if addr
            (do (swap! free #(cond-> (dissoc % a)
                               (< a addr) (assoc a (- addr a))
                               (< (+ addr size) (+ a len)) (assoc (+ addr size) (- (+ a len) addr size))))
                (swap! busy assoc addr size)
                (cc/put-r ok 1 addr))
            (cc/put-r state 15 4)))))))


(defn ^{:static true :edit "2026-12-21"} service
  "Run the length-prefixed C payload in a private checked arena bounded by the current guest."
  [driver]
  (fn [cpu _]
    (let [p (cc/reg cpu 1) n (cc/number-of (cc/read-b cpu p 4))
          _ (check (<= 1 n 65536) "C payload length")
          bytes (byte-array (map unchecked-byte (cc/read-b cpu (+ p 4) n)))
          start (max (+ p 4 n) (or (last (:program-locations cpu)) 0))
          _ (check (empty? (some-> cpu :allocated deref)) "Release supervisor storage before C entry")
          program (GuestC. (String. bytes "UTF-8"))
          rc (.run program (Heap. start (count (:memory cpu))) driver)]
      (cc/put-r cpu 15 rc))))
