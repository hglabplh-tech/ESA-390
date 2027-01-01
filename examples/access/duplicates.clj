(require '[esa390.cp-test :refer [sandbox]] '[esa390.dasd :as d] '[esa390.vsam :as vs]
         '[esa390.rexx.vsamio :as vio])
(sandbox
 (fn [root]
   (let [path (str root "/data") vars (atom {"S.1" "01AA" "S.2" "02AA"}) state (atom {})]
     (d/format! path :vse "D001" 4)
     (with-open [v (d/mount path)]
       (vs/define! v {:name "K" :org :KSDS :keys [2 0] :max 4})
       (vs/define! v {:name "A" :org :NONUNIQUE :catalog "K" :keys [2 2] :max 4})
       (vs/define! v {:name "P" :org :PATH :catalog "A"})
       (assert (= 0 (:rc (vio/batch {"K" {:volume v :name "K" :vsam true}} state vars
                                    "VSAMIO WRITE FILENAME K STEM S. RECORDS 2 CLOSE")))))
     (with-open [v (d/mount path)]
       (let [f {"P" {:volume v :name "P" :vsam true}}
             run #(let [r (vio/batch f state vars (str "VSAMIO " %))] (println % r) (:rc r))]
         (assert (= 0 (run "READ FILENAME P STEM T. STARTKEY AA")))
         (assert (= "01AA" (@vars "T.1")))
         (assert (= 0 (run "READ FILENAME P STEM T. CLOSE")))
         (assert (= "02AA" (@vars "T.1")))
         (assert (= 3 (run "DELETE FILENAME P STARTKEY AA CLOSE")))
         (assert (= 3 (run "UPDATE FILENAME P STEM S. CLOSE")))
         (assert (= 0 (run "READ FILENAME P STEM T. RECORDS * CLOSE")))
         (assert (= "2" (str (@vars "T.0")))))))))
