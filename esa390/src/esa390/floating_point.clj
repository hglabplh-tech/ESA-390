;; floating_point.clj — floating point constants and bit representation.
;; MAINTENANCE.md
(ns esa390.floating-point
  (:require [clojure.string :as s])
  (:import [java.math BigDecimal BigInteger RoundingMode]))


(def ^{:static true :edit "2026-12-20"} sizes
  "Defines sizes for floating point constants and bit representation."
   {:E 4 :EH 4 :D 8 :DH 8 :L 16 :LH 16})


(defn- ^{:static true :edit "2026-12-20"} power
  "Forms the required scaling factor."
  [n] (.shiftLeft BigInteger/ONE (int n)))


(defn- ^{:static true :edit "2026-12-20"} half-word
  "Processes the partial word of a floating point number."
  [head n width]
  (into [head] (for [i (reverse (range width))]
                 (bit-and 255 (.intValue (.shiftRight ^BigInteger n (* i 8)))))))


(defn ^{:static true :edit "2026-12-20"} encode
  "Decimal text -> normalized IBM HFP. No IEEE interrounding."
  [type value]
  (let [size (sizes type)
        _ (when-not size (throw (ex-info "HFP-Typ erwartet" {:type type})))
        [_ decimal mode] (re-matches #"(?i)(.+?)(?:R([14567]))?" (str value))
        _ (when (and mode (not (#{:EH :DH :LH} type)))
            (throw (ex-info "Rounding requires H extension" {:type type})))
        x (bigdec decimal)
        rounding (case mode
                   "4" RoundingMode/HALF_EVEN
                   "5" RoundingMode/DOWN
                   "6" (if (neg? x) RoundingMode/DOWN RoundingMode/UP)
                   "7" (if (neg? x) RoundingMode/UP RoundingMode/DOWN)
                   RoundingMode/HALF_UP)
        bits ({4 24 8 56 16 112} size)
        sign (if (neg? x) 128 0)]
    (if (zero? x) (vec (repeat size 0))
      (do
        (when (> (Math/abs (long (- (.precision x) (.scale x)))) 85)
          (throw (ex-info "HFP-Bereich überschritten" {:value value})))
        (loop [f (.abs x) e 0]
          (cond
            (not (<= -64 e 63)) (throw (ex-info "HFP-Exponent außerhalb des Bereichs" {:e e}))
            (>= f 1M) (recur (.divide f 16M) (inc e))
            (< f 0.0625M) (recur (.multiply f 16M) (dec e))
            :else
            (let [limit (power bits)
                  n (-> (.multiply f (bigdec limit)) (.setScale 0 rounding) .toBigIntegerExact)
                  head (+ sign e 64)]
              (cond
                (= n limit) (recur 0.0625M (inc e))
                (= size 16) (into (half-word head (.shiftRight n 56) 7)
                                  (half-word (+ sign (mod (+ e 50) 128)) n 7))
                :else (half-word head n (dec size))))))))))


(defn ^{:static true :edit "2026-12-20"} decode
  "IBM HFP bytes -> exact BigDecimal. Also accepts Java byte[]."
  [bytes]
  (let [v (mapv #(bit-and % 255) bytes)
        n (count v)
        bits ({4 24 8 56 16 112} n)]
    (when-not bits (throw (ex-info "4, 8 oder 16 Bytes erwartet" {:length n})))
    (let [head (first v) e (- (mod head 128) 64)
          fraction (if (= n 16) (concat (subvec v 1 8) (subvec v 9)) (rest v))
          m (reduce #(+ (*' %1 256) %2) 0N fraction)
          shift (- (* 4 e) bits)
          x (bigdec (if (> head 127) (- m) m))]
      (if (neg? shift) (.divide x (bigdec (power (- shift))))
          (.multiply x (bigdec (power shift)))))))


(defn ^{:static true :edit "2026-12-20"} read-number
  "Interpreter hook. Return float, double or bigdecimal."
  [memory address type]
  (let [n (sizes type)
        _ (when-not (and n (<= 0 address (- (count memory) n)))
            (throw (ex-info "Ungültiger HFP-Zugriff" {:address address :type type})))
        x (decode (map #(nth memory %) (range address (+ address n))))]
    (case n 4 (float (.floatValue x)) 8 (double x) 16 x)))


(defn ^{:static true :edit "2026-12-20"} constant
  "Generates the floating point constant to be represented."
  [{:keys [type value length]}]
  (when (and length (not= length (sizes type)))
    (throw (ex-info "Nur natürliche HFP-Länge unterstützt" {:length length})))
  (vec (mapcat #(encode type (s/trim %)) (s/split value #"," -1))))
