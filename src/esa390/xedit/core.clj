;; core.clj — XEDIT line buffers and commands.
;; MAINTENANCE.md
(ns esa390.xedit.core
  "File positions start at 1. Zero and size+1 are sentinels."
  (:require [clojure.string :as s] [esa390.subsystem3270 :as term] [esa390.rexx.parse :as p]))


(defn ^{:static true :edit "2026-12-20"} fail
  "Ends the current processing path with a diagnosis."
  [rc msg] (throw (ex-info msg {:rc rc})))


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok msg] (when-not ok (fail 5 msg)))


(defn ^{:static true :edit "2026-12-20"} number
  "Read the line number."
  [v]
  (let [n (parse-long v)] (check (and n (<= -9999999 n 9999999)) "Invalid number") n))


(defn ^{:static true :edit "2026-12-20"} amount
  "Determines the number of affected lines."
  [x n] (let [v (if (= x "*") n (number (or x "1")))]
                     (check (<= 1 v 100000) "Invalid count") v))


(defn ^{:static true :edit "2026-12-20"} records
  "Decomposes the content into editor lines."
  [text]
    (if (empty? text) [] (vec (s/split (s/replace text #"\n\z" "") #"\n" -1))))


(defn ^{:static true :edit "2026-12-20"} contents
  "Adds the editor lines to the file contents."
  [{:keys [lines newline]}]
  (str (s/join "\n" lines) (when (and (seq lines) (or newline (= "" (peek lines)))) "\n")))


(defn ^{:static true :edit "2026-12-20"} dirty?
  "Check for unsecured changes."
  [e] (not= (contents e) (or (:original e) "")))


(defn ^{:static true :edit "2026-12-20"} init
  "Initialize the buffer."
  [id text]
  (let [v (records text)]
    {:id id :recfm "F" :lrecl 80 :original text :lines v :newline (boolean (and text (s/ends-with? text "\n")))
     :pos (min 1 (count v)) :ins? true :undo [] :redo [] :col 1 :alter 0 :marks {}
     :settings {:case "MIXED" :respect false :prefix true :number false :wrap false
                :pf {1 "HELP" 2 "EDIT" 3 "QUIT" 4 "CMDLINE" 5 "RCHANGE" 6 "SAVE"
                     7 "BACKWARD" 8 "FORWARD" 9 "=" 10 "LEFT 40" 11 "RIGHT 40" 12 "FILE"}}
     :message (if text "Ready" "New file")}))


(defn ^{:static true :edit "2026-12-20"} size
  "Provides the number of lines."
  [e] (count (:lines e)))


(defn ^{:static true :edit "2026-12-20"} current
  "Determines the current line."
  [e] (get (:lines e) (dec (:pos e)) ""))


(defn ^{:static true :edit "2026-12-20"} real!
  "Request a real data line."
  [e] (check (<= 1 (:pos e) (size e)) "At file boundary"))


(defn ^{:static true :edit "2026-12-20"} first-row
  "Determines the first line displayed."
  [e] (or (:page-top e) (max 1 (- (:pos e) 8))))


(defn ^{:static true :edit "2026-12-20"} position
  "Sets the current position."
  [e n] (assoc (dissoc e :page-top) :pos (min (inc (size e)) (max 0 n))))


(defn- ^{:static true :edit "2026-12-24"} page
  "Allow numbered CMS screens to reach line 100 without padding the file or moving POS beyond EOF."
  [e delta]
  (if-let [ids (:visible e)]
    (position e (nth ids (max 0 (min (dec (count ids)) (+ (count (take-while #(< % (:pos e)) ids)) delta)))))
    (if (or (:page-top e) (and (get-in e [:settings :number]) (not (:ispf e)) (< (size e) 100)))
    (let [top (max 1 (min (max 82 (- (size e) 17)) (+ (first-row e) delta)))]
      (assoc (position e top) :page-top top))
    (position e (+ (:pos e) delta)))))


(defn ^{:static true :edit "2026-12-20"} snapshot
  "Secures lines, position, marks and line end for Undo."
  [e] (select-keys e [:lines :pos :marks :newline]))


(defn ^{:static true :edit "2026-12-20"} history
  "Manages the sequence of processing statuses."
  [e from to]
  (let [v (from e)] (check (seq v) "History empty")
    (-> (merge e (peek v)) (update from pop) (update to conj (snapshot e)))))


(defn ^{:static true :edit "2026-12-20"} edited
  "Indicates the changed buffer."
  [old new]
  (if (= (:lines old) (:lines new)) new
    (do (check (and (<= (size new) 100000) (<= (count (contents new)) 4194304)) "Buffer limit")
        (check (not (:visible old)) "Filtered view is read-only. Enter ALL first.")
        (-> new (update :alter inc) (assoc :redo [])
            (update :undo #(vec (take-last 64 (conj % (snapshot old)))))))))


(defn ^{:static true :edit "2026-12-20"} splice
  "Replaces a continuous row range."
  [e at n rows]
  (let [v (:lines e) end (+ at n) delta (- (count rows) n)]
    (check (<= 0 at end (count v)) "Invalid range")
    (-> e (assoc :lines (into (into (into [] (subvec v 0 at)) rows) (subvec v end)))
        (update :marks #(into {} (for [[k i] % :when (or (<= i at) (> i end) (= delta 0))]
                                   [k (if (> i end) (+ i delta) i)])))
        (position (+ at (count rows) (if (empty? rows) 1 0))))))


(defn ^{:static true :edit "2026-12-20"} insert
  "Add new lines."
  [e rows] (splice e (min (:pos e) (size e)) 0 rows))


(defn ^{:static true :edit "2026-12-20"} pattern
  "Creates the search pattern."
  [e x]
  (java.util.regex.Pattern/compile (java.util.regex.Pattern/quote x)
    (if (get-in e [:settings :respect]) 0 66)))


(defn ^{:static true :edit "2026-12-20"} locate
  "Positioned on a hit."
  [e target]
  (let [n (:pos e) end (inc (size e)) k (s/upper-case target)]
    (cond
      (= target "*") (position e end)
      (= target "-*") (position e 0)
      (s/starts-with? target ".") (position e (or (get-in e [:marks k]) (fail 2 "Point not found")))
      (re-matches #":\d+" target) (position e (number (subs target 1)))
      (re-matches #"[+-]?\d+" target) (position e (+ n (number target)))
      :else
      (let [back (s/starts-with? target "-") t (s/replace-first target #"^[+-]" "")
            _ (check (seq t) "Missing target") d (first t)
            x (if (Character/isLetterOrDigit ^char d) t
                (subs t 1 (if (and (> (count t) 1) (= d (last t))) (dec (count t)) (count t))))
            re (pattern e x)
            idx (if back (range (dec n) 0 -1) (range (inc n) end))
            more (when (get-in e [:settings :wrap]) (if back (range (dec end) n -1) (range 1 n)))
            i (some #(when (re-find re (get (:lines e) (dec %))) %) (concat idx more))]
        (if i (assoc e :pos i :search target) (fail 2 "Target not found"))))))


(defn ^{:static true :edit "2026-12-20"} change-text
  "Replaces the found text."
  [e arg]
  (check (seq arg) "CHANGE /old/new/ [count] [G]")
  (let [[old new opts] (s/split (subs arg 1) (pattern e (subs arg 0 1)) 3)
        _ (check (and (seq old) new) "Invalid CHANGE")
        [a b] (s/split (s/upper-case (s/trim (or opts ""))) #"\s+")
        i (max 0 (dec (:pos e))) end (min (size e) (+ i (amount (when-not (#{"G" ""} a) a) (size e))))
        re (pattern e old) f (if (or (= a "G") (= b "G")) s/replace s/replace-first)
        hits (filter #(re-find re ((:lines e) %)) (range i end))]
    (when (empty? hits) (fail 2 "No match"))
    (assoc (reduce #(update-in %1 [:lines %2] f re (s/re-quote-replacement new)) e hits)
           :pos (inc (last hits)) :change arg :message (str (count hits) " records matched"))))


(declare pf-query)


(defn ^{:static true :edit "2026-12-20"} item
  "Read a single editor property."
  [e key]
  (let [[fnm ft fm] (s/split (:id e) #" ") cfg (:settings e) on #(if % "ON" "OFF")]
    (if (re-matches #"PF(?:\s+[0-9]{1,2})?" key) (pf-query e key)
      (case key
      "LINE" [(:pos e)] "SIZE" [(size e)] "FNAME" [fnm] "FTYPE" [ft] "FMODE" [fm]
      "CURLINE" ["ON" (+ 3 (- (:pos e) (first-row e))) (current e) (on (dirty? e))]
      "COLUMN" [(:col e)] "TOF" [(if (zero? (:pos e)) 1 0)] "EOF" [(if (> (:pos e) (size e)) 1 0)]
      "ALTER" [(:alter e) (:alter e)] "LENGTH" [(count (current e))]
      "CASE" [(:case cfg) (if (:respect cfg) "RESPECT" "IGNORE")]
      "WIDTH" [(or (:width e) (max 80 (:lrecl e)))]
      "RECFM" [(:recfm e)] "LRECL" [(:lrecl e)]
      "CAPS" [(on (= "UPPER" (:case cfg)))]
      "INSERT" [(on (:ins? e))]
      "PREFIX" [(on (:prefix cfg))] "NUMBER" [(on (:number cfg))] "WRAP" [(on (:wrap cfg))]
      "RING" [(inc (count (:ring e)))] "POINT" [(s/join " " (for [[k i] (:marks e) :when (= i (:pos e))] k))]
      (fail 5 (str "Unknown item " key))))))


(defn ^{:static true :edit "2026-12-20"} extract
  "Provides the requested EXTRACT values."
  [e arg vars]
  (check (and vars (seq arg)) "EXTRACT requires a REXX caller and delimiter")
  (let [keys (remove empty? (map #(s/upper-case (s/trim %))
                              (s/split (subs arg 1) (pattern e (subs arg 0 1)))))]
    (doseq [k keys :let [v (item e k)]]
      (doseq [[i x] (map-indexed vector (cons (count v) v))]
        (p/assign vars (str k "." i) x))) e))


(defn ^{:static true :edit "2026-12-22"} pf-setting?
  "Identify every supported PF SET spelling."
  [arg]
  (boolean (re-find #"(?i)^['\"]?(?:PF|F)(?:\s|[0-9])" (s/trim arg))))


(defn ^{:static true :edit "2026-12-22"} set-pf
  "Bind PF1 through PF24; OFF, NONE or an empty command clears a key."
  [e arg]
  (let [[_ raw command] (re-matches #"(?i)['\"]?(?:PF|F)\s*([0-9]{1,2})['\"]?(?:\s+(.*))?" (s/trim arg))
        n (some-> raw parse-long)
        cmd (s/trim (or command ""))]
    (check (and n (<= 1 n 24) (<= (count cmd) 240) (not (re-find #"[\r\n\x00]" cmd))) "SET PF1..PF24 command (or OFF)")
    (-> (if (or (empty? cmd) (#{"OFF" "NONE"} (s/upper-case cmd)))
          (update-in e [:settings :pf] dissoc n) (assoc-in e [:settings :pf n] cmd))
        (assoc :message (str "PF" n " = " (if (empty? cmd) "OFF" cmd))))))


(defn ^{:static true :edit "2026-12-22"} pf-legend
  "Render the effective bindings, abbreviated only when the screen is too narrow."
  [e]
  (let [keys (sort-by key (remove (comp s/blank? val) (get-in e [:settings :pf])))
        full (str "PF " (s/join " " (map (fn [[n cmd]] (str n "=" cmd)) keys)))
        labels (map (fn [[n cmd]] (str n "=" (first (s/split cmd #"\s+")))) keys)
        text (if (<= (count full) 79) full (str "PF " (s/join " " labels)))]
    (if (<= (count text) 79) text
      (str (subs text 0 (max 0 (.lastIndexOf (subs text 0 66) " "))) " ... QUERY PF"))))


(defn ^{:static true :edit "2026-12-22"} pf-query
  "Show exact bindings including OFF for an explicitly queried key."
  [e arg]
  (let [[_ raw] (re-matches #"(?i)PF(?:\s+([0-9]{1,2}))?" (s/trim arg))
        n (some-> raw parse-long) bindings (get-in e [:settings :pf])]
    (check (or (nil? n) (<= 1 n 24)) "PF 1-24")
    (mapv (fn [k] (str "PF" k " = " (get bindings k "OFF")))
          (if n [n] (range 1 25)))))


(defn ^{:static true :edit "2026-12-20"} settings
  "Processes the editor options."
  [e arg]
  (let [[k v w] (s/split (s/upper-case arg) #"\s+" 3)]
    (if (pf-setting? arg) (set-pf e arg)
      (case (case k ("LR" "LRE" "LREC") "LRECL" "RECF" "RECFM" k)
      "LRECL" (let [n (number v)] (check (and (nil? w) (<= 1 n 65535)) "LRECL 1..65535")
                (check (not (:ispf e)) "Dataset attributes are fixed") (assoc e :lrecl n))
      "RECFM" (do (check (and (nil? w) (not (:ispf e)) (#{"F" "V"} v)) "Use F or V on CMS") (assoc e :recfm v))
      "INSERT" (do (check (and (nil? w) (#{"ON" "OFF" "TOGGLE"} v)) "SET INSERT ON|OFF|TOGGLE")
                   (assoc e :ins? (case v "ON" true "OFF" false "TOGGLE" (not (:ins? e)))))
      ("PREFIX" "NUMBER" "WRAP") (do (check (#{"ON" "OFF"} v) "Use ON or OFF")
                                      (assoc-in e [:settings (keyword (s/lower-case k))] (= v "ON")))
      "CASE" (do (check (#{"MIXED" "UPPER"} v) "CASE MIXED or UPPER")
                 (update e :settings merge {:case v :respect (= w "RESPECT")}))
      "POINT" (do (real! e) (check (s/starts-with? v ".") "Use .name")
                  (assoc-in e [:marks v] (:pos e)))
      (fail 5 "Unknown setting")))))


(defn ^{:static true :edit "2026-12-20"} text-case
  "Apply the uppercase or lowercase."
  [e x] (if (= "UPPER" (get-in e [:settings :case])) (s/upper-case x) x))


(def standard-macros #{"ALL" "ALTER" "CANCEL" "CAPPEND" "HELP" "HEXTYPE" "JOIN" "MODIFY" "PARSE" "RGTLEFT" "SCHANGE" "SI" "SORT" "SPLIT" "SPLTJOIN" "STATUS" "PREFIXX" "PRFSHIFT" "PRFSHOW"})

(defn- byte-char [v]
  (if (re-matches #"(?i)[a-f0-9]{2}" v)
    (String. (byte-array [(unchecked-byte (Integer/parseInt v 16))]) (term/encoding))
    (do (check (= 1 (count v)) "Expected character or EBCDIC hex byte") v)))

(defn ^{:static true :edit "2026-12-20"} command
  "Processes an XEDIT command line."
  [e op arg vars]
  (let [i (dec (:pos e)) n (size e) line (current e) x (text-case e arg)
        qty #(amount (not-empty arg) (- n i))
        offset #(if (empty? arg) % (amount arg n))
        span #(do (real! e) (min (- n i) (qty)))
        transform #(let [k (span)] (splice e i k (mapv % (subvec (:lines e) i (+ i k)))))]
    (case op
      "CAPPEND" (do (real! e) (update-in e [:lines i] str x))
      "ALTER" (let [[a b extra] (s/split arg #"\s+")]
                (real! e) (check (and b (nil? extra)) "ALTER old new")
                (update-in e [:lines i] s/replace (byte-char a) (byte-char b)))
      "HEXTYPE" (assoc e :message (s/join " " (map #(format "%02X" (bit-and 255 %)) (term/ebcdic (if (seq arg) arg line)))))
      "STATUS" (assoc e :message (str (:id e) " " (:recfm e) " " (:lrecl e) " Line " (:pos e) "/" n " Column " (:col e)))
      "MODIFY" (assoc e :message (str "Previous command: " (:last e)))
      "PARSE" (let [words (s/split (s/trim (if (seq arg) arg line)) #"\s+")]
                (when vars (doseq [[k v] (map-indexed vector (cons (count words) words))] (p/assign vars (str "WORD." k) v)))
                (assoc e :message (s/join " | " words)))
      "RGTLEFT" (assoc e :col (if (> (:col e) 1) 1 (max 1 (- (count line) 72))))
      "SI" (insert e [(str (re-find #"^\s*" line) x)])
      "SPLTJOIN" (command e (if (> (:col e) (count line)) "JOIN" "SPLIT") arg vars)
      "SCHANGE" (if (= "CONFIRM" (s/upper-case arg))
                  (let [[old proposal] (:proposal e)]
                    (check (= old (:lines e)) "Preview SCHANGE first")
                    (assoc (dissoc e :proposal) :lines proposal))
                  (let [r (change-text e arg)]
                    (assoc e :proposal [(:lines e) (:lines r)] :message "SCHANGE CONFIRM applies this change")))
      "ALL" (if (empty? arg) (dissoc e :visible)
              (let [pat (pattern e (s/replace arg #"^/|/$" ""))
                    ids (vec (keep-indexed #(when (re-find pat %2) (inc %1)) (:lines e)))]
                (check (seq ids) "No matching records")
                (assoc (position e (first ids)) :visible ids :message (str (count ids) " matches. ALL restores all lines."))))
      "PRFSHOW" (dissoc e :visible)
      "PREFIXX" (let [ids (filterv #(not (<= (:pos e) % (+ i (qty)))) (or (:visible e) (range 1 (inc n))))]
                  (real! e) (check (seq ids) "Cannot hide every record")
                  (assoc (position e (or (first (filter #(> % (:pos e)) ids)) (peek ids))) :visible ids))
      "PRFSHIFT" (do (real! e) (check (#{"<" ">"} arg) "PRFSHIFT < or >")
                     (when (= arg "<") (check (s/starts-with? line " ") "Shift would lose data"))
                     (assoc-in e [:lines i] (if (= arg ">") (str " " line) (subs line 1))))
      "TOP" (position e 0) ("BOT" "BOTTOM") (position e n)
      ("N" "NEXT" "DOWN" "DOW") (position e (+ (:pos e) (offset 1)))
      ("U" "UP") (position e (- (:pos e) (offset 1)))
      ("F" "FORWARD") (page e (* 18 (offset 1)))
      ("B" "BACKWARD") (page e (* -18 (offset 1)))
      "LEFT" (update e :col #(max 1 (- % (offset 70))))
      "RIGHT" (update e :col #(min 99999 (+ % (offset 70))))
      ("L" "LOC" "LOCATE" "FIND") (locate e arg)
      "RLOCATE" (locate e (or (:search e) (fail 5 "No search")))
      ("C" "CH" "CHANGE") (change-text e arg)
      "RCHANGE" (change-text e (or (:change e) (fail 5 "No change")))
      ("I" "IN" "INPUT") (insert e [x])
      ("A" "ADD") (insert e (repeat (qty) ""))
      ("R" "REP" "REPLACE") (do (real! e) (assoc-in e [:lines i] x))
      ("D" "DEL" "DELETE") (splice e i (span) [])
      ("DUP" "DUPLICATE") (do (real! e) (insert e (repeat (qty) line)))
      "UPPERCASE" (transform s/upper-case) "LOWERCASE" (transform s/lower-case)
      "SORT" (let [[cnt dir lo hi extra] (s/split (s/upper-case arg) #"\s+")
                   k (if (empty? cnt) (- n i) (min (- n i) (amount cnt (- n i))))
                   a (dec (number (or lo "1"))) b (number (or hi "99999"))
                   keyfn #(mapv (fn [v] (bit-and 255 v)) (term/ebcdic (subs % (min a (count %)) (min b (count %)))))
                   cmp (fn [x y] (loop [[p & ps] x [q & qs] y]
                                   (if (and p (= p q)) (recur ps qs) (compare p q))))]
               (real! e) (check (and (nil? extra) (<= 0 a (dec b)) (#{nil "A" "D"} dir)) "SORT count A|D [first last]")
               (splice e i k (sort-by keyfn (if (= dir "D") #(cmp %2 %1) cmp) (subvec (:lines e) i (+ i k)))))
      "JOIN" (do (real! e) (check (< (:pos e) n) "No next line")
                 (splice e i 2 [(str line arg ((:lines e) (inc i)))]))
      "SPLIT" (let [c (dec (offset (:col e)))] (real! e) (check (<= 0 c (count line)) "Column outside line")
                (splice e i 1 [(subs line 0 c) (subs line c)]))
      "SET" (settings e arg)
      "PRESERVE" (update e :saved (fnil conj []) (:settings e))
      "RESTORE" (do (check (seq (:saved e)) "No preserved settings")
                    (assoc e :settings (peek (:saved e)) :saved (pop (:saved e))))
      ("EXTRACT" "EX") (extract e arg vars)
      ("Q" "QUERY") (let [k (s/upper-case arg)] (assoc e :message (str k " " (s/join " " (item e k)))))
      ("MSG" "MESSAGE" "EMSG") (assoc e :message arg)
      "HELP" (assoc e :message "I text | R text | /find/ | C/a/b/ * G | D n | UNDO | SAVE | FILE | QUIT")
      "UNDO" (history e :undo :redo) "REDO" (history e :redo :undo)
      (fail 1 (str "Unknown subcommand " op)))))


(defn ^{:static true :edit "2026-12-21"} overflow
  "Return the first record exceeding the buffer limit."
  [e]
  (some identity (map-indexed (fn [i line]
                                (if (> (count line) (or (:width e) 65535))
                                  (str "Line " (inc i) " exceeds WIDTH " (:width e))
                                  (when (> (count line) (:lrecl e))
                                  (format "Error: line %d length %d exceeds %s %d"
                                          (inc i) (count line) (:recfm e) (:lrecl e)))))
                              (:lines e))))
