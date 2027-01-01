(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (let [t (a/login h "MAIN") c #(cp/command! h t %)
           run (fn [line rc] (let [r (c line)] (println line r) (assert (= rc (:rc r)))))]
       (run "EXEC ADMIN CMS NEW1" 0)
       (run "EXEC ADMIN CMS NEW1" 8)
       (assert (= 12 (:rc (cp/command! h (a/login h "NEW1") "EXEC ADMIN CMS REJECT"))))
       (doseq [[name ft] [["HIUSER" "C"] ["HELLOM" "JCL"] ["HELLOV" "JCL"]]]
         (cp/write-member! h t (str name " " ft " A") (slurp (str "labs/844/admin/" name "." ft))))
       (doseq [[os g id job] [["MVS" "NEW2" "NEWS02" "HELLOM"] ["VSE" "NEW3" "NEWS03" "HELLOV"]]]
         (run (str "EXEC ADMIN " os " " g " " id " 8") 0)
         (c (str "MSG OPERATOR INSTALL CICS " g))
         (when (= os "MVS") (cp/command! h (a/login h g) "IPL 250"))
         (let [r (c (str "SUBMIT " job " JCL A TO " g))
               end (if (= os "VSE") r
                     (loop [i 1000]
                       (let [s (c (str "RECEIVE MVS " g " " (:id r)))]
                         (if (and (pos? i) (:active s)) (do (Thread/sleep 20) (recur (dec i))) s))))]
           (println end) (assert (= 0 (:rc end))))
         (run (str "EXEC CICSREG " g " HELO MISSING") 8)
         (run (str "EXEC CICSREG " g " HELO HIUSER") 0)
         (run (str "EXEC CICSREG " g " HELO HIUSER") 8)
         (when (= os "MVS")
           (c "RACF RDEFINE TCICSTRN HELO UACC(NONE)")
           (c "RACF SETROPTS CLASSACT(TCICSTRN)"))
         (c "RACF PERMIT HELO CLASS(TCICSTRN) ID(MAIN) ACCESS(NONE)")
         (assert (try (c (str "CICS START HELO TO " g)) false
                      (catch Exception e (.contains (.getMessage e) "ICH408I"))))
         (println g "transaction denied")
         (c "RACF PERMIT HELO CLASS(TCICSTRN) ID(MAIN) ACCESS(READ)")
         (let [out (c (str "CICS START HELO TO " g))]
           (println out) (assert (= "HELLO VM" (first (:output out))))))))))
(shutdown-agents)
