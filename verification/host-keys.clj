;; Repeat XEDIT and FILELIST checks in disposable labs. See HOST-ADMIN.md.
(require '[clojure.test :as t] '[esa390.windows-test :as windows]
         '[esa390.terminal-focus-test :as term] '[esa390.keyboard-test :as kb]
         '[esa390.xedit-test :as editor])
(assert (not (java.awt.GraphicsEnvironment/isHeadless)))
(binding [t/*report-counters* (ref t/*initial-report-counters*)]
  (doseq [test [#'kb/keyboard #'editor/cms-xedit #'editor/panel-scrolling
                #'editor/records-and-prefix #'editor/record-options
                #'term/insert-overwrite #'term/prefix-toggle #'term/caps-and-footer
                #'term/numbered-pages #'windows/filelist-grid #'windows/filelist-grid
                #'term/robot-filelist #'term/robot-filelist]]
    (println "Testing" test)
    (t/test-vars [test]))
  (let [r @t/*report-counters*]
    (prn r)
    (shutdown-agents)
    (System/exit (if (and (= 13 (:test r)) (zero? (+ (:fail r) (:error r)))) 0 1))))
