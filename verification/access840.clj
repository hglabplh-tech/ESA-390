;; Additional catalog and concurrency checks for the packaged JAR.
(require '[esa390.cp-test :refer [sandbox]] '[esa390.dasd :as d]
         '[esa390.vsam :as vs] '[esa390.rexx.vsamio :as vio]
         '[esa390.cp :as cp] '[cics.region :as region])
(sandbox
 (fn [root]
   (let [path (str root "/data")]
     (d/format! path :vse "D001" 4)
     (with-open [v (d/mount path)]
       (doseq [cmd ["DEFINE CLUSTER (NAME(DEMO.K) INDEXED KEYS(2 0) RECORDSIZE(4 4))"
                    "DEFINE AIX (NAME(DEMO.A) RELATE(DEMO.K) KEYS(2 2) NONUNIQUEKEY)"
                    "DEFINE PATH (NAME(DEMO.P) PATHENTRY(DEMO.A))"
                    "BLDINDEX INDATASET(DEMO.K) OUTDATASET(DEMO.A)"]]
         (println (vs/catalog-command {:system :vse :volumes {"D001" v}} {} cmd)))
       (let [f {"K" {:volume v :name "DEMO.K" :vsam true}}
             vars (atom {"S.1" "01AA" "S.2" "01BB"})]
         (assert (= 9 (:rc (vio/batch f (atom {}) vars "VSAMIO WRITE FILENAME K STEM S. RECORDS 2 PROCESSED N CLOSE"))))
         (assert (= "1" (str (@vars "N"))))
         (assert (= 12 (:rc (vio/batch (assoc-in f ["K" :status] "SHR") (atom {}) vars "VSAMIO DELETE FILENAME K STARTKEY 01")))))))
   (with-open [h (cp/open! root)]
     (let [r (region/disk-region h (str root "/cics.img") :vse)
           call (fn [op vars] (region/vsam-request r "MAIN" (atom {}) (atom vars)
                                {:op op "FILENAME" "CUSTOMER" "STEM" "S." "OPEN_WRITE" true "CLOSE" true}))]
       (.lock (:lock r))
       (try (assert (= 7 (:rc (deref (future (call "READ" {})) 5000 nil))))
            (finally (.unlock (:lock r))))
       (assert (= 0 (:rc (call "WRITE" {"S.1" "0001ONE"}))))
       (assert (= 9 (:rc (call "WRITE" {"S.1" "0001TWO"}))))
       (assert (= 0 (:rc (call "UPDATE" {"S.1" "0001NEXT"}))))
       (let [v (atom {})]
         (assert (= 0 (:rc (region/vsam-request r "MAIN" (atom {}) v {:op "READ" "FILENAME" "CUSTOMER" "STEM" "S."}))))
         (assert (= "0001NEXT" (clojure.string/trim (@v "S.1")))))
       (assert (= 0 (:rc (region/vsam-request r "MAIN" (atom {}) (atom {}) {:op "DELETE" "FILENAME" "CUSTOMER" "STARTKEY" "0001"}))))))))
(println :access840-passed)
(shutdown-agents)
