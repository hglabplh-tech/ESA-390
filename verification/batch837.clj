;; C90-837.md — exercise the regular station drivers on scratch volumes.
(require '[esa390.batch-languages-test :as jobs] '[clojure.string :as s])
(let [deck (slurp "examples/c90-batch/CVARMVS.JCL")]
  (assert (s/includes? deck (slurp "CMS/CVAR837.C")))
  (doseq [[name driver source] [["MVS" jobs/mvs deck]
                                ["DOS/VSE" jobs/vse (slurp "examples/c90-batch/CVARVSE.JCL")]]]
    (let [result (driver source)]
      (println name (select-keys result [:rc :lines]))
      (assert (zero? (:rc result)))
      (assert (some #(= "42" (s/trim %)) (:lines result))))))
(shutdown-agents)
