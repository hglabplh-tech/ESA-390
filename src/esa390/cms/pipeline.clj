;; PIPE.md — bounded CMS record pipeline dispatcher.
(ns esa390.cms.pipeline
  "Linear CMS pipelines, with explicit record sources, filters and sinks."
  (:require [clojure.string :as s] [esa390.commands :as cmd]
            [esa390.rexx.parse :as p]))


(def ^:dynamic *depth* 0)


(def ^:private max-rows 65536)


(def ^:private max-bytes (* 4 1024 1024))


(defn ^{:static true :edit "2026-12-22"} check
  "Reject unsupported or invalid pipeline operands."
  [v msg] (when-not v (throw (ex-info msg {:rc 8}))) v)


(defn ^{:static true :edit "2026-12-22"} bounded
  "Realize a stream within the interpreter's record and storage quota."
  [rows]
  (loop [xs (seq rows) n 0 size 0 out (transient [])]
    (if-let [row (first xs)]
      (let [row (str row) size (+ size 1 (count row))]
        (check (and (< n max-rows) (<= size max-bytes)) "PIPE record or storage quota")
        (recur (next xs) (inc n) size (conj! out row)))
      (persistent! out))))


(defn ^{:static true :edit "2026-12-22"} stages
  "Split top-level stages; quoted operands and slash-delimited strings protect separators."
  [text]
  (check (and (string? text) (<= (count text) 16384)) "PIPE command length limit")
  (let [[_ sep tail] (re-matches #"(?is)\s*\(\s*SEP(?:ARATOR)?\s+([^\s()])\s*\)\s*(.*)" text)
        sep (if sep (first sep) \|)
        text (or tail text)]
    (check (not (#{\' \" \/} sep)) "Invalid pipeline separator")
    (loop [xs (seq text) part "" quote nil slash-left 0 out []]
      (if-let [c (first xs)]
        (cond
          quote (recur (next xs) (str part c) (when-not (= c quote) quote) slash-left out)
          (pos? slash-left) (recur (next xs) (str part c) nil (if (= c \/) (dec slash-left) slash-left) out)
          (= c sep) (do (check (not (s/blank? part)) "Empty PIPE stage")
                         (check (< (count out) 63) "PIPE stage limit")
                         (recur (next xs) "" nil 0 (conj out (s/trim part))))
          (#{\' \"} c) (recur (next xs) (str part c) c 0 out)
          (and (= c \/)
               (re-find #"(?i)^\s*(LOCATE|NLOCATE|CHANGE|SPLIT|CHOP|SPECS?)\b" part))
          (recur (next xs) (str part c) nil (if (re-find #"(?i)^\s*CHANGE\s*$" part) 2 1) out)
          :else (recur (next xs) (str part c) nil 0 out))
        (do (check (and (nil? quote) (zero? slash-left) (not (s/blank? part))) "Incomplete PIPE stage")
            (conj out (s/trim part)))))))


(defn ^{:static true :edit "2026-12-22"} literal
  "Remove optional quote or delimiter around a string argument."
  [arg]
  (let [arg (or arg "")]
    (if (and (>= (count arg) 2) (#{\' \" \/} (first arg)) (= (first arg) (last arg)))
      (subs arg 1 (dec (count arg))) arg)))


(defn ^{:static true :edit "2026-12-22"} number
  "Read a bounded nonnegative integer."
  [arg]
  (let [n (parse-long (or arg ""))]
    (check (and n (<= 0 n max-rows)) "Invalid PIPE count") n))


(defn ^{:static true :edit "2026-12-22"} select-count
  "Parse TAKE/DROP count and FIRST/LAST selection."
  [arg]
  (let [[_ side n] (re-matches #"(?i)(?:(FIRST|LAST)\s+)?(\d+)" (or arg "1"))]
    (check n "Expected [FIRST|LAST] count")
    [(= "LAST" (s/upper-case (or side ""))) (number n)]))


(defn ^{:static true :edit "2026-12-22"} fields
  "Extract a one-based inclusive column range."
  [row spec]
  (let [[_ a b] (re-matches #"(\d+)(?:-(\d+|\*))?" spec)
        start (when a (number a))
        end (if (= b "*") (count row) (when a (number (or b a))))]
    (check (and start (pos? start) (or (= b "*") (>= end start))) "Invalid column range")
    (subs row (min (count row) (dec start)) (min (count row) (max (dec start) end)))))


(defn ^{:static true :edit "2026-12-22"} specs
  "Build a record from column ranges, NUMBER and literals placed at columns or NEXT."
  [row index arg]
  (let [tokens (re-seq #"/[^/]*/|\S+" (or arg ""))]
    (check (and (seq tokens) (even? (count tokens))) "SPECS requires item/position pairs")
    (reduce (fn [out [item place]]
              (let [part (cond
                           (s/starts-with? item "/") (literal item)
                           (= "NUMBER" (s/upper-case item)) (str (inc index))
                           :else (fields row item))
                    col (if (= "NEXT" (s/upper-case place)) (count out) (dec (number place)))
                    _ (check (and (>= col 0) (<= (+ col (count part)) max-rows)) "SPECS output column limit")
                    out (str out (apply str (repeat (max 0 (- (+ col (count part)) (count out))) \space)))]
                (str (subs out 0 col) part (subs out (+ col (count part))))))
            "" (partition 2 tokens))))


(defn ^{:static true :edit "2026-12-22"} command-result
  "Convert a CP or CMS command response to its independent RC and record stream."
  [f env arg]
  (check (and f (not (s/blank? arg))) "Missing command stage")
  (check (not= "PIPE" (first (cmd/split-line arg))) "Nested PIPE not supported")
  (let [result (try (f env arg)
                    (catch Exception e {:rc (or (:rc (ex-data e)) 8) :error (.getMessage e)}))
        rc (get result :rc 0)
        data (cond
               (or (nil? result) (= :ok result)) nil
               (and (map? result) (contains? result :rc)) (or (:error result) (:output result) (:response result) (:lines result) (:message result))
               :else result)]
    [rc (bounded (mapcat #(s/split (str %) #"\n" -1) (cond (nil? data) [] (sequential? data) data :else [data])))]))


(defn ^{:static true :edit "2026-12-22"} transform
  "Apply one built-in filter to the current records."
  [op arg rows]
  (case op
    "SORT" (let [[direction range] (if (re-find #"(?i)^(ASCENDING|DESCENDING)(?:\s|$)" (or arg ""))
                                    (s/split (s/upper-case arg) #"\s+" 2)
                                    ["ASCENDING" arg])
                 sorted (sort-by #(if (s/blank? range) % (fields % range)) rows)]
             (if (= direction "DESCENDING") (reverse sorted) sorted))
    "REVERSE" (reverse rows)
    "UNIQUE" (distinct rows)
    ("UPPER" "LOWER" "XLATE" "TRANSLATE") (let [mode (if (#{"UPPER" "LOWER"} op) op (s/upper-case (or arg "UPPER")))]
                                          (check (#{"UPPER" "LOWER"} mode) "XLATE UPPER or LOWER")
                                          (map (if (= mode "UPPER") s/upper-case s/lower-case) rows))
    "LOCATE" (filter #(s/includes? % (literal arg)) rows)
    "NLOCATE" (remove #(s/includes? % (literal arg)) rows)
    "FIND" (filter #(s/starts-with? % (literal arg)) rows)
    "NFIND" (remove #(s/starts-with? % (literal arg)) rows)
    ("TAKE" "DROP") (let [[last? n] (select-count arg)]
                      ((if last? (if (= op "TAKE") take-last drop-last)
                           (if (= op "TAKE") take drop)) n rows))
    "COUNT" (let [mode (s/upper-case (or arg "LINES"))]
              [(str (case mode
                      ("LINES" "RECORDS") (count rows)
                      ("BYTES" "CHARS") (reduce + 0 (map count rows))
                      "WORDS" (reduce + 0 (map #(count (re-seq #"\S+" %)) rows))
                      (check false "COUNT LINES, BYTES or WORDS")))])
    "CHOP" (if (re-matches #"\d+" (or arg ""))
             (let [n (number arg)] (map #(subs % 0 (min n (count %))) rows))
             (let [pat (literal arg)] (check (seq pat) "CHOP string or column")
               (map #(if-let [i (s/index-of % pat)] (subs % 0 i) %) rows)))
    "STRIP" (let [mode (s/upper-case (or arg "BOTH"))]
              (check (#{"BOTH" "LEADING" "TRAILING"} mode) "STRIP BOTH, LEADING or TRAILING")
              (map (case mode "LEADING" s/triml "TRAILING" s/trimr s/trim) rows))
    "CHANGE" (let [[_ old new] (re-matches #"(?s)/([^/]+)/([^/]*)/" (or arg ""))]
               (check old "CHANGE /old/new/") (map #(s/replace % old new) rows))
    "SPLIT" (let [pat (literal arg)] (check (seq pat) "SPLIT delimiter")
              (mapcat #(s/split % (re-pattern (java.util.regex.Pattern/quote pat)) -1) rows))
    "JOIN" (let [sep (literal arg)]
             (check (<= (+ (reduce + 0 (map count rows)) (* (max 0 (dec (count rows))) (count sep))) max-bytes) "JOIN quota")
             [(s/join sep rows)])
    "DUPLICATE" (let [n (number (or arg "1"))] (mapcat #(repeat (inc n) %) rows))
    ("SPECS" "SPEC") (map-indexed #(specs %2 %1 arg) rows)
    nil))


(defn ^{:static true :edit "2026-12-22"} network-stage
  "Translate supported IBM TCPCLIENT address/port operands to the authorized TCP driver."
  [driver op arg rows]
  (check driver "TCPIP unavailable")
  (if (= op "TCPCLIENT")
    (let [[host port stack transport & extra] (s/split (s/trim (or arg "")) #"\s+")]
      (check (and host port (or (nil? stack) (= "TCPIP" (s/upper-case stack)))
                  (or (nil? transport) (= "TCP" (s/upper-case transport))) (empty? extra))
             "TCPCLIENT IPv4 port [TCPIP [TCP]]")
      (driver (str host ":" port) rows))
    (driver (if (= op "TCPIP") arg (str op " " arg)) rows)))


(defn ^{:static true :edit "2026-12-22"} execute!
  "Execute a linear pipeline using the same authorized CMS and CP session callbacks."
  [{:keys [me native! store queue vars pipe-command input tcp-stage] :as ctx} file text]
  (check (< *depth* 1) "Nested PIPE not supported")
  (binding [*depth* (inc *depth*)]
    (let [[source & tail] (stages text)
          [op arg] (cmd/split-line source)
          [rc rows] (case op
                      ("<" "DISK") [0 (s/split (native! (str "TYPE " (file arg))) #"\n" -1)]
                      "LITERAL" [0 [(literal arg)]]
                      "STACK" [0 (first (reset-vals! queue []))]
                      ("CONSOLE" "CONS") [0 (if input (take max-rows (take-while some? (repeatedly input))) (first (reset-vals! queue [])))]
                      "STEM" (let [stem (p/stem-name arg)]
                               (check vars "REXX required")
                               [0 (mapv #(p/value vars (str stem %)) (range 1 (inc (number (p/value vars (str stem "0"))))))])
                      "VAR" (do (check vars "REXX required") [0 [(p/value vars (s/upper-case arg))]])
                      ("CP" "CMS") (command-result pipe-command op arg)
                      ("TCPIP" "TCPCLIENT" "HTTP" "QUIC" "QUICHEX") [0 (network-stage tcp-stage op arg [])]
                      (cmd/unknown "PIPE input" op #{}))
          result (loop [rows (bounded rows) parts tail]
                   (if-let [stage (first parts)]
                     (let [[op arg] (cmd/split-line stage) more (next parts)]
                       (if-let [changed (if (#{"TCPIP" "TCPCLIENT" "HTTP" "QUIC" "QUICHEX"} op)
                                          (network-stage tcp-stage op arg rows)
                                          (transform op arg rows))]
                         (recur (bounded changed) more)
                         (do (check (nil? more) "Output must be the final stage")
                             (case op
                               ("CONSOLE" "CONS") (s/join "\n" rows)
                               "HOLE" :ok
                               ("STACK" "QUEUE") (do (swap! queue #(bounded (concat % rows))) :ok)
                               "STEM" (do (check vars "REXX required") (p/collect! vars arg rows false) :ok)
                               "VAR" (do (check vars "REXX required") (check (<= (count rows) 1) "VAR requires one record")
                                         (p/assign vars (s/upper-case arg) (or (first rows) "")) :ok)
                               (">" "DISK" ">>") (let [dest (file arg) exists (seq (native! (str "FILELIST " dest)))]
                                                   (when-not (= op ">>") (check (not exists) "Target exists"))
                                                   (store dest (s/join "\n" (bounded (concat (when (and exists (= op ">>"))
                                                                                              (s/split (native! (str "TYPE " dest)) #"\n" -1)) rows)))))
                               (cmd/unknown "PIPE" op #{})))))
                     (s/join "\n" rows)))]
      (if (zero? rc) result (cond-> {:rc rc} (string? result) (assoc :output result))))))
