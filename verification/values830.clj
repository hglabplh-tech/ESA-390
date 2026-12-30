;; ALGOL-830.md
;; Inspect the actual work area just before the guest epilogue frees the block.
(require '[esa390.os-phases :as p] '[esa390.cc :as cc] '[esa390.interpreter :as cpu]
         '[esa390.cms.module :as m] '[clojure.java.io :as io])
(doseq [[file value] [["assign" [1 0]] ["loop" [11 55]] ["real" [0x41a00000 0]]]]
  (let [deck (m/text-file (java.nio.file.Files/readAllBytes
                           (.toPath (io/file (first *command-line-args*) (str file ".obj")))))
        runtime (slurp "guest/algol/IHIFSAIN.TEXT")
        image (m/link (m/autolink [deck] (constantly runtime)) 1048576)
        saved (atom nil)
        execute cpu/execute
        inspect (fn [s i]
                  (when (and (>= (:pc s) (get-in image [:symbols "PROGRAM"]))
                             (= [69 240 208 236] (cc/read-b s (:pc s) 4)))
                    (reset! saved (mapv #(cc/number-of (cc/read-b s (+ (cc/reg s 10) %) 4)) [24 28]))))
        end (with-redefs [cpu/execute (fn ([s i] (execute s i))
                                        ([table s i] (inspect s i) (execute table s i)))]
              (p/run image 1048576 (atom {}) println))]
    (println file @saved "RC" (cc/reg end 15))
    (assert (and (= value @saved) (zero? (cc/reg end 15))))))
