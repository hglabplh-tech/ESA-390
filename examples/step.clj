;; step.clj — Beispiel für step.
;; MAINTENANCE.md
(require '[esa390.machine :as machine])
(require '[esa390.interpreter :as vm] '[esa390.parser :as p])
(let [cpu {:memory [0x40 0x20 0x20 0x20 0x12 0x3c]
           :hercules {:modules (System/getenv "HERCULES_MODULES")}}
      result (vm/run [(p/parse-line "ED 0(4,0),4(0)")] {:cpu cpu :table {:ED machine/hercules}})]
  (prn (:memory result))
  (assert (= [64 241 242 243 18 60] (:memory result))))
(require '[esa390.machine :as machine] '[esa390.object-deck :as deck])
(let [image (deck/machine-code (map p/parse-line ["LHI 1,6" "LHI 2,7" "MSR 1,2" "ST 1,16"]))
      cpu (assoc (vm/initial-state) :memory (into image [0 0 0 0])
                 :hercules {:modules (System/getenv "HERCULES_MODULES")})
      result (machine/run-image cpu 0 16)]
  (assert (= 42 (get-in result [:gpr 1]) (get-in result [:memory 19])))
  (println "Native image result" (get-in result [:gpr 1])))
(let [cpu {:memory (into [49 50 51 0] (repeat 16 0))
           :hercules {:modules (System/getenv "HERCULES_MODULES")}}
      result (vm/run [(p/parse-line "PKA 4(0),0(3,0)")] {:cpu cpu})]
  (prn (:memory result))
  (assert (= [18 60] (take-last 2 (:memory result)))))
