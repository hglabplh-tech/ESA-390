;; panel.clj — XEDIT screen and input fields.
;; MAINTENANCE.md
(ns esa390.xedit.panel
  (:require [esa390.keyboard :as kb] [esa390.xedit.core :as x] [esa390.subsystem3270 :as t] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} field
  "Creates a screen field."
  [row col attr length text]
  (concat [17] (t/address (+ (* row 80) col)) [29 attr]
          (map #(if (< % 64) 64 %) (take length (t/ebcdic text)))))


(defn ^{:static true :edit "2026-12-20"} shown
  "Determines the visible line section."
  [e i]
  (let [v (get (:lines e) (dec i) "") j (min (count v) (dec (:col e)))]
    (subs v j (min (count v) (+ j 73)))))


(defn- ^{:static true :edit "2026-12-22"} prefix-label
  "Keep pending commands visible and avoid truncating six-digit line numbers."
  [e i]
  (when (get-in e [:settings :prefix])
    (or (get (:pending e) i)
        (if (get-in e [:settings :number])
          (if (> i 99999) "#####" (format "%05d" i))
          "====="))))


(defn- ^{:static true :edit "2026-12-22"} mode-legend
  "Show current input and prefix modes in the footer without shortening user PF bindings."
  [e insert?]
  (let [{:keys [number prefix case]} (:settings e)]
    (str "Insert/Alt+O " (if insert? "INS" "OVR")
         "   Caps Lock/Alt+U " (if (= case "UPPER") "ON" "OFF")
         "   Alt+P " (cond (not prefix) "OFF" number "00001" :else "=====")
         "  C/CC Copy D/DD Del")))


(defn- view-start [e]
  (max 0 (- (count (take-while #(< % (:pos e)) (:visible e))) 8)))

(defn- record-at [e row]
  (if-let [ids (:visible e)]
    (get ids (+ (view-start e) (- row 2)) (+ (x/size e) row))
    (+ (x/first-row e) (- row 2))))

(defn ^{:static true :edit "2026-12-20"} render
  "Draws prefix, text and command fields."
  [e]
  (let [n (x/size e) start (x/first-row e) cfg (:settings e)
        rows (for [r (range 2 21) :let [i (record-at e r) tag (prefix-label e i)]]
               (concat (field r 0 (if (:prefix cfg) 0 32) 5 (if (:prefix cfg) tag ""))
                       (field r 6 (if (= i (:pos e)) 8 0) 73 (shown e i))))]
    (assoc (t/write-stream (t/blank)
      (concat [245 194]
              (field 0 0 40 79 (format "%s %-21.21s Line %d/%d  %s %d  Col %-5d %s %s"
                                       (if (:ispf e) "ISPF" "XEDIT") (:id e) (:pos e) n (:recfm e) (:lrecl e) (:col e) (if (:ins? e) "INS" "OVR") (if (x/dirty? e) "Changed" "Saved")))
              (field 1 0 32 79 (or (x/overflow e) (:message e) "")) (apply concat rows)
              (field 21 0 32 79 (mode-legend e (:ins? e)))
              (field 22 0 40 4 "===>") (field 22 5 0 74 "") [17] (t/address (+ 167 (* 80 (if (:visible e) (- (count (take-while #(< % (:pos e)) (:visible e))) (view-start e)) (max 0 (- (:pos e) start)))))) [19]
              (field 23 0 32 79 (x/pf-legend e))))
      :ins? (:ins? e false) :status-clock true :buffer e :draft {})))


(defn ^{:static true :edit "2026-12-20"} normalize
  "Normalizes the input text."
  [code]
  (let [v (s/upper-case (s/trim code))]
    (if (re-matches #"([CDMRU])\1\1\1" v) (subs v 0 2) v)))


(defn ^{:static true :edit "2026-12-20"} prefix
  "Processes the line prefix."
  [e entries]
  (let [all (reduce (fn [m [i raw]]
                      (x/check (<= 1 i (x/size e)) "Prefix outside file")
                      (let [v (normalize raw)]
                        (if (empty? v) (dissoc m i) (assoc m i v)))) (or (:pending e) {}) entries)
        copy? (some #(re-matches #"CC?\d*" %) (vals all))
        all (if copy? (into {} (map (fn [[i op]] [i (if (= op "I") "F" op)]) all)) all)
        cmds (sort-by key all)
        dest (filter #(contains? #{"A" "B" "F" "P"} (val %)) cmds)
        src (remove (set dest) cmds)
        [a code] (first src) [b lastcode] (second src) [at where] (first dest)
        [_ op cnt] (when code (re-matches #"(CC|DD|MM|RR|UU|LL|C|M|D|I|R|U|L|>|<|/)(\d*)" code))
        block (= 2 (count op)) copies (#{"C" "CC" "M" "MM"} op)
        k (when op (x/amount (not-empty cnt) 1))
        wait #(assoc e :pending all :message "Pending prefix. Mark other end or destination. RESET cancels.")]
    (x/check (<= (count dest) 1) "Multiple destinations")
    (cond
      (empty? all) (dissoc e :pending)
      (= ["XX"] (mapv val cmds)) (wait)
      (= ["XX" "XX"] (mapv val cmds))
      (let [a (ffirst cmds) b (key (second cmds))]
        (x/command (x/position (dissoc e :pending) a) "PREFIXX" (str (inc (- b a))) nil))
      (and (= 1 (count cmds)) (#{"X" "S" "SI" ">" "<"} (val (first cmds))))
      (let [[k v] (first cmds)]
        (x/command (x/position (dissoc e :pending) k)
                   (case v "X" "PREFIXX" "S" "PRFSHOW" "SI" "SI" "PRFSHIFT")
                   (if (#{"<" ">"} v) v "") nil))
      (empty? src) (wait)
      (and (> (count src) 1) (empty? dest) (every? #(re-matches #"[DIRUL]\d*" (val %)) src))
      (reduce #(prefix %1 [%2]) (dissoc e :pending) (reverse src))
      :else
      (do
        (x/check (and op (<= (count src) (if block 2 1)) (or (nil? b) (= code lastcode))
                      (or copies (empty? dest))) "Invalid or conflicting prefixes")
        (if (or (and block (nil? b)) (and copies (nil? at))) (wait)
          (let [e (dissoc e :pending) lo (dec a)
                hi (if block b (if (#{"I" "R" ">" "<" "/"} op) a (+ lo k)))
                _ (x/check (<= hi (x/size e)) "Prefix range outside file")
                rows (subvec (:lines e) lo hi) len (- hi lo)
                put #(x/splice e lo len %)]
            (case op
              "/" (x/position e a)
              ("D" "DD") (put [])
              "I" (x/splice e a 0 (repeat k ""))
              ("R" "RR") (x/splice e hi 0 (apply concat (repeat k rows)))
              ("U" "UU") (put (mapv s/upper-case rows))
              ("L" "LL") (put (mapv s/lower-case rows))
              ">" (put [(str (apply str (repeat k " ")) (first rows))])
              "<" (put [(subs (first rows) (min k (count (first rows))))])
              (let [j (if (#{"A" "F"} where) at (dec at)) move (#{"M" "MM"} op)]
                (x/check (not (and move (< lo j hi))) "Destination inside block")
                (x/splice (if move (put []) e) (if (and move (>= j hi)) (- j len) j) 0 rows)))))))))


(defn ^{:static true :edit "2026-12-20"} receive
  "Applies modified fields."
  [e screen]
  (let [lines (t/display screen) modified #(odd? (get (:fields screen) (+ (* 80 %1) %2) 0))
        start (x/first-row e) idx #(record-at e %) rows (range 2 21)
        edits (for [r rows :when (modified r 6)] [(idx r) (s/trimr (subs (lines r) 7))])
        prefixes (for [r rows :when (modified r 0)]
                   [(idx r) (s/replace (subs (lines r) 1 6) #"^[.= ]+|[.= ]+$" "")])
        extent (apply max (x/size e) (concat (map first edits) (map first prefixes)))
        padded (update (assoc e :settings (get-in screen [:buffer :settings] (:settings e)) :col (get-in screen [:buffer :col] (:col e)) :ins? (:ins? screen false)) :lines into (repeat (- extent (x/size e)) ""))
        changed (reduce (fn [buf [i v]]
                          (let [old ((:lines buf) (dec i)) j (dec (:col e))
                                left (subs old 0 (min j (count old))) tail (subs old (min (+ j 73) (count old)))
                                pad #(apply str (repeat % " "))]
                            (assoc-in buf [:lines (dec i)]
                                      (or (get (:draft screen) i) (str left (pad (- j (count left))) (x/text-case e v)
                                           (when (seq tail) (pad (- 73 (count v)))) tail))))) padded edits)]
    [(assoc (x/edited e (let [buf (if (and (seq edits) (zero? (:pos changed))) (x/position changed 1) changed)]
                   (if (seq prefixes) (prefix buf prefixes) buf))) :ins? (:ins? screen false))
     (s/trimr (subs (lines 22) 6))]))


(defn ^{:static true :edit "2026-12-20"} edit-key
  "Process the editing button."
  [screen action]
  (let [p (:cursor screen) m (:fields screen) f (ffirst (rsubseq m < p))
        end (or (ffirst (subseq m > p)) 1920) v (:cells screen)]
    (cond
      (= action :home) (assoc screen :cursor 1766)
      (or (nil? f) (contains? m p) (bit-test (m f) 5)) screen
      :else (let [data (case action
                         :delete (conj (vec (subvec v (inc p) end)) 0)
                         :erase (repeat (- end p) 0)
                         :insert (do (x/check (#{0 64} (v (dec end))) "Field full")
                                     (cons 0 (subvec v p (dec end)))))]
              (-> screen (assoc :cells (into (into (into [] (subvec v 0 p)) data) (subvec v end)))
                  (update-in [:fields f] bit-set 0))))))


(defn ^{:static true :edit "2026-12-21"} basic-stroke
  "Moves within editable rows and skips field attributes."
  [screen key text shift]
  (let [p (:cursor screen) r (quot p 80) c (mod p 80) cmd (= r 22)
        prefix (and (not cmd) (< c 6)) lo (cond cmd 6 prefix 1 :else 7)
        hi (if prefix 5 79)
        go (fn [row col] (assoc screen :cursor (+ (* 80 row) col)))]
    (case (kb/key-code key)
      :text (reduce
             (fn [v ch]
               (let [at (:cursor v) col (mod at 80) row (quot at 80)
                     f (* row 80) pre (and (<= 2 row 20) (< col 6))
                     v (if (and pre (even? (get-in v [:fields f])))
                         (update v :cells #(reduce (fn [cells i] (assoc cells i 0)) % (range (inc f) (+ f 6)))) v)
                     out (t/type-text (if (and (:ins? v) (not pre)) (edit-key v :insert) v) (str ch))]
                 (if (= col 79) (assoc out :cursor (if (< row 20) (+ at 8) at)) out))) screen text)
      :HOME (go 22 6)
      :END (let [line ((t/display screen) r)]
           (go r (min hi (+ lo (count (s/trimr (subs line lo (inc hi))))))))
      :LEFT (go r (cond (= c 7) 5 (> c lo) (dec c) :else lo))
      :RIGHT (go r (cond (and prefix (= c 5)) 7 :else (min hi (inc c))))
      :UP (if cmd (go 20 7) (go (max 2 (dec r)) c))
      :DOWN (if cmd (go 2 7) (go (min 20 (inc r)) c))
      :TAB (if shift
          (cond cmd (go 20 7) (not prefix) (go r 1) (= r 2) (go 22 6) :else (go (dec r) 7))
          (t/tab screen))
      :BACKSPACE (if (> c lo) (edit-key (go r (dec c)) :delete) screen)
      :DELETE (edit-key screen :delete)
      :CAPS (update-in screen [:buffer :settings :case] #(if (= % "UPPER") "MIXED" "UPPER"))
      :INSERT (update screen :ins? not)
      screen)))


(defn ^{:static true :edit "2026-12-21"} paint-text
  "Replace cells without resetting modified-field bits."
  [v p n text]
  (update v :cells #(reduce-kv (fn [cells i b] (assoc cells (+ p i) b)) %
                               (vec (take n (concat (t/ebcdic text) (repeat 64)))))))


(defn ^{:static true :edit "2026-12-21"} scroll-data
  "Keep the cursor on the same record when it crosses a viewport edge."
  [screen delta]
  (let [e (:buffer screen) start (x/first-row e)
        col (+ (:col e) delta) j (dec col)]
    (reduce (fn [v r]
              (let [i (record-at e r) line (get (:draft v) i (get (:lines e) (dec i) ""))]
                (paint-text v (+ 7 (* 80 r)) 73 (subs line (min j (count line))))))
            (-> screen (assoc-in [:buffer :col] col) (update :cursor + (- (compare delta 0) delta)))
            (range 2 21))))


(defn ^{:static true :edit "2026-12-21"} stroke
  "Edit the complete record behind the 73-column viewport."
  [v code text shift]
  (let [k (kb/key-code code)]
   (if (and (= k :text) (> (count text) 1))
    (reduce #(stroke %1 k (str %2) shift) v text)
    (let [e (:buffer v) p (:cursor v) r (quot p 80) c (mod p 80)
          data (and e (<= 2 r 20) (>= c 7))
          i (when data (record-at e r))
          out (if (and data (or (= k :text) (= k :DELETE) (and (= k :BACKSPACE) (> c 7))))
                (let [old (get (:draft v) i (get (:lines e) (dec i) ""))
                      j (dec (:col e)) at (+ j (- c 7) (if (= k :BACKSPACE) -1 0))
                      typed (= k :text)
                      row (str (subs old 0 (min at (count old)))
                               (when typed (apply str (repeat (- at (count old)) " ")))
                               (when typed (t/check-input (x/text-case e text)))
                               (subs old (min (count old) (+ at (if (and typed (:ins? v)) 0 1)))))
                      f (+ (* r 80) 6)]
                  (-> v (assoc-in [:draft i] row)
                      (update-in [:fields f] bit-set 0)
                      (paint-text (inc f) 73 (subs row (min j (count row))))
                      (assoc :cursor (cond (= k :BACKSPACE) (dec p) (and typed (< c 79)) (inc p) :else p))))
                (if (= k :toggle-prefix)
                  (let [buf (update-in e [:settings :number] not)]
                    (reduce (fn [view row]
                              (let [base (* row 80)]
                                (if (odd? (get-in view [:fields base])) view
                                  (paint-text view (inc base) 5
                                              (prefix-label buf (record-at buf row))))))
                            (assoc v :buffer buf) (range 2 21)))
                  (basic-stroke v k text shift)))
          out (cond
                (and data (= c 79) (#{:text :RIGHT} k) (< (:col e) 99960)) (scroll-data out 40)
                (and data (= c 7) (= k :LEFT) (> (:col e) 1))
                (scroll-data (assoc out :cursor p) (- (min 40 (dec (:col e)))))
                :else out)
          e (:buffer out)
          col (mod (:cursor out) 80)
          err (when e (some (fn [[idx line]] (when (> (count line) (:lrecl e))
                                                (str "Error: line " idx " length " (count line) " exceeds LRECL " (:lrecl e))))
                            (:draft out)))]
      (if-not e out
        (cond-> (paint-text out 1 79
                  (format "%s %-21.21s Line %d/%d %s %d Col %-5d %s %s"
                          (if (:ispf e) "ISPF" "XEDIT") (:id e) (:pos e) (x/size e)
                          (:recfm e) (:lrecl e) (+ (:col e) (max 0 (- col 7)))
                          (if (:ins? out) "INS" "OVR") (if (or (seq (:draft out)) (x/dirty? e)) "Changed" "Saved")))
          (#{:CAPS :INSERT :toggle-prefix} k) (paint-text 1681 79 (mode-legend e (:ins? out)))
          (seq (:draft out)) (paint-text 81 79 (or err ""))))))))
