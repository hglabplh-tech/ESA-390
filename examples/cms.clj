;; cms.clj — Beispiel für Dekodierung der CMS-SVC-Parameter.
;; MAINTENANCE.md
(require '[esa390.cms :as cms] '[esa390.interpreter :as vm] '[esa390.parser :as p])


(def ^{:static true :edit "2026-12-20"} plist
  "Datenbindung plist für Beispiel für Dekodierung der CMS-SVC-Parameter."
   (concat (.getBytes "STATE   TEST    ASSEMBLEA1      " "Cp037") (repeat 8 255)))


(def ^{:static true :edit "2026-12-20"} guest
  "Datenbindung guest für Beispiel für Dekodierung der CMS-SVC-Parameter."
   (-> (vm/initial-state) cms/install
               (assoc :memory (vec (concat (repeat 256 0) plist)))
               (assoc-in [:gpr 1] 0x00000100)))


(def ^{:static true :edit "2026-12-20"} result
  "Datenbindung result für Beispiel für Dekodierung der CMS-SVC-Parameter."
   (vm/run (p/parse-source "SVC 202") {:cpu guest}))
(prn (get-in result [:last-svc :args]))
(assert (= ["STATE" "TEST" "ASSEMBLE" "A1"] (get-in result [:last-svc :args :tokens])))
