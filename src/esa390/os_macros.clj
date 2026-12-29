;; OS macro expansion and the ESA teaching monitor request layout.
;; OS-829.md
(ns esa390.os-macros
  (:require [clojure.string :as s] [esa390.macro-values :as v]
            [esa390.parser :as p] [esa390.directives :refer [check]]))


(def ^{:static true :edit "2026-12-29"} names
  "Fallback operations after caller macros and COPY expansion."
  #{"SAVE" "RETURN" "GETMAIN" "FREEMAIN" "FREEPOOL" "DCB" "DCBD" "IEZREGS" "IEZBITS"
    "OPEN" "CLOSE" "GET" "PUT" "READ" "WRITE" "CHECK" "NOTE" "POINT"
    "LINK" "LOAD" "DELETE" "XCTL" "SPIE" "TIME" "WTO"})


(defn- ^{:static true :edit "2026-12-29"} pair-range
  "Map a wraparound register pair to the standard 72-byte save area."
  [arg]
  (let [[a b] (map #(parse-long (s/replace % #"^R" "")) (v/elements arg))]
    (check (and a (<= 0 a 15) (<= 0 (or b a) 15)) "Bad register range" arg)
    (str a "," (or b a) "," (+ 12 (* 4 (mod (- a 14) 16))) "(13)")))


(defn- ^{:static true :edit "2026-12-29"} load-reg
  "Generate a register copy, immediate address or fullword load."
  [n x]
  (check x "Missing register operand" n)
  (if-let [[_ r] (re-matches #"\(R?(\d+)\)" x)]
    (str "LR " n "," r)
    (if (and (parse-long x) (<= 0 (parse-long x) 4095))
      (str "LA " n "," x) (str "L " n "," (if (parse-long x) (str "=F'" x "'") x)))))


(defn- ^{:static true :edit "2026-12-29"} request
  "Encode an even-length monitor call with relocated fullword operands."
  [op args]
  (let [refs (atom [])
        operand (fn [x] (if (or (s/blank? x) (re-matches #"\(R?\d+\)|\d+" x)) (or x "")
                          (str "#" (dec (count (swap! refs conj x))))))
        fields (case op
                 ("OPEN" "CLOSE") (map-indexed #(if (even? %1) (operand %2) %2) (v/elements (first args)))
                 ("GET" "PUT" "POINT" "NOTE" "CHECK" "FREEPOOL") (map operand args)
                 ("READ" "WRITE") (map operand [(first args) (nth args 2) (nth args 3)
                                                 (when-not (= "'S'" (nth args 4 nil)) (nth args 4 nil))])
                 "SPIE" (let [x (first args)] (if (s/starts-with? x "MF=")
                                               ["LIST" (operand (second (v/elements (subs x 3))))]
                                               ["DIRECT" (operand x)]))
                 ("LINK" "LOAD" "DELETE" "XCTL")
                 (let [[k ep] (s/split (first args) #"=" 2)]
                   (check (and ep (#{"EP" "EPLOC"} k)) "Expected EP or EPLOC" args)
                   [k (if (= k "EP") ep (operand ep))])
                 "WTO" (let [x (first args)] (check (re-matches #"'(.*)'" x) "WTO requires text" args)
                         [(s/replace (subs x 1 (dec (count x))) "''" "'")])
                 args)
        text (s/join "|" (cons (if (and (= op "CLOSE") (some #{"TYPE=T"} args)) "TCLOSE" op) fields))
        data (.getBytes text "UTF-8") n (alength data)]
    (check (< n 4096) "Request too long" op)
    (concat ["SVC 238"
             (str "DC X'" (format "%04X" n) (apply str (map #(format "%02X" %) data))
                  (apply str (repeat (mod (- n) 4) "00")) "'")]
            (map #(str "DC A(" % ")") @refs))))


(defn- ^{:static true :edit "2026-12-29"} lower
  "Emit instructions or control blocks for one recognized operation."
  [op args]
  (let [opts (into {} (for [x args :when (s/includes? x "=")] (s/split x #"=" 2)))
        x (first args)]
    (case op
      "SAVE" [(str "STM " (pair-range x))]
      "RETURN" (let [rc (opts "RC")]
                 (concat (when rc [(load-reg 15 rc)])
                         (when (and rc x) ["ST 15,16(13)"])
                         (when x [(str "LM " (pair-range x))]) ["BR 14"]))
      ("GET" "PUT" "POINT") (if (and (second args) (re-matches #"[A-Z@$#][A-Z0-9@$#]*" (second args)) (re-matches #"\(R?[1-9]\d?\)" x))
                (cons (str "LA 0," (second args)) (request op [x "(0)"])) (request op args))
      "GETMAIN" [(load-reg 0 (opts "LV")) "SVC 4"]
      "FREEMAIN" [(load-reg 1 (opts "A")) "SVC 5"]
      "IEZREGS" (map #(str "R" % " EQU " %) (range 16))
      "IEZBITS" (map #(str "BIT" % " EQU " (bit-shift-right 128 %)) (range 8))
      "DCBD" ["IHADCB DSECT" "DS 16X" "DCBEXLSA DS F" "DCBEXLST EQU DCBEXLSA"
              "DS 20X" "DCBDDNAM DS CL8" "DCBOFLGS DS X" "DCBOFOPN EQU 16"
              "DS 13X" "DCBBLKSI DS H" "DS 18X" "DCBLRECL DS H" "DS 12X"]
      "DCB" (let [dd (opts "DDNAME") size (opts "LRECL" (opts "BLKSIZE" "80"))]
              (check (and dd (re-matches #"[A-Z0-9@$#]{1,8}" dd)) "Invalid DDNAME" dd)
              ["DS 0F" (str "DC A(" (opts "EODAD" "0") ")") (str "DC A(" (opts "SYNAD" "0") ")")
               "DS 32X" (str "DC CL8'" dd "'") "DS 14X" (str "DC H'" (opts "BLKSIZE" size) "'")
               "DS 18X" (str "DC H'" size "'") "DS 12X"])
      "SPIE" (if (= "L" (opts "MF")) [(str "DC A(" x ")")] (request op args))
      (request op args))))


(defn ^{:static true :edit "2026-12-29"} expand
  "Respect labels that coincide with macro names and retain user macro precedence."
  [source]
  (let [lines (s/split-lines source)
        labels (set (keep #(second (re-find #"^(\S+)\s+\S+" %)) lines))
        decbs (atom (sorted-set))
        body (mapcat (fn [line]
              (let [[a b c] (s/split (s/trim line) #"\s+" 3)
                    first-op (some-> a s/upper-case) second-op (some-> b s/upper-case)
                    label? (and b (not (re-find #"^\s" line)) (or (and c (names second-op))
                                    (and (not (#'p/known? (keyword first-op)))
                                         (or (names second-op) (#'p/known? (keyword second-op))))))
                    op (if label? second-op first-op)]
                (if (names op)
                  (let [args (if label? c (second (s/split (s/trim line) #"\s+" 2)))
                        fields (v/fields args)
                        _ (when (and (#{"WRITE" "READ"} op) (re-matches #"[A-Z@$#][A-Z0-9@$#]*" (first fields))
                                     (not (labels (first fields)))) (swap! decbs conj (first fields)))
                        rows (lower op fields)]
                    (cons (str (when label? (str a " ")) (first rows)) (rest rows)))
                  (if (and (seq @decbs) (#{"DSECT" "END" "CSECT"} op))
                    (let [pending @decbs] (reset! decbs (sorted-set))
                      (concat (map #(str % " DS 5F") pending) [line])) [line])))) lines)]
    (s/join "\n" body)))
