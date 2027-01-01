(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.es9000 :as es] '[clojure.string :as s])
(defn denied [f pattern]
  (let [reason (try (f) nil (catch Exception e (.getMessage e)))]
    (println "Rejected:" reason)
    (assert (and reason (s/includes? reason pattern)))))
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (let [main (a/login h "MAIN") c #(cp/command! h main %)
           r #(let [v (c (str "RACF " %))] (println % v) v)]
       (assert (= 0 (:rc (c "EXEC ADMIN CMS NEW1"))))
       (r "RDEFINE FACILITY ESA.LOGON UACC(NONE)")
       (denied #(r "SETROPTS CLASSACT(FACILITY)") "ICH408I")
       (r "RDELETE FACILITY ESA.LOGON")
       (doseq [line ["HELP" "ADDGROUP TEAM" "ALTGROUP TEAM OWNER(MAIN)" "ADDUSER NEW1" "CONNECT NEW1 GROUP(TEAM)"
                     "LISTUSER NEW1" "LISTGRP TEAM" "RDEFINE TCICSTRN HELO UACC(NONE)" "SETROPTS CLASSACT(TCICSTRN)"
                     "SETROPTS LIST" "PERMIT HELO CLASS(TCICSTRN) ID(TEAM) ACCESS(READ)"
                     "CHECK NEW1 TCICSTRN HELO READ" "PERMIT HELO CLASS(TCICSTRN) ID(NEW1) ACCESS(NONE)"
                     "RLIST TCICSTRN HELO AUTHUSER" "SEARCH CLASS(TCICSTRN)"]] (r line))
       (denied #(r "CHECK NEW1 TCICSTRN HELO READ") "ICH408I")
       (r "PERMIT HELO CLASS(TCICSTRN) ID(NEW1) DELETE")
       (r "CHECK NEW1 TCICSTRN HELO READ")
       (r "ALTUSER NEW1 REVOKE")
       (denied #(a/login h "NEW1") "ICH408I")
       (r "ALTUSER NEW1 RESUME")
       (let [u (a/login h "NEW1")]
         (denied #(cp/command! h u "RACF DELGROUP TEAM") "MAIN"))
       (doseq [line ["REMOVE NEW1 GROUP(TEAM)" "RALTER TCICSTRN HELO UACC(READ)" "RDELETE TCICSTRN HELO"
                     "DELUSER NEW1" "DELGROUP TEAM" "SETROPTS NOCLASSACT(TCICSTRN)"]] (r line))
       (assert (= 0 (:rc (c "EXEC ADMIN MVS MVSG MVST01 4"))))
       (let [owner (a/login h "MVSG") _ (cp/command! h owner "IPL 250")
             pw (char-array "Temporary12345") _ (cp/tso! h "MVSG" :init owner "ADMIN" pw)
             m (atom {:cp h :phase :running}) run #(es/issue! m % (fn [f] (f pw)))]
         (run "TSO MVSG ADMIN")
         (run "ALLOC TEST.DATA") (run "WRITE TEST.DATA Original")
         (r "ADDUSER MVSG/ADMIN")
         (r "ADDSD TEST.** UACC(NONE)") (r "SETROPTS CLASSACT(DATASET)")
         (denied #(run "BROWSE TEST.DATA") "ICH408I")
         (r "PERMIT TEST.** ID(MVSG/ADMIN) ACCESS(READ)")
         (assert (s/includes? (run "BROWSE TEST.DATA") "Original"))
         (denied #(run "WRITE TEST.DATA BAD") "ICH408I")
         (r "ALTDSD TEST.** UACC(READ)") (r "LISTDSD DATASET(TEST.**) ALL")
         (r "PERMIT TEST.** ID(MVSG/ADMIN) ACCESS(UPDATE)")
         (run "WRITE TEST.DATA New")
         (denied #(run "DELETE TEST.DATA") "ICH408I")
         (r "DELDSD TEST.**")
         (r "ADDSD TEST.DATA UACC(NONE)"))))
   (with-open [h (cp/open! root)]
     (let [t (a/login h "MAIN")]
       (denied #(cp/command! h t "RACF CHECK MVSG/ADMIN DATASET TEST.DATA READ") "ICH408I")))))
(println "RACF persistence passed")
(shutdown-agents)
