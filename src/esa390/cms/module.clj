;; module.clj — CMS-Linker und Modulformat.
;; docs/OBJECT-DECK.md
(ns esa390.cms.module
  "Classic FB80 TEXT and the VM's own relocatable input and absolute MODULE formats."
  (:require [clojure.edn :as edn] [esa390.linkage :as linkage] [clojure.string :as s] [esa390.cc :as cc] [esa390.object-deck :as d]
            [esa390.relocations :as rel] [esa390.cms.decode :as decode])
  (:import [java.util Base64]))


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab. Siehe docs/OBJECT-DECK.md."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn- ^{:static true :edit "2026-12-20"} number
  "Liest ein numerisches Kartenfeld. Siehe docs/OBJECT-DECK.md."
  [v p n] (cc/number-of (subvec v p (+ p n))))


(defn- ^{:static true :edit "2026-12-20"} text
  "Dekodiert das Zeichenfeld einer Objektkarte. Siehe docs/OBJECT-DECK.md."
  [v] (s/trim (String. (d/raw v) "Cp037")))


(defn- ^{:static true :edit "2026-12-20"} binary
  "Codiert die Bytefolge als Base64 für das CMS-Textformat. Siehe docs/OBJECT-DECK.md."
  [v] (.encodeToString (Base64/getEncoder) (d/raw v)))


(defn- ^{:static true :edit "2026-12-20"} unbinary
  "Rekonstruiert Bytes aus Base64. Siehe docs/OBJECT-DECK.md."
  [s] (mapv #(bit-and 255 %) (.decode (Base64/getDecoder) ^String s)))


(defn ^{:static true :edit "2026-12-20"} text-file
  "Verpackt binäre 80-Byte-Karten als Base64 hinter der Kennung ESATEXT1. Siehe docs/OBJECT-DECK.md."
  [bs] (str "ESATEXT1 " (binary bs)))


(defn ^{:static true :edit "2026-12-20"} cards
  "Zerlegt das Deck in einzelne Objektkarten. Siehe docs/OBJECT-DECK.md."
  [s]
  (check (s/starts-with? s "ESATEXT1 ") "Not a CMS binary TEXT file")
  (let [data (unbinary (subs s 9))]
    (check (and (seq data) (zero? (mod (count data) 80))) "Expected 80-byte records")
    (let [rows (mapv (fn [c]
                       (let [kind (text (subvec c 1 4)) n (number c 10 2)]
                         (check (and (= 2 (c 0)) (#{"ESD" "TXT" "RLD" "END"} kind)) "Bad deck card")
                         (when-not (= kind "END") (check (<= 1 n 56) "Invalid OBJ data length"))
                         {:kind kind :id (number c 14 2) :addr (number c 5 3)
                          :data (when-not (= kind "END") (subvec c 16 (+ 16 n)))}))
                     (map vec (partition 80 data)))]
      (check (and (= "END" (:kind (last rows))) (= 1 (count (filter #(= "END" (:kind %)) rows)))) "Missing or duplicate END")
      rows)))


(defn- ^{:static true :edit "2026-12-20"} symbols
  "Erfasst die externen Symbole des Decks. Siehe docs/OBJECT-DECK.md."
  [idx {:keys [id data]}]
  (check (zero? (mod (count data) 16)) "Short ESD")
  (loop [xs (partition 16 data) next-id id out []]
    (if-let [row (first xs)]
      (let [v (vec row) k (v 8) ld (= k 1)
            sym {:name (text (subvec v 0 8)) :kind k :id [idx next-id] :origin (number v 9 3)
                 :length (number v 13 3) :owner [idx (number v 13 3)]}]
        (check (#{0 1 2 4 5 10} k) "Unsupported ESD type")
        (recur (next xs) (if ld next-id (inc next-id)) (conj out sym))) out)))


(defn- ^{:static true :edit "2026-12-20"} patch
  "Wendet die Adresskorrekturen am geladenen Text an. Siehe docs/OBJECT-DECK.md."
  [mem addr values]
  (check (<= 0 addr (- (count mem) (count values))) "Patch outside load area")
  (reduce-kv #(assoc %1 (+ addr %2) %3) mem values))


(defn ^{:static true :edit "2026-12-20"} link
  "Bindet Textabschnitte und bestimmt die Einsprungadresse. Siehe docs/OBJECT-DECK.md."
  [sources capacity]
  (let [decks (mapv cards sources)
        all (for [[idx rows] (map-indexed vector decks) row rows] (assoc row :deck idx))
        syms (mapcat #(symbols (:deck %) %) (filter #(= "ESD" (:kind %)) all))
        sections (filter #(#{0 4 5} (:kind %)) syms)
        [size table] (reduce (fn [[n tab] {:keys [id length] :as sec}]
                               (let [a (* 8 (quot (+ n 7) 8))]
                                 (check (not (tab id)) "Duplicate ESDID")
                                 [(+ a length) (assoc tab id (assoc sec :base a))])) [0 {}] sections)
        _ (check (<= 1 size (min 0xfffffe capacity)) "Insufficient CMS storage")
        resolve-pos (fn [id offset n]
                      (let [{:keys [base length origin]} (check (table id) "Unknown section")
                            a (- offset origin)]
                        (check (<= 0 a (- length n)) "Address outside section")
                        (+ base a)))
        names (reduce (fn [m {:keys [kind id owner origin name]}]
                        (if (or (#{2 10} kind) (empty? name)) m
                          (do (check (not (contains? m name)) (str "Duplicate symbol " name))
                              (assoc m name (if (= kind 1) (resolve-pos owner origin 0) (:base (table id)))))))
                      {} syms)
        refs (reduce (fn [m {:keys [kind id name origin]}]
                       (case kind 1 m
                             (2 10) (assoc m id (or (names name) (when (= kind 10) 0)
                                                   (throw (ex-info (str "Unresolved external " name) {}))))
                             (assoc m id (- (:base (table id)) origin)))) {} syms)
        used (java.util.BitSet.)
        mem (reduce (fn [v {:keys [deck addr id data]}]
                      (let [a (resolve-pos [deck id] addr (count data)) end (+ a (count data))
                            next (.nextSetBit used a)]
                        (check (or (neg? next) (>= next end)) "Overlapping TXT")
                        (.set used a end)
                        (patch v a data))) (vec (repeat size 0)) (filter #(= "TXT" (:kind %)) all))
        relocated
        (reduce (fn [v {:keys [deck data]}]
                  (check (zero? (mod (count data) 8)) "Only full RLD fields supported")
                  (reduce (fn [v row]
                            (let [x (vec row) flags (x 4) n (inc (bit-and 3 (quot flags 4)))
                                  _ (check (zero? (bit-and flags 225)) "Unsupported RLD flags")
                                  a (resolve-pos [deck (number x 2 2)] (number x 5 3) n)
                                  delta (check (refs [deck (number x 0 2)]) "Unknown RLD reference")
                                  result ((if (bit-test flags 1) - +) (number v a n) delta)]
                              (patch v a (rel/be n result)))) v (partition 8 data)))
                mem (filter #(= "RLD" (:kind %)) all))
        end (last (first decks)) entry (resolve-pos [0 (:id end)] (:addr end) 2)]
    (check (and (even? entry) (.get used entry)) "Invalid entry point")
    {:entry entry :bytes relocated :symbols names :binary? true}))


(defn ^{:static true :edit "2026-12-20"} validate
  "Prüft das geladene Modul vor Ausführung. Siehe docs/OBJECT-DECK.md."
  [image capacity]
  (let [{:keys [entry bytes]} image]
    (check (and (integer? entry) (even? entry) (<= 0 entry (- (count bytes) 2))
                (<= (count bytes) capacity)) "Invalid MODULE size or entry")
    (let [n (decode/size (bytes entry))]
      (check (<= (+ entry n) (count bytes)) "Short entry instruction")
      (decode/decode (subvec bytes entry (+ entry n))))
    image))


(defn ^{:static true :edit "2026-12-20"} encode
  "Serialisiert das gebundene Modul. Siehe docs/OBJECT-DECK.md."
  [{:keys [entry bytes symbols]}]
  (str "ESAMOD1 " entry " " (binary bytes) "\n"
       (s/join "\n" (map (fn [[k v]] (str k " " v)) (sort symbols)))))


(defn ^{:static true :edit "2026-12-20"} read-module
  "Liest und prüft das persistierte Modul. Siehe docs/OBJECT-DECK.md."
  [payload capacity]
  (let [[head & rows] (s/split-lines payload) [tag start b] (s/split head #" ")]
    (check (= "ESAMOD1" tag) "Invalid module header")
    (let [bytes (unbinary b)
          labels (into {} (for [line rows :let [[_ k v] (re-matches #"([A-Z@#$][A-Z0-9@#$]{0,7}) (\d+)" line)]]
                            (do (check k "Invalid symbol record") [k (Integer/parseInt v)])))]
      (validate {:bytes bytes :entry (Integer/parseInt start) :symbols labels :binary? true} capacity))))


(defn ^{:static true :edit "2026-12-20"} object-file
  "Erzeugt ein FB80-Deck für CMS und den VSE-Linkage-Editor. Siehe docs/OBJECT-DECK.md."
  [member image]
  (text-file (mapcat identity (linkage/deck member image))))


(defn ^{:static true :edit "2026-12-20"} ir-file
  "Speichert ausführbare IR samt Objektdeck für die spätere Bindung mit GENMOD."
  [image deck]
  (check (and (nil? (:sections image)) (seq (:instructions image))
              (empty? (:externals image))) "IR requires a single self-contained section")
  (str "ESAIR1 " (pr-str [deck (:locations image) (:instructions image)])))


(defn ^{:static true :edit "2026-12-20"} read-ir
  "Prüft die IR gegen die Maschinenbytes und legt einen Index nach Befehlsadresse an."
  [payload capacity]
  (check (s/starts-with? payload "ESAIR1 ") "Invalid IR header")
  (let [[deck offsets rows] (edn/read-string (subs payload 7))
        {:keys [bytes entry] :as image} (link [deck] capacity)
        program (zipmap offsets rows)]
    (check (and (vector? rows) (= (count offsets) (count rows) (count program))
                (contains? program entry)) "Invalid IR locations")
    (doseq [[a ir] program]
      (check (and (integer? a) (even? a) (<= 0 a (dec (count bytes))) (vector? ir))
             "Invalid IR address")
      (let [raw (subvec bytes a (+ a (decode/size (bytes a))))]
        (check (= raw (d/encode ir)) "IR does not match object code")
        (check (= ir (decode/decode raw)) "Invalid IR opcode")))
    (assoc image :ir program)))
