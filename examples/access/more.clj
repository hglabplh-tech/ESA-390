(require '[esa390.cp-test :refer [sandbox]] '[esa390.dasd :as d] '[esa390.vsam :as vs]
         '[esa390.rexx.vsamio :as vio])
(sandbox
 (fn [root]
  (let [path (str root "/org") vars (atom {"S.1" "C12Alpha" "S.2" "A34Bravo"}) st (atom {})]
   (d/format! path :vse "D001" 4)
   (with-open [v (d/mount path)]
    (vs/define! v {:name "E" :org :ESDS :average 5 :max 40})
    (vs/define! v {:name "R" :org :RRDS :max 8})
    (vs/define! v {:name "VR" :org :VRRDS :average 5 :max 40})
    (vs/define! v {:name "LONG" :org :KSDS :keys [255 1] :average 260 :max 500})
    (vs/define! v {:name "A" :org :AIX :keys [2 1] :max 40 :catalog "E"})
    (vs/define! v {:name "P" :org :PATH :catalog "A"})
    (let [files (into {} (for [dd ["E" "R" "VR" "P" "LONG"]] [dd {:name dd :volume v :vsam true}]))
          run (fn [expected line]
                (let [r (vio/batch files st vars (str "VSAMIO " line))]
                  (println (:rc r) line)
                  (assert (= expected (:rc r)))))]
      (run 0 "WRITE FILENAME E STEM S. RECORDS 2 CLOSE")
      (run 0 "READ FILENAME P STARTKEY 34 STEM T. FILETYPE TYPE CLOSE")
      (assert (= ["ESDP" "A34Bravo"] (mapv @vars ["TYPE" "T.1"])))
      (swap! vars assoc "S.1" "B34Bravo")
      (run 0 "UPDATE FILENAME P STEM S. CLOSE")
      (run 0 "READ FILENAME E STARTREC 2 STEM T. CLOSE")
      (assert (= "B34Bravo" (@vars "T.1")))
      (run 0 "READ FILENAME E RECORDS 0 OPEN_READ STEM T.")
      (run 0 "READ FILENAME E STEM T.")
      (assert (= "C12Alpha" (@vars "T.1")))
      (run 0 "READ FILENAME E STEM T. CLOSE")
      (assert (= "B34Bravo" (@vars "T.1")))
      (doseq [dd ["R" "VR"]]
        (swap! vars assoc "S.1" " 0000000009 ABCDEFGH")
        (run 0 (str "WRITE FILENAME " dd " STEM S. CLOSE"))
        (swap! vars assoc "S.1" " 0000000009 XYZ")
        (run 0 (str "UPDATE FILENAME " dd " STEM S. CLOSE"))
        (run 0 (str "READ FILENAME " dd " STEM T. STARTREC 9 CLOSE"))
        (assert (= (str " 0000000009 " (if (= "R" dd) "XYZDEFGH" "XYZ")) (@vars "T.1")))
        (run 0 (str "DELETE FILENAME " dd " STARTREC 9 CLOSE")))
      (let [key (apply str (repeat 255 "X"))]
        (swap! vars assoc "S.1" (str "A" key "TEST"))
        (run 0 "WRITE FILENAME LONG STEM S. CLOSE")
        (run 0 "READ FILENAME LONG STARTKEY X STEM T. KEYLEN N KEYPOS P CLOSE")
        (assert (= [(@vars "S.1") "255" "1"] (mapv @vars ["T.1" "N" "P"]))))
      (assert (try (vs/delete! v "E") false (catch Exception _ true)))
      (run 0 "WRITE FILENAME E STEM S. RECORDS 0 OPEN_WRITE CLOSE")
      (run 4 "READ FILENAME E STEM T."))))))
(println :more-pass)
