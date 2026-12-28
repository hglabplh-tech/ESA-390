;; Standalone five-window test. See WINDOWS.md.
(require '[clojure.test :as t] '[esa390.terminal-focus-test :as focus])
(assert (not (java.awt.GraphicsEnvironment/isHeadless)))
(println "Running five-foreground-windows on a graphical desktop with java.awt.Robot")
(binding [t/*report-counters* (ref t/*initial-report-counters*)]
  (t/test-vars [#'focus/five-foreground-windows])
  (let [r @t/*report-counters*]
    (prn r)
    (shutdown-agents)
    (System/exit (if (and (= 1 (:test r)) (pos? (:pass r)) (zero? (+ (:fail r) (:error r)))) 0 1))))
