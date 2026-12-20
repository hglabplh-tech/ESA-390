;; assets.clj — Ressourcen aus Projektbaum oder JAR.
;; MAINTENANCE.md
(ns esa390.assets
  (:require [esa390.host-io :as hio] [clojure.java.io :as io] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} resource
  "Sucht die benannte Ressource im Projekt oder Klassenpfad."
  [path] (io/resource (second (s/split path #"/" 2))))


(defn ^{:static true :edit "2026-12-20"} text
  "Liest eine gefundene Ressource als Text."
  [path] (hio/read-text (or (resource path) path) :encoding "UTF-8"))


(defonce ^{:doc "Stellt die IPL-Platte bei Bedarf als lokale Datei bereit." :static true :edit "2026-12-20"} ipl-file
  (delay
    (if-let [url (resource "native/cp249.ckd")]
      (let [f (java.io.File/createTempFile "esa390-ipl" ".ckd")]
        (.deleteOnExit f)
        (hio/call! (fn [] (with-open [in (io/input-stream url)] (io/copy in f))))
        (.getAbsolutePath f))
      "native/cp249.ckd")))
