;; object_deck.clj — Machine bytes and 80-byte object cards.
;; docs/OBJECT-DECK.md
(ns esa390.object-deck
  (:require [esa390.host-io :as hio] [esa390.formats :as f] [esa390.opcodes :as op]
            [clojure.java.io :as io] [clojure.string :as str]))


(defn- ^{:static true :edit "2026-12-20"} pair4
  "Pack two four-bit fields into one byte, the first into the top half."
  [x y] (+ (* 16 x) y))


(defn- ^{:static true :edit "2026-12-20"} be
  "Breaks down a number into bytes, highest-ordered byte first."
  [n x]
  (mapv #(bit-and 255 (unsigned-bit-shift-right (long x) (* 8 %)))
        (reverse (range n))))


(defn- ^{:static true :edit "2026-12-20"} bd
  "Combines base register number and 12-bit shift in address field. See docs/OBJECT-DECK.md."
  [[d & more]] (be 2 (+ (* 4096 (last more)) d)))


(defn- ^{:static true :edit "2026-12-20"} opcode
  "Divides the operation code into two bytes. See docs/OBJECT-DECK.md."
  [o] (be 2 o))


(defn ^{:static true :edit "2026-12-20"} encode
  "Tested intermediate vector -> vector of 2, 4 or 6 unsigned bytes."
  [[m fmt o & args :as row]]
  (when-not (and (op/opcodes m) (= o (op/opcodes m)) (= fmt (f/formats m)))
    (throw (ex-info "Mnemonic, Format oder Opcode inkonsistent" {:row row})))
  (let [[a b c d] (f/operands fmt args)
        [hi lo] (opcode o)
        rr #(pair4 %1 %2)
        ss (fn [v x y] (into [o v] (concat (bd x) (bd y))))
        ext (fn [v x y] (into [hi v] (concat (bd x) [y lo])))]
    (case fmt
      :S-none [hi lo 0 0]
      :SS4 (ss (rr (second a) c) a b)
      :E [hi lo]
      :I [o a]
      (:RR :RR-mask) [o (rr a b)]
      :RR-single [o (rr a 0)]
      :RRE [hi lo 0 (rr a b)]
      :RRE-single [hi lo 0 (rr a 0)]
      :RRF1 [hi lo (rr a 0) (rr b c)]
      :RRF2 [hi lo (rr b 0) (rr a c)]
      :RRF3 [hi lo (rr b d) (rr a c)]
      (:RX :RX-mask) (into [o (rr a (second b))] (bd b))
      :RXE (ext (rr a (second b)) b 0)
      :RXF (ext (rr b (second c)) c (rr a 0))
      (:RS :RS2) (into [o (rr a b)] (bd c))
      :RS-shift (into [o (rr a 0)] (bd b))
      :RSE (ext (rr a b) c 0)
      :RSL (ext (rr (dec (second a)) 0) a 0)
      :RSI (into [o (rr a b)] (be 2 c))
      (:RI :RI-mask :RI-rel :RI-branch :RIL :RIL-branch)
      (into [(quot o 16) (rr a (mod o 16))]
            (be (if (#{:RIL :RIL-branch} fmt) 4 2) b))
      :SI (into [o b] (bd a))
      :S (into [hi lo] (bd a))
      :SSE (into [hi lo] (concat (bd a) (bd b)))
      :SS (ss (dec (second a)) a b)
      :SS-src (ss (dec (second b)) a b)
      :SS2 (ss (rr (dec (second a)) (dec (second b))) a b)
      :SS3 (ss (rr (dec (second a)) c) a b)
      :SS5 (ss (rr a c) b d))))


(defn ^{:static true :edit "2026-12-20"} hex
  "Formats bytes as two-digit hex values. See docs/OBJECT-DECK.md."
  [xs] (str/join " " (map #(format "%02X" %) xs)))


(defn ^{:static true :edit "2026-12-20"} binary
  "Formats each byte as eight binary digits with leading zeros."
  [xs]
  (str/join " " (map #(subs (Integer/toBinaryString (+ 256 %)) 1) xs)))


(defn ^{:static true :edit "2026-12-20"} raw
  "Copies the lower eight bits of each value into a Java byte[] for binary output."
  [xs] (byte-array (map unchecked-byte xs)))


(defn ^{:static true :edit "2026-12-20"} machine-code
  "Link the coded instructions in program order. See docs/OBJECT-DECK.md."
  [rows] (vec (mapcat encode rows)))


;; Classic OBJ, an SD entry, ESDID 1, AMODE 31, RMODE 24
(defn ^{:static true :edit "2026-12-20"} ebcdic
  "Converts characters with Cp037 to unsigned EBCDIC bytes. See docs/OBJECT-DECK.md."
  [^String s] (mapv #(bit-and 255 %) (.getBytes s "Cp037")))


(defn ^{:static true :edit "2026-12-20"} card
  "Place fields from one counted columns into an 80-byte card filled with X'40'."
  [kind seqno fields]
  (reduce (fn [v [col values]]
            (reduce-kv #(assoc %1 (+ (dec col) %2) %3) v (vec values)))
          (vec (repeat 80 0x40))
          (merge {1 [2] 2 (ebcdic kind)
                  73 (ebcdic (String/format java.util.Locale/ROOT "%08d" (to-array [seqno])))}
                 fields)))


(defn ^{:static true :edit "2026-12-20"} deck-bytes
  "Generated for a single named section ESD, TXT blocks of up to 56 bytes and the END card."
  [section code]
  (when-not (re-matches #"[A-Z@#$][A-Z0-9@#$]{0,7}" section)
    (throw (ex-info "Ungültiger CSECT-Name" {:section section})))
  (let [size (count code)]
    (when-not (<= 1 size 0xffffff)
      (throw (ex-info "Ungültige Abschnittslänge" {:size size})))
    (let [txt (map-indexed
               (fn [i chunk]
                 (card "TXT" (+ 2 i) {6 (be 3 (* 56 i)) 11 (be 2 (count chunk))
                                       15 [0 1] 17 chunk}))
               (partition-all 56 code))]
      (into [(card "ESD" 1 {11 [0 16] 15 [0 1] 17 (ebcdic section)
                            25 [0 0 0 0 2] 30 (be 3 size)})]
            (concat txt [(card "END" (+ 2 (count txt)) {6 [0 0 0] 15 [0 1]})])))))


(defn ^{:static true :edit "2026-12-20"} deck
  "Codifies the IR lines and packs the resulting section into object maps."
  [section rows] (deck-bytes section (machine-code rows)))


(defn ^{:static true :edit "2026-12-20"} write-deck!
  "Write the cards without a line separator and provide their number."
  [path section rows]
  (let [cards (deck section rows)]
    (hio/call! (fn [] (with-open [out (io/output-stream path)]
      (doseq [record cards] (.write out ^bytes (raw record))))))
    (count cards)))
