;; module.clj — CMS linker and module format.
;; docs/OBJECT-DECK.md
(ns esa390.cms.module
  "Classic FB80 TEXT and the VM's own relocatable input and absolute MODULE formats."
  (:require [esa390.assembly :as asm] [clojure.edn :as edn] [esa390.linkage :as linkage] [clojure.string :as s] [esa390.cc :as cc] [esa390.object-deck :as d]
            [esa390.relocations :as rel] [esa390.cms.decode :as decode])
  (:import [java.util Base64]))


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn- ^{:static true :edit "2026-12-20"} number
  "Read a numeric field of cards. See docs/OBJECT-DECK.md."
  [v p n] (cc/number-of (subvec v p (+ p n))))


(defn- ^{:static true :edit "2026-12-20"} text
  "Decodes the character field of an object map. See docs/OBJECT-DECK.md."
  [v] (s/trim (String. (d/raw v) "Cp037")))


(defn- ^{:static true :edit "2026-12-20"} binary
  "Code the byte sequence as base64 for the CMS text format."
  [v] (.encodeToString (Base64/getEncoder) (d/raw v)))


(defn- ^{:static true :edit "2026-12-20"} unbinary
  "Reconstructed bytes from Base64. See docs/OBJECT-DECK.md."
  [s] (mapv #(bit-and 255 %) (.decode (Base64/getDecoder) ^String s)))


(defn ^{:static true :edit "2026-12-20"} text-file
  "Packages 80-byte binary cards as base64 behind ESATEXT1."
  [bs] (str "ESATEXT1 " (binary bs)))


(defn ^{:static true :edit "2026-12-20"} cards
  "Break down the deck into individual object cards. See docs/OBJECT-DECK.md."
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
  "Captures the external symbols of the deck. See docs/OBJECT-DECK.md."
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
  "Apply the address corrections to the loaded text. See docs/OBJECT-DECK.md."
  [mem addr values]
  (check (<= 0 addr (- (count mem) (count values))) "Patch outside load area")
  (reduce-kv #(assoc %1 (+ addr %2) %3) mem values))


(defn ^{:static true :edit "2026-12-20"} link
  "Binds text sections and determines the entry address. See docs/OBJECT-DECK.md."
  [sources capacity & [origin]]
  (check (<= 0 (or origin 0) capacity) "Invalid load origin")
  (let [decks (mapv cards sources)
        all (for [[idx rows] (map-indexed vector decks) row rows] (assoc row :deck idx))
        syms (mapcat #(symbols (:deck %) %) (filter #(= "ESD" (:kind %)) all))
        sections (filter #(#{0 4 5} (:kind %)) syms)
        [size table] (reduce (fn [[n tab] {:keys [id length] :as sec}]
                               (let [a (* 8 (quot (+ n 7) 8))]
                                 (check (not (tab id)) "Duplicate ESDID")
                                 [(+ a length) (assoc tab id (assoc sec :base a))])) [(or origin 0) {}] sections)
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
                                                   (throw (ex-info (str "Unresolved external " name) {:unresolved name}))))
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
  "Checks the charged module before running. See docs/OBJECT-DECK.md."
  [image capacity]
  (let [{:keys [entry bytes]} image]
    (check (and (integer? entry) (even? entry) (<= 0 entry (- (count bytes) 2))
                (<= (count bytes) capacity)) "Invalid MODULE size or entry")
    (let [n (decode/size (bytes entry))]
      (check (<= (+ entry n) (count bytes)) "Short entry instruction")
      (decode/decode (subvec bytes entry (+ entry n))))
    image))


(defn ^{:static true :edit "2026-12-20"} encode
  "Serializes the bound module. See docs/OBJECT-DECK.md."
  [{:keys [entry bytes symbols]}]
  (str "ESAMOD1 " entry " " (binary bytes) "\n"
       (s/join "\n" (map (fn [[k v]] (str k " " v)) (sort symbols)))))


(defn ^{:static true :edit "2026-12-20"} read-module
  "Read and check the persisted module. See docs/OBJECT-DECK.md."
  [payload capacity]
  (let [[head & rows] (s/split-lines payload) [tag start b] (s/split head #" ")]
    (check (= "ESAMOD1" tag) "Invalid module header")
    (let [bytes (unbinary b)
          labels (into {} (for [line rows :let [[_ k v] (re-matches #"([A-Z@#$][A-Z0-9@#$]{0,7}) (\d+)" line)]]
                            (do (check k "Invalid symbol record") [k (Integer/parseInt v)])))]
      (validate {:bytes bytes :entry (Integer/parseInt start) :symbols labels :binary? true} capacity))))


(defn ^{:static true :edit "2026-12-20"} object-file
  "Creates an FB80 deck for CMS and VSE linkage editor."
  [member image]
  (text-file (mapcat identity (linkage/deck member image))))


(defn ^{:static true :edit "2026-12-25"} link-runtime
  "Prefer caller-supplied decks. Supply a 24-bit FORTRAN DSQRT adapter only for a missing strong reference."
  [sources capacity]
  (try (link sources capacity)
       (catch clojure.lang.ExceptionInfo e
         (if (= "DSQRT" (:unresolved (ex-data e)))
           (let [;; R1 points at a list of addresses. Clear the last-argument flag.
                 code "DSQRT CSECT\n L 1,0(1)\n SLL 1,8\n SRL 1,8\n LD 0,0(1)\n SQDR 0,0\n BR 14\n END DSQRT"
                 deck (object-file "DSQRT" (asm/assemble code))]
             (link (conj (vec sources) deck) capacity))
           (throw e)))))


(defn ^{:static true :edit "2026-12-20"} ir-file
  "Stores executable IR including object deck for later binding with GENMOD."
  [image deck]
  (check (and (nil? (:sections image)) (seq (:instructions image))
              (empty? (:externals image))) "IR requires a single self-contained section")
  (str "ESAIR1 " (pr-str [deck (:locations image) (:instructions image)])))


(defn ^{:static true :edit "2026-12-20"} read-ir
  "Checks the IR against the machine bytes and creates an index by command address."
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


(defn ^{:static true :edit "2026-12-30"} autolink
  "Resolve a single SD deck with deferred length and symbolic END through the TEXT search path."
  [sources lookup]
  (let [s (first sources)]
    (if-not (and (= 1 (count sources)) (s/starts-with? s "ESATEXT1 ")) sources
      (let [b (unbinary (subs s 9)) n (- (count b) 80)]
        (if-not (and (>= n 80) (= "ESD" (text (subvec b 1 4))) (zero? (b 24))
                     (zero? (number b 29 3)) (= "END" (text (subvec b (inc n) (+ n 4))))
                     (= 0x404040 (number b (+ n 5) 3))) sources
          (let [entry (text (subvec b (+ n 16) (+ n 24)))
                _ (check (re-matches #"[A-Z@#$][A-Z0-9@#$]{0,7}" entry) "Bad symbolic END")
                lib (lookup entry)
                deck (text-file (patch b 29 (subvec b (+ n 29) (+ n 32))))]
            (if (s/starts-with? lib "ESALIB1\n")
              (let [members (vec (rest (s/split-lines lib)))]
                (check (<= 1 (count members) 128) "Invalid library size")
                (conj members deck))
              [lib deck])))))))
