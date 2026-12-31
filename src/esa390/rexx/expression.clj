;; expression.clj — REXX expressions and conversion functions.
;; MAINTENANCE.md
(ns esa390.rexx.expression
  (:refer-clojure :exclude [num])
  (:require [esa390.rexx.conditions :as traps] [esa390.rexx.lists :as lists] [esa390.rexx.builtins :as bi] [clojure.string :as s] [esa390.rexx.parse :as p] [esa390.rexx.files :as files] [esa390.tcpip :as tcp])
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
  (p/check (= "1" (bi/call {} "DATATYPE" [x (if (= radix 16) "X" "B")])) "Invalid digit grouping")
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
  (let [v (.toBigIntegerExact (bi/decimal x))]
    (p/check (or n (not (neg? v))) "Negative D2X requires a width")
    (when n (p/check (<= 0 (num n) 65536) "Bad width"))
    (width (s/upper-case (.toString (if (neg? v) (.mod v (.shiftLeft BigInteger/ONE (* 4 (num n)))) v) 16)) n)))


(defn- ^{:static true :edit "2026-12-20"} c2x
  "Outputs the active EBCDIC bytes as hex digits."
  [x] (s/upper-case (.formatHex (java.util.HexFormat/of) (p/encode-bytes x))))


(defn- ^{:static true :edit "2026-12-20"} x2c
  "Decodes hex numbers as characters."
  [x]
  (p/check (= "1" (bi/call {} "DATATYPE" [x "X"])) "Invalid hex grouping")
  (let [v (s/replace x #"\s" "")]
    (p/decode-bytes (.parseHex (java.util.HexFormat/of) (if (odd? (count v)) (str "0" v) v)))))


(defn- ^{:static true :edit "2026-12-20"} truth
  "Determines the logic REXX value."
  [b] (if b "1" "0"))


(defn ^{:static true :edit "2026-12-20"} call
  "Calls the selected built-in function."
  [{:keys [vars queue env arguments] :as ctx} f [x y z :as args]]
  (bi/validate! f args)
  (case f
      "CONDITION" (traps/info ctx x)
      "ERRORTEXT" (let [n (num x)]
                    (p/check (<= 0 n 99) "Incorrect arguments to ERRORTEXT")
                    (get {4 "Program interrupted" 16 "Label not found"
                          34 "Logical value expected" 35 "Invalid expression"
                          36 "Unmatched parenthesis" 40 "Incorrect call to routine"
                          41 "Bad arithmetic conversion" 42 "Arithmetic overflow or division by zero"
                          43 "Routine not found"} n ""))
      ("LISTPREFIX" "LISTITEM" "LISTCONTROL" "LISTHEADING" "LISTINIT" "LISTSTYLE" "LISTCOLUMN" "LISTDISPLAY" "LISTUP" "LISTDOWN" "LISTSELECT" "LISTCURSOR") (lists/invoke ctx f args)
      ("RXREGISTER" "RXENV")
      (str (if-let [control (:environment-control ctx)]
             (control (if (= f "RXREGISTER") (str "REGISTER ENVIRONMENT " (s/join " " args)) x))
             12))
      "RXCMD" (get-in ctx [:rx-request :command] "")
      "RXNAME" (get-in ctx [:rx-request :name] "")
      "RXWORD" (str (if-let [cell (get-in ctx [:rx-request :word])] @cell 0))
      "RXSET" (if-let [cell (get-in ctx [:rx-request :word])]
                (try (reset! cell (Integer/parseInt (str x))) "0"
                     (catch NumberFormatException _ "16")) "12")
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
      "LOWER" (s/lower-case x) "UPPER" (s/upper-case x)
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
      "VALUE" (let [id (s/upper-case x)]
                (if z ((p/check (:global-value ctx) "CMS VALUE selector unavailable") id y z)
                  (let [v (p/value vars id)] (when y (p/assign vars id y)) v)))
      ("LINEIN" "LINEOUT" "CHARIN" "CHAROUT" "LINES" "CHARS" "STREAM") (files/stream ctx f args)
      (bi/call ctx f args)))


(def ^{:static true :edit "2026-12-20"} precedence
  "Defines precedence for REXX expressions and conversion functions."
   {"&&" 1 "|" 1 "&" 2 "=" 3 "==" 3 "<>" 3 "\\=" 3 "<" 3 ">" 3 ">=" 3 "<=" 3
                 "**" 7 "><" 3 ">>" 3 "<<" 3 ">>=" 3 "<<=" 3 "\\==" 3 "\\<" 3 "\\>" 3 "\\<<" 3 "\\>>" 3
                 "||" 4 " " 4 "+" 5 "-" 5 "*" 6 "/" 6 "%" 6 "//" 6})


(defn- ^{:static true :edit "2026-12-20"} calc
  "Calculates the result of the operator application."
  [ctx op a b]
  (let [{:keys [digits fuzz]} (if (:numeric ctx) @(:numeric ctx) {:digits 9 :fuzz 0})
        precision (java.math.MathContext. digits java.math.RoundingMode/HALF_UP)
        comparison (java.math.MathContext. (- digits fuzz) java.math.RoundingMode/HALF_UP)
        n bi/decimal render #(.toPlainString (.stripTrailingZeros (.round (bigdec %) precision)))
        cmp #(try (compare (.round (n a) comparison) (.round (n b) comparison)) (catch NumberFormatException _ (compare (s/trim a) (s/trim b))))]
    (when (#{"|" "&" "&&"} op) (p/check (every? #{"0" "1"} [a b]) "Logical value expected"))
    (case op
      "**" (let [k (num b)]
             (p/check (<= -999  k 999) "Power exceeds local limits")
             (render (.pow ^java.math.BigDecimal (n a) k precision)))
      "&&" (truth (not= a b))
      "\\==" (truth (not= a b))
      ">>" (truth (pos? (compare a b))) "<<" (truth (neg? (compare a b)))
      (">>=" "\\<<") (truth (not (neg? (compare a b))))
      ("<<=" "\\>>") (truth (not (pos? (compare a b))))
      "\\>" (truth (not (pos? (cmp)))) "\\<" (truth (not (neg? (cmp))))
      "||" (str a b) " " (str a " " b)
      "+" (render (+ (n a) (n b))) "-" (render (- (n a) (n b))) "*" (render (* (n a) (n b)))
      "/" (render (.divide (n a) (n b) precision)) "%" (str (quot (bigint a) (bigint b))) "//" (str (rem (bigint a) (bigint b)))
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
                      (= x "-") (calc ctx "-" "0" (primary))
                      (= x "+") (primary)
                      (= x "\\") (truth (= "0" (p/check (#{"0" "1"} (primary)) "Logical value expected")))
                      (and (p/variable? x) (= "(" (next-token)))
                      (let [outer? (and (:subroutine ctx) (= x (:subroutine ctx)) (= (count @ts) (dec (count tokens))))
                            actual (args)]
                        (if (contains? (:labels ctx) x)
                          ((:internal ctx) (dissoc ctx :subroutine) x actual (if outer? :call :function))
                          (call ctx x actual)))
                      (p/variable? x) (let [vars (:vars ctx)]
                                         (when (traps/active? ctx "NOVALUE")
                                           (let [id (p/resolve-name vars x) i (.indexOf id ".")]
                                             (when-not (or (contains? @vars id)
                                                           (and (pos? i) (contains? @vars (subs id 0 (inc i)))))
                                               (traps/raise! ctx "NOVALUE" id nil))))
                                         (p/value vars x))
                      (or (precedence x) (#{")" ","} x)) (throw (ex-info "Operand expected" {}))
                      :else x)))
            (expr [minimum]
              (loop [x (primary)]
                (let [op (next-token) explicit (precedence op)
                      priority (or explicit (if (or (nil? op) (#{")" ","} op)) 0 4))]
                  (if (< priority minimum) x
                    (do (when explicit (pop-token))
                        (recur (calc ctx (if explicit op " ") x (expr (inc priority)))))))))]
      (if-not (seq tokens) ""
        (let [value (expr 1)] (p/check (nil? @ts) "Extra expression tokens") value)))))
