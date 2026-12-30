;; ALGOL-832.md
(require '[esa390.cp-test :refer [sandbox]] '[esa390.mvs.station :as m])
(sandbox
 (fn [root]
  (let [db (m/install {:users {"OS" {:storage 1048576} "STUDENT" {:system :cms}}}
                      root ["OS" "250" "RES830" "4" "STUDENT"])
        spec (get-in db [:users "OS"])
        spool (atom [])
        r (#'m/run-job spec "JCL" (slurp (first *command-line-args*)) #(swap! spool conj (str %)) (constantly false))]
    (println r)
    (assert (some #(= "+123" (.trim %)) @spool))
    (assert (= [0 0] (mapv :rc (:steps r))))
    (assert (every? pos? (map :instructions (:steps r)))))))
(shutdown-agents)
