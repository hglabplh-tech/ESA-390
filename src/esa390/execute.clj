;; execute.clj — Execution of ESA machine commands.
;; MAINTENANCE.md
(ns esa390.execute
  (:require [esa390.privileged :as privilege] [esa390.cc :refer [u reg put-r ea read-b write-b octets number-of sign cmp packed check-pairs]]
            [esa390.PSW :as psw] [esa390.floating-point :as fp]
            [esa390.object-deck :as deck]))


(defn- ^{:static true :edit "2026-12-20"} require!
  "Raise an error if the required condition fails."
  [ok msg] (when-not ok (throw (ex-info msg {:interrupt :program}))))


(defn- ^{:static true :edit "2026-12-20"} pair
  "Read a register pair."
  [cpu r]
  (check-pairs r r)
  (bit-or (bit-shift-left (reg cpu r) 32) (u (reg cpu (inc r)))))


(defn- ^{:static true :edit "2026-12-20"} put-pair
  "Distributes the result to two registers."
  [cpu r v]
  (check-pairs r r)
  (-> cpu (put-r r (bit-shift-right v 32)) (put-r (inc r) v)))


(defn- ^{:static true :edit "2026-12-20"} word
  "Read a full word."
  [cpu a] (unchecked-int (number-of (read-b cpu a 4))))


(defn- ^{:static true :edit "2026-12-20"} index-of
  "Assigns a machine address to the IR index."
  [cpu a]
  (or (get (:address-index cpu) a) (throw (ex-info "Not an instruction boundary" {:address a}))))


(defn- ^{:static true :edit "2026-12-20"} here
  "Determines the current instruction address."
  [cpu] (nth (:locations cpu) (:pc cpu)))


(defn- ^{:static true :edit "2026-12-20"} jump
  "Sets the execution position to the released jump target."
  [cpu a] (assoc cpu :next-pc (index-of cpu (ea cpu [a]))))


(defn- ^{:static true :edit "2026-12-20"} link
  "Secures the return information for the jump."
  [cpu op ret length]
  (let [p (psw/snapshot cpu)]
    (cond (= 1 (:amode31 p)) (bit-or 0x80000000 ret)
          (#{:BAL :BALR} op)
          (bit-or ret (bit-shift-left (quot length 2) 30)
                  (bit-shift-left (reduce #(+ (* 2 %1) (p %2)) (:cc p) esa390.cc/flags) 24))
          :else (bit-and 0xffffff ret))))


(defn ^{:static true :edit "2026-12-20"} control
  "Process the control flow and, where applicable, the return register."
  [cpu [op fmt _ r s x :as ir]]
  (let [length (count (deck/encode ir)) ret (+ (here cpu) length)
        rel #(+ (here cpu) (* 2 %))
        rr (= fmt :RR)
        target (fn [] (case fmt :RR (reg cpu s) :RX (ea cpu s) (:RI-rel :RIL) (rel s)))
        branch? (or (not rr) (not (zero? s)))]
    (case op
      (:BAL :BALR :BAS :BASR :BRAS :BRASL)
      (let [out (put-r cpu r (link cpu op ret length))]
        (if branch? (jump out (target)) out))
      (:BASSM :BSM)
      (let [t (reg cpu s) a31 (bit-test t 31)
            out (cond (= op :BASSM) (put-r cpu r (link cpu op ret length))
                      (zero? r) cpu
                      :else (put-r cpu r (bit-or (bit-and (reg cpu r) 0x7fffffff)
                                                 (bit-shift-left (:amode31 (psw/snapshot cpu)) 31))))]
        (if-not branch? out
          (let [pc (index-of cpu (bit-and t (if a31 0x7fffffff 0xffffff)))]
            (swap! (:psw cpu) assoc :amode31 (if a31 1 0)) (assoc out :next-pc pc))))
      :LARL (put-r cpu r (ea cpu [(rel s)]))
      (:BCT :BCTR :BRCT)
      (let [v (unchecked-int (dec (long (reg cpu r)))) out (put-r cpu r v)]
        (if (and branch? (not (zero? v))) (jump out (target)) out))
      (:BXH :BXLE :BRXH :BRXLE)
      (let [n (unchecked-int (+ (long (reg cpu r)) (reg cpu s)))
            limit (reg cpu (bit-or s 1)) out (put-r cpu r n)]
        (if ((if (#{:BXH :BRXH} op) > <=) n limit)
          (jump out (if (= fmt :RS) (ea cpu x) (rel x))) out)))))


(defn ^{:static true :edit "2026-12-20"} load-store
  "Transfers operands between memory and registers."
  [cpu [op _ _ r x]]
  (let [v (reg cpu r) a (if (vector? x) (ea cpu x) 0)]
    (case op
      :IC (put-r cpu r (bit-or (bit-and v 0xffffff00) (first (read-b cpu a 1))))
      :STC (write-b cpu a [(bit-and 255 v)])
      :STH (write-b cpu a (drop 2 (octets v)))
      :LRVR (put-r cpu r (Integer/reverseBytes (reg cpu x)))
      :LRV (put-r cpu r (Integer/reverseBytes (word cpu a)))
      :LRVH (put-r cpu r (unchecked-short (number-of (reverse (read-b cpu a 2)))))
      :STRV (write-b cpu a (reverse (octets v)))
      :STRVH (write-b cpu a (take 2 (reverse (octets v))))
      :LAE (-> cpu (put-r r a) (assoc-in [:ar r] (if (and (= 1 (:asc (psw/snapshot cpu))) (pos? (last x)))
                                                  (get-in cpu [:ar (last x)] 0) 0)))
      :EAR (put-r cpu r (get-in cpu [:ar x] 0))
      :SAR (assoc-in cpu [:ar r] (reg cpu x))
      :CPYA (assoc-in cpu [:ar r] (get-in cpu [:ar x] 0)))))


(defn- ^{:static true :edit "2026-12-20"} supervisor
  "Passes the guest request to the supervisor."
  [cpu] (require! (zero? (:problem (psw/snapshot cpu))) "Privileged operation"))


(defn ^{:static true :edit "2026-12-20"} multiple
  "Transfers a sequence of registers."
  [cpu [op _ _ r s addr]]
  (let [a (ea cpu addr) regs (mapv #(mod (+ r %) 16) (range (inc (mod (- s r) 16))))
        bank (case op (:LM :STM :STCM) :gpr (:LAM :STAM) :ar (:LCTL :STCTL) :cr)]
    (when (= bank :cr) (supervisor cpu))
    (cond (= op :STCM) (write-b cpu a (keep-indexed (fn [i b] (when (bit-test s (- 3 i)) b))
                                                   (octets (reg cpu r))))
          (#{:STM :STAM :STCTL} op) (write-b cpu a (mapcat #(octets (get-in cpu [bank %] 0)) regs))
          :else (reduce-kv (fn [out i k] (assoc-in out [bank k] (word cpu (+ a (* 4 i))))) cpu regs))))


(defn ^{:static true :edit "2026-12-20"} arithmetic
  "Calculates the arithmetic register result."
  [cpu [op fmt _ r x]]
  (let [b (long (case fmt (:RR :RRE) (reg cpu x) :RI x
                      (:RX :RXE) (let [a (ea cpu x)]
                                   (if (= op :MH) (unchecked-short (number-of (read-b cpu a 2))) (word cpu a)))))]
    (case op
      (:MHI :MH :MS :MSR) (put-r cpu r (* (long (reg cpu r)) b))
      (:M :MR :ML :MLR)
      (do (check-pairs r r)
          (let [a (reg cpu (inc r))]
            (put-pair cpu r (if (#{:ML :MLR} op) (unchecked-multiply (u a) (u b)) (* (long a) b)))))
      (:D :DR :DL :DLR)
      (let [a (long (pair cpu r)) unsigned (#{:DL :DLR} op)]
        (require! (not (zero? b)) "Divide by zero")
        (let [q (if unsigned (Long/divideUnsigned a (u b)) (quot a b))
              rem1 (if unsigned (Long/remainderUnsigned a (u b)) (rem a b))]
          (require! (if unsigned (<= 0 q 0xffffffff) (<= -2147483648 q 2147483647)) "Quotient overflow")
          (-> cpu (put-r r rem1) (put-r (inc r) q)))))))


(defn ^{:static true :edit "2026-12-20"} shift
  "Shifts the register contents by the calculated number of digits."
  [cpu [op _ _ r x y]]
  (let [n (bit-and 63 (ea cpu (or y x)))]
    (case op
      :SLL (put-r cpu r (bit-shift-left (reg cpu r) n))
      :SRL (put-r cpu r (unsigned-bit-shift-right (u (reg cpu r)) n))
      :SLDL (put-pair cpu r (bit-shift-left (pair cpu r) n))
      :SRDL (put-pair cpu r (unsigned-bit-shift-right (pair cpu r) n))
      :RLL (put-r cpu r (Integer/rotateLeft (reg cpu x) n)))))


(defn- ^{:static true :edit "2026-12-20"} value-at
  "Read the operand at the effective address."
  [mem a]
  (require! (< -1 a (count mem)) "Addressing exception")
  (bit-and 255 (nth mem a)))


(defn ^{:static true :edit "2026-12-20"} string-op
  "Performs the addressed drawing operation."
  [cpu [op _ _ [d n b] y]]
  (let [a (ea cpu [d b]) src (ea cpu y) mem (if (vector? (:memory cpu)) (:memory cpu) (vec (:memory cpu)))]
    (read-b cpu a n)
    (assoc cpu :memory
           (reduce (fn [m i]
                     (let [p (+ a i) old (value-at m p)
                           x (value-at m (case op :MVCIN (- src i) :TR (+ src old) (+ src i)))]
                       (assoc m p (case op
                                    :MVN (bit-or (bit-and 240 old) (bit-and 15 x))
                                    :MVZ (bit-or (bit-and 15 old) (bit-and 240 x)) x))))
                   mem (range n)))))


(defn ^{:static true :edit "2026-12-20"} move-long
  "Copies long areas according to register pairs."
  [cpu [op _ _ r s addr]]
  (check-pairs r s)
  (let [classic (= op :MVCL) mask (if classic 0xffffff 0xffffffff)
        a (ea cpu [(reg cpu r)]) b (ea cpu [(reg cpu s)])
        n (bit-and mask (reg cpu (inc r))) m (bit-and mask (reg cpu (inc s)))
        k (min n m) unit (if (= op :MVCLU) 2 1)
        pad (if classic [(first (octets (reg cpu (inc s))))]
              (take-last unit (octets (ea cpu addr))))]
    (require! (or (= unit 1) (and (even? m) (even? n))) "Odd Unicode length")
    (if (< b a (+ b k)) (psw/set-cc! cpu 3)
      (do (require! (<= (+ a n) (count (:memory cpu))) "Destination outside memory")
          (-> (write-b cpu a (concat (read-b cpu b k) (take (- n k) (cycle pad))))
              (put-r r (ea cpu [(+ a n)])) (put-r (inc r) (- (reg cpu (inc r)) n))
              (put-r s (ea cpu [(+ b k)])) (put-r (inc s) (- (reg cpu (inc s)) k))
              (cmp n m))))))


(defn ^{:static true :edit "2026-12-20"} strings
  "Processes the memory areas of a string instruction."
  [cpu [op _ _ r s]]
  (let [a (ea cpu [(reg cpu r)]) b (ea cpu [(reg cpu s)])
        end (bit-and (reg cpu 0) 255)]
    (loop [i 0]
      (let [p (+ a i) q (+ b i)]
        (cond
          (and (= op :SRST) (>= q a)) (psw/set-cc! cpu 2)
          (= i 8192) (psw/set-cc! (cond-> (put-r (if (= op :MVST) (write-b cpu a (read-b cpu b i)) cpu) s q) (not= op :SRST) (put-r r p)) 3)
          :else
          (let [v (value-at (:memory cpu) q)]
            (case op
              :SRST (if (= v end) (psw/set-cc! (put-r cpu r q) 1) (recur (inc i)))
              :MVST (if (= v end) (psw/set-cc! (put-r (write-b cpu a (read-b cpu b (inc i))) r p) 1)
                         (recur (inc i)))
              :CLST (let [w (value-at (:memory cpu) p)]
                      (cond (not= w v) (psw/set-cc! (-> cpu (put-r r p) (put-r s q))
                                                   (cond (= w end) 1 (= v end) 2 (< w v) 1 :else 2))
                            (= w end) (psw/set-cc! cpu 0)
                            :else (recur (inc i)))))))))))


(defn- ^{:static true :edit "2026-12-20"} fit
  "Adjusts the value to the target field width."
  [n xs] (take-last n (concat (repeat n 0) xs)))


(defn- ^{:static true :edit "2026-12-20"} nibbles
  "Decompose bytes into half-bytes."
  [xs] (mapcat #(vector (quot % 16) (mod % 16)) xs))


(defn- ^{:static true :edit "2026-12-20"} combine-digits
  "Packs two digits per byte."
  [ds] (map (fn [[a b]] (+ (* 16 a) b)) (partition 2 ds)))


(defn- ^{:static true :edit "2026-12-20"} decimal-bytes
  "Forms the byte sequence of the decimal field."
  [n x]
  (combine-digits (concat (fit (dec (* n 2)) (map #(Character/digit ^char % 10) (str (abs x))))
                          [(if (neg? x) 13 12)])))


(defn ^{:static true :edit "2026-12-20"} conversion
  "Converts between the formats set by the opcode."
  [cpu [op _ _ r addr]]
  (let [a (ea cpu addr)]
    (if (= op :CVD) (write-b cpu a (decimal-bytes 8 (long (reg cpu r))))
      (let [x (packed (read-b cpu a 8))]
        (require! (<= -2147483648 x 2147483647) "Conversion overflow")
        (put-r cpu r (long x))))))


(defn ^{:static true :edit "2026-12-20"} decimal
  "Processes the decimal fields of the command."
  [cpu [op _ _ [d n b] [e m c] rnd]]
  (let [a (ea cpu [d b]) dest (read-b cpu a n)
        src (when c (read-b cpu (ea cpu [e c]) m))
        write #(write-b cpu a %)]
    (case op
      :PACK (write (combine-digits (concat (fit (dec (* n 2)) (map #(mod % 16) src)) [(quot (last src) 16)])))
      :UNPK (let [ds (nibbles src) v (mapv #(+ 240 %) (fit n (butlast ds)))]
              (write (assoc v (dec n) (+ (* 16 (last ds)) (mod (last v) 16)))))
      :MVO (write (combine-digits (concat (fit (dec (* 2 n)) (nibbles src)) [(mod (last dest) 16)])))
      :TP (let [ds (nibbles dest)]
            (psw/set-cc! cpu (+ (if (< (last ds) 10) 1 0) (if (some #(> % 9) (butlast ds)) 2 0))))
      :SRP (let [s (mod (ea cpu [e m]) 64) k (if (> s 31) (- s 64) s)
                 x (packed dest) scale #(.pow java.math.BigInteger/TEN (int %))
                 _ (require! (<= rnd 9) "Invalid round digit")
                 v (if (neg? k) (* (if (neg? x) -1 1)
                                    (quot (+ (abs x) (* rnd (bigint (scale (dec (- k)))))) (bigint (scale (- k)))))
                       (* x (bigint (scale k))))]
             (psw/set-cc! (write (decimal-bytes n v))
                          (if (>= (abs v) (scale (dec (* n 2)))) 3 (sign v))))
      (:MP :DP)
      (let [x (packed dest) y (packed src)]
        (require! (and (< m n) (<= m 8)) "Invalid decimal lengths")
        (if (= op :MP)
          (do (require! (every? zero? (take m dest)) "Missing multiply prefix")
              (write (decimal-bytes n (* x y))))
          (let [_ (require! (not (zero? y)) "Decimal division by zero") q (quot x y)]
            (require! (< (count (str (abs q))) (* 2 (- n m))) "Decimal quotient overflow")
            (write (concat (decimal-bytes (- n m) q) (decimal-bytes m (rem x y))))))))))


(defn- ^{:static true :edit "2026-12-20"} binary-number
  "Reconstruct the binary number."
  [bs]
  (let [buf (java.nio.ByteBuffer/wrap (byte-array (map unchecked-byte bs)))]
    (if (= 4 (count bs)) (.getFloat buf) (.getDouble buf))))


(defn- ^{:static true :edit "2026-12-20"} jvm-floating
  "Uses the floating point representation of the JVM."
  [cpu [op fmt _ r s t]]
  (let [id (name op) f #(double (nth (:fpr cpu) %))
        size (if (re-find #"^(?:SQ|M[AS]|L[DX]|M[DX]|C)[E]|^[A-Z]E|^[SU]TE|^[AS]U" id) 4 8)
        arg (if (= fmt :RXF) t s)
        src (fn [] (if (vector? arg)
                     (let [data (read-b cpu (ea cpu arg) size)]
                       (double (if (.contains id "B") (binary-number data) (fp/decode data))))
                     (f arg)))
        store #(assoc-in cpu [:fpr r] %)
        result #(if (re-find #"^(?:[AS]E|MEE|DE|SQE|LE|CE|FIE|MAE|MSE|HER|LRER)" id)
                  (double (float %)) (double %))
        status #(psw/set-cc! (store (result %)) (if (Double/isNaN (result %)) 3 (sign (result %))))
        round (fn [x mode] (case mode 1 (* (Math/signum (double x)) (Math/floor (+ 0.5 (abs x))))
                                5 (if (neg? x) (Math/ceil x) (Math/floor x))
                                6 (Math/ceil x) 7 (Math/floor x) (Math/rint x)))]
    (cond
      (#{:STE :STD} op) (write-b cpu (ea cpu s) (fp/encode (if (= op :STE) :E :D) (str (f r))))
      (#{:CDB :CEB :KDB :KEB} op) (let [x (f r) y (src)]
                                    (if (or (Double/isNaN x) (Double/isNaN y)) (psw/set-cc! cpu 3) (cmp cpu x y)))
      (.startsWith id "LZ") (store 0.0)
      (.startsWith id "L") (store (result (src)))
      (.startsWith id "H") (store (result (* 0.5 (src))))
      (.startsWith id "CF") (let [v (round (f (or t s)) (if t s 0))]
                              (if (<= -2147483648 v 2147483647)
                                (psw/set-cc! (put-r cpu r (long v)) (sign v))
                                (psw/set-cc! (put-r cpu r (if (pos? v) Integer/MAX_VALUE Integer/MIN_VALUE)) 3)))
      (.startsWith id "C") (store (result (reg cpu s)))
      (.startsWith id "FI") (store (result (round (f (or t s)) (if t s 0))))
      (.startsWith id "SQ") (store (result (Math/sqrt (src))))
      (.startsWith id "A") (status (+ (f r) (src)))
      (.startsWith id "S") (status (- (f r) (src)))
      (.startsWith id "D") (store (result (/ (f r) (src))))
      (.startsWith id "MA") (store (result (+ (f r) (* (f s) (src)))))
      (.startsWith id "MS") (store (result (- (* (f s) (src)) (f r))))
      (.startsWith id "M") (store (result (* (f r) (src))))
      :else (throw (ex-info "Floating instruction" {:op op})))))


(defn ^{:static true :edit "2026-12-20"} checksum
  "Update the checksum over the memory area."
  [cpu [_ _ _ r s]]
  (check-pairs s s)
  (let [a (ea cpu [(reg cpu s)]) n (u (reg cpu (inc s)))
        sum (reduce (fn [acc bytes]
                      (let [x (+ acc (number-of bytes))] (+ (u x) (bit-shift-right x 32))))
                    (u (reg cpu r)) (partition 4 4 (repeat 0) (read-b cpu a n)))]
    (-> cpu (put-r r sum) (put-r s (ea cpu [(+ a n)])) (put-r (inc s) 0) (psw/set-cc! 0))))


(def ^{:static true :edit "2026-12-20"} hfp-ops
  "Defines hfp-ops for executing ESA machine commands."
  #{:LE :LER :LD :LDR :LXR :STE :STD :LDE :LDER :LXE :LXER :LXD :LXDR
    :LRER :LRDR :LEDR :LDXR :LEXR :AE :AER :AD :ADR :AXR :SE :SER :SD :SDR :SXR
    :ME :MER :MEE :MEER :MD :MDR :MXD :MXDR :MXR :DE :DER :DD :DDR :DXR
    :HER :HDR :SQE :SQER :SQD :SQDR :SQXR :CEFR :CDFR :CXFR :LZER :LZDR :LZXR
    :MAD :MADR :MAE :MAER :MSD :MSDR :MSE :MSER})


(defn- ^{:static true :edit "2026-12-20"} hfp-format
  "Select the hexadecimal floating point format."
  [kind x rounded]
  (fp/encode (case kind 4 :EH 8 :DH 16 :LH) (str x (if rounded "R1" "R5"))))


(defn- ^{:static true :edit "2026-12-20"} hfp-number
  "Decodes the hexadecimal floating point number."
  [width x] (fp/decode (hfp-format width x false)))


(defn- ^{:static true :edit "2026-12-20"} guard-add
  "Add the mantissas with protection site."
  [width a b]
  ;; Align at the larger characteristic, keeping one hexadecimal guard digit.
  (let [characteristic #(if (zero? %) -64 (- (mod (first (hfp-format width % false)) 128) 64))
        scale (- (max (characteristic a) (characteristic b)) ({4 7 8 15 16 29} width))
        base (.pow 16M (int (abs scale)))
        unit (if (neg? scale) (.divide 1M base) base)
        align #(.multiply unit (.divide ^java.math.BigDecimal % unit 0 java.math.RoundingMode/DOWN))]
    (+ (align a) (align b))))


(defn- ^{:static true :edit "2026-12-20"} hfp
  "Processes hexadecimal floating point commands."
  [cpu [op fmt _ r s t]]
  (let [id (name op)
        width (cond (#{:LDE :LDER :LXE :LXER :ME :MER :MEER :MEE :SQE :SQER :MAE :MAER :MSE :MSER :HER :STE} op) 4
                    (#{:LXD :LXDR :MXDR :MXD :LRER :LEDR :SQD :SQDR :MAD :MADR :MSD :MSDR :HDR :STD} op) 8
                    (#{:LRDR :LDXR :LEXR :LXR :AXR :SXR :MXR :DXR :SQXR} op) 16
                    (= (second id) \E) 4 :else 8)
        out (cond (#{:LRER :LEDR :LEXR :CEFR :LZER} op) 4
                  (#{:LDE :LDER :ME :MER :LRDR :LDXR :CDFR :LZDR} op) 8
                  (#{:LXD :LXDR :LXE :LXER :MXD :MXDR :CXFR :LZXR} op) 16
                  :else width)
        f #(hfp-number width (bigdec (nth (:fpr cpu) %)))
        operand (if (= fmt :RXF) t s)
        y (delay (if (vector? operand) (fp/decode (read-b cpu (ea cpu operand) width)) (f operand)))
        x (delay (f r))
        mc (java.math.MathContext. 96 java.math.RoundingMode/DOWN)]
    (if (#{:STE :STD} op)
      (write-b cpu (ea cpu s) (hfp-format width @x false))
      (let [v (cond
                (#{:CEFR :CDFR :CXFR} op) (bigdec (reg cpu s))
                (.startsWith id "LZ") 0M
                (.startsWith id "L") @y
                (.startsWith id "SQ") (.sqrt ^java.math.BigDecimal @y mc)
                (.startsWith id "H") (/ @y 2M)
                (.startsWith id "A") (guard-add width @x @y)
                (.startsWith id "S") (guard-add width @x (- @y))
                (.startsWith id "D") (do (require! (not (zero? @y)) "HFP divide by zero")
                                         (.divide ^java.math.BigDecimal @x @y mc))
                (.startsWith id "MA") (+ @x (* (f s) @y))
                (.startsWith id "MS") (- (* (f s) @y) @x)
                :else (* @x @y))
            exact (fp/decode (hfp-format out v (#{:LRER :LRDR :LEDR :LDXR :LEXR} op)))
            result (assoc-in cpu [:fpr r] exact)]
        (if (#{:AE :AER :AD :ADR :AXR :SE :SER :SD :SDR :SXR} op)
          (psw/set-cc! result (sign exact)) result)))))


(defn- ^{:static true :edit "2026-12-25"} long-bits
  "Keep the original characteristic while a register still holds the same HFP value."
  [cpu r]
  (let [x (nth (:fpr cpu) r) [saved bytes] (get-in cpu [:long-hfp r])]
    (if (and bytes (identical? saved x)) bytes (hfp-format 8 (bigdec x) false))))


(defn- ^{:static true :edit "2026-12-25"} load-long
  "Store both the numeric value and the eight guest bytes, including leading zero digits."
  [cpu r bytes]
  (let [v (fp/decode bytes)]
    (-> cpu (assoc-in [:fpr r] v) (assoc-in [:long-hfp r] [v bytes]))))


(defn- ^{:static true :edit "2026-12-25"} unnormalized
  "Align two 56-bit fractions with a hexadecimal guard digit and truncate without left normalization."
  [cpu [op _ _ r src]]
  (let [a (long-bits cpu r)
        b (if (vector? src) (read-b cpu (ea cpu src) 8) (long-bits cpu src))
        exponent #(bit-and 127 (first %))
        e (max (exponent a) (exponent b))
        align (fn [bytes]
                (let [shift (* 4 (- e (exponent bytes)))
                      mag (bit-shift-left (number-of (rest bytes)) 4)]
                  (if (>= shift 60) 0
                    (* (if (>= (first bytes) 128) -1 1) (bit-shift-right mag shift)))))
        sum ((if (#{:SW :SWR} op) - +) (align a) (align b))
        carry (>= (abs sum) (bit-shift-left 1 60))
        frac (bit-shift-right (abs sum) (if carry 8 4))
        exp (if carry (inc e) e)
        _ (require! (< exp 128) "HFP exponent overflow")
        header (if (zero? frac) 0 (+ exp (if (neg? sum) 128 0)))
        bytes (into [header] (for [i (range 6 -1 -1)] (bit-and 255 (bit-shift-right frac (* 8 i)))))]
    (psw/set-cc! (load-long cpu r bytes) (if (zero? frac) 0 (sign sum)))))


(defn ^{:static true :edit "2026-12-20"} floating
  "Processes floating point operands according to the selected command family."
  [cpu [op _ _ r src :as ir]]
  (case op
    (:AW :AWR :SW :SWR) (unnormalized cpu ir)
    :LD (load-long cpu r (read-b cpu (ea cpu src) 8))
    :LDR (load-long cpu r (long-bits cpu src))
    :STD (write-b cpu (ea cpu src) (long-bits cpu r))
    (if (hfp-ops op) (hfp cpu ir) (jvm-floating cpu ir))))


(defn- ^{:static true :edit "2026-12-20"} wide
  "Treats operands of extended width."
  [x] (concat (octets (bit-shift-right x 32)) (octets x)))


(defn- ^{:static true :edit "2026-12-20"} tod
  "Determines the value of the emulated time of day."
  [] (unchecked-multiply (long (+ 2208988800000 (System/currentTimeMillis))) 4096000))


(defn ^{:static true :edit "2026-12-20"} system
  "Processes the machine-specific system instruction."
  [cpu [op _ _ r s :as ir]]
  (let [p (psw/snapshot cpu)
        a (when (vector? r) (ea cpu r))
        mask (+ (* 64 (:per p)) (* 4 (:dat p)) (* 2 (:io p)) (:external p))
        change (fn [k v] (swap! (:psw cpu) assoc k v) cpu)
        load64 #(reduce (fn [x b] (bit-or (bit-shift-left x 8) b)) 0 (read-b cpu a 8))
        page #(unsigned-bit-shift-right (u (reg cpu s)) 12)]
    (when-not (#{:EFPC :EPSW :IAC :LFPC :SAM24 :SAM31 :SFPC :SRNM :STCK :STFPC :TAM} op)
      (supervisor cpu))
    (case op
      :TAM (psw/set-cc! cpu (:amode31 p))
      :SAM24 (change :amode31 0)
      :SAM31 (change :amode31 1)
      :IPK (put-r cpu 2 (bit-or (bit-and (reg cpu 2) 0xffffff0f) (* 16 (:key p))))
      :SPKA (change :key (bit-and 15 (quot a 16)))
      (:SAC :SACF) (change :asc (bit-and 3 (quot a 256)))
      :IAC (put-r cpu r (bit-or (bit-and (reg cpu r) 0xfffffcff) (* 256 (:asc p))))
      :EPSW (let [hi (number-of [mask (+ (* 16 (:key p)) 8 (* 4 (:machine-check p)) (* 2 (:wait p)) (:problem p))
                                 (+ (* 64 (:asc p)) (reduce #(+ (* 2 %1) (p %2)) (:cc p) esa390.cc/flags)) 0])]
              (cond-> (put-r cpu r hi) (pos? s) (put-r s (+ (* 0x80000000 (:amode31 p)) (here cpu) 4))))
      :LPSW (let [next (psw/load-ipl (read-b cpu a 8))
                  out (if (= 1 (:wait next)) (assoc cpu :halted? true) (assoc cpu :next-pc (index-of cpu (:ia next))))]
              (reset! (:psw cpu) next) out)
      (:SSM :STNSM :STOSM)
      (let [x (case op :SSM (first (read-b cpu a 1)) :STNSM (bit-and mask s) :STOSM (bit-or mask s))
            out (if (= op :SSM) cpu (write-b cpu a [mask]))]
        (require! (zero? (bit-and x 0xb8)) "Invalid system mask")
        (swap! (:psw cpu) merge (zipmap [:per :dat :io :external] (map #(if (bit-test x %) 1 0) [6 2 1 0]))) out)
      :EFPC (put-r cpu r (:fpc cpu 0))
      :SFPC (assoc cpu :fpc (reg cpu r))
      :LFPC (assoc cpu :fpc (word cpu a))
      :STFPC (write-b cpu a (octets (:fpc cpu 0)))
      :SRNM (assoc cpu :fpc (bit-or (bit-and -4 (:fpc cpu 0)) (bit-and a 3)))
      :STAP (write-b cpu a (take-last 2 (octets (:cpu-id cpu 0))))
      :STIDP (write-b cpu a (wide (:cpu-serial cpu 0)))
      :SPX (assoc cpu :prefix (bit-and 0x7ffff000 (word cpu a)))
      :STPX (write-b cpu a (octets (:prefix cpu 0)))
      :STCK (psw/set-cc! (write-b cpu a (wide (unchecked-add (tod) (:clock-offset cpu 0)))) 0)
      :SCK (psw/set-cc! (assoc cpu :clock-offset (unchecked-subtract (load64) (tod))) 0)
      :SCKC (assoc cpu :clock-comparator (load64))
      :STCKC (write-b cpu a (wide (:clock-comparator cpu 0)))
      :SPT (assoc cpu :timer (load64) :timer-start (tod))
      :STPT (write-b cpu a (wide (unchecked-subtract (:timer cpu 0) (unchecked-subtract (tod) (:timer-start cpu (tod))))))
      :LURA (put-r cpu r (word cpu (u (reg cpu s))))
      :STURA (write-b cpu (u (reg cpu s)) (octets (reg cpu r)))
      :SSKE (assoc-in cpu [:storage-keys (page)] (bit-and 254 (reg cpu r)))
      (:ISKE :IVSK) (put-r cpu r (bit-or (bit-and -256 (reg cpu r))
                                        (bit-and (if (= op :ISKE) 254 248) (get-in cpu [:storage-keys (page)] 0))))
      :RRBE (let [v (get-in cpu [:storage-keys (page)] 0)]
              (psw/set-cc! (assoc-in cpu [:storage-keys (page)] (bit-and v 251)) (bit-and 3 (quot v 2)))))))


(defn ^{:static true :edit "2026-12-20"} execute-target
  "Executes the destination command designated by EX."
  [cpu [_ _ _ r addr]]
  (let [i (index-of cpu (ea cpu addr))
        [op fmt _ :as ir] (get (:esa390.interpreter/program cpu) i)
        _ (require! (and op (not= op :EX)) "Invalid EX target")
        _ (privilege/authorize! cpu op)
        bits (if (zero? r) 0 (bit-and 255 (reg cpu r)))
        b (bit-or bits (second (deck/encode ir)))
        target (if (zero? bits) ir
                 (case fmt
                   :SS (assoc-in ir [3 1] (inc b))
                   :SS2 (-> ir (assoc-in [3 1] (inc (quot b 16))) (assoc-in [4 1] (inc (mod b 16))))
                   :SI (assoc ir 4 b)
                   (:RR :RR-mask) (assoc ir 3 (quot b 16) 4 (mod b 16))
                   :RX (-> ir (assoc 3 (quot b 16)) (assoc-in [4 1] (mod b 16)))
                   (throw (ex-info "Unsupported EX modifier" {:ir ir}))))]
    ((requiring-resolve (symbol "esa390.handlers" (str "op-" (.toLowerCase (name op))))) cpu target)))


(defn ^{:static true :edit "2026-12-20"} float-extra
  "Processes further floating point operations."
  [cpu [op _ _ r s t mode]]
  (let [f #(double (nth (:fpr cpu) %))
        small #(double (float %))
        store #(assoc-in cpu [:fpr r] %)]
    (case op
      (:TCEB :TCDB :TCXB)
      (let [x (f r)
            neg-bit (if (neg? (Double/doubleToRawLongBits x)) 1 0)
            position (cond (zero? x) 11 (Double/isInfinite x) 5 (Double/isNaN x) 3
                           (< (abs x) (if (= op :TCEB) Float/MIN_NORMAL Double/MIN_NORMAL)) 7
                           :else 9)]
        (psw/set-cc! cpu (if (bit-test (ea cpu s) (- position neg-bit)) 1 0)))
      (:THDR :THDER) (let [x (f s)]
                       (require! (Double/isFinite x) "Non-finite HFP conversion")
                       (psw/set-cc! (store (fp/decode (fp/encode :D (str x)))) (sign x)))
      (:TBDR :TBEDR) (store (if (= op :TBEDR) (small (f t)) (f t)))
      (:DIDBR :DIEBR)
      (let [x (f r) y (f t)
            _ (require! (and (Double/isFinite x) (Double/isFinite y) (not (zero? y))
                             (distinct? r s t)) "Invalid divide-to-integer operands")
            z (/ x y)
            q (case mode 1 (* (Math/signum z) (Math/floor (+ 0.5 (abs z))))
                    5 (if (neg? z) (Math/ceil z) (Math/floor z))
                    6 (Math/ceil z) 7 (Math/floor z) (Math/rint z))
            cast (if (= op :DIEBR) small identity)]
        (-> (store (cast (- x (* y q)))) (assoc-in [:fpr s] (cast q)) (psw/set-cc! 0))))))


(defn ^{:static true :edit "2026-12-20"} unicode-compare
  "Compares Unicode characters in guest memory."
  [cpu [_ _ _ r s addr]]
  (check-pairs r s)
  (let [a (ea cpu [(reg cpu r)]) b (ea cpu [(reg cpu s)])
        n (u (reg cpu (inc r))) m (u (reg cpu (inc s)))
        pad (bit-and 65535 (ea cpu addr))
        advance (fn [c regno start len i]
                  (let [k (min len i)]
                    (-> c (put-r regno (ea cpu [(+ start k)])) (put-r (inc regno) (- len k)))))]
    (require! (and (even? n) (even? m)) "Odd unicode length")
    (loop [i 0]
      (let [x (if (< i n) (number-of (read-b cpu (+ a i) 2)) pad)
            y (if (< i m) (number-of (read-b cpu (+ b i) 2)) pad)]
        (if (and (= x y) (< i (max n m))) (recur (+ i 2))
          (cmp (-> cpu (advance r a n i) (advance s b m i)) x y))))))


(defn ^{:static true :edit "2026-12-20"} edit
  "Formats decimal data based on the editing pattern."
  [cpu [op _ _ [disp n base] src]]
  (let [a (ea cpu [disp base]) b (ea cpu src)
        pat (read-b cpu a n) fill (first pat)]
    (loop [i 0 j 0 significant false cc 0 mark nil out []]
      (if (= i n)
        (let [result (write-b cpu a out)]
          (psw/set-cc!
           (if (and (= op :EDMK) mark)
             (put-r result 1 (bit-or (if (= 1 (:amode31 (psw/snapshot cpu))) 0
                                       (bit-and 0xff000000 (reg cpu 1))) mark))
             result) cc))
        (let [p (pat i)]
          (case p
            34 (recur (inc i) j false 0 mark (conj out fill))
            (32 33)
            (let [x (value-at (:memory cpu) (+ b (quot j 2)))
                  digit (if (even? j) (quot x 16) (mod x 16))
                  _ (require! (< digit 10) "Invalid edit digit")
                  sign-nibble (when (and (even? j) (> (mod x 16) 9)) (mod x 16))
                  positive (and sign-nibble (not (#{11 13} sign-nibble)))
                  show (or significant (pos? digit))
                  cc2 (if (or (pos? digit) (pos? cc)) (if positive 2 1) 0)]
              (recur (inc i) (+ j (if sign-nibble 2 1)) (and (not positive) (or show (= p 33)))
                     cc2 (if (and (not significant) (pos? digit)) (+ a i) mark)
                     (conj out (if show (+ 240 digit) fill))))
            (recur (inc i) j significant cc mark (conj out (if significant p fill)))))))))
