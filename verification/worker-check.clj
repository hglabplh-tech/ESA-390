;; Repeat task cleanup checks from MVS-PARALLEL.md on the packaged JAR.
(require '[clojure.test :as test] '[esa390.extensions-test :as ext])
(binding [test/*report-counters* (ref test/*initial-report-counters*)]
  (dotimes [_ 100] (test/test-vars [#'ext/c-worker-bounds]))
  (let [result @test/*report-counters*]
    (prn result)
    (shutdown-agents)
    (System/exit (if (and (= 100 (:test result)) (zero? (+ (:fail result) (:error result)))) 0 1))))
