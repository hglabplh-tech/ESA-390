;; files.clj — REXX file accesses.
;; MAINTENANCE.md
(ns esa390.rexx.files
  (:require [clojure.string :as s] [esa390.rexx.parse :as p]))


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
  "Checks a numeric file."
  [x default] (if (s/blank? x) default (Integer/parseInt x)))


(defn ^{:static true :edit "2026-12-20"} stream
  "Processes the REXX stream operation."
  [{:keys [read-file write-file positions say pull]} op [name data start]]
  (if (s/blank? name)
    (case op ("LINEOUT" "CHAROUT") (do (say (or data "")) "0")
          ("LINEIN" "CHARIN") (pull false) (throw (ex-info "Missing stream" {})))
    (let [id (file-id name) v (read-file id) lines (if v (vec (s/split v #"\n" -1)) [])
          txt (or v "") offset (get @positions id 0)
          seek #(swap! positions assoc id %)
          close #(swap! positions dissoc id)
          linepos (fn [n] (min (count lines) (count (s/split (subs txt 0 (min n (count txt))) #"\n" -1))))
          index (fn [n] (reduce + 0 (map #(inc (count %)) (take n lines))))]
      (case op
        "STREAM" (case (s/upper-case (or data "S"))
                   "C" (case (s/upper-case start)
                         ("CLOSE" "RESET" "OPEN" "OPEN READ" "OPEN WRITE") (do (close) "READY")
                         "OPEN WRITE REPLACE" (do (write-file id "") (close) "READY")
                         "QUERY EXISTS" (if v id "")
                         "QUERY SIZE" (str (count txt))
                         "ERROR")
                   (if v "READY" "UNKNOWN"))
        "LINES" (str (if (> offset (count txt)) 0 (max 0 (- (count lines) (dec (linepos offset))))))
        "CHARS" (str (max 0 (- (count txt) offset)))
        "LINEIN" (let [pos (if (s/blank? data) offset (index (dec (number data 1))))
                       end (or (s/index-of txt "\n" pos) (count txt))]
                   (cond (= start "0") (do (seek pos) "")
                         (or (nil? v) (> pos (count txt))) ""
                         :else (do (seek (inc end)) (subs txt pos end))))
        "CHARIN" (let [pos (min (count txt) (dec (number data (inc offset))))
                       n (number start 1) end (min (count txt) (+ n pos))]
                   (seek end) (subs txt pos end))
        "LINEOUT" (if (nil? data) (do (close) "0")
                    (let [i (dec (number start (inc (count lines))))]
                      (p/check (<= 0 i (count lines)) "Invalid record number")
                      (write-file id (s/join "\n" (assoc lines i data))) "0"))
        "CHAROUT" (if (nil? data) (do (close) "0")
                    (let [pos (dec (number start (inc (count txt))))]
                      (p/check (<= 0 pos (count txt)) "Invalid character position")
                      (write-file id (str (subs txt 0 pos) data (subs txt (min (count txt) (+ pos (count data)))))) "0"))))))


(defn ^{:static true :edit "2026-12-20"} execio
  "Transfers records between guest file and REXX variables."
  [{:keys [read-file write-file vars positions queue empty-records?]} line]
  (let [[_ amount op fnm ft fm first-row options]
        (re-matches #"(?i)EXECIO\s+(\*|\d+)\s+(DISKR|DISKW)\s+(\S+)\s+(\S+)(?:\s+([A-Z]))?(?:\s+(\d+))?\s*(?:\(\s*([^)]*)\)?)?" (s/trim line))
        _ (p/check op "Invalid EXECIO")
        id (file-id (str fnm " " ft " " (or fm "A")))
        opts (s/upper-case (or options ""))
        stem (second (re-find #"\bSTEM\s+([A-Z0-9_@$#.]+)" opts))
        read? (= "DISKR" (s/upper-case op)) rows (records read-file id)
        i (dec (number first-row (if read? (inc (get @positions [:record id] 0)) (inc (count rows)))))
        available (if read? (max 0 (- (count rows) i))
                    (if stem (number (p/value vars (str stem "0")) 0) (count @queue)))
        requested (if (= amount "*") available (number amount 0))
        n (if (and stem (not read?)) requested (min requested available))]
    (p/check (and (<= 0 n 65536) (<= 0 i)) "EXECIO count or position")
    (when (and read? (not empty-records?) (nil? (read-file id))) (throw (ex-info "File not found" {:file id})))
    (if read?
      (let [data (take n (drop i rows))]
        (if stem (do (p/assign vars (str stem "0") n)
                     (doseq [[k x] (map-indexed vector data)] (p/assign vars (str stem (inc k)) x)))
          (swap! queue into data))
        (swap! positions assoc [:record id] (+ i n)))
      (when (pos? n)
        (let [data (if stem (map #(p/value vars (str stem (inc %))) (range n)) (take n @queue))]
          (p/check (<= i (count rows)) "Bad EXECIO start record")
          (write-file id (s/join "\n" (concat (take i rows) data (drop (+ i n) rows))))
          (when-not stem (swap! queue #(vec (drop n %)))))))
    (when (re-find #"\bFINIS\b" opts) (swap! positions dissoc [:record id] id))
    (if (< n requested) 2 0)))
