;; One assembler task must be able to work with more than 14 distinct keys
;; in a single unit of work. Check both commit and rollback.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[cics.region :as r])
(defn program [end]
  (str "FILL LHI 5,40\n ST 5,LEFT\n"
       "LOOP EXEC CICS WRITE FILE('CUSTOMER') FROM(REC) RIDFLD(REC) LENGTH(32) END-EXEC\n"
       " L 5,REC\n AHI 5,1\n ST 5,REC\n L 5,LEFT\n AHI 5,-1\n ST 5,LEFT\n CHI 5,0\n BH LOOP\n"
       end "\n EXEC CICS RETURN END-EXEC\nLEFT DS F\nREC DC CL32'0000SAMPLE'"))
(sandbox
 (fn [root]
   (with-open [host (cp/open! root)]
     (let [t (a/login host "MAIN") p (str root "/CICS.img") reg (r/disk-region host p :vse)]
       (doseq [[command expected] [[" EXEC CICS SYNCPOINT ROLLBACK END-EXEC" 0]
                                   [" EXEC CICS SYNCPOINT END-EXEC" 40]]]
         (let [image (r/build {"panel" (program command)})
               result (r/run! (assoc reg :image image) t "T001" "DEMO")]
           (println command (:rc result) (count @(:records reg)))
           (assert (zero? (:rc result)))
           (assert (= expected (count @(:records reg))))
           (assert (= expected (count @(:records (r/disk-region host p :vse)))))))))))
