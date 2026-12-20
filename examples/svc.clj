;; svc.clj — Beispiel für SVC-Katalog und austauschbare Supervisor-Routinen.
;; MAINTENANCE.md
(require '[esa390.interpreter :as vm] '[esa390.parser :as p] '[esa390.svc :as svc])


;; Demonstration only. No WTO parameter list is decoded here.
(defn ^{:static true :edit "2026-12-20"} demo-wto
  "Veranschaulicht die Ausgabe einer Operatornachricht über einen Gastdienst."
  [cpu ir]
  (update cpu :console (fnil conj []) "WTO received"))


(def ^{:static true :edit "2026-12-20"} guest
  "Datenbindung guest für Beispiel für SVC-Katalog und austauschbare Supervisor-Routinen."
   (svc/install (vm/initial-state) 35 demo-wto))


(def ^{:static true :edit "2026-12-20"} result
  "Datenbindung result für Beispiel für SVC-Katalog und austauschbare Supervisor-Routinen."
   (vm/run (p/parse-source "SVC 35") {:cpu guest}))
(assert (= ["WTO received"] (:console result)))
(println (:last-svc result) (:console result))
