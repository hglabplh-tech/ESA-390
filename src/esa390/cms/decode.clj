;; decode.clj — Decodierung geladener CMS-Module.
;; MAINTENANCE.md
(ns esa390.cms.decode
  "Inverse of object-deck/encode. Decode on instruction fetch, never by scanning data."
  (:require [esa390.formats :as f] [esa390.opcodes :as ops] [esa390.object-deck :as d]
            [esa390.cc :as cc] [esa390.interpreter :as vm]))


(defn- ^{:static true :edit "2026-12-20"} family
  "Gruppiert Formate nach Lage der Opcode-Felder."
  [fmt]
  (case fmt
    (:RI :RI-mask :RI-rel :RI-branch :RIL :RIL-branch) :half
    (:RXE :RXF :RSE :RSL) :last
    (:E :S :S-none :RRE :RRE-single :RRF1 :RRF2 :RRF3 :SSE) :two
    :one))


(def ^{:static true :edit "2026-12-20"} lookup
  "Datenbindung lookup für Decodierung geladener CMS-Module."
   (group-by (fn [[m op]] [(family (f/formats m)) op]) (sort-by #(if (#{:ME :MER :LRER :LRDR} (first %)) 0 1) ops/opcodes)))


(defn- ^{:static true :edit "2026-12-20"} operands
  "Zerlegt die Maschinenbytes in Register und Adressfelder."
  [fmt [_ pair u v w z :as bs]]
  (let [hi #(quot % 16) lo #(mod % 16)
        a (hi pair) b (lo pair)
        db (fn [x y] [(+ (* 256 (lo x)) y) (hi x)])
        ext (fn [x y middle] [(+ (* 256 (lo x)) y) middle (hi x)])
        first-addr #(ext u v %)
        disp #(db u v)
        second-addr #(db w z)
        imm #(cc/number-of (subvec bs 2))]
    (case fmt
      (:E :S-none) []
      :I [pair]
      (:RR :RR-mask) [a b]
      :RR-single [a]
      :RRE [(hi v) (lo v)]
      :RRE-single [(hi v)]
      :RRF1 [(hi u) (hi v) (lo v)]
      :RRF2 [(hi v) (hi u) (lo v)]
      :RRF3 [(hi v) (hi u) (lo v) (lo u)]
      (:RX :RX-mask :RXE) [a (first-addr b)]
      :RXF [(hi w) a (first-addr b)]
      (:RS :RS2 :RSE) [a b (disp)]
      :RS-shift [a (disp)]
      :RSL [(first-addr (inc a))]
      :RSI [a b (unchecked-short (imm))]
      (:RI :RI-rel :RI-branch) [a (unchecked-short (imm))]
      :RI-mask [a (imm)]
      (:RIL :RIL-branch) [a (unchecked-int (imm))]
      :SI [(disp) pair]
      :S [(disp)]
      :SSE [(disp) (second-addr)]
      :SS [(first-addr (inc pair)) (second-addr)]
      :SS-src [(disp) (ext w z (inc pair))]
      :SS2 [(first-addr (inc a)) (ext w z (inc b))]
      :SS3 [(first-addr (inc a)) (second-addr) b]
      :SS4 [(first-addr a) (second-addr) b]
      :SS5 [a (disp) b (second-addr)])))


(defn ^{:static true :edit "2026-12-20"} size
  "Bestimmt aus dem ersten Byte die Länge 2, 4 oder 6."
  [op] (cond (< op 64) 2 (< op 192) 4 :else 6))


(defn ^{:static true :edit "2026-12-20"} decode
  "Rekonstruiert eine ausführbare IR-Zeile aus dem Maschinenbefehl."
  [[op b :as bytes]]
  (or (when (and op b (= (count bytes) (size op)))
        (some (fn [[m opcode]]
                (let [fmt (f/formats m)
                      ir (into [m fmt opcode] (operands fmt bytes))]
                  (when (= bytes (d/encode ir)) ir)))
              (mapcat lookup [[:two (+ (* 256 op) b)] [:half (+ (* 16 op) (mod b 16))]
                              [:last (+ (* 256 op) (last bytes))] [:one op]])))
      (throw (ex-info "Invalid machine instruction" {:bytes bytes}))))


(defn- ^{:static true :edit "2026-12-20"} index-by
  "Erstellt die Zuordnung für den schnellen Decoderzugriff."
  [f]
  (reify clojure.lang.ILookup
    (valAt [_ k] (f k)) (valAt [_ k default] (or (f k) default))))


(defn ^{:static true :edit "2026-12-20"} execute
  "Beginnt am Moduleinstieg und führt decodierte Instruktionen aus."
  [guest {:keys [entry bytes ir]}]
  (let [limit (count bytes) end (+ limit (mod limit 2))
        address #(when (and (integer? %) (even? %) (<= 0 % end)) %)
        fetch (fn [state a]
                (when-not (and (address a) (< a limit))
                  (throw (ex-info "Instruction outside loaded image" {:address a})))
                (let [n (size (first (cc/read-b state a 1)))]
                  (when (> (+ a n) limit) (throw (ex-info "Truncated instruction" {:address a})))
                  (let [raw (cc/read-b state a n) cached (get ir a)]
                    (if (and cached (= raw (d/encode cached))) cached (decode raw)))))]
    (loop [c (-> guest (assoc :pc entry :locations (range (inc end)) :address-index (index-by address))
                 (cc/put-r 14 end) (cc/put-r 15 entry))]
      (let [a (:pc c)]
        (cond
          (or (:halted? c) (= a end)) (-> c (assoc :halted? true)
                                          (dissoc :locations :address-index :esa390.interpreter/program))
          (>= (:steps c) 100000) (throw (ex-info "START instruction limit" {:pc a}))
          :else (let [ir (fetch c a) next (+ a (count (d/encode ir)))]
                  (swap! (:psw c) assoc :ia a)
                  (recur (vm/execute (assoc c :next-pc next
                                          :esa390.interpreter/program (index-by #(fetch c %))) ir))))))))
