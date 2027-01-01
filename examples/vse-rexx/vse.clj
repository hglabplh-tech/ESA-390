(require '[esa390.batch-languages-test :as jobs] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(let [r (jobs/vse (slurp "VSE/VSECRUD.JCL"))]
 (println (:lines r))
 (assert (and (= 0 (:rc r)) (every? (set (:lines r)) ["HELLO VSE" "0001FIRST" "0001SECOND"]))))
(sandbox (fn [root]
 (with-open [h (cp/open! root)]
  (cp/admin! h "INSTALL CMS MAIN AB")
  (cp/admin! h "CREATE USER VSE 1M")
  (cp/admin! h "INSTALL VSE VSE 150 VSE001 8 MAIN")
  (let [t (a/login h "MAIN")]
   (cp/write-member! h t "RXHELLO EXEC A" (slurp "CMS/RXHELLO.EXEC"))
   (cp/write-member! h t "RXHELLO JCL A" (slurp "VSE/RXHELLO.JCL"))
   (println (cp/command! h t "SUBMIT RXHELLO JCL A TO VSE"))
   (println (cp/command! h t "RECEIVE VSE"))
   (let [v (a/login h "VSE") r (cp/command! h v "REXX RXHELLO Harry")]
    (println r)
    (assert (= ["HELLO Harry"] (:output r))))))))
(let [r (jobs/vse (slurp "VSE/RXSEQ.JCL"))]
 (println (:lines r))
 (assert (some #{"FIRST"} (:lines r))))
