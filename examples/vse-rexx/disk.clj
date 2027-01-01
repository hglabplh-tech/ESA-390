(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(sandbox (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN AB")
    (cp/admin! h "INSTALL VSAM MAIN 291 LAB291 4 LAB.CAT")
    (assert (try (cp/admin! h "INSTALL VSAM MAIN 191 BAD191 4 BAD.CAT") false (catch Exception _ true)))
    (let [t (a/login h "MAIN") c #(println % (cp/command! h t %))]
      (doseq [x ["QUERY DISK" "RELEASE A" "ACCESS 191 K" "GETFMADR K" "RELEASE K" "ACCESS 191 A" "GETFMADR A" "VSAM 291 LISTCAT" "VSAM 291 DEFINE LAB.TEST" "VSAM 291 LISTCAT"]] (c x))
      (cp/write-member! h t "VCRUD EXEC A" (slurp "CMS/VCRUD.EXEC"))
      (dotimes [_ 2] (let [r (cp/command! h t "VCRUD")] (println r) (assert (= ["0001FIRST" "0001SECOND"] (or (:response r) (:output r))))))))
  (with-open [h (cp/open! root)]
    (let [r (cp/command! h (a/login h "MAIN") "VSAM 291 LISTCAT")]
      (println r)
      (assert (re-find #"KSDS LAB.TEST LAB.CAT" (str r)))))))
