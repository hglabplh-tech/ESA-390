;; controls.clj — Steueranweisungen des Assemblers.
;; MAINTENANCE.md
(ns esa390.controls
  (:require [esa390.directives :as d] [clojure.string :as s]
            [esa390.relocations :as rel]))


(defn- ^{:static true :edit "2026-12-20"} number-field
  "Liest ein numerisches Steuerfeld."
  [text limit]
  (let [[_ x] (re-matches #"(?i)X'([0-9A-F]+)'" text)
        n (if x (Long/parseLong x 16) (Long/parseLong text))]
    (d/check (<= 0 n limit) "CCW-Feld außerhalb des Bereichs" text)
    n))


(defn ^{:static true :edit "2026-12-20"} ccw
  "Codiert die Felder eines Kanalbefehls."
  [st {:keys [directive args label]}]
  (d/check (= 4 (count args)) "CCW braucht vier Operanden" args)
  (d/check (nil? (:dummy st)) "CCW in DSECT nicht unterstützt" label)
  (let [[cmd address flags cnt] args
        op (number-field cmd 255) f (number-field flags 255)
        [hi lo] (rel/be 2 (number-field cnt 65535))
        fmt1 (= directive :CCW1)
        offset (:offset st)
        width (if fmt1 4 3)
        bytes (if fmt1 [op f hi lo 0 0 0 0] [op 0 0 0 f 0 hi lo])]
    (d/check (<= (+ offset 8) 0xffffff) "CCW außerhalb des Abschnitts" offset)
    (-> st (update :bytes into bytes) (update :offset + 8)
        (update :addresses conj {:offset (+ offset (if fmt1 4 1)) :expr address
                                 :width width :type :A}))))


(defn ^{:static true :edit "2026-12-20"} stack-op
  "Verarbeitet das Sichern oder Wiederherstellen von Optionen."
  [st {:keys [directive args]}]
  (reduce
   (fn [state token]
     (let [kind (keyword (s/upper-case token))
           ks ({:USING [:bases :base-domains] :PRINT [:print]} kind)
           path [:stacks kind] stack (get-in state path [])]
       (d/check ks "PUSH/POP erwartet USING oder PRINT" token)
       (if (= directive :PUSH)
         (assoc-in state path (conj stack (select-keys state ks)))
         (do (d/check (seq stack) "POP ohne PUSH" token)
             (merge (assoc-in (apply dissoc state ks) path (pop stack)) (peek stack))))))
   st args))


(defn ^{:static true :edit "2026-12-20"} print-options
  "Ändert die Druckoptionen der Assemblerliste."
  [st row]
  (-> st (assoc :print (:args row)) (update :listing conj row)))


(defn ^{:static true :edit "2026-12-20"} note
  "Erzeugt eine Assemblerdiagnose aus der Meldungsanweisung."
  [st {:keys [args] :as row}]
  (let [severity (if (and (> (count args) 1) (re-matches #"\d+" (first args)))
                   (Long/parseLong (first args)) 0)]
    (d/check (< severity 8) "MNOTE mit Fehlerstufe" args)
    (update st :listing conj row)))
