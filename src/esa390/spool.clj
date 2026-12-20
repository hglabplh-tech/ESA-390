;; spool.clj — virtuelle Ein- und Ausgabewarteschlangen.
;; MAINTENANCE.md
(ns esa390.spool (:require [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} require!
  "Prüft die notwendige Bedingung und signalisiert bei Verletzung einen Fehler."
  [ok] (when-not ok (throw (ex-info "Invalid spool request or access denied" {}))))


(defn- ^{:static true :edit "2026-12-20"} queue-name
  "Bestimmt die Zielwarteschlange."
  [x]
  (case x ("RDR" "READER") :reader ("PUN" "PUNCH") :punch ("PRT" "PRINTER") :printer
        (throw (ex-info "Use RDR, PUN or PRT" {}))))


(defn- ^{:static true :edit "2026-12-20"} listing
  "Erzeugt die Liste der Spooldateien."
  [db uid q]
  (sort-by :id (filter #(and (= uid (:owner %)) (= q (:queue %))) (vals (:spool db)))))


(defn ^{:static true :edit "2026-12-20"} add
  "Fügt einen Auftrag in die Warteschlange ein."
  [db from to q lines class held copies]
  (let [id (inc (get db :seq 0)) limit (if (= q :printer) 132 80)
        f {:id id :owner to :from from :queue q :class class :held? held :copies copies
           :records (count lines) :lines (vec lines)}]
    (require! (and (get-in db [:users to]) (<= 1 (count lines) 10000)
                   (every? #(<= (count %) limit) lines) (< (count (:spool db)) 1000)))
    [(-> db (assoc :seq id) (assoc-in [:spool id] f)) (dissoc f :lines)]))


(defn ^{:static true :edit "2026-12-20"} execute
  "Verarbeitet das Spoolkommando der Sitzung."
  [db uid line]
  (let [[op a b c] (s/split line #"\s+" 4)
        up #(s/upper-case (or % "")) q (when (#{"QUERY" "SPOOL" "READ" "DRAIN" "START"} (up op)) (queue-name (up a)))
        file #(let [v (get-in db [:spool (Long/parseLong a)])] (require! (= uid (:owner v))) v)]
    (case (up op)
      ("START" "DRAIN") [(assoc-in db [:users uid :drained q] (= (up op) "DRAIN")) :ok]
      "SPOOL" (let [key (case (up b) "TO" :to "CLASS" :class "HOLD" :hold "NOHOLD" :hold "COPIES" :copies)
                    v (case key :to (when-not (= (up c) "OFF") (require! (get-in db [:users (up c)])) (up c))
                            :hold (= (up b) "HOLD")
                            :class (do (require! (re-matches #"[A-Z0-9]" (up c))) (up c))
                            :copies (let [n (Long/parseLong c)] (require! (<= 1 n 99)) n))]
                (require! (and (not= q :reader) (or (not= key :to) (= q :punch))))
                [(assoc-in db [:users uid :spool-options q key] v) :ok])
      ("PUNCH" "PRINT") (let [src (if (= (up op) "PUNCH") :punch :printer)
                              {:keys [to class hold copies]} (get-in db [:users uid :spool-options src])
                              lines (s/split (second (s/split line #"\s+" 2)) #"\|" -1)]
                          (add db uid (or to uid) (if to :reader src) lines (or class "A") (boolean hold) (or copies 1)))
      "QUERY" [db (mapv #(dissoc % :lines :record-widths) (listing db uid q))]
      "READ" (do (require! (not (get-in db [:users uid :drained q]))) (let [f (first (filter #(and (not (:held? %)) (or (nil? b) (= (up b) (:class %)))) (listing db uid q)))]
               (if f [(if (= 1 (:copies f)) (update db :spool dissoc (:id f))
                        (update-in db [:spool (:id f) :copies] dec)) f] [db nil])))
      "PURGE" [(update db :spool dissoc (:id (file))) :ok]
      "HOLD" [(assoc-in db [:spool (:id (file)) :held?] true) :ok]
      "FREE" [(assoc-in db [:spool (:id (file)) :held?] false) :ok]
      "TRANSFER" (let [f (file)] (require! (get-in db [:users (up b)]))
                   [(assoc-in db [:spool (:id f)] (assoc f :owner (up b) :queue :reader)) :ok]))))
