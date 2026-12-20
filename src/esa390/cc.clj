;; cc.clj — Register, Hauptspeicher und Condition Codes.
;; MAINTENANCE.md
(ns esa390.cc
  (:require [esa390.PSW :as psw] [esa390.floating-point :as fp]))


(defn ^{:static true :edit "2026-12-20"} u
  "Begrenzt einen Wert auf die unteren 32 Bits."
  [x] (bit-and 0xffffffff x))


(defn ^{:static true :edit "2026-12-20"} reg
  "Liest das angegebene allgemeine Register."
  [cpu r] (unchecked-int (nth (:gpr cpu) r)))


(defn ^{:static true :edit "2026-12-20"} put-r
  "Ersetzt das Zielregister im zurückgegebenen CPU-Zustand."
  [cpu r n] (assoc-in cpu [:gpr r] (unchecked-int n)))


(defn ^{:static true :edit "2026-12-20"} ea
  "Berechnet die effektive Adresse aus Verschiebung und beteiligten Registern."
  [cpu [d & rs]]
  (bit-and (if (= 1 (:amode31 (psw/snapshot cpu))) 0x7fffffff 0xffffff)
           (reduce + d (map #(reg cpu %) (remove zero? rs)))))


(defn ^{:static true :edit "2026-12-20"} read-b
  "Liest einen begrenzten Bytebereich aus dem Gastspeicher."
  [cpu a n]
  (let [mem (:memory cpu)]
    (when (> (+ a n) (count mem))
      (throw (ex-info "Storage outside :memory" {:address a :length n})))
    (mapv #(bit-and 255 (nth mem %)) (range a (+ a n)))))


(defn ^{:static true :edit "2026-12-20"} write-b
  "Ersetzt die adressierten Gastbytes und liefert den neuen CPU-Zustand."
  [cpu a data]
  (read-b cpu a (count data))
  (assoc cpu :memory (reduce-kv #(assoc %1 (+ a %2) %3) (vec (:memory cpu)) (vec data))))


(defn ^{:static true :edit "2026-12-20"} number-of
  "Fasst Bytes in Big-Endian-Reihenfolge zu einer Zahl zusammen."
  [bs] (reduce #(+ (* 256 %1) %2) 0 bs))


(defn ^{:static true :edit "2026-12-20"} octets
  "Zerlegt ein Vollwort in vier Bytes in Speicherreihenfolge."
  [v] (mapv #(bit-and 255 (bit-shift-right v %)) [24 16 8 0]))


(defn ^{:static true :edit "2026-12-20"} sign
  "Ordnet Null, negativ und positiv den CC-Werten 0, 1 und 2 zu."
  [v] (cond (zero? v) 0 (neg? v) 1 :else 2))


(defn ^{:static true :edit "2026-12-20"} cmp
  "Setzt den CC nach dem Vergleich beider Operanden."
  [cpu a b] (psw/set-cc! cpu (sign (compare a b))))


(defn ^{:static true :edit "2026-12-20"} logic
  "Wertet das Ergebnis einer logischen Operation aus."
  [cpu data] (psw/set-cc! cpu (if (every? zero? data) 0 1)))


(defn ^{:static true :edit "2026-12-20"} fixed
  "Verarbeitet das Festkommaergebnis einschließlich Überlauf."
  [cpu r v]
  (psw/set-cc! (put-r cpu r v) (if (<= -2147483648 v 2147483647) (sign v) 3)))


(defn ^{:static true :edit "2026-12-20"} integer-op
  "Verarbeitet ganzzahlige Operanden und aktualisiert das PSW nach dem Befehl."
  [cpu [op fmt _ r operand]]
  (let [a (long (reg cpu r))
        b (long (case fmt
                  :RR (reg cpu operand)
                  :RRE (reg cpu operand)
                  :RI operand
                  (:RX :RXE) (let [addr (ea cpu operand)]
                        (case op
                          (:AH :SH :CH :LH) (unchecked-short (number-of (read-b cpu addr 2)))
                          :LA addr
                          :ST a
                          (unchecked-int (number-of (read-b cpu addr 4)))))))]
    (case op
      (:L :LH :LR :LHI :LA) (put-r cpu r b)
      :ST (write-b cpu (ea cpu operand) (octets a))
      (:C :CR :CH :CHI) (cmp cpu a b)
      (:CL :CLR) (cmp cpu (u a) (u b))
      (:A :AH :AHI :AR) (fixed cpu r (+ a b))
      (:S :SH :SR) (fixed cpu r (- a b))
      :LTR (fixed cpu r b)
      :LCR (fixed cpu r (- b))
      :LPR (fixed cpu r (Math/abs b))
      :LNR (fixed cpu r (- (Math/abs b)))
      (:AL :ALR :ALC :ALCR :SL :SLR :SLB :SLBR)
      (let [sub (#{:SL :SLR :SLB :SLBR} op)
            carry (if (#{:ALC :ALCR :SLB :SLBR} op)
                    (quot (psw/cc cpu) 2) (if sub 1 0))
            sum (+ (u a) (if sub (u (bit-not b)) (u b)) carry)]
        (psw/set-cc! (put-r cpu r sum)
                     (+ (if (> sum 0xffffffff) 2 0) (if (zero? (u sum)) 0 1))))
      (let [v ((case op (:N :NR) bit-and (:O :OR) bit-or (:X :XR) bit-xor) a b)]
        (logic (put-r cpu r v) [v])))))


(defn ^{:static true :edit "2026-12-20"} storage
  "Verarbeitet Speicheroperanden und setzt den Condition Code der jeweiligen Operation."
  [cpu [op fmt _ x y]]
  (let [[d len base] x
        si (= fmt :SI)
        a (ea cpu (if si x [d base]))
        n (if si 1 len)
        left (read-b cpu a n)
        right (if si [y] (read-b cpu (ea cpu y) n))]
    (case op
      (:CLC :CLI) (cmp cpu left right)
      :TM (let [v (bit-and (first left) y)]
            (psw/set-cc! cpu (cond (zero? v) 0 (= v y) 3 :else 1)))
      :MVI (write-b cpu a right)
      (:NI :OI :XI :NC :OC :XC)
      (let [f ({:NI bit-and :NC bit-and :OI bit-or :OC bit-or :XI bit-xor :XC bit-xor} op)
            b (when-not si (ea cpu y))
            result (reduce (fn [out i]
                             (let [j (when b (- (+ b i) a))]
                               (conj out (f (left i) (if (and j (<= 0 j) (< j i))
                                                      (out j) (right i)))))) [] (range n))]
        (logic (write-b cpu a result) result)))))


(defn ^{:static true :edit "2026-12-20"} masked
  "Verarbeitet nur die per Maske ausgewählten Registerbytes."
  [cpu [op _ _ r m addr]]
  (let [idx (filterv #(bit-test m (- 3 %)) (range 4))
        bs (octets (reg cpu r))
        data (read-b cpu (ea cpu addr) (count idx))]
    (if (= op :CLM) (cmp cpu (mapv bs idx) data)
        (psw/set-cc! (put-r cpu r (number-of (reduce #(assoc %1 (first %2) (second %2))
                                                     bs (map vector idx data))))
                     (cond (every? zero? data) 0 (> (first data) 127) 1 :else 2)))))


(defn ^{:static true :edit "2026-12-20"} branch
  "Wertet die Sprungbedingung aus und bestimmt die Fortsetzung."
  [cpu [op _ _ mask target]]
  (when (and (psw/matches? cpu mask) (not (and (= op :BCR) (zero? target))))
    (let [addr (case op :BC (ea cpu target) :BCR (ea cpu [0 target])
                     (:BRC :BRCL) (+ (nth (:locations cpu) (:pc cpu)) (* 2 target)))
          dest (get (:address-index cpu) addr)]
      (when (nil? dest) (throw (ex-info "Unknown branch target" {:address addr})))
      (assoc cpu :next-pc dest))))


(def ^{:static true :edit "2026-12-20"} flags
  "Datenbindung flags für Register, Hauptspeicher und Condition Codes."
   [:fixed-overflow :decimal-overflow :exponent-underflow :significance])


(defn ^{:static true :edit "2026-12-20"} program-mask
  "Überträgt Maskenfelder zwischen PSW und Register."
  [cpu [op _ _ r]]
  (let [v (reg cpu r)]
    (if (= op :SPM)
      (do (swap! (:psw cpu) merge (zipmap (cons :cc flags)
               (cons (bit-and 3 (bit-shift-right v 28))
                     (map #(bit-and 1 (bit-shift-right v %)) [27 26 25 24])))) cpu)
      (let [p (psw/snapshot cpu)]
        (put-r cpu r (bit-or (bit-and v 0xffffff)
                             (bit-shift-left (reduce #(+ (* 2 %1) (p %2)) (:cc p) flags) 24)))))))


(defn ^{:static true :edit "2026-12-20"} shifts
  "Verschiebt Bits unter Berücksichtigung der Zielbreite."
  [cpu [op _ _ r addr]]
  (let [n (bit-and 63 (ea cpu addr))
        pair (#{:SLDA :SRDA} op)
        _ (when (and pair (odd? r)) (throw (ex-info "Even register required" {:r r})))
        a (if pair (bit-or (bit-shift-left (reg cpu r) 32) (u (reg cpu (inc r)))) (reg cpu r))
        width (if pair 64 32)
        left (#{:SLA :SLDA} op)
        v (if left (.shiftLeft (biginteger a) n) (.shiftRight (biginteger a) n))
        overflow (> (.bitLength v) (dec width))
        result (bit-or (bit-and (.longValue v) (if pair Long/MAX_VALUE Integer/MAX_VALUE))
                       (if (neg? a) (if pair Long/MIN_VALUE Integer/MIN_VALUE) 0))
        state (if pair (-> cpu (put-r r (bit-shift-right result 32)) (put-r (inc r) result))
                  (put-r cpu r result))]
    (psw/set-cc! state (if overflow 3 (sign result)))))


(defn ^{:static true :edit "2026-12-20"} packed
  "Verarbeitet gepackte Dezimalziffern."
  [data]
  (let [digits (mapcat #(vector (quot % 16) (mod % 16)) data)
        s (last digits)]
    (when (or (< s 10) (some #(> % 9) (butlast digits)))
      (throw (ex-info "Invalid packed decimal" {:bytes data})))
    (* (if (#{11 13} s) -1 1) (reduce #(+ (*' %1 10) %2) 0N (butlast digits)))))


(defn ^{:static true :edit "2026-12-20"} decimal-op
  "Verarbeitet gepackte Dezimalwerte und setzt den Ergebnisstatus."
  [cpu [op _ _ [d n b] [e m c]]]
  (let [a (ea cpu [d b])
        x (if (= op :ZAP) 0N (packed (read-b cpu a n)))
        y (packed (read-b cpu (ea cpu [e c]) m))]
    (if (= op :CP) (cmp cpu x y)
      (let [v ((if (= op :SP) - +) x y)
            digits (str (abs v))
            width (dec (* 2 n))
            overflow (> (count digits) width)
            ds (take-last width (concat (repeat width 0) (map #(Character/digit ^char % 10) digits)))
            data (mapv (fn [[h l]] (+ (* h 16) l))
                       (partition 2 (concat ds [(if (and (neg? v) (or overflow (some pos? ds))) 13 12)])))]
        (psw/set-cc! (write-b cpu a data) (if overflow 3 (sign v)))))))


(defn ^{:static true :edit "2026-12-20"} fp-compare
  "Vergleicht Gleitkommaoperanden und setzt den CC."
  [cpu [op fmt _ r operand]]
  (let [a (nth (:fpr cpu) r)
        b (if (= fmt :RX)
            (fp/decode (read-b cpu (ea cpu operand) (if (= op :CE) 4 8)))
            (nth (:fpr cpu) operand))]
    (if (or (Double/isNaN (double a)) (Double/isNaN (double b)))
      (psw/set-cc! cpu 3) (cmp cpu a b))))


(defn ^{:static true :edit "2026-12-20"} test-mask
  "Prüft die durch die Bitmaske ausgewählten Stellen."
  [cpu [op _ _ r mask]]
  (let [v (bit-and mask (bit-shift-right (reg cpu r) (if (= op :TMH) 16 0)))]
    (psw/set-cc! cpu (cond (zero? v) 0 (= v mask) 3
                           (zero? (bit-and v (Integer/highestOneBit mask))) 1 :else 2))))


(defn ^{:static true :edit "2026-12-20"} test-set
  "Prüft das Speicherbyte und markiert es als belegt."
  [cpu [_ _ _ addr]]
  (let [a (ea cpu addr) b (first (read-b cpu a 1))]
    (psw/set-cc! (write-b cpu a [255]) (quot b 128))))


(defn ^{:static true :edit "2026-12-20"} check-pairs
  "Prüft die zulässige Paarung der Register."
  [r s]
  (when (or (odd? r) (odd? s))
    (throw (ex-info "Even register pair required" {:registers [r s]}))))


(defn ^{:static true :edit "2026-12-20"} compare-swap
  "Vergleicht den Speicherwert mit dem Register und führt den bedingten Austausch aus."
  [cpu [op _ _ r s addr]]
  (let [a (ea cpu addr) n (if (= op :CS) 4 8)
        _ (when (= n 8) (check-pairs r s))
        _ (when-not (zero? (mod a n)) (throw (ex-info "Unaligned operand" {:address a})))
        data (read-b cpu a n)
        as-bytes (fn [idx] (vec (mapcat #(octets (reg cpu %)) (range idx (+ idx (quot n 4))))))]
    (if (= data (as-bytes r))
      (psw/set-cc! (write-b cpu a (as-bytes s)) 0)
      (psw/set-cc! (reduce-kv #(put-r %1 (+ r %2) (number-of %3))
                              cpu (vec (partition 4 data))) 1))))


(defn ^{:static true :edit "2026-12-20"} compare-long
  "Vergleicht lange Speicherbereiche über Registerpaare."
  [cpu [op _ _ r s addr]]
  (check-pairs r s)
  (let [classic (= op :CLCL)
        mask (if classic 0xffffff 0xffffffff)
        length-of #(bit-and mask (reg cpu (inc %)))
        n (length-of r) m (length-of s)
        a (ea cpu [(reg cpu r)]) b (ea cpu [(reg cpu s)])
        pad (if classic (first (octets (reg cpu (inc s)))) (bit-and 255 (ea cpu addr)))
        advance (fn [state idx base len i]
                  (let [k (min i len)]
                    (-> state (put-r idx (ea cpu [(+ base k)]))
                        (put-r (inc idx) (- (reg cpu (inc idx)) k)))))]
    (loop [i 0]
      (let [x (if (< i n) (first (read-b cpu (+ a i) 1)) pad)
            y (if (< i m) (first (read-b cpu (+ b i) 1)) pad)]
        (if (and (= x y) (< i (max n m))) (recur (inc i))
          (cmp (-> cpu (advance r a n i) (advance s b m i)) x y))))))


(defn ^{:static true :edit "2026-12-20"} translate-test
  "Sucht das erste durch die Übersetzungstabelle markierte Byte."
  [cpu [_ _ _ [d n b] table]]
  (let [a (ea cpu [d b]) t (ea cpu table)]
    (loop [i 0]
      (if (= i n) (psw/set-cc! cpu 0)
        (let [x (first (read-b cpu (+ a i) 1))
              code (first (read-b cpu (+ t x) 1))]
          (if (zero? code) (recur (inc i))
            (psw/set-cc!
              (-> cpu (put-r 1 (bit-or (if (= 1 (:amode31 (psw/snapshot cpu))) 0
                                         (bit-and 0xff000000 (reg cpu 1))) (+ a i)))
                  (put-r 2 (bit-or (bit-and 0xffffff00 (reg cpu 2)) code)))
              (if (= i (dec n)) 2 1))))))))


(defn ^{:static true :edit "2026-12-20"} fp-sign
  "Behandelt Vorzeichen und CC des Gleitkommawerts."
  [cpu [op _ _ r s]]
  (let [x (nth (:fpr cpu) s)
        v (case (subs (name op) 0 2)
            "LT" x "LC" (- x) "LP" (abs x) "LN" (- (abs x)))]
    (psw/set-cc! (assoc-in cpu [:fpr r] v) (if (Double/isNaN (double v)) 3 (sign v)))))
