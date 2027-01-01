(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (doseq [id ["HGLABPLH" "ABBY" "S48DEV" "TOLL"]] (cp/admin! h (str "CREATE USER " id " 1M")) (cp/admin! h (str "INSTALL CMS " id " AB")))
     (cp/admin! h "CREATE USER OTHER 1M")
     (cp/admin! h "INSTALL CMS OTHER AB")
     (doseq [uid ["MAIN" "HGLABPLH" "ABBY" "S48DEV" "TOLL" "OTHER"]]
       (let [t (a/login h uid)]
         (cp/write-member! h t "GUESTDB EXEC A" (slurp "labs/845/mariadb/GUESTDB.EXEC"))
         (let [r (cp/command! h t "EXEC GUESTDB")]
           (println uid (:rc r) (:output r))
           (if (not= uid "OTHER")
             (assert (and (zero? (:rc r)) (= ["BEFORE 42" "AFTER 57" "RESTORED 42"] (:output r))))
             (assert (= 8 (:rc r))))))))))
(shutdown-agents)
