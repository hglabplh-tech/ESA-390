;; emit.clj — Ausgabe binärer Objektkarten.
;; docs/OBJECT-DECK.md
(ns esa390.emit
  (:require [esa390.host-io :as hio] [esa390.linkage :as link] [esa390.assembly :as asm]
            [esa390.object-deck :as obj]
            [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-20"} emit
  "Quelltext oder IR -> binäres Object Deck als byte[]. Siehe docs/OBJECT-DECK.md."
  ([section input] (emit section input {}))
  ([section input opts]
   (obj/raw (mapcat identity (link/deck section (asm/assemble input opts))))))


(defn ^{:static true :edit "2026-12-20"} emit!
  "Schreibt das vollständige Deck in einen binären Ausgabestrom und meldet Abschnitt, Karten- und Bytezahl. Siehe docs/OBJECT-DECK.md."
  ([path section input] (emit! path section input {}))
  ([path section input opts]
  (let [^bytes data (emit section input opts)]
    (hio/call! (fn [] (with-open [out (io/output-stream path)] (.write out data))))
    {:section section :cards (quot (alength data) 80) :bytes (alength data)})))


(defn ^{:static true :edit "2026-12-20"} -main
  "Prüft die drei Aufrufparameter und verhindert das Überschreiben des Quelltexts. Siehe docs/OBJECT-DECK.md."
  [& args]
  (when-not (= 3 (count args))
    (throw (ex-info "Aufruf: esa390.emit quelle.asm CSECT ziel.obj" {})))
  (let [[src section dest] args]
    (when (= (.getCanonicalFile (io/file src)) (.getCanonicalFile (io/file dest)))
      (throw (ex-info "Quelle und Ziel identisch" {})))
    (println (emit! dest section (hio/read-text src :encoding "UTF-8")))))
