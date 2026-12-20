;; linkage.clj — Symbolverzeichnis, Text- und Relokationskarten.
;; docs/OBJECT-DECK.md
(ns esa390.linkage
  (:require [esa390.object-deck :as obj] [esa390.relocations :refer [be]]
            [esa390.directives :as d]))


(defn- ^{:static true :edit "2026-12-20"} esd
  "Packt Name, Symbolart, Adresse und optionale Länge in einen 16-Byte-ESD-Eintrag. Siehe docs/OBJECT-DECK.md."
  [id k kind addr flags length]
  (d/check (re-matches #"[A-Z@#$][A-Z0-9@#$]{0,7}" (name k)) "Invalid OBJ name" k)
  (let [data (concat (obj/ebcdic (format "%-8s" (name k)))
                     [({:SD 0 :ENTRY 1 :EXTRN 2 :COM 5 :DXD 6 :WXTRN 10} kind)]
                     (be 3 addr) [flags] (if length (be 3 length) [64 64 64]))]
    (obj/card "ESD" 0 (cond-> {11 [0 16] 17 data} id (assoc 15 (be 2 id))))))


(defn- ^{:static true :edit "2026-12-20"} rld
  "Verknüpft Ziel- und Abschnitts-ID mit Korrekturart, Feldbreite und Offset. Siehe docs/OBJECT-DECK.md."
  [ids owner items]
  (let [data (mapcat (fn [{:keys [target width type offset negative?]}]
                       (let [id (if (= target :code) owner (ids target))]
                         (d/check id "Unknown relocation target" target)
                         (concat (be 2 id) (be 2 owner)
                                 [(+ (* 4 (dec width)) (get {:V 16 :Q 32} type 0)
                                     (if negative? 2 0))]
                                 (be 3 offset)))) items)]
    (obj/card "RLD" 0 {11 (be 2 (count data)) 17 data})))


(defn ^{:static true :edit "2026-12-20"} deck
  "Vergibt ESD-IDs in Abschnittsreihenfolge und nummeriert ESD, TXT, RLD und END erst nach dem Zusammenfügen. Siehe docs/OBJECT-DECK.md."
  [section result]
  (let [parts (or (:sections result) [result])
        names (mapv #(or (:section %) (keyword section)) parts)
        output (assoc names 0 (keyword section))
        ext (apply dissoc (into (sorted-map) (mapcat :externals parts)) names)
        info (apply merge (map :dummy-info parts))
        ids (zipmap (concat names (keys ext)) (range 1 65536))
        _ (d/check (and (<= (+ (count names) (count ext)) 65535)
                        (apply distinct? (concat output (keys ext)))) "Duplicate or excessive ESD names" names)
        sd (for [[i p] (map-indexed vector parts)]
             (esd (inc i) (output i) :SD 0 (if (:read-only p) 10 2) (count (:bytes p))))
        er (for [[k kind] ext :let [{:keys [alignment length]} (get info k)]]
             (esd (ids k) k kind (if (= kind :DXD) (dec alignment) 0)
                  (if (= kind :COM) 2 64) length))
        ld (for [[i p] (map-indexed vector parts) k (distinct (:entries p))
                 :when (not= k (output i))]
             (esd nil k :ENTRY (get-in p [:symbols k]) 64 (inc i)))
        txt (for [[i p] (map-indexed vector parts)
                  [j chunk] (map-indexed vector (partition-all 56 (:bytes p)))]
              (obj/card "TXT" 0 {6 (be 3 (* 56 j)) 11 (be 2 (count chunk))
                                 15 (be 2 (inc i)) 17 chunk}))
        _ (d/check (seq txt) "Empty object" section)
        rel (for [[i p] (map-indexed vector parts) group (partition-all 7 (:relocations p))]
              (rld ids (inc i) group))
        end (obj/card "END" 0 {6 (be 3 (:entry result 0))
                              15 (be 2 (get ids (:entry-section result) 1))})]
    (map-indexed (fn [i card]
                   (into (subvec card 0 72)
                         (obj/ebcdic (String/format java.util.Locale/ROOT "%08d" (to-array [(inc i)])))))
                 (concat sd er ld txt rel [end]))))
