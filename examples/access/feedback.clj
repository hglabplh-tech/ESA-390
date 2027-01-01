(require '[esa390.cp-test :refer [sandbox]] '[esa390.dasd :as d] '[esa390.vsam :as vs]
         '[esa390.rexx.vsamio :as vio])
(sandbox
 (fn [root]
  (let [path (str root "/lab") vars (atom {"S.1" "01hello" "S.2" "02world"}) state (atom {})]
   (d/format! path :vse "D001" 3)
   (with-open [v (d/mount path)]
    (doseq [[name org keys] [["K" :KSDS [2 0]] ["E" :ESDS [0 0]] ["R" :RRDS [0 0]]]]
      (vs/define! v {:name name :org org :keys keys :average (if (= org :RRDS) 7 4) :max 7}))
    (vs/define! v {:name "A" :org :AIX :keys [2 2] :max 7 :catalog "K"})
    (vs/define! v {:name "PATH" :org :PATH :catalog "A"})
    (let [files (into {} (for [dd ["K" "E" "R" "PATH"]] [dd {:name dd :volume v :vsam true}]))
          run (fn [expected line]
                (let [result (vio/batch files state vars (str "VSAMIO " line))]
                  (println (:rc result) line)
                  (assert (= expected (:rc result)))))]
      (doseq [[rc line] [[21 "XYZ"] [20 "READ BAD"] [22 "READ FILENAME K"]
                         [23 "READ STEM S."] [23 "READ FILENAME ABCDEFGH STEM T."] [24 "READ FILENAME K STEM S. PASSWORD TOOLONGPW"]
                         [25 "READ FILENAME E STEM S. STARTKEY 1"] [26 "READ FILENAME K STEM S. STARTREC 1"]
                         [16 "READ FILENAME K STEM S. RECORDS 10001"]
                         [4 "READ FILENAME K STEM T."] [8 "READ FILENAME Z STEM T."]
                         [0 "WRITE FILENAME K STEM S. RECORDS 2 CLOSE"]
                         [9 "WRITE FILENAME K STEM S. CLOSE"]
                         [0 "READ FILENAME K STEM T. STARTKEY X'F0' OPEN_READ"]
                         [12 "WRITE FILENAME K STEM S."]
                         [2 "READ FILENAME K STEM T. RECORDS 2 CLOSE"]
                         [3 "READ FILENAME K STEM T. STARTKEY 99"]
                         [0 "READ FILENAME PATH STEM T. STARTKEY wo CLOSE"]]]
        (run rc line))
      (assert (= "02world" (@vars "T.1")))
      (swap! vars assoc "S.1" "03world")
      (run 9 "WRITE FILENAME K STEM S. CLOSE")
      (swap! vars assoc "S.1" "03abcde123")
      (run 1 "WRITE FILENAME K STEM S. CLOSE")
      (run 0 "READ FILENAME K STEM T. RECORDS * CLOSE")
      (assert (= "03abcde" (@vars "T.3")))
      (run 0 "WRITE FILENAME E STEM S. RECORDS 0 OPEN_UPDATE")
      (run 8 "DELETE FILENAME E")
      (run 0 "DELETE FILENAME K STARTKEY 03 CLOSE")
      (run 3 "UPDATE FILENAME K STEM S. CLOSE")
      (with-redefs [vs/listcat (fn [_] (throw (java.nio.channels.OverlappingFileLockException.)))]
        (run 7 "READ FILENAME K STEM T."))))
   (with-open [v (d/mount path)]
     (assert (= :PATH (:org (first (filter #(= "PATH" (:name %)) (vs/listcat v))))))
     (with-open [h (vs/open v "K")] (assert (= 2 (count (vs/scan h)))))))))
(println :feedback-pass)
