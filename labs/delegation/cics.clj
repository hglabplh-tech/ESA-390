(require '[esa390.es9000 :as es] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (let [t (a/login h "MAIN") c #(cp/command! h t %)
           run (fn [line rc] (let [r (c line)] (println line r) (assert (= rc (:rc r)))))]
       (run "EXEC ADMIN CMS NEW1" 0)
       (run "EXEC ADMIN CMS NEW1" 8)
       (c "RACF ADDUSER NEW1")
       (c "RACF SETROPTS CLASSACT(FACILITY)")
       (doseq [[name ft] [["HIUSER" "C"] ["HELLOM" "JCL"] ["HELLOV" "JCL"]]]
         (cp/write-member! h t (str name " " ft " A") (slurp (str "labs/844/admin/" name "." ft))))
       (let [cms (a/login h "NEW1")] (doseq [[os g id job] [["MVS" "NEW2" "NEWS02" "HELLOM"] ["VSE" "NEW3" "NEWS03" "HELLOV"]]]
         (run (str "EXEC ADMIN " os " " g " " id " 8") 0)
         (c (str "MSG OPERATOR INSTALL CICS " g))
         (let [owner (a/login h g)]
         (when (= os "MVS") (cp/command! h owner "IPL 250"))
         (let [r (c (str "SUBMIT " job " JCL A TO " g))
               end (if (= os "VSE") r
                     (loop [i 1000]
                       (let [s (c (str "RECEIVE MVS " g " " (:id r)))]
                         (if (and (pos? i) (:active s)) (do (Thread/sleep 20) (recur (dec i))) s))))]
           (println end) (assert (= 0 (:rc end))))
         (run (str "EXEC CICSREG " g " HELO MISSING") 8)
         (run (str "EXEC CICSREG " g " HELO HIUSER") 0)
         (run (str "EXEC CICSREG " g " HELO HIUSER") 8)
         (let [pw (char-array "Temporary12345")
               m (atom {:cp h :phase :running :tok cms :system :cms})
               issue #(es/issue! m % (fn [f] (f pw)))
               profile (str "ESA.CICS.REGISTER." g)
               permit (fn [id level] (c (str "RACF PERMIT " profile " CLASS(FACILITY) ID(" id ") ACCESS(" level ")")))
               local (str g "/DEV")
               denied (fn [line] (assert (try (issue line) false (catch Exception e (println (.getMessage e)) true))))
               register #(cp/command! h cms (str "EXEC CICSREG " g " GUES HIUSER"))]
           (assert (= 8 (:rc (register))))
           (c (str "RACF RDEFINE FACILITY " profile " UACC(NONE)"))
           (permit "NEW1" "UPDATE")
           (assert (= 0 (:rc (register))))
           (if (= os "MVS")
             (do (cp/tso! h g :init owner "DEV" pw)
                 (swap! m dissoc :tok :system)
                 (issue (str "TSO " g " DEV")))
             (do (es/issue! (atom {:cp h :tok owner :system :vse}) "VSEUSER ADD DEV" (fn [f] (f pw)))
                 (issue (str "VSELOGON " g " DEV"))))
           (c (str "RACF ADDUSER " local))
           (denied "CICSREG LOC1 HIUSER")
           (permit local "UPDATE")
           (c "RACF RDEFINE TCICSTRN CEDA UACC(NONE)")
           (c "RACF SETROPTS CLASSACT(TCICSTRN)")
           (denied "CICSREG LOC1 HIUSER")
           (c "RACF RDELETE TCICSTRN CEDA")
           (println (issue "CICSREG LOC1 HIUSER"))
           (assert (= "HIUSER" (get-in @(:state h) [:users g :cics :transactions "LOC1"])))
           (permit local "NONE")
           (denied "CICSREG LOC2 HIUSER")
           (when (= os "VSE")
             (cp/vse-user! h owner "REVOKE" "DEV" nil)
             (denied "USERID"))
           (issue "LOGOFF")
           (when (= os "VSE") (c "RACF ADDUSER NEW3") (c "RACF PERMIT HELO CLASS(TCICSTRN) ID(NEW3) ACCESS(READ)"))
           (assert (:module (cp/cics-directory! h owner "START" "HELO" nil)))))
         (when (= os "MVS")
           (c "RACF RDEFINE TCICSTRN HELO UACC(NONE)")
           (c "RACF SETROPTS CLASSACT(TCICSTRN)"))
         (c "RACF PERMIT HELO CLASS(TCICSTRN) ID(MAIN) ACCESS(NONE)")
         (assert (try (c (str "CICS START HELO TO " g)) false
                      (catch Exception e (.contains (.getMessage e) "ICH408I"))))
         (println g "transaction denied")
         (c "RACF PERMIT HELO CLASS(TCICSTRN) ID(MAIN) ACCESS(READ)")
         (let [out (c (str "CICS START HELO TO " g))]
           (println out) (assert (= "HELLO VM" (first (:output out)))))))))))
(shutdown-agents)
