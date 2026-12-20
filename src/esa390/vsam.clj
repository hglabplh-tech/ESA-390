;; vsam.clj — VSAM-Katalog und Datensatzoperationen.
;; MAINTENANCE.md
(ns esa390.vsam
  (:require [esa390.host-io :as hio] [clojure.java.io :as io] [clojure.string :as s] [esa390.dasd :as d] [esa390.cms :as cms]
            [esa390.svc :as svc] [esa390.interpreter :as vm] [esa390.assembly :as asm])
  (:import [esa390.dasd Vsam Vsam$Org Vsam$Spec Vsam$Feedback Vsam$Row]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [ok msg] (when-not ok (throw (ex-info msg {}))))


(defn- ^{:static true :edit "2026-12-20"} spec-map
  "Überführt die Katalogdefinition in eine Map."
  [^Vsam$Spec x]
  {:name (.name x) :catalog (.catalog x) :org (keyword (.name (.org x)))
   :average (.average x) :max (.max x) :keys [(.keyLength x) (.keyOffset x)]})


(defn ^{:static true :edit "2026-12-20"} listcat
  "Listet die katalogisierten Cluster auf."
  [v] (mapv spec-map (Vsam/list v)))


(defn ^{:static true :edit "2026-12-20"} define!
  "Legt einen VSAM-Cluster an."
  [v {:keys [name org catalog average max keys tracks]
                  :or {catalog "MASTER" tracks 1 keys [0 0]}}]
  (let [n (or max (if (= org :LDS) 4096 80))
        spec (Vsam$Spec. name catalog (Vsam$Org/valueOf (clojure.core/name org))
                          (int (or average n)) (int n) (int (first keys)) (int (second keys)))]
    (Vsam/define v spec (int tracks)) (spec-map spec)))


(defn ^{:static true :edit "2026-12-20"} delete!
  "Entfernt den Cluster."
  [v name] (Vsam/drop v name))


(defn ^{:static true :edit "2026-12-20"} open
  "Öffnet einen schließbaren VSAM-Zugriff."
  ^Vsam [v name] (Vsam. v name))


(defn- ^{:static true :edit "2026-12-20"} raw
  "Überführt Datensatzbytes in die Darstellung der Java-Schnittstelle."
  [x]
  (cond (bytes? x) x
        (string? x) (d/encode x (count x))
        :else (do (check (and (sequential? x) (every? #(and (integer? %) (<= -128 % 255)) x)) "Invalid bytes")
                  (byte-array (map unchecked-byte x)))))


(defn- ^{:static true :edit "2026-12-20"} row
  "Überträgt das Satzergebnis in eine Map."
  [^Vsam$Row r]
  {:address (.address r) :key (mapv #(bit-and 255 %) (.key r))
   :data (mapv #(bit-and 255 %) (.data r))})


(defn ^{:static true :edit "2026-12-20"} text
  "Dekodiert die Satzdaten mit Cp037."
  [r] (String. ^bytes (raw (:data r)) "Cp037"))


(defn- ^{:static true :edit "2026-12-20"} keyed?
  "Prüft auf Schlüsselorganisation."
  [^Vsam h] (= Vsam$Org/KSDS (.org (.-spec h))))


(defn- ^{:static true :edit "2026-12-20"} location
  "Bestimmt den Satzort."
  [h k] (if (keyed? h) [0 (raw k)] [(long k) nil]))


(defn ^{:static true :edit "2026-12-20"} put!
  "Fügt einen Satz ein."
  [^Vsam h addr data] (row (.put h (long addr) (raw data))))


(defn ^{:static true :edit "2026-12-20"} fetch
  "Liest den angeforderten Satz."
  [^Vsam h k] (let [[a b] (location h k)] (row (.get h a b))))


(defn ^{:static true :edit "2026-12-20"} update!
  "Ändert den vorhandenen Satz."
  [^Vsam h k data] (let [[a b] (location h k)] (.update h a b (raw data))))


(defn ^{:static true :edit "2026-12-20"} erase!
  "Löscht einen Satz."
  [^Vsam h k] (let [[a b] (location h k)] (.erase h a b)))


(defn ^{:static true :edit "2026-12-20"} point!
  "Positioniert den sequentiellen Zugriff."
  [^Vsam h k] (let [[a b] (location h k)] (.point h a b)))


(defn ^{:static true :edit "2026-12-20"} rewind!
  "Setzt den Cursor zurück."
  [^Vsam h] (.rewind h))


(defn ^{:static true :edit "2026-12-20"} next!
  "Liest den nächsten Satz."
  [^Vsam h] (row (.next h)))


(defn ^{:static true :edit "2026-12-20"} scan
  "Liest die Satzfolge des Clusters."
  [^Vsam h] (mapv row (.scan h)))


(defn- ^{:static true :edit "2026-12-20"} param
  "Dekodiert einen Steuerparameter."
  [line field]
  (second (re-find (re-pattern (str "\\b" field "\\s*\\(\\s*([^()]+?)\\s*\\)")) line)))


(defn- ^{:static true :edit "2026-12-20"} numbers
  "Liest numerische Katalogwerte."
  [line k] (when-let [v (param line k)] (mapv #(Integer/parseInt %) (s/split v #"[ ,]+"))))


(defn- ^{:static true :edit "2026-12-20"} select-volume
  "Wählt das angeforderte Volume."
  [env line]
  (let [vs (:volumes env) ser (or (param line "VOLUMES") (:default-volume env) (when (= 1 (count vs)) (ffirst vs)))
        v (vs ser)]
    (check (and v (= (:system env) (:system (d/label v)))) "Select one mounted volume with VOLUMES or :default-volume")
    v))


(defn- ^{:static true :edit "2026-12-20"} catalog-command
  "Führt die Katalogoperation aus."
  [env files line]
  (let [v (select-volume env line)
        name (param line "NAME")
        cat (param line "CATALOG")
        params (fn [x] (mapv #(nth % 1) (re-seq #"([A-Z]+)\s*\(" x)))]
    (cond
      (re-find #"^DEFINE (?:USERCATALOG|MASTERCATALOG|CLUSTER)\b" line)
      (let [cluster? (s/starts-with? line "DEFINE CLUSTER")
            org (cond (not cluster?) :CATALOG
                      (re-find #"\bLINEAR\b" line) :LDS
                      (re-find #"\bNONINDEXED\b" line) :ESDS
                      (re-find #"\bNUMBERED\b" line) (if (apply = (or (numbers line "RECORDSIZE") [80 80])) :RRDS :VRRDS)
                      :else :KSDS)
            sizes (or (numbers line "RECORDSIZE") (if (= org :LDS) [4096 4096] [80 80]))
            keys (or (numbers line "KEYS") (if (= org :KSDS) [8 0] [0 0]))
            [primary secondary] (or (numbers line "TRACKS") (numbers line "CYLINDERS") [1])
            tracks (if (numbers line "CYLINDERS") (* primary 15) primary)]
        (check (and name (= 2 (count sizes)) (= 2 (count keys))
                    (<= (count (re-seq #"\b(?:NONINDEXED|INDEXED|LINEAR|NUMBERED)\b" line)) 1)
                    (zero? (or secondary 0))
                    (every? #{"CLUSTER" "USERCATALOG" "MASTERCATALOG" "NAME" "VOLUMES" "CATALOG" "RECORDSIZE" "KEYS" "TRACKS" "CYLINDERS"}
                            (params line))) "Unsupported DEFINE options")
        (let [r (define! v {:name name :org org :catalog (or cat "MASTER") :average (first sizes)
                            :max (second sizes) :keys keys :tracks tracks})]
          [(str "DEFINED " (:name r) " " (clojure.core/name org))]))
      (re-find #"^LISTCAT\b" line)
      (for [r (listcat v) :when (and (or (nil? cat) (= cat (:catalog r)))
                                    (or (nil? (param line "ENTRIES")) (= (param line "ENTRIES") (:name r))))]
        (str (:name r) " " (clojure.core/name (:org r)) " CATALOG=" (:catalog r) " MAX=" (:max r)))
      (re-matches #"DELETE [A-Z0-9.$#@-]+(?: CLUSTER| USERCATALOG)?" line)
      (let [ds (second (s/split line #" "))] (delete! v ds) [(str "DELETED " ds)])
      (re-matches #"REPRO INFILE\([A-Z0-9]+\) OUTFILE\([A-Z0-9]+\)" line)
      (let [in (files (param line "INFILE")) out (files (param line "OUTFILE"))]
        (check (and (:name out) (:volume out) in) "REPRO requires input and target DD")
        (with-open [h (open (:volume out) (:name out))]
          (let [rows (cond (:data in) (:data in)
                           (some #(= (:name in) (:name %)) (listcat (:volume in)))
                           (with-open [src (open (:volume in) (:name in))] (mapv :data (scan src)))
                           :else (d/records (:volume in) (:name in)))
                spec (.-spec h)]
            (doseq [[i r] (map-indexed vector rows)]
              (put! h (if (= Vsam$Org/LDS (.org spec)) (* i 4096) (inc i))
                    (if (string? r) (d/encode r (if (= (.average spec) (.max spec)) (.max spec) (count r))) r)))
            [(str "REPRO " (count rows))])))
      :else (throw (ex-info "Unsupported IDCAMS statement" {:line line})))))


(defn ^{:static true :edit "2026-12-20"} idcams
  "Verarbeitet die IDCAMS-Steuerkarten."
  [env {:keys [files]}]
  (let [cards (get-in files ["SYSIN" :data])
        lines (->> cards (map s/trim) (remove #(or (empty? %) (s/starts-with? % "*")))
                   (s/join "\n") s/upper-case (#(s/replace % #"-\n" " ")) s/split-lines
                   (map #(s/replace % #"\s+" " ")))]
    (check (seq lines) "IDCAMS needs SYSIN")
    {:spool (vec (mapcat #(catalog-command env files %) lines))}))


(defn- ^{:static true :edit "2026-12-20"} rc
  "Setzt den Rückgabecode."
  [cpu code] (assoc-in cpu [:gpr 15] code))


(defn ^{:static true :edit "2026-12-20"} service
  "Verarbeitet die VSAM-Anforderung des Gastprogramms."
  [handles cpu _]
  (try
    (let [r #(cms/reg cpu %) op (r 0) p (r 1) n (r 2) a (r 3)
          ^Vsam h (or (get handles (r 4)) (throw (Vsam$Feedback. 16 "No DD at R4")))
          k #(if (keyed? h) (cms/storage cpu a (.keyLength (.-spec h))) a)
          data #(cms/storage cpu p n)]
      (case op
        0 (do (rewind! h) (rc cpu 0))
        (1 2) (do (data)
                  (let [row (if (= op 1) (fetch h (k)) (row (.next h (int n))))
                        bytes (:data row)]
                    (if (> (count bytes) n) (rc cpu 16)
                      (cond-> (-> cpu (rc 0) (assoc-in [:gpr 2] (count bytes))
                                  (update :memory #(reduce-kv (fn [m i b] (assoc m (+ p i) b)) (vec %) bytes)))
                        (not (keyed? h)) (assoc-in [:gpr 3] (:address row))))))
        3 (let [out (put! h a (data))]
            (cond-> (rc cpu 0) (not (keyed? h)) (assoc-in [:gpr 3] (:address out))))
        4 (do (update! h (k) (data)) (rc cpu 0))
        5 (do (erase! h (k)) (rc cpu 0))
        6 (do (point! h (k)) (rc cpu 0))
        (rc cpu 16)))
    (catch Vsam$Feedback e (rc cpu (.-code e)))
    (catch clojure.lang.ExceptionInfo _ (rc cpu 16))))


(defn ^{:static true :edit "2026-12-20"} install
  "Bindet SVC 247 an die geöffneten Cluster."
  [cpu handles] (svc/install cpu 247 (fn [c ir] (service handles c ir))))


(defn ^{:static true :edit "2026-12-20"} program
  "Erzeugt den VSAM-Programmaufruf."
  ([source bindings] (program source bindings {}))
  ([source bindings options]
  (let [{:keys [sections instructions bytes locations entry]} (asm/assemble source {:copies {"VSAM" (hio/read-text (io/resource "esa390/VSAM.mac"))}})]
    (check (and (nil? sections) (seq instructions) (some #{entry} locations)) "Expected single executable CSECT")
    (fn [{:keys [files]}]
      (let [handles (atom {})]
        (try
          (doseq [[id dd] bindings]
            (let [{:keys [volume name]} (files dd)]
              (check volume "VSAM DD missing")
              (swap! handles assoc id (open volume name))))
          (let [cpu (-> (vm/initial-state) (merge (select-keys options [:machine-handler :hercules])) (assoc :pc (.indexOf locations entry)
                           :memory (vec bytes) :program-locations (conj locations (count bytes)))
                        (install @handles)
                        (svc/install 246 (fn [c _] (assoc c :halted? true))))
                end (vm/run instructions {:cpu cpu :max-steps (:max-steps options 100000)})]
            {:rc (get-in end [:gpr 15]) :gpr (:gpr end) :memory (:memory end) :steps (:steps end)})
          (finally (doseq [h (vals @handles)] (.close ^Vsam h)))))))))
