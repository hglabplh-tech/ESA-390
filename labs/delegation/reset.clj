(require '[esa390.es9000 :as es] '[esa390.cp :as cp] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]])
(defn denied [f pattern]
  (let [reason (try (f) nil (catch Exception e (.getMessage e)))]
    (println "Rejected" reason)
    (assert (and reason (.contains reason pattern)))))
(defn console [h token]
  (atom {:cp h :phase :running :tok token :system :cms}))
(defn issue [m text pw] (es/issue! m text (fn [f] (f (char-array pw)))))
(def old "OldTestSecret123")
(def fresh "NewTestSecret456")
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (let [t (a/login h "MAIN") m (console h t) c #(cp/command! h t %)]
       (doseq [cmd ["EXEC ADMIN CMS DEV" "EXEC ADMIN MVS MVSG MVST01 4" "EXEC ADMIN VSE VSEG VSET01 4"]]
         (assert (= 0 (:rc (c cmd)))))
       (issue m "CP MSG OPERATOR PASSWORD DEV" old)
       (issue m "CP MSG OPERATOR PASSWORD DEV" fresh)
       (let [u (console h (cp/logon! h "DEV" (char-array fresh)))
             owner (a/login h "MVSG") v (a/login h "VSEG")
             tso #(cp/tso! h "MVSG" :login nil "SYSADM" (char-array %))]
         (cp/command! h owner "IPL 250")
         (cp/tso! h "MVSG" :init owner "SYSADM" (char-array old))
         (let [key (:token (tso old))
               profile #(get-in @(:state h) [:mvs-accounts "MVSG" "SYSADM"])
               orig (dissoc (profile) :credential)]
           (denied #(issue u "RESETTSO MVSG SYSADM" fresh) "administrator")
           (let [answers (atom [old fresh])]
             (denied #(es/issue! m "RESETTSO MVSG SYSADM"
                                 (fn [f] (let [v (first @answers)] (swap! answers rest) (f (char-array v))))) "match"))
           (assert (:special orig))
           (assert (= "SYSADM" (:uid (cp/tso! h "MVSG" :context key "" nil))))
           (issue m "RESETTSO MVSG SYSADM" fresh)
           (assert (= orig (dissoc (profile) :credential)))
           (denied #(cp/tso! h "MVSG" :context key "" nil) "ended")
           (denied #(tso old) "Authentication failed")
           (assert (:token (tso fresh))))
         (cp/vse-user! h v "ADD" "DEV" (char-array old))
         (issue u "VSELOGON VSEG DEV" old)
         (issue m "RESETVSE VSEG DEV" fresh)
         (denied #(issue u "USERID" old) "sign-on")
         (issue u "LOGOFF" nil)
         (denied #(issue u "VSELOGON VSEG DEV" old) "sign-on")
         (issue u "VSELOGON VSEG DEV" fresh)
         (assert (= "VSEG/DEV" (issue u "USERID" nil)))
         (c "RACF ADDUSER VSEG/DEV")
         (c "RACF RDEFINE FACILITY ESA.CICS.REGISTER.VSEG UACC(NONE)")
         (c "RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(VSEG/DEV) ACCESS(UPDATE)")
         (c "RACF SETROPTS CLASSACT(FACILITY)"))))
   (with-open [h (cp/open! root)]
     (let [u (console h (cp/logon! h "DEV" (char-array fresh)))]
       (issue u "VSELOGON VSEG DEV" fresh)
       (assert (= "VSEG/DEV" (issue u "USERID" nil)))
       (assert (esa390.racf/require-delegation! @(:state h) "VSEG/DEV" "ESA.CICS.REGISTER.VSEG" "UPDATE"))
       (println "Password and persistence tests passed")))))
(shutdown-agents)
