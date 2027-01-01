(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[cics.session :as cs] '[cics.region :as region])
(sandbox (fn [root]
 (with-open [h (cp/open! root)]
  (doseq [cmd ["INSTALL CMS MAIN AB" "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN" "INSTALL CICS VSE"]]
    (cp/admin! h cmd))
  (let [t (a/login h "MAIN") m (atom {:cp h :tok (a/login h "VSE") :uid "VSE" :system :vse :dir root})]
   (println (cs/enter! m nil nil) (cs/command! m "ICVA LAB1"))
   (cp/write-member! h t "CROSS EXEC A" (slurp "CMS/CROSS.EXEC"))
   (let [res (cp/command! h t "CROSS")]
     (println res)
     (assert (clojure.string/includes? (str res) "0001HELLO")))
   (cp/write-member! h t "CROSSV JCL A" (slurp "VSE/CROSSV.JCL"))
   (cp/write-member! h t "CROSSV EXEC A" (slurp "CMS/CROSSV.EXEC"))
   (println (cp/command! h t "SUBMIT CROSSV JCL A TO VSE"))
   (let [spool (cp/command! h t "RECEIVE VSE")]
     (println spool)
     (assert (clojure.string/includes? (str spool) "0001HELLO")))
   (assert (= 12 (:rc (region/vsam-request (get-in @m [:regions "VSE"]) "TELLER" (atom {}) (atom {}) {:op "DELETE" "FILENAME" "CUSTOMER"}))))
   (println (cs/command! m "ICVP LAB1"))
   (let [restored (region/disk-region h (str (clojure.java.io/file root "VSE-CICS.img")) :vse) v (atom {})]
     (assert (= 0 (:rc (region/vsam-request restored "MAIN" (atom {}) v {:op "READ" "FILENAME" "CUSTOMER" "STEM" "X." "STARTKEY" "0001"}))))
     (assert (= "0001HELLO" (clojure.string/trim (@v "X.1")))))
   (assert (= 8 (:rc (cp/command! h t "CROSS"))))))))
