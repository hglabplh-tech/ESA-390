;; vtoc.clj — Inhaltsverzeichnis der CKD-Platte.
;; MAINTENANCE.md
(ns esa390.vtoc
  "Classic unindexed 3390 VTOC. Raw DSCBs retained for unsupported formats."
  (:require [esa390.host-io :as hio] [esa390.classic :as d] [clojure.string :as s] [clojure.java.io :as io]
            [clojure.java.shell :as shell]))


(defn- ^{:static true :edit "2026-12-20"} u16
  "Liest ein vorzeichenloses Halbwort."
  [b p] (+ (* 256 (b p)) (b (inc p))))


(defn- ^{:static true :edit "2026-12-20"} trk
  "Berechnet die Spurnummer."
  [b p] (+ (* 15 (u16 b p)) (u16 b (+ p 2))))


(defn- ^{:static true :edit "2026-12-20"} text
  "Dekodiert das Zeichenfeld."
  [b] (s/trim (String. (byte-array (map unchecked-byte b)) "Cp037")))


(defn- ^{:static true :edit "2026-12-20"} track
  "Liest die angesprochene Spur."
  [disk t] (rest (d/records disk (quot t 15) (mod t 15))))


(defn- ^{:static true :edit "2026-12-20"} extent
  "Ermittelt die Grenzen des Dateibereichs."
  [b p] {:first (trk b (+ p 2)) :last (trk b (+ p 6))})


(defn ^{:static true :edit "2026-12-20"} catalog
  "Liest die Datenträgereinträge."
  [disk]
  (let [label (:data (first (filter #(= "VOL1" (text (:key %))) (track disk 0))))
        start (trk label 11) id (label 15)
        f4 (:data (first (filter #(= id (:id %)) (track disk start))))]
    (when-not (= 244 (first f4)) (throw (ex-info "No format 4 DSCB" {})))
    (let [{lo :first hi :last} (extent f4 61)]
      (when-not (<= 0 lo start hi (dec (* 15 (d/units disk)))) (throw (ex-info "Invalid VTOC extent" {})))
      {:serial (text (subvec label 4 10)) :vtoc [lo hi]
       :dscbs (vec (for [t (range lo (inc hi)) {:keys [id key data]} (track disk t)
                         :when (and (= 44 (count key)) (= 96 (count data)) (pos? (first data)))]
                     (cond-> {:track t :id id :format (- (first data) 240) :key key :data data}
                       (= (first data) 241)
                       (assoc :name (text key) :blksize (u16 data 42) :lrecl (u16 data 44)
                              :recfm (data 40) :extents (mapv #(extent data %) (take (min (data 15) 3) [61 71 81]))))))})))


(defn ^{:static true :edit "2026-12-20"} datasets
  "Listet die definierten Dateien auf."
  [disk] (filterv :name (:dscbs (catalog disk))))


(defn ^{:static true :edit "2026-12-20"} create!
  "Legt den Dateieintrag im VTOC an."
  [path serial cylinders specs]
  ;; Rebuild only into a new file, using the original Hercules allocation utility.
  (when-not (and (re-matches #"[A-Z0-9]{1,6}" serial) (<= 1 cylinders 65535)
                 (integer? cylinders) (= (count specs) (count (set (map :name specs)))))
    (throw (ex-info "Bad volume or duplicate name" {})))
  (let [dst (.toPath (.getAbsoluteFile (io/file path)))
        dir (java.nio.file.Files/createTempDirectory (.getParent dst) "vtoc-"
                                                     (make-array java.nio.file.attribute.FileAttribute 0))
        file #(.toFile (.resolve dir ^String %))]
    (try
      (when (.exists (.toFile dst)) (throw (ex-info "Destination exists" {})))
      (hio/write-text! (file "layout") (str serial " 3390 " cylinders "\nSYSVTOC VTOC TRK 1\n"
             (apply str (for [{:keys [name tracks lrecl]} specs]
              (do (when-not (and (re-matches #"[A-Z@$#][A-Z0-9@$#-]{0,7}(\.[A-Z@$#][A-Z0-9@$#-]{0,7})*" name)
                                 (<= (count name) 44) (integer? tracks) (pos? tracks)
                                 (integer? lrecl) (<= 1 lrecl 32760))
                    (throw (ex-info "Invalid allocation" {:name name})))
                  (str name " EMPTY TRK " tracks " 0 0 PS FB " lrecl " " lrecl "\n"))))))
      (let [r (shell/sh "dasdload" "layout" "pack" "0" :dir (.toFile dir))]
        (when-not (zero? (:exit r)) (throw (ex-info "dasdload failed" r))))
      (with-open [d (d/mount (file "pack") :ckd false)]
        (when-not (= (set (map :name specs)) (set (map :name (datasets d))))
          (throw (ex-info "Directory verification failed" {}))))
      (hio/call! (fn [] (java.nio.file.Files/move (.toPath (file "pack")) dst (make-array java.nio.file.CopyOption 0))))
      (finally (doseq [f (reverse (file-seq (.toFile dir)))] (io/delete-file f true))))))
