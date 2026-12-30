;; Repeat MAIN / OPERATOR startup with fresh disposable states. See WINDOWS.md.
(require '[clojure.test :as t] '[esa390.windows-test :as windows])
(binding [t/*report-counters* (ref t/*initial-report-counters*)]
  (dotimes [attempt 3]
    (println "Concurrent logon trial" (inc attempt))
    (t/test-vars [#'windows/parallel-guests]))
  (let [r @t/*report-counters*]
    (prn r)
    (shutdown-agents)
    (System/exit (if (and (= 3 (:test r)) (pos? (:pass r)) (zero? (:fail r)) (zero? (:error r))) 0 1))))
