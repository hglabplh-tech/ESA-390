;; svc.clj — Example of SVC catalogue and interchangeable supervisor routines.
;; MAINTENANCE.md
(require '[esa390.interpreter :as vm] '[esa390.parser :as p] '[esa390.svc :as svc])


;; No WTO parameter list is decoded here.
(defn ^{:static true :edit "2026-12-20"} demo-wto
  "Shows the output of an operator message via a guest service."
  [cpu ir]
  (update cpu :console (fnil conj []) "WTO received"))


(def ^{:static true :edit "2026-12-20"} guest
  "Defines guest for example for SVC catalogue and interchangeable supervisor routines."
   (svc/install (vm/initial-state) 35 demo-wto))


(def ^{:static true :edit "2026-12-20"} result
  "Defines result for example for SVC catalogue and interchangeable supervisor routines."
   (vm/run (p/parse-source "SVC 35") {:cpu guest}))
(assert (= ["WTO received"] (:console result)))
(println (:last-svc result) (:console result))
