;; See C-DEVICES.md for guest record conventions and the private SVC ABI.
(ns esa390.cdevices
  (:require [esa390.rexx.panel :as rp] [esa390.rexx.parse :as parse] [esa390.subsystem3270 :as t]
            [esa390.panel-stream :as ps] [esa390.cms.script :as script] [esa390.rexx.runtime :as rx] [clojure.string :as s] [esa390.cc :as cc] [esa390.dasd :as d]
            [esa390.assembly :as asm] [esa390.interpreter :as vm] [esa390.PSW :as psw] [esa390.jcl :as jcl] [esa390.vsam :as vs] [esa390.mvs.storage :as storage])
  (:import [esa390.c GuestC Heap Streams$Device TcpConnection]
           [java.io ByteArrayOutputStream]))


(defn ^{:static true :edit "2026-12-21"} check
  "Reject a request before the backing device changes."
  [x msg] (when-not x (throw (ex-info msg {}))) x)


(defn ^{:static true :edit "2026-12-21"} raw
  "Encode one-byte guest stream characters."
  [^String text] (.getBytes text (esa390.CodePage/cText)))


(defn ^{:static true :edit "2026-12-21"} text
  "Decode stream characters without invoking the platform charset."
  [^bytes data] (String. data (esa390.CodePage/cText)))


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


(def ^{:dynamic true :static false :edit "2026-12-25"} *named-inputs*
  "PL/I preserves visible empty fields and the AID key. C keeps the historical packed list."
  false)


(defn ^{:static true :edit "2026-12-21"} show-panel
  "Decode an editable guest panel and collect visible input in C row-major order."
  ([source driver] (show-panel source driver false))
  ([source driver compiled?]
  (let [fields (:fields ((if compiled? ps/decode ps/parse-source) source))
        screen (t/build-panel fields)
        reply (t/panel-result screen (driver screen fields))]
    (if *named-inputs*
      (into [(s/upper-case (name (:key reply)))]
            (mapcat (fn [{:keys [id text]}]
                      [(s/upper-case (name id)) (or (get (:values reply) id text) "")])
                    (sort-by (juxt :row :col) (filter #(and (:input %) (not (:hidden %))) fields))))
      (rp/filled fields (:values reply) false)))))


(defn ^{:static true :edit "2026-12-24"} linked-exec
  "Look up only the validated member and expose the remaining text as one REXX argument."
  [line lookup emit io]
  (let [[name tail] (s/split line #"\s+" 2)]
    (binding [rx/*io* (merge {:input (constantly nil) :say emit} io
                             {:arguments (if tail [tail] [])})]
      (script/execute :rexx (lookup name) [] (constantly {:rc -3})))))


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


(defn ^{:static true :edit "2026-12-22"} call-assembler
  "Call a bounded single-section integer subroutine in private problem-state memory."
  [source args]
  (check (and (<= 1 (count source) 8192) (<= (count args) 16)) "Assembler helper limits")
  (let [{:keys [instructions bytes locations entry sections]} (asm/assemble source {:max-image 49152})
        start (.indexOf locations entry) end (count bytes)
        ;; Only pure register, storage and control-flow instructions; no SVC or I/O.
        allowed #{:LA :L :LR :LHI :LH :ST :STH :STC :LM :STM :A :AH :AHI :AR :S :SH :SR
                  :M :MH :MS :MSR :CR :C :CH :CHI :LTR :NR :N :OR :O :XR :X
                  :SLL :SRL :SLA :SRA :MVC :CLC :MVI :CLI :BCR :BC :BAS :BASR :BAL :BALR :BCT :BCTR}
        _ (check (and (nil? sections) (<= 0 start) (<= 1 end 49152)
                      (every? #(allowed (first %)) instructions)) "Invalid assembler helper")
        plist 49152 data 49408 save 49664
        cpu (-> (vm/initial-state)
                (assoc :pc start :psw (psw/new-psw {:problem 1 :amode31 1})
                       :program-locations (conj locations end)
                       :memory (into (vec bytes) (repeat (- 65536 end) 0)))
                (cc/put-r 0 (count args)) (cc/put-r 1 (if (seq args) plist 0))
                (cc/put-r 13 save) (cc/put-r 14 end) (cc/put-r 15 entry))
        cpu (reduce (fn [c [i value]]
                      (let [p (+ data (* 4 i))]
                        (-> c (cc/write-b p (cc/octets value))
                            (cc/write-b (+ plist (* 4 i))
                                        (cc/octets (if (= i (dec (count args))) (bit-or p 0x80000000) p))))))
                    cpu (map-indexed vector args))
        ;; A return must branch explicitly to the private return address.
        returned (atom false)
        result (vm/run instructions {:cpu cpu :max-steps 10000
                                     :trace (fn [before ir after]
                                              (when (= (count instructions) (:pc after))
                                                (reset! returned (and (= :BCR (first ir))
                                                                      (= [15 14] (subvec ir 3))
                                                                      (= end (bit-and 0x7fffffff (cc/reg before 14)))))))})]
    (check @returned "Assembler helper must return with BR 14")
    (cc/reg result 15)))


(defn ^{:static true :edit "2026-12-22"} fullword-args
  "Read a conventional high-bit-terminated pointer vector of signed scalar fullwords."
  [cpu ptr n]
  (check (and (<= 0 n 16) (or (zero? n) (and (pos? ptr) (zero? (mod ptr 4))))) "Invalid C argument list")
  (int-array
   (for [i (range n)
         :let [word (cc/number-of (cc/read-b cpu (+ ptr (* 4 i)) 4))
               addr (bit-and word 0x7fffffff)]]
     (do (check (and (= (= i (dec n)) (bit-test word 31))
                     (pos? addr) (zero? (mod addr 4))) "Invalid C argument pointer")
         (unchecked-int (cc/number-of (cc/read-b cpu addr 4)))))))


(def ^:dynamic *command-depth* 0)


(defn- ^{:static true :edit "2026-12-24"} command-result
  "Return the guest status followed by console lines. Never invoke a host shell."
  [route environment line]
  (try
    (check (and route (< *command-depth* 8)) "Command environment unavailable or nesting limit")
    (check (and (not (s/blank? line)) (not (re-find #"[\r\n]" line))) "Expected one guest command")
    (let [r (binding [*command-depth* (inc *command-depth*)] (route environment line))
          result (if (and (map? r) (contains? r :rc))
                   (or (:error r) (:output r) (get-in r [:response :output]) (:response r)
                       (:lines r) (:message r) (:text r) (:result r)) r)
          rows (cond (or (nil? result) (= :ok result)) []
                     (sequential? result) result :else [result])]
      (into [(or (:rc r) 0)] (mapcat #(if (= "" %) [""] (s/split-lines (str %))) rows)))
    (catch Exception e [(or (:rc (ex-data e)) 8) (or (.getMessage e) "Command failed")])))


(defn ^{:static true :edit "2026-12-21"} device
  "Bind standard streams and spool names to a guest. Delegate private filenames to its resolver."
  [{:keys [emit input reader publish resolve panel exec list-call mvs cics named-ipc guest-command cluster rx-control rx-request]}]
  (reify Streams$Device
    (namedIpc [_] named-ipc)
    (openVsam [_ id write] (when cluster (cluster id write)))
    (openTcp [_ endpoint] (TcpConnection/open endpoint))
    (assemble [_ source args]
      (try (int-array [(call-assembler source args)])
           (catch Exception _ (int-array 0))))
    (cics [_ index data key] ((check cics "No CICS task") index data key))
    (invoke [_ op member stem]
      (try
        (let [;; Validate only the program identifier. Uppercasing the tail would
              ;; corrupt mixed-case PARSE ARG data and quoted user input.
              [name tail] (if (= op "rexx") (s/split (s/trim member) #"\s+" 2) [member])
              id (s/upper-case name)]
          (when-not (#{"system" "available"} op) (check (re-matches #"[A-Z0-9@$#]{1,8}" id) "Invalid member"))
          (into-array String (map str (case op
                                        ("lstopen" "lstget" "lstput") [(if list-call (list-call op stem)
                                                                 (if (= op "lstget") "" "8"))]
                                        "rxenv" [(if rx-control (rx-control stem) 12)]
                                        "rxword" [(if-let [cell (:word rx-request)] @cell 0)]
                                        "rxset" [(if-let [cell (:word rx-request)]
                                                   (do (reset! cell (Integer/parseInt stem)) 0) 12)]
                                        "rxcmd" [(or (:command rx-request) "")]
                                        "rxname" [(or (:name rx-request) "")]
                                        "system" [(if mvs 0 8)]
                                        "available" [(if guest-command 0 8)]
                                        "command" (command-result guest-command id stem)
                                        "pli-panel" (binding [*named-inputs* true] (into [0] ((check panel "Panel unavailable") id)))
                                        "panel" (into [0] ((check panel "Panel unavailable") id))
                                        "rexx" (strings ((check exec "EXEC unavailable") (if tail (str id " " tail) id)) stem)))))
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
  [files emit & [mvs lookup named-ipc]]
  (device {:emit emit :mvs mvs :named-ipc named-ipc :exec #(linked-exec % lookup emit (if mvs {:initial-env "MVS" :default-env "COMMAND" :tcpip-enabled true} {:tcpip-enabled true}))
           :cluster (fn [id write]
                      (when-let [[_ key] (re-matches #"DD:([A-Z0-9@$#]{1,8})" id)]
                        (let [{:keys [volume name status vsam]} (files key)]
                          (when vsam
                            (check (or (not write) (not= "SHR" status)) "Read-only VSAM DD")
                            (vs/open volume name)))))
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


(def ^:dynamic *command-words*
  "Foreground CRUN arguments captured when installing the guest service."
  nil)


(defn ^{:static true :edit "2026-12-24"} command-words
  "Keep empty quoted operands and embedded spaces. No shell is involved."
  [program tail]
  (loop [chars (seq tail) quoted false token nil words [program]]
    (if-let [ch (first chars)]
      (cond
        (= ch \") (recur (next chars) (not quoted) (or token "") words)
        (and (not quoted) (Character/isWhitespace ^char ch))
        (recur (next chars) false nil (if token (conj words token) words))
        :else (recur (next chars) quoted (str token ch) words))
      (do (check (not quoted) "Unclosed quote in CRUN")
          (into-array String (if token (conj words token) words))))))


(defn ^{:static true :edit "2026-12-21"} service
  "Run a normal or callable length-prefixed C payload in a private checked arena."
  [driver & [cancelled?]]
  (let [words *command-words*
        cancel (reify java.util.function.BooleanSupplier
                 (getAsBoolean [_] (boolean (when cancelled? (cancelled?)))))]
    (fn [cpu _]
      (let [p (cc/reg cpu 1) length (unchecked-int (cc/number-of (cc/read-b cpu p 4)))
          callable? (neg? length) n (Math/abs (long length))
          _ (check (and (not (neg? p)) (<= 1 n 2097152)) "C payload length")
          bytes (byte-array (map unchecked-byte (cc/read-b cpu (+ p 4) n)))
          start (max (+ p 4 n) (or (last (:program-locations cpu)) 0))
          _ (check (empty? (some-> cpu :allocated deref)) "Release supervisor storage before C entry")
          source (esa390.c.CImage/decode bytes)
          pli? (.startsWith source "PLI1\u0000")
          program (when-not pli? (GuestC. source))
          heap (Heap. start (count (:memory cpu)))
          rc (cond
               pli? (.runWords (esa390.pli.Pli. (subs source 5)) driver cancel
                              (int (- (count (:memory cpu)) start))
                              (if callable? (fullword-args cpu (cc/reg cpu 2) (cc/reg cpu 0)) (int-array 0)))
               callable?
               (.runWithArgs program heap driver (fullword-args cpu (cc/reg cpu 2) (cc/reg cpu 0)) cancel)
                :else (if words (.runCommand program heap driver cancel words)
                         (.run program heap driver cancel)))]
        (cc/put-r cpu 15 rc)))))
