;; See REXX-BUILTINS.md for examples and guest conventions.
(ns esa390.rexx.builtins
  "REXX/VM single-byte string, bit and numeric functions. See REXX-BUILTINS.md."
  (:require [clojure.string :as s] [esa390.rexx.parse :as p])
  (:import [java.math BigDecimal MathContext RoundingMode]))


(def ^:private signatures
  "Required leading values and maximum argument slots. Omitted optionals remain nil."
  (into {}
        (for [[bounds names] { [0 0] "LISTUP LISTDOWN LISTSELECT RXNAME RXCMD RXWORD DIGITS FUZZ FORM USERID LINESIZE"
                               [0 1] "SOURCELINE CONDITION"
                               [0 2] "XRANGE"
                               [0 3] "RANDOM"
                               [1 1] "ERRORTEXT LISTCONTROL LISTCURSOR RXENV RXSET ABS SIGN LENGTH REVERSE X2C C2X B2X X2B SYMBOL"
                               [1 2] "LISTPREFIX TRUNC DATATYPE X2D D2X C2D D2C"
                               [1 3] "LISTDISPLAY VALUE STRIP SPACE BITAND BITOR BITXOR"
                               [1 4] "TRANSLATE"
                               [1 5] "FORMAT"
                               [2 2] "LISTHEADING LISTSTYLE COPIES FIND WORDINDEX WORDLENGTH WORD"
                               [2 3] "ABBREV CENTER CENTRE COMPARE DELSTR DELWORD INDEX JUSTIFY LASTPOS LEFT POS RIGHT SUBWORD WORDPOS"
                               [2 4] "SUBSTR VERIFY"
                               [2 5] "INSERT OVERLAY"
                               [3 3] "LISTITEM LISTINIT LISTCOLUMN" [4 5] "RXREGISTER"}
              name (s/split names #" ")]
          [name bounds])))


(defn ^{:static true :edit "2026-12-24"} validate!
  "Reject missing operands and unsupported extra arguments before dispatch."
  [f args]
  (when-let [[required limit] (signatures f)]
    (p/check (and (<= required (count args) limit) (every? some? (take required args)))
             (str "Incorrect arguments to " f))))


(defn ^{:static true :edit "2026-12-24"} decimal
  "Accept surrounding blanks and whitespace separating a sign from its number."
  [x] (bigdec (s/replace-first (s/trim (str x)) #"^([+-]) +" "$1")))


(defn ^{:static true :edit "2026-12-24"} integer
  "Read a whole-number argument without silently discarding fractions."
  [x] (.intValueExact (decimal x)))


(defn- ^{:static true :edit "2026-12-24"} size
  "Validate a guest string length before allocation."
  [x] (let [n (integer x)] (p/check (<= 0 n 4194304) "Invalid REXX length") n))


(defn- ^{:static true :edit "2026-12-24"} offset
  "Convert a positive REXX position to a zero-based offset."
  [x] (let [i (integer x)] (p/check (pos? i) "Position must be positive") (dec i)))


(defn- ^{:static true :edit "2026-12-24"} pad
  "Validate a one-character fill argument."
  [x] (if x (do (p/check (= 1 (count x)) "Expected one pad character") x) " "))


(defn- ^{:static true :edit "2026-12-24"} fill
  "Repeat a string within the guest output limit."
  [x n] (size (* n (count x))) (.repeat ^String x (int n)))


(defn- ^{:static true :edit "2026-12-24"} fit
  "Right-pad or truncate to exactly n characters."
  [x n c] (str (subs x 0 (min n (count x))) (fill c (max 0 (- n (count x))))))


(defn- ^{:static true :edit "2026-12-24"} option
  "Read an option by its initial letter."
  [x default] (if x (first (s/upper-case x)) default))


(defn- ^{:static true :edit "2026-12-24"} flag
  "Encode a REXX logical result."
  [x] (if x "1" "0"))


(defn- ^{:static true :edit "2026-12-24"} spans
  "Locate blank-delimited words without losing their original spacing."
  [x]
  (let [m (re-matcher #"[^ ]+" x)]
    (loop [v []] (if (.find m) (recur (conj v [(.start m) (.end m)])) v))))


(defn- ^{:static true :edit "2026-12-24"} word-range
  "Extract or delete a range, preserving internal blanks and word positions."
  [f x y z]
  (let [v (spans x) i (offset y) n (if z (size z) (count v))
        j (min (count v) (+ i n)) [a b] (get v i)]
    (case f
      "WORDINDEX" (str (if a (inc a) 0))
      "WORDLENGTH" (str (if a (- b a) 0))
      "WORD" (if a (subs x a b) "")
      "SUBWORD" (if (< i j) (subs x a (second (v (dec j)))) "")
      "DELWORD" (if (< i j) (str (subs x 0 a) (subs x (get-in v [j 0] (count x)))) x))))


(defn- ^{:static true :edit "2026-12-24"} words
  "Split on the CMS blank character."
  [x] (vec (re-seq #"[^ ]+" x)))


(defn- ^{:static true :edit "2026-12-24"} word-position
  "Find a contiguous word phrase starting at the requested word."
  [phrase text start]
  (let [a (words phrase) b (words text) n (count a)]
    (str (or (when (pos? n)
               (some #(when (= a (subvec b % (+ % n))) (inc %))
                     (range start (inc (- (count b) n))))) 0))))


(defn- ^{:static true :edit "2026-12-24"} justify
  "Normalize and truncate first, then spread excess fill from left to right."
  [x n c]
  (let [v (words (fit (s/join " " (words x)) n " "))
        gaps (dec (count v)) extra (- n (reduce + (map count v)))]
    (if (pos? gaps)
      (apply str (first v) (map-indexed #(str (fill c (+ (quot extra gaps) (if (< %1 (rem extra gaps)) 1 0))) %2) (next v)))
      (fit (or (first v) "") n c))))


(defn- ^{:static true :edit "2026-12-24"} octets
  "Return unsigned EBCDIC code points."
  [x] (mapv #(bit-and 255 %) (p/encode-bytes x)))


(defn- ^{:static true :edit "2026-12-24"} decode
  "Decode an unsigned byte sequence in the guest code page."
  [xs] (p/decode-bytes (byte-array (map unchecked-byte xs))))


(defn- ^{:static true :edit "2026-12-24"} bit-operation
  "Operate on corresponding bytes and preserve unmatched bytes unless a pad was given."
  [f x y z]
  (let [a (octets x) b (octets (or y "")) c (when z (first (octets (pad z))))
        op (case f "BITAND" bit-and "BITOR" bit-or "BITXOR" bit-xor)]
    (decode (map (fn [i] (let [l (get a i c) r (get b i c)]
                           (if (and l r) (op l r) (or l r))))
                 (range (max (count a) (count b)))))))


(defn- ^{:static true :edit "2026-12-24"} translate
  "Use the first matching input-table entry or an implicit EBCDIC byte index."
  [x out in c]
  (if (and (nil? out) (nil? in)) (s/upper-case x)
    (let [index (when in (into {} (reverse (map-indexed #(vector %2 %1) in))))]
      (apply str (map (fn [ch i] (if (nil? i) ch (get out i c)))
                      x (if in (map index x) (octets x)))))))


(defn- ^{:static true :edit "2026-12-24"} datatype
  "Classify single-byte data and recognize balanced shift-out/shift-in byte pairs."
  [x y digits]
  (let [n (try (decimal x) (catch NumberFormatException _ nil))]
    (if-not y (if n "NUM" "CHAR")
      (flag (case (option y nil)
              \A (re-matches #"[A-Za-z0-9]+" x)
              \B (re-matches #"(?:[01]{1,4}(?: *[01]{4})*)?" x)
              \C (re-matches #"(?s)(?:[^\x0e\x0f]|\x0e(?:[^\x0e\x0f]{2})*\x0f)*" x)
              \D (re-matches #"(?s)\x0e(?:[^\x0e\x0f]{2})*\x0f" x)
              \L (re-matches #"[a-z]+" x)
              \M (re-matches #"[a-zA-Z]+" x)
              \N n
              \S (re-matches #"[a-zA-Z0-9_@$#!?.]+" x)
              \U (re-matches #"[A-Z]+" x)
              \W (and n (<= (.scale (.stripTrailingZeros (.round n (MathContext. digits RoundingMode/HALF_UP)))) 0))
              \X (re-matches #"(?i)(?:[a-f0-9]{1,2}(?: *[a-f0-9]{2})*)?" x)
              (throw (ex-info "Invalid DATATYPE option" {})))))))


(defn- ^{:static true :edit "2026-12-24"} left-pad
  "Align an integer or exponent, rejecting undersized fields."
  [x n c]
  (p/check (<= (count x) n) "FORMAT field too narrow")
  (str (fill c (- n (count x))) x))


(defn- ^{:static true :edit "2026-12-24"} formatted
  "Format a rounded decimal with optional mantissa and exponent widths."
  [settings [x before after expp expt] truncate?]
  (let [{:keys [digits form]} settings
        n (.round (decimal x) (MathContext. digits RoundingMode/HALF_UP))
        _ (p/check (<= -65536 (.scale n) 65536) "Exponent out of range")
        threshold (size (or expt digits)) places (when expp (size expp))
        _ (p/check (or (nil? places) (< places 10)) "Invalid exponent width")
        power (fn [v] (if (zero? v) 0 (- (.precision v) (.scale v) 1)))
        exponent (fn [v] (let [e (power v)] (if (= form "ENGINEERING") (- e (mod e 3)) e)))
        exp? (and (not truncate?) (not= 0 places)
                  (or (zero? threshold) (>= (power n) threshold) (< (power n) (* -2 threshold))))
        scale (when after (size after))
        round (fn [v] (if scale (.setScale v scale (if truncate? RoundingMode/DOWN RoundingMode/HALF_UP)) v))
        e (if exp? (exponent n) 0)
        v (round (.scaleByPowerOfTen n (- e)))
        shift (if exp? (exponent v) 0)
        e (+ e shift)
        text (.toPlainString (if (zero? shift) v (round (.scaleByPowerOfTen v (- shift)))))
        [whole frac] (s/split text #"\.")]
    (str (if before (left-pad whole (size before) " ") whole)
         (when frac (str "." frac))
         (when exp?
           (if (zero? e) (when places (fill " " (+ 2 places)))
             (str "E" (if (neg? e) "-" "+")
                  (let [a (str (abs e))] (if places (left-pad a places "0") a))))))))


(defn- ^{:static true :edit "2026-12-24"} random-value
  "Generate a repeatable sequence local to one EXEC."
  [rng [x y z :as args]]
  (let [single (= 1 (count args))
        lo (if single 0 (integer (or x 0))) hi (integer (or (if single x y) 999))]
    (p/check (and (<= 0 lo hi) (<= (- hi lo) 100000)) "Invalid RANDOM range")
    (when z (let [seed (integer z)] (p/check (<= 0 seed 999999999) "Invalid seed") (.setSeed rng seed)))
    (str (+ lo (.nextInt rng (inc (- hi lo)))))))


(defn ^{:static true :edit "2026-12-24"} call
  "Dispatch the REXX/VM built-ins without invoking host commands."
  [{:keys [numeric rng source-lines userid vars]} f [x y z w v :as args]]
  (let [settings (if numeric @numeric {:digits 9 :fuzz 0 :form "SCIENTIFIC"})
        number decimal]
    (case f
      "ABBREV" (flag (and (s/starts-with? x y) (>= (count y) (size (or z (count y))))))
      ("CENTER" "CENTRE") (let [n (size y) d (- n (count x)) c (pad z)]
                            (if (neg? d) (let [i (quot (- d) 2)] (subs x i (+ i n)))
                              (fit (str (fill c (quot d 2)) x) n c)))
      "COMPARE" (let [n (max (count x) (count y)) c (first (pad z))]
                  (str (or (some #(when (not= (get x % c) (get y % c)) (inc %)) (range n)) 0)))
      "COPIES" (fill x (size y))
      "DELSTR" (let [i (min (count x) (offset y))] (str (subs x 0 i) (subs x (min (count x) (+ i (size (or z (count x))))))))
      ("DELWORD" "WORD" "WORDINDEX" "WORDLENGTH" "SUBWORD") (word-range f x y z)
      "WORDPOS" (word-position x y (offset (or z 1)))
      "FIND" (word-position y x 0)
      "WORDS" (str (count (words x)))
      "SPACE" (let [items (words x) n (size (or y 1))]
                (size (+ (reduce + (map count items)) (* n (max 0 (dec (count items))))))
                (s/join (fill (pad z) n) items))
      "JUSTIFY" (justify x (size y) (pad z))
      ("INSERT" "OVERLAY")
      (let [insert? (= f "INSERT") i (if insert? (size (or z 0)) (offset (or z 1)))
            n (size (or w (count x))) c (pad v)]
        (str (fit y (size i) c) (fit x n c) (subs y (min (count y) (if insert? i (+ i n))))))
      ("INDEX" "POS" "LASTPOS")
      (let [[needle hay] (if (= f "INDEX") [y x] [x y]) back (= f "LASTPOS")
            i (if z (offset z) (if back (dec (count hay)) 0))]
        (str (if (empty? needle) 0
               (inc (or (if back (s/last-index-of hay needle (- (inc (long i)) (count needle))) (s/index-of hay needle i)) -1)))))
      "VERIFY" (let [match (option z \N) chars (set y)]
                 (p/check (#{\M \N} match) "Invalid VERIFY option")
                 (str (or (some #(when (= (= match \M) (contains? chars (nth x %))) (inc %))
                                (range (offset (or w 1)) (count x))) 0)))
      "XRANGE" (let [a (if x (first (octets (pad x))) 0) b (if y (first (octets (pad y))) 255)]
                 (decode (map #(mod % 256) (range a (inc (if (< b a) (+ b 256) b))))))
      ("BITAND" "BITOR" "BITXOR") (bit-operation f x y z)
      "STRIP" (let [opt (option y \B) c (first (pad z))
                    _ (p/check (#{\B \L \T} opt) "Invalid STRIP option")
                    l (if (= opt \T) 0 (count (take-while #{c} x)))
                    r (if (= opt \L) 0 (count (take-while #{c} (reverse x))))]
                (subs x l (max l (- (count x) r))))
      "TRANSLATE" (translate x y z (first (pad w)))
      "LEFT" (fit x (size y) (pad z))
      "RIGHT" (let [n (size y)] (str (fill (pad z) (max 0 (- n (count x)))) (subs x (max 0 (- (count x) n)))))
      "SUBSTR" (let [a (subs x (min (count x) (offset y)))] (if z (fit a (size z) (pad w)) a))
      "DATATYPE" (datatype x y (:digits settings))
      "DIGITS" (str (:digits settings))
      "FUZZ" (str (:fuzz settings))
      "FORM" (:form settings)
      "ABS" (str (abs (number x)))
      "SIGN" (str (.signum (number x)))
      ("MAX" "MIN") (str (apply (if (= f "MAX") max min) (map number args)))
      "TRUNC" (formatted settings [x nil (or y 0)] true)
      "FORMAT" (formatted settings args false)
      "RANDOM" (random-value rng args)
      "USERID" (or userid "")
      "LINESIZE" "80"
      "SOURCELINE" (if x (p/check (get source-lines (offset x)) "Source line out of range") (str (count source-lines)))
      "SYMBOL" (let [id (s/upper-case x)]
                 ;; Use the same name grammar as assignment. Membership also
                 ;; recognizes a variable explicitly assigned the empty string.
                 (cond (not (p/variable? id)) "BAD"
                       (or (contains? @vars (p/resolve-name vars id))
                           (and (s/includes? id ".") (contains? @vars (str (first (s/split id #"\.")) ".")))) "VAR"
                       :else "LIT"))
      (throw (ex-info (str "Unknown REXX function " f) {})))))
