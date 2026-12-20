;; relocations.clj — externe Symbole und Adresskorrekturen.
;; docs/OBJECT-DECK.md
(ns esa390.relocations
  (:require [esa390.expressions :as expr] [esa390.address-resolution :as addr] [esa390.directives :as d]
            [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} declare-names
  "Registriert externe Namen. Siehe docs/OBJECT-DECK.md."
  [st {:keys [directive args]}]
  (d/check (seq args) "Symbol fehlt" directive)
  (reduce (fn [a x]
            (let [k (keyword (s/upper-case x))]
              (d/check (re-matches #"[A-Z@#$][A-Z0-9@#$]{0,7}" (name k)) "OBJ-Symbol ungültig" x)
              (if (= directive :ENTRY) (update a :entries conj k)
                  (assoc-in a [:externals k] directive)))) st args))


(defn ^{:static true :edit "2026-12-20"} reserve
  "Reserviert den benötigten Bereich. Siehe docs/OBJECT-DECK.md."
  [st spec]
  (let [{:keys [type length value]} spec
        width (or length (d/widths type))
        names (when value (d/split-fields value))]
    (d/check (and (seq names) (<= 1 width 4) (or (not= type :V) (= width 4)))
             "Ungültige Adresskonstante" spec)
    (let [n (*' width (count names) (:repeat spec))]
      (d/check (<= n 0xffffff) "Adressfeld zu groß" spec)
      (reduce (fn [a [i x]]
                (let [st1 (if (= type :V) (declare-names a {:directive :EXTRN :args [x]}) a)]
                  (update st1 :addresses conj {:offset (+ (:offset st) (* i width))
                                               :expr x :width width :type type})))
              st (map-indexed vector (take (quot n width) (cycle names)))))))


(defn ^{:static true :edit "2026-12-20"} be
  "Zerlegt eine Zahl in Bytes, höchstwertiges Byte zuerst. Siehe docs/OBJECT-DECK.md."
  [n v] (mapv #(bit-and 255 (bit-shift-right v (* 8 %))) (reverse (range n))))


(defn ^{:static true :edit "2026-12-20"} patch
  "Setzt die Adresskorrektur an der vorgesehenen Stelle ein. Siehe docs/OBJECT-DECK.md."
  [st]
  (doseq [x (:entries st)] (d/check (= :code (get-in st [:domains x])) "ENTRY fehlt" x))
  (doseq [x (keys (:externals st))] (d/check (not (contains? (:symbols st) x)) "Extern und lokal" x))
  (reduce
   (fn [a {:keys [expr offset width type] :as item}]
     (let [[v terms] (expr/evaluate (assoc st :offset offset) expr)]
       (when (= type :Q)
         (d/check (= :DXD (get-in st [:externals (keyword (s/upper-case expr))])) "Q requires DXD" expr))
       (d/check (<= (- (bit-shift-left 1 (dec (* 8 width)))) v (dec (bit-shift-left 1 (* 8 width))))
                "Address overflow" expr)
       (reduce (fn [state [domain weight]]
                 (d/check (or (= domain :code) (get-in st [:externals domain]))
                          "DSECT is not loadable" expr)
                 (update state :relocations into
                         (repeat (abs weight) (assoc item :target domain :negative? (neg? weight)))))
               (update a :bytes #(reduce-kv (fn [b i x] (assoc b (+ offset i) x)) % (be width v)))
               (sort-by (comp str key) terms))))
   st (:addresses st)))
