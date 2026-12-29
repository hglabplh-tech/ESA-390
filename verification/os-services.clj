;; OS-829.md — additional monitor integration checks, run with the packaged JAR.
(require '[esa390.mvs.supervisor :as sup] '[esa390.assembly :as asm])
(let [out (atom []) dd (atom {})
      execute (fn [body]
                (:rc (sup/execute (str "MAIN CSECT\n USING MAIN,12\n" body "\n END") 65536
                                  #(swap! out conj %) (constantly false) {:os-dd dd})))]
  (assert (= 7 (execute " SPIE TRAP,((1,15))\n DR 2,4\n SVC 3\nTRAP LA 15,7\n SVC 3")))
  (assert (= 4 (execute " LOAD EP=ABSENT\n SVC 3")))
  (assert (= 8 (execute " DELETE EP=ABSENT\n SVC 3")))
  (assert (= 8 (execute " FREEMAIN R,A=(1),LV=128\n SVC 3")))
  (assert (= 4 (execute " GETMAIN R,LV=65536\n SVC 3")))
  (assert (= 0 (execute " OPEN (D,INPUT)\n GET D,BUF\n LA 15,8\n SVC 3\nEOF WTO 'END OF INPUT'\n SVC 3\nD DCB DDNAME=IN,LRECL=80,EODAD=EOF\nBUF DS CL80")))
  (assert (= ["END OF INPUT"] @out))
  (assert (try (asm/assemble " WTO 'OFF'" {:os-macros false}) false (catch Exception _ true)))
  (println "SPIE transfer, missing LOAD/DELETE, storage errors, EODAD and fallback disable passed"))
