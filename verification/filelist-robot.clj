;; See FILELIST.md for the protected key assignments.
(require '[clojure.test :as t] '[esa390.terminal-focus-test :as focus])
(assert (not (java.awt.GraphicsEnvironment/isHeadless)))
(println "Running robot-filelist on a graphical desktop with java.awt.Robot")
(binding [t/*report-counters* (ref t/*initial-report-counters*)]
  (t/test-vars [#'focus/robot-filelist])
  (let [r @t/*report-counters*]
    (prn r)
    (shutdown-agents)
    (System/exit (if (and (= 1 (:test r)) (pos? (:pass r)) (zero? (+ (:fail r) (:error r)))) 0 1))))
