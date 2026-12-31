;; files.clj — REXX file accesses.
;; MAINTENANCE.md
(ns esa390.rexx.files
  (:require [esa390.rexx.conditions :as traps] [clojure.string :as s] [esa390.rexx.parse :as p]))


(defn ^{:static true :edit "2026-12-20"} file-id
  "Normalizes the CMS file specification."
  [name]
  (let [[fnm ft fm & extra] (s/split (s/upper-case (s/trim name)) #"[.\s]+")]
    (p/check (and (nil? extra) (every? #(and % (re-matches #"[A-Z0-9$#@]{1,8}" %)) [fnm ft])
                  (re-matches #"[A-Z]" (or fm "A"))) "Expected CMS filename filetype [mode]")
    (str fnm " " ft " " (or fm "A"))))


(defn- ^{:static true :edit "2026-12-20"} records
  "Read the record sequence."
  [read id]
  (if-let [v (read id)] (vec (s/split v #"\n" -1)) []))


(defn- ^{:static true :edit "2026-12-20"} number
  "Use the default for an omitted operand and parse decimal text otherwise."
  [x default] (if (s/blank? x) default (Integer/parseInt x)))


(defn ^{:static true :edit "2026-12-20"} stream
  "Processes the REXX stream operation."
  [{:keys [read-file write-file positions say pull] :as ctx} op [name data start]]
  (if (s/blank? name)
    (case op ("LINEOUT" "CHAROUT") (do (say (or data "")) "0")
          ("LINEIN" "CHARIN") (pull false) (throw (ex-info "Missing stream" {})))
    (let [id (file-id name)
          ;; Restrict NOTREADY to actual guest I/O. Invalid arguments remain SYNTAX.
          io! (fn [f & args]
                (try (apply f args)
                     (catch InterruptedException e (throw e))
                     (catch Exception e
                       (traps/raise! ctx "NOTREADY" id nil)
                       (throw e))))
          v (io! read-file id) lines (if v (vec (s/split v #"\n" -1)) [])
          txt (or v "") offset (get @positions id 0)
          seek #(swap! positions assoc id %)
          close #(swap! positions dissoc id)
          linepos (fn [n] (min (count lines) (count (s/split (subs txt 0 (min n (count txt))) #"\n" -1))))
          index (fn [n] (reduce + 0 (map #(inc (count %)) (take n lines))))]
      (case op
        "STREAM" (case (s/upper-case (or data "S"))
                   "C" (case (s/upper-case start)
                         ("CLOSE" "RESET" "OPEN" "OPEN READ" "OPEN WRITE") (do (close) "READY")
                         "OPEN WRITE REPLACE" (do (io! write-file id "") (close) "READY")
                         "QUERY EXISTS" (if v id "")
                         "QUERY SIZE" (str (count txt))
                         "ERROR")
                   (if v "READY" "UNKNOWN"))
        "LINES" (str (if (> offset (count txt)) 0 (max 0 (- (count lines) (dec (linepos offset))))))
        "CHARS" (str (max 0 (- (count txt) offset)))
        "LINEIN" (let [pos (if (s/blank? data) offset (index (dec (number data 1))))
                       end (or (s/index-of txt "\n" pos) (count txt))]
                   (cond (= start "0") (do (seek pos) "")
                         (or (nil? v) (> pos (count txt))) (do (traps/raise! ctx "NOTREADY" id nil) "")
                         :else (do (seek (inc end)) (subs txt pos end))))
        "CHARIN" (let [pos (min (count txt) (dec (number data (inc offset))))
                       n (number start 1) end (min (count txt) (+ n pos))]
                   (when (< (- end pos) n) (traps/raise! ctx "NOTREADY" id nil))
                   (seek end) (subs txt pos end))
        "LINEOUT" (if (nil? data) (do (close) "0")
                    (let [i (dec (number start (inc (count lines))))]
                      (p/check (<= 0 i (count lines)) "Invalid record number")
                      (io! write-file id (s/join "\n" (assoc lines i data))) "0"))
        "CHAROUT" (if (nil? data) (do (close) "0")
                    (let [pos (dec (number start (inc (count txt))))]
                      (p/check (<= 0 pos (count txt)) "Invalid character position")
                      (io! write-file id (str (subs txt 0 pos) data (subs txt (min (count txt) (+ pos (count data)))))) "0"))))))


(defn- ^{:static true :edit "2026-12-24"} positive
  "Reject zero before converting a one-based position to a storage offset."
  [x]
  (p/check (and x (re-matches #"[0-9]+" x) (pos? (number x 0))) "Expected positive integer")
  (number x 0))


(defn- ^{:static true :edit "2026-12-24"} token
  "Separate the next option from the remaining text without folding its data."
  [text]
  (let [[word tail] (s/split (s/triml (or text "")) #"\s+" 2)]
    [(s/upper-case word) tail]))


(defn- ^{:static true :edit "2026-12-24"} options
  "Parse operands separately from case-sensitive search and STRING data."
  [text initial]
  (loop [rest text opts initial]
    (let [[key tail] (token rest)
          [arg more] (token tail)
          k (keyword (s/lower-case key))]
      (p/check (not (contains? opts k)) (str "Repeated EXECIO option " key))
      (case key
        ("" ")") (do (p/check (s/blank? tail) "Unexpected trailing options") opts)
        "STRING" (assoc opts :string (or tail ""))
        ("FIFO" "LIFO" "SKIP" "FINIS") (recur tail (assoc opts k true))
        ("VAR" "STEM") (do (p/check (p/variable? arg) "Invalid REXX name")
                           (recur more (assoc opts k arg)))
        "RECFM" (do (p/check (#{"F" "V"} arg) "Expected RECFM F or V")
                    (recur more (assoc opts k arg)))
        "LRECL" (recur more (assoc opts k (positive arg)))
        "TRUNC" (if (re-matches #"\d+" arg)
                  (recur more (assoc opts k (positive arg)))
                  (recur tail (assoc opts k true)))
        ("ZONE" "MARGINS")
        (let [[end after] (token more) a (positive arg) b (if (= end "*") Integer/MAX_VALUE (positive end))]
          (p/check (<= a b) "Reversed column range")
          (recur after (assoc opts k [(dec a) b])))
        ("FIND" "LOCATE" "AVOID")
        (let [end (when (seq tail) (s/index-of tail (first tail) 1))]
          (p/check (and end (> end 1) (not (:search opts))) "Expected one delimited search")
          (recur (subs tail (inc end)) (assoc opts :search [k (subs tail 1 end)])))
        (throw (ex-info (str "Unknown EXECIO option " key) {}))))))


(defn- ^{:static true :edit "2026-12-24"} parse-request
  "Check operand combinations before consuming input or modifying a file."
  [line]
  (let [[head tail] (s/split line #"\(" 2)
        [_ amount op args] (re-matches #"EXECIO\s+(\*|\d+)\s+(DISKR|DISKW|CP|PRINT|PUNCH|CARD)(?:\s+(.+))?" (s/upper-case (s/trim head)))
        disk? (#{"DISKR" "DISKW"} op)
        write? (#{"DISKW" "PUNCH" "PRINT"} op)
        [_ fnm ft fm start fmt len] (when disk? (re-matches #"(\S+)\s+(\S+)(?:\s+([A-Z]))?(?:\s+(\d+)(?:\s+([FV])(?:\s+(\d+))?)?)?" (or args "")))
        raw (or tail "")
        opts (options (if (re-find #"(?i)(?:^|\s)STRING(?:\s|$)" raw) raw (s/replace raw #"\)\s*$" ""))
                      (cond-> {} fmt (assoc :recfm fmt) len (assoc :lrecl (positive len))))
        {:keys [var stem string fifo lifo skip zone search recfm lrecl trunc]} opts
        n (when-not (= amount "*") (number amount 0))]
    (p/check (and op (if disk? fnm (nil? args))) "Invalid EXECIO operands")
    (p/check (or (nil? n) (<= 0 n 65536)) "Invalid EXECIO count")
    (p/check (<= (count (filter identity [var stem skip fifo lifo])) 1) "Conflicting EXECIO destinations")
    (p/check (or (not var) (= n 1)) "VAR requires one record")
    (p/check (or (nil? string) (= op "CP") (and write? (= n 1) (not (or stem var)))) "Invalid STRING source")
    (p/check (or (not write?) (not (or skip search zone fifo lifo))) "Read option on output")
    (p/check (or (not zone) search) "ZONE requires a search")
    (p/check (not (and search var)) "Search requires STEM or stack")
    (p/check (or (= op "DISKW") (not (or recfm lrecl))) "Format requires DISKW")
    (p/check (or (not (true? trunc)) write?) "TRUNC requires a length")
    (assoc opts :op op :write? write? :n n :id (when disk? (file-id (str fnm " " ft " " (or fm "A"))))
           :offset (when start (dec (positive start))))))


(defn- ^{:static true :edit "2026-12-24"} columns
  "Clip a half-open column range to the actual length of a short record."
  [row bounds]
  (if-let [[a b] bounds] (subs row (min a (count row)) (min b (count row))) row))


(defn- ^{:static true :edit "2026-12-24"} matches?
  "Apply the search zone before testing a prefix, substring or exclusion."
  [{:keys [search zone]} row]
  (let [[mode pattern] search part (columns row zone)]
    (case mode :find (s/starts-with? part pattern)
               :locate (s/includes? part pattern)
               :avoid (not (s/includes? part pattern)))))


(defn- ^{:static true :edit "2026-12-24"} deliver!
  "Store the stem count at index zero. Stack searches put the position first."
  [{:keys [vars queue]} {:keys [skip stem var lifo fifo search]} data]
  (cond skip nil
        stem (do (p/assign vars (str stem "0") (count data))
                 (doseq [[i row] (map-indexed vector data)]
                   (p/assign vars (str stem (inc i)) row)))
        var (p/assign vars var (or (first data) ""))
        (or lifo (and search (not fifo))) (swap! queue #(into (vec (reverse data)) %))
        :else (swap! queue into data)))


(defn- ^{:static true :edit "2026-12-24"} cp-response
  "Consume one queued command only when STRING is absent and preserve the CP status."
  [{:keys [queue vars route-command]} {:keys [string]}]
  (p/check route-command "No CP host")
  (let [cmd (or string (first @queue))]
    (p/check (not (s/blank? cmd)) "Missing CP command")
    (when-not string (swap! queue #(vec (rest %))))
    (let [r (route-command "CP" cmd vars)
          v (if (and (map? r) (contains? r :rc))
              (or (:output r) (:response r) (:lines r) (:message r) (:text r) (:error r)) r)]
      [(or (:rc r) 0)
       (vec (mapcat #(s/split-lines (str %)) (cond (or (nil? v) (= :ok v)) [] (sequential? v) v :else [v])))])))


(defn- ^{:static true :edit "2026-12-24"} read-records!
  "Advance by records consumed, including skipped rows up to a search hit."
  [{:keys [positions read-file cards reader empty-records?] :as ctx}
                      {:keys [op id n offset search margins trunc finis] :as req}]
  (let [[rc rows] (case op
                    "CP" (cp-response ctx req)
                    "CARD" (do (p/check (and cards reader) "No reader")
                               (when (empty? @cards) (reset! cards (vec (reader))))
                               [0 @cards])
                    "DISKR" (let [v (read-file id)]
                              (p/check (or v empty-records?) (str "File not found: " id))
                              [0 (if v (s/split v #"\n" -1) [])]))
        start (or offset (if id (get @positions [:record id] 0) 0))
        batch (take (or n (count rows)) (drop start rows))
        hit (when search (first (keep-indexed #(when (matches? req %2) %1) batch)))
        used (if hit (inc hit) (count batch))
        render #(columns (columns % margins) (when trunc [0 trunc]))
        _ (p/check (<= used 65536) "EXECIO transfer limit")
        data (cond hit [(render (nth batch hit)) (str used (when id (str " " (+ start used))))]
                   search [] :else (mapv render batch))]
    (when-not (= n 0) (deliver! ctx req data))
    (when id (swap! positions assoc [:record id] (+ start used)))
    (when (= op "CARD") (swap! cards #(if finis [] (vec (drop used %)))))
    (cond (not= rc 0) rc (and search (nil? hit)) 3 (and n (< used n)) 2 :else 0)))


(defn- ^{:static true :edit "2026-12-24"} write-records!
  "Validate the entire output before publishing a job or replacing a file slice."
  [{:keys [vars queue read-file write-file attributes write-records publish]}
                       {:keys [n id op offset stem var string recfm lrecl trunc margins]}]
  (let [stack? (not (or stem var string))
        size (or n (if stem (number (p/value vars (str stem "0")) 0) (count @queue)))
        _ (p/check (<= 0 size 65536) "EXECIO transfer limit")
        source (cond stem (map #(p/value vars (str stem (inc %))) (range size))
                     var [(p/value vars var)] string [string] :else (take size @queue))
        rows (when id (records read-file id))
        i (or offset (count rows))
        old (when (and attributes (seq rows)) (attributes id))
        fmt (or recfm (:recfm old) "V")
        width (case op "PRINT" 132 "PUNCH" 80 (or lrecl (:lrecl old) (when (= fmt "F") 80)))
        limit (if (true? trunc) width trunc)
        _ (p/check (or (not trunc) limit) "Specify TRUNC length")
        _ (p/check (or (not width) (<= width 65535)) "LRECL too large")
        _ (p/check (or (not (seq rows)) (not (or recfm lrecl))
                       (and (= fmt (:recfm old)) (= width (:lrecl old)))) "Cannot change existing record format")
        _ (p/check (or (not width) (<= (* size width) 16777216) (not= fmt "F")) "Fixed output too large")
        format-row (fn [r]
                     (let [v (columns (columns (str r) margins) (when limit [0 (min limit (or width limit))]))]
                       (p/check (not (s/includes? v "\n")) "Embedded line break")
                       (p/check (or (nil? width) (<= (count v) width)) "Record too long")
                       (if (= fmt "F") (str v (.repeat " " (- width (count v)))) v)))
        data (mapv format-row source)
        cnt (count data)]
    (when (pos? cnt)
      (if id
        (let [_ (p/check (<= i (count rows)) "Invalid start record")
              text (s/join "\n" (concat (take i rows) data (drop (+ i cnt) rows)))]
          (if (or recfm lrecl)
            (do (p/check write-records "Record attributes unavailable")
                (write-records id text (cond-> {:recfm fmt} width (assoc :lrecl width))))
            (write-file id text)))
        (do (p/check publish "No spool device") (publish op data)))
      (when stack? (swap! queue #(vec (drop cnt %)))))
    (if (< cnt size) 2 0)))


(defn ^{:static true :edit "2026-12-24"} execio
  "Run one validated REXX transfer. Zero-count CP still issues the command."
  [{:keys [positions cards] :as ctx} line]
  (let [{:keys [id n finis op write?] :as req} (parse-request line)
        rc (cond (and (= n 0) (not= op "CP")) 0
                 write? (write-records! ctx req)
                 :else (read-records! ctx req))]
    (when (and finis id) (swap! positions dissoc [:record id] id))
    (when (and finis cards (= op "CARD")) (reset! cards []))
    rc))
