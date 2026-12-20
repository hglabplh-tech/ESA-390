;; panel.clj — XEDIT-Bildschirm und Eingabefelder.
;; MAINTENANCE.md
(ns esa390.xedit.panel
  (:require [esa390.xedit.core :as x] [esa390.subsystem3270 :as t] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} field
  "Erzeugt ein Bildschirmfeld."
  [row col attr length text]
  (concat [17] (t/address (+ (* row 80) col)) [29 attr]
          (map #(if (< % 64) 64 %) (take length (t/ebcdic text)))))


(defn ^{:static true :edit "2026-12-20"} shown
  "Ermittelt den sichtbaren Zeilenausschnitt."
  [e i]
  (let [v (get (:lines e) (dec i) "") j (min (count v) (dec (:col e)))]
    (subs v j (min (count v) (+ j 73)))))


(defn ^{:static true :edit "2026-12-20"} render
  "Zeichnet Präfix-, Text- und Befehlsfelder."
  [e]
  (let [n (x/size e) start (x/first-row e) cfg (:settings e)
        rows (for [r (range 2 21) :let [i (+ start (- r 2)) valid (<= i n)
                                        tag (or (get (:pending e) i)
                                                (when (:number cfg) (format "%05d" i))
                                                (when (= i (:pos e)) "====>") ".....")]]
               (if valid
                 (concat (field r 0 (if (:prefix cfg) 0 32) 5 (if (:prefix cfg) tag ""))
                         (field r 6 (if (= i (:pos e)) 8 0) 73 (shown e i)))
                 (field r 0 32 79 (if (= i (inc n)) "      * * * End of File * * *" ""))))]
    (t/write-stream (t/blank)
      (concat [245 194]
              (field 0 0 40 79 (format "XEDIT  %-21s   Line %6d of %-6d   Col %-5d  %s"
                                       (:id e) (:pos e) n (:col e) (if (x/dirty? e) "Changed" "Saved")))
              (field 1 0 32 79 (or (:message e) "")) (apply concat rows)
              (field 21 0 32 79 "PF1 Help  2 Add  3 Quit  5 Chg  6 Find  7 Up  8 Down  10/11 Scroll  12 File")
              (field 22 0 40 4 "===>") (field 22 5 0 74 "") [19]
              (field 23 0 32 79 (str (if (seq (:pending e)) "Pending " "Ready   ")
                                     "  C / CC Copy   M / MM Move   A After   B Before   D / DD Delete"))))))


(defn ^{:static true :edit "2026-12-20"} normalize
  "Normalisiert den Eingabetext."
  [code]
  (let [v (s/upper-case (s/trim code))]
    (if (re-matches #"([CDMRU])\1\1\1" v) (subs v 0 2) v)))


(defn ^{:static true :edit "2026-12-20"} prefix
  "Verarbeitet den Zeilenpräfix."
  [e entries]
  (let [all (reduce (fn [m [i raw]]
                      (x/check (<= 1 i (x/size e)) "Prefix outside file")
                      (let [v (normalize raw)]
                        (if (empty? v) (dissoc m i) (assoc m i v)))) (or (:pending e) {}) entries)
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
  "Übernimmt geänderte Felder."
  [e screen]
  (let [lines (t/display screen) modified #(odd? (get (:fields screen) (+ (* 80 %1) %2) 0))
        start (x/first-row e) idx #(+ start (- % 2)) rows (range 2 21)
        edits (for [r rows :when (modified r 6)] [(idx r) (s/trimr (subs (lines r) 7))])
        prefixes (for [r rows :when (modified r 0)]
                   [(idx r) (s/replace (subs (lines r) 1 6) #"[.=> ]+$" "")])
        changed (reduce (fn [buf [i v]]
                          (let [old ((:lines buf) (dec i)) j (dec (:col e))
                                left (subs old 0 (min j (count old))) tail (subs old (min (+ j 73) (count old)))
                                pad #(apply str (repeat % " "))]
                            (assoc-in buf [:lines (dec i)]
                                      (str left (pad (- j (count left))) (x/text-case e v)
                                           (when (seq tail) (pad (- 73 (count v)))) tail)))) e edits)]
    [(x/edited e (if (seq prefixes) (prefix changed prefixes) changed))
     (s/trimr (subs (lines 22) 6))]))


(defn ^{:static true :edit "2026-12-20"} edit-key
  "Verarbeitet die Editiertaste."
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
