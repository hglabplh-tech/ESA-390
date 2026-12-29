;; Exercise the two examples in MACRO-828.md from the release directory.
(require '[clojure.string :as s] '[esa390.assembly :as asm] '[esa390.macros :as macros]
         '[esa390.cards :as cards])
(let [[program loop-body] (map second (re-seq #"(?s)```asm\n(.*?)```" (slurp "MACRO-828.md")))
      report (atom nil)
      image (asm/assemble program {:source-format :fixed :on-expansion #(reset! report %)})
      emitted (s/replace (:source @report) #" +" " ")]
  (assert (= :DEMO (:section image)))
  (assert (= 2 (:invocations @report)))
  (assert (= ["DEMO CSECT" "FIRST DC H'7'" "SECOND DC F'12'" "END"] (mapv s/trim (s/split-lines emitted))))
  (assert (= ["DC H'1'" "DC H'2'" "DC H'3'"]
             (mapv s/trim (s/split-lines (macros/expand (cards/preprocess loop-body :fixed) {})))))
  (println "Both fixed-card guide examples passed"))
