;; HOST-ADMIN.md — Isolated end-to-end HOST check on a temporary VM.
(require '[esa390.cp :as cp] '[esa390.lab :as lab] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]] '[clojure.java.io :as io]
         '[esa390.host-transfer :as transfer])

(sandbox
 (fn [root]
   (let [home (lab/create! (str root "/state"))
         up (io/file home "Input files") down (io/file home "Output files")
         inbox (io/file up "DEV")]
     (.mkdirs inbox)
     (.mkdirs down)
     (spit (io/file inbox "LOCAL.TXT") "private")
     (doseq [f ["ONE.EXEC" "TWO.EXEC" "ABC.DATA"]]
       (spit (io/file up f) (str "Hello " f)))
     (with-open [h (cp/open! home)]
       (cp/admin! h "CREATE USER DEV 1M")
       (cp/admin! h "INSTALL CMS DEV AB")
       (let [tok (a/login h "MAIN") c #(cp/command! h tok %)
             dev (a/login h "DEV")
             selection (atom {}) issue #(:rc (transfer/issue h dev % selection))]
         (c "CP DEFINE HOST UPLOAD SOURCES Input files")
         (c "CP DEFINE HOST DOWNLOAD EXPORT Output files")
         (c "CP SET HOST UPLOAD DEFAULT SOURCES")
         (c "CP SET HOST DOWNLOAD DEFAULT EXPORT")
         (c "CP GRANT DEV HOST UPLOAD SOURCES")
         (assert (= 0 (issue "USE UPLOAD SOURCES")))
         (c "CP REVOKE DEV HOST UPLOAD SOURCES")
         (assert (= 12 (issue "UPLOAD LOCAL TXT A TEXT LOCAL.TXT")))
         (println "Revocation invalidates a prior selection immediately")
         (c (str "WRITE BULKXFR EXEC A " (slurp "examples/host/BULKXFR.EXEC")))
         (c "REXXC BULKXFR A RXBULK")
         (c "ASSEMBLE RXBULK")
         (c "ERASE BULKXFR EXEC A")
         (c "ERASE RXBULK ASSEMBLE A")
         (doseq [arg ["UP * EXEC B TEXT" "DOWN * EXEC B TEXT" "UP * * B" "DOWN * * B"]]
           (let [result (c (str "RUN RXBULK " arg))]
             (println arg (:response result))
             (assert (= 0 (:rc result)))))
         (doseq [f ["ONE.EXEC" "TWO.EXEC" "ABC.DATA"]]
           (assert (= (slurp (io/file up f)) (slurp (io/file down f)))))
         (spit (io/file up "ONE.EXEC") "changed source")
         (spit (io/file down "ONE.EXEC") "protected download")
         (doseq [arg ["UP * EXEC B TEXT" "DOWN * EXEC B TEXT"]]
           (let [result (c (str "RUN RXBULK " arg))]
             (assert (some #{"Transferred 0 Skipped 2 Errors 0"} (:response result)))))
         (assert (= "Hello ONE.EXEC" (c "TYPE ONE EXEC B")))
         (assert (= "protected download" (slurp (io/file down "ONE.EXEC"))))
         (println "Compiled bulk transfer and overwrite protection passed"))))))
