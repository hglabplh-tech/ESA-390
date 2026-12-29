;; directives.clj — Constants and memory definitions.
;; MAINTENANCE.md
(ns esa390.directives
  (:require [esa390.floating-point :as fp] [clojure.string :as s]))


;; Internal IDs in your own namespace, no machine opcodes.
(def ^{:static true :edit "2026-12-20"} directives
  "Defines directives for constants and memory definitions."
  {:DSECT 0x0A :CSECT 0x0B :DC 0x0C :DS 0x0D :START 0x0E :END 0x0F
   :EQU 0x10 :ORG 0x11 :USING 0x12 :DROP 0x13 :LTORG 0x14 :CNOP 0x15
   :TITLE 0x16 :SPACE 0x17 :EJECT 0x18 :PRINT 0x19 :PUSH 0x1A :POP 0x1B
   :AMODE 0x1C :RMODE 0x1D :ENTRY 0x1E :EXTRN 0x1F :WXTRN 0x20 :COPY 0x21
   :RSECT 0x22 :LOCTR 0x23 :COM 0x24 :DXD 0x25 :CCW 0x26 :CCW0 0x27
   :CCW1 0x28 :MACRO 0x29 :MEND 0x2A :MEXIT 0x2B :ANOP 0x2C :AGO 0x2D
   :AIF 0x2E :SETA 0x2F :SETB 0x30 :SETC 0x31 :GBLA 0x32 :GBLB 0x33
   :GBLC 0x34 :LCLA 0x35 :LCLB 0x36 :LCLC 0x37 :OPSYN 0x38 :ICTL 0x39
   :ISEQ 0x3A :REPRO 0x3B :MNOTE 0x3C :ALIAS 0x3D :CNTRL 0x3E :PUNCH 0x3F})


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok msg x] (when-not ok (throw (ex-info msg {:value x}))))


(defn ^{:static true :edit "2026-12-20"} split-fields
  "Separates fields by observing the constant syntax."
  [line]
  (loop [xs (seq line) quoted false depth 0 field "" result []]
    (let [c (first xs)]
      (cond
        (or (nil? c) (and (not quoted) (= c \;)))
        (do (check (and (not quoted) (zero? depth)) "Offenes Feld" line)
            (conj result (s/trim field)))
        (and (not quoted) (= c \') (re-find #"(?:^|[(,+-])L$" field))
        (recur (next xs) false depth (str field c) result)
        (= c \') (recur (next xs) (not quoted) depth (str field c) result)
        quoted (recur (next xs) true depth (str field c) result)
        (= c \() (recur (next xs) false (inc depth) (str field c) result)
        (= c \)) (do (check (pos? depth) "Überzählige Klammer" line)
                     (recur (next xs) false (dec depth) (str field c) result))
        (and (zero? depth) (= c \,))
        (recur (next xs) false depth "" (conj result (s/trim field)))
        :else (recur (next xs) quoted depth (str field c) result)))))


(def ^{:static true :edit "2026-12-20"} widths
  "Defines widths for constants and memory definitions."
   (merge fp/sizes {:H 2 :F 4 :D 8 :E 4 :A 4 :Y 2 :Q 4 :AD 8 :V 4 :FD 8}))


(defn ^{:static true :edit "2026-12-20"} data-spec
  "Analyses type and repetition of a data definition."
  [token]
  (let [[_ n t l val addr] (re-matches #"(?i)(\d*)(AD|FD|EH|DH|LH|[A-Z])(?:L(\d+))?(?:'(.*)'|\((.*)\))?" token)]
    (check t "Ungültige Datendefinition" token)
    (let [k (keyword (s/upper-case t))
          len (when l (Long/parseLong l))]
      (when len (check (<= 1 len 0xffffff) "Ungültige Länge" token))
      {:type k :repeat (if (empty? n) 1 (Long/parseLong n))
       :length len :align (if len 1 (min 8 (widths k 1)))
       :value (if val (s/replace val "''" "'") addr) :source token})))


(defn ^{:static true :edit "2026-12-20"} parse
  "Break down the directive into its components."
  [label op args]
  (let [fields (if (s/blank? args) [] (split-fields args))]
    (cond-> {:directive op :id (directives op) :label label :args fields}
      (#{:DC :DS} op) (assoc :data (mapv data-spec fields)))))


(defn- ^{:static true :edit "2026-12-20"} chars-data
  "Coded character constants."
  [{:keys [value length]}]
  (let [cs (java.nio.charset.Charset/forName (esa390.CodePage/name))
        _ (check (.canEncode (.newEncoder cs) ^String value) "Character outside the active EBCDIC page" value)
        bs (mapv #(bit-and 255 %) (.getBytes ^String value cs))]
    (vec (take (or length (count bs)) (concat bs (repeat 64))))))


(defn- ^{:static true :edit "2026-12-20"} digits
  "Read the sequence of the digits of the constant."
  [x radix len]
  (let [n (java.math.BigInteger. ^String x (int radix))
        size (or len (max 1 (quot (+ 7 (* (count x) (if (= radix 16) 4 1))) 8)))]
    (check (<= (.bitLength n) (* 8 size)) "Datenüberlauf" x)
    (mapv #(bit-and 255 (.intValue (.shiftRight n (* 8 %)))) (reverse (range size)))))


(defn- ^{:static true :edit "2026-12-20"} numeric
  "Determines the numerical constant value."
  [{:keys [type length value]}]
  (let [size (or length (widths type))]
    (check (<= 1 size 8) "Ungültige Ganzzahlbreite" size)
    (vec (mapcat
      (fn [x]
        (let [n (biginteger x)]
          (check (< (.bitLength n) (* 8 size)) "Vorzeichenüberlauf" x)
          (digits x 10 size)))
      (s/split value #"," -1)))))


(defn- ^{:static true :edit "2026-12-20"} decimal-data
  "Coded the decimal constant."
  [{:keys [type length value]}]
  (check (re-matches #"[+-]?\d+" value) "Dezimalzahl erwartet" value)
  (let [x (s/replace value #"^[+-]" "")
        neg (s/starts-with? value "-")
        z (= type :Z)
        n (or length (if z (count x) (inc (quot (count x) 2))))]
    (if z
      (do (check (<= (count x) n) "Zonenüberlauf" value)
          (let [v (mapv #(+ 240 (Character/digit ^char % 10)) (str (apply str (repeat (- n (count x)) "0")) x))]
            (update v (dec n) - (if neg 32 48))))
      (do (check (< (count x) (* 2 n)) "Packüberlauf" value)
          (digits (str x (if neg "D" "C")) 16 n)))))


(defn- ^{:static true :edit "2026-12-20"} bits
  "Creates the desired bit sequence."
  [{:keys [type value length]}]
  (check (re-matches (if (= type :X) #"[0-9a-fA-F]+" #"[01]+") value) "Ungültige Ziffer" value)
  (digits value (if (= type :X) 16 2) length))


(def ^{:static true :edit "2026-12-20"} basic-hooks
  "Defines basic-hooks for Data binding basic hooks for constants and memory definitions."
  {:C #'chars-data :X #'bits :B #'bits :H #'numeric :F #'numeric :FD #'numeric
   :P #'decimal-data :Z #'decimal-data})


(def ^{:static true :edit "2026-12-20"} data-hooks
  "Defines data-hooks for constants and memory definitions."
   (merge basic-hooks (zipmap (keys fp/sizes) (repeat #'fp/constant))))


(defn ^{:static true :edit "2026-12-20"} data-unit
  "Determines the length and content of a single data unit."
  [hooks {:keys [type length value directive] :as spec}]
  (if (and (= directive :DS) (not (contains? hooks [:DS type])))
    (do (check (or (widths type) (data-hooks type)) "Unbekannter DS-Typ" spec)
        (repeat (or length (widths type 1)) 0))
    (let [hook (get hooks [directive type] (get hooks type))]
      (check (and hook (or (= directive :DS) (some? value))) "DC-Wert oder Daten-Hook fehlt" spec)
      (let [v (vec (hook spec))]
        (check (every? #(and (integer? %) (<= 0 % 255)) v) "Byte erwartet" spec)
        v))))
