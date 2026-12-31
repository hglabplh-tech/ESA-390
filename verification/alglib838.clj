;; Run after installing the compiler sources in a new disposable lab.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[clojure.string :as s])
(with-open [h (cp/open! (System/getenv "LAB"))]
  (let [t (a/login h "MAIN") issue #(cp/command! h t %)
        run #(issue "EXEC ALGLIB C B")]
    (println (issue "EXECLOAD ALGLIB EXEC C"))
    (let [result (run)]
      (println (select-keys result [:rc :output]))
      (assert (zero? (:rc result))))
    (let [lib (issue "TYPE IHIFSAIN TEXT C")]
      (assert (= 37 (count (s/split-lines lib))))
      (assert (s/starts-with? lib "ESALIB1"))
      (assert (try (not= 0 (:rc (run))) (catch Exception e (s/includes? (.getMessage e) "Target exists"))))
      (assert (= lib (issue "TYPE IHIFSAIN TEXT C")))
      (spit (System/getenv "L210_LIB") lib)
      (println "36 decks verified. Duplicate build refused. Library unchanged."))))
(shutdown-agents)
