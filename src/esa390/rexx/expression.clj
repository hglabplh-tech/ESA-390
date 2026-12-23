;; expression.clj — REXX expressions and conversion functions.
;; MAINTENANCE.md
(ns esa390.rexx.expression
  (:refer-clojure :exclude [num])
  (:require [clojure.string :as s] [esa390.rexx.parse :as p] [esa390.rexx.files :as files] [esa390.tcpip :as tcp])
  (:import [java.math BigInteger]))


(defn- ^{:static true :edit "2026-12-20"} num
  "Interprets the REXX value as a number."
  [v] (Integer/parseInt (str v)))


(defn- ^{:static true :edit "2026-12-20"} pad
  "Fill the result to the desired width."
  [x n c] (str (apply str (repeat (max 0 (- n (count x))) c)) x))


(defn- ^{:static true :edit "2026-12-20"} width
  "Adjusts the string to the requested result width."
  [s n]
  (if (nil? n) s
    (let [n (num n) _ (p/check (<= 0 n 65536) "Invalid conversion width")
          x (pad s n "0")]
      (subs x (- (count x) n)))))


(defn- ^{:static true :edit "2026-12-20"} convert
  "Converts a REXX expression."
  [x radix target n]
  (let [digits (s/replace x #"\s" "") _ (p/check (re-matches (if (= radix 16) #"(?i)[0-9A-F]*" #"[01]*") digits) "Invalid digits")
        digits (width digits (when (= target 10) n))
        v (BigInteger. (str "0" digits) radix)
        bits (* (if (= radix 16) 4 1) (count digits))
        signed (and n (= target 10) (pos? bits) (.testBit v (dec bits)))]
    (cond (= target 10) (str (if signed (.subtract v (.shiftLeft BigInteger/ONE bits)) v))
          :else (width (s/upper-case (.toString v target))
                       (if (= target 2) bits (quot (+ bits 3) 4))))))


(defn- ^{:static true :edit "2026-12-20"} d2x
  "Converts a decimal number into hex digits."
  [x n]
  (let [v (BigInteger. x)]
    (p/check (or n (not (neg? v))) "Negative D2X requires a width")
    (when n (p/check (<= 0 (num n) 65536) "Bad width"))
    (width (s/upper-case (.toString (if (neg? v) (.mod v (.shiftLeft BigInteger/ONE (* 4 (num n)))) v) 16)) n)))


(defn- ^{:static true :edit "2026-12-20"} c2x
  "Outputs the Cp037 bytes as hex digits."
  [x] (s/upper-case (.formatHex (java.util.HexFormat/of) (.getBytes ^String x "Cp037"))))


(defn- ^{:static true :edit "2026-12-20"} x2c
  "Decodes hex numbers as characters."
  [x]
  (let [v (s/replace x #"\s" "")]
    (String. (.parseHex (java.util.HexFormat/of) (if (odd? (count v)) (str "0" v) v)) "Cp037")))


(defn- ^{:static true :edit "2026-12-20"} truth
  "Determines the logic REXX value."
  [b] (if b "1" "0"))


(defn ^{:static true :edit "2026-12-20"} call
  "Calls the selected built-in function."
  [{:keys [vars queue env arguments] :as ctx} f [x y z :as args]]
  (let [words #(vec (re-seq #"\S+" x))]
    (case f
      "SOCKET" (if (:tcpip-enabled ctx) (tcp/socket-call (:tcp-context ctx) args) "45 EOPNOTSUPP SOCKET unavailable")
      ("DIAG" "DIAGRC") (let [verbose (= "?" y)
                               params (if verbose (into [x] (drop 2 args)) args)]
                           (try ((p/check (:diag ctx) "CMS session required") f params)
                             (catch Exception e
                               (when verbose ((:say ctx) (.getMessage e)))
                               (throw e))))
      "X2D" (convert x 16 10 y) "D2X" (d2x x y)
      "C2X" (c2x x) "X2C" (x2c x)
      "X2B" (convert x 16 2 nil) "B2X" (convert x 2 16 nil)
      "C2D" (convert (c2x x) 16 10 (when y (* 2 (num y))))
      "D2C" (x2c (d2x x (when y (* 2 (num y)))))
      "LENGTH" (str (count x))
      "WORDS" (str (count (words)))
      "WORD" (get (words) (dec (num y)) "")
      "SUBWORD" (s/join " " (take (if z (num z) Integer/MAX_VALUE) (drop (dec (num y)) (words))))
      "STRIP" (case (some-> y s/upper-case) "L" (s/triml x) "T" (s/trimr x) (s/trim x))
      "SPACE" (s/join (apply str (repeat (if y (num y) 1) (or z " "))) (words))
      "TRANSLATE" (if y (apply str (replace (zipmap z (concat y (repeat \space))) x)) (s/upper-case x))
      "LOWER" (s/lower-case x) "UPPER" (s/upper-case x)
      "POS" (str (inc (or (s/index-of y x (if z (dec (num z)) 0)) -1)))
      "LEFT" (apply str (take (num y) (concat x (repeat (or z " ")))))
      "RIGHT" (apply str (take-last (num y) (pad x (num y) (or z " "))))
      "SUBSTR" (let [xs (drop (dec (num y)) x)] (apply str (if z (take (num z) (concat xs (repeat " "))) xs)))
      "REVERSE" (s/reverse x)
      "ADDRESS" @env "QUEUED" (str (count @queue))
      "OUTTRAP" (let [trap (:trap ctx) prior (or @trap "OFF")]
                  (when x
                    (let [stem (when-not (= "OFF" (s/upper-case x)) (p/stem-name x))]
                      (when stem (p/collect! vars stem [] false))
                      (reset! trap stem)))
                  prior)
      "ARG" (if-not x (str (count arguments))
              (let [index (num x)
                    _ (p/check (pos? index) "ARG requires a positive index")
                    value (get arguments (dec index))]
                (case (some-> y s/upper-case first)
                  nil (or value "")
                  \E (truth (some? value))
                  \O (truth (nil? value))
                  (throw (ex-info "ARG option must be E or O" {})))))
      "VALUE" (let [id (s/upper-case x) v (p/value vars id)] (when y (p/assign vars id y)) v)
      "DATATYPE" (let [n (re-matches #"[+-]?\d+(?:\.\d+)?" x)]
                   (if y (truth (case (s/upper-case y) "W" (re-matches #"[+-]?\d+" x)
                                      "X" (re-matches #"(?i)[a-f0-9 ]*" x) "N" n false)) (if n "NUM" "CHAR")))
      ("LINEIN" "LINEOUT" "CHARIN" "CHAROUT" "LINES" "CHARS" "STREAM") (files/stream ctx f args)
      (throw (ex-info (str "Unknown REXX function " f) {})))))


(def ^{:static true :edit "2026-12-20"} precedence
  "Defines precedence for REXX expressions and conversion functions."
   {"&&" 1 "|" 1 "&" 2 "=" 3 "==" 3 "<>" 3 "\\=" 3 "<" 3 ">" 3 ">=" 3 "<=" 3
                 "**" 7 "><" 3 ">>" 3 "<<" 3 ">>=" 3 "<<=" 3 "\\==" 3 "\\<" 3 "\\>" 3 "\\<<" 3 "\\>>" 3
                 "||" 4 " " 4 "+" 5 "-" 5 "*" 6 "/" 6 "%" 6 "//" 6})


(defn- ^{:static true :edit "2026-12-20"} calc
  "Calculates the result of the operator application."
  [op a b]
  (let [n #(bigdec %) render #(str (.toPlainString (.stripTrailingZeros ^java.math.BigDecimal %)))
        cmp #(try (compare (n a) (n b)) (catch NumberFormatException _ (compare (s/trim a) (s/trim b))))]
    (when (#{"|" "&" "&&"} op) (p/check (every? #{"0" "1"} [a b]) "Logical value expected"))
    (case op
      "**" (let [k (num b)]
             (p/check (<= -999  k 999) "Power exceeds local limits")
             (render (.pow ^java.math.BigDecimal (n a) k (java.math.MathContext. 9 java.math.RoundingMode/HALF_UP))))
      "&&" (truth (not= a b))
      "\\==" (truth (not= a b))
      ">>" (truth (pos? (compare a b))) "<<" (truth (neg? (compare a b)))
      (">>=" "\\<<") (truth (not (neg? (compare a b))))
      ("<<=" "\\>>") (truth (not (pos? (compare a b))))
      "\\>" (truth (not (pos? (cmp)))) "\\<" (truth (not (neg? (cmp))))
      "||" (str a b) " " (str a " " b)
      "+" (render (+ (n a) (n b))) "-" (render (- (n a) (n b))) "*" (render (* (n a) (n b)))
      "/" (render (with-precision 9 (/ (n a) (n b)))) "%" (str (quot (bigint a) (bigint b))) "//" (str (rem (bigint a) (bigint b)))
      "==" (truth (= a b)) "=" (truth (zero? (cmp))) ("<>" "><" "\\=") (truth (not (zero? (cmp))))
      "<" (truth (neg? (cmp))) ">" (truth (pos? (cmp))) "<=" (truth (not (pos? (cmp)))) ">=" (truth (not (neg? (cmp))))
      "|" (truth (or (= a "1") (= b "1"))) "&" (truth (and (= a "1") (= b "1"))))))


(defn ^{:static true :edit "2026-12-20"} evaluate
  "Evaluates the expression with the variable stock."
  [ctx tokens]
  (let [ts (atom (seq tokens)) next-token #(first @ts)
        pop-token #(let [x (first @ts)] (swap! ts next) x)]
    (letfn [(args []
              (pop-token)
              (if (= ")" (next-token)) (do (pop-token) [])
                (loop [a []]
                  (let [v (when-not (#{"," ")"} (next-token)) (expr 1))
                        a (conj a v)]
                    (case (pop-token) "," (recur a) ")" a (throw (ex-info "Bad function arguments" {})))))))
            (primary []
              (let [x (p/check (pop-token) "Missing expression")]
                (cond (re-matches #"(FIELD|MODIFIED)\.'[A-Z][A-Z0-9_]*'" x)
                      (let [id (s/replace x "'" "")] (get @(:vars ctx) id id))
                      (p/quoted? x) (p/unquote-text x)
                      (= x "(") (let [v (expr 1)] (p/check (= ")" (pop-token)) "Missing )") v)
                      (= x "-") (calc "-" "0" (primary))
                      (= x "+") (primary)
                      (= x "\\") (truth (= "0" (p/check (#{"0" "1"} (primary)) "Logical value expected")))
                      (and (p/variable? x) (= "(" (next-token)))
                      (let [outer? (and (:subroutine ctx) (= x (:subroutine ctx)) (= (count @ts) (dec (count tokens))))
                            actual (args)]
                        (if (contains? (:labels ctx) x)
                          ((:internal ctx) (dissoc ctx :subroutine) x actual (if outer? :call :function))
                          (call ctx x actual)))
                      (p/variable? x) (p/value (:vars ctx) x)
                      (or (precedence x) (#{")" ","} x)) (throw (ex-info "Operand expected" {}))
                      :else x)))
            (expr [minimum]
              (loop [x (primary)]
                (let [op (next-token) explicit (precedence op)
                      priority (or explicit (if (or (nil? op) (#{")" ","} op)) 0 4))]
                  (if (< priority minimum) x
                    (do (when explicit (pop-token))
                        (recur (calc (if explicit op " ") x (expr (inc priority)))))))))]
      (if-not (seq tokens) ""
        (let [value (expr 1)] (p/check (nil? @ts) "Extra expression tokens") value)))))
