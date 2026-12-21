;; cms.clj — Example of decoding the CMS-SVC parameters.
;; MAINTENANCE.md
(require '[esa390.cms :as cms] '[esa390.interpreter :as vm] '[esa390.parser :as p])


(def ^{:static true :edit "2026-12-20"} plist
  "Defines plist for example for decoding the CMS-SVC parameters."
   (concat (.getBytes "STATE   TEST    ASSEMBLEA1      " "Cp037") (repeat 8 255)))


(def ^{:static true :edit "2026-12-20"} guest
  "Defines guest for example for decoding the CMS-SVC parameters."
   (-> (vm/initial-state) cms/install
               (assoc :memory (vec (concat (repeat 256 0) plist)))
               (assoc-in [:gpr 1] 0x00000100)))


(def ^{:static true :edit "2026-12-20"} result
  "Defines result for example for decoding the CMS-SVC parameters."
   (vm/run (p/parse-source "SVC 202") {:cpu guest}))
(prn (get-in result [:last-svc :args]))
(assert (= ["STATE" "TEST" "ASSEMBLE" "A1"] (get-in result [:last-svc :args :tokens])))
