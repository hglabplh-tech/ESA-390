;; ALGOL-832.md
(require '[esa390.os-phases :as p] '[esa390.assembly :as a] '[esa390.cms.module :as m] '[clojure.string :as s])
(let [decks (zipmap (s/split-lines (slurp "guest/cmsbuild/IHIFSAIN.BIND"))
                    (rest (s/split-lines (slurp (or (System/getenv "L210_LIB") "guest/algol/IHIFSAIN.TEXT")))))]
 (doseq [[name x value] [["IHILSQ" "9" 3] ["IHILLO" "2" (Math/log 2)] ["IHILEX" "1" (Math/exp 1)]
                         ["IHILSCC" "0.5" (Math/cos 0.5)] ["IHILSCS" "0.5" (Math/sin 0.5)] ["IHILAT" "1" (Math/atan 1)]]]
   (let [source (str "TEST CSECT\n USING TEST,12\n LR 12,15\n ST 14,BACK\n LA 13,AREA\n LA 1,PARM\n L 15,PROG\n BALR 14,15\n L 14,BACK\n SR 15,15\n BR 14\nBACK DS F\nAREA DS 18F\nPROG DC V(" name ")\nPARM DC A(NUM)\nNUM DC D'" x "'\n END TEST")
         im (m/link [(m/object-file "TEST" (a/assemble source)) (decks (subs name 0 6))] 1048576)
         end (p/run im 1048576 (atom {}) println)
         actual (double (first (:fpr end)))]
     (println name actual "error" (- actual value))
     (assert (< (Math/abs (- actual (double value))) 1e-12)))))
