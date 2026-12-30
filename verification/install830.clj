;; ALGOL-830.md
(require '[esa390.cp :as cp] '[esa390.lab :as lab] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]] '[clojure.java.io :as io]
         '[esa390.host-transfer :as x])
(sandbox
 (fn [root]
  (let [home (lab/create! (str root "/state")) up (io/file home "stage")]
   (.mkdirs up)
   (doseq [f (.listFiles (io/file "guest/algol"))]
     (io/copy f (io/file up (.getName f))))
   (with-open [h (cp/open! home)]
     (cp/admin! h "CREATE USER MTEST 1M")
     (cp/admin! h "INSTALL MVS MTEST 250 RES830 4 MAIN")
     (let [t (a/login h "MAIN") m (a/login h "MTEST")
           cmd #(cp/command! h t %) os #(cp/command! h m %)
           selection (atom {}) issue #(x/issue h t % selection)]
       (cmd "CP DEFINE HOST UPLOAD STAGE stage")
       (doseq [line ["USE UPLOAD STAGE" "UPLOAD ALGINST EXEC A TEXT ALGINST.EXEC"
                     "UPLOAD ALGLOOP JCL C TEXT ALGLOOP.JCL"]]
         (let [r (issue line)] (println line r) (assert (= 0 (:rc r)))))
       (let [r (cmd "EXEC ALGINST STAGE")] (println r) (assert (= 0 (:rc r))))
       (println (os "IPL 250"))
       (let [job (cmd "SUBMIT ALGLOOP JCL C TO MTEST")]
         (println job)
         (loop [left 900]
           (let [r (os (str "D JOB " (:id job)))]
             (if (:active r)
               (do (assert (pos? left)) (Thread/sleep 100) (recur (dec left)))
               (do (println (dissoc r :output))
                   (assert (= [0 0] (mapv :rc (:steps r))))))))))))))
(shutdown-agents)
