;; RELEASE-0.65.0.md — Tests for durable terminal profiles, TSO IPC, DIAG and DOS VSAM.
(ns esa390.release65-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.lab :as lab] [esa390.accounts :as accounts]
            [esa390.cp-test :refer [sandbox]] [esa390.mvs.ispf :as ispf]
            [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as t]
            [esa390.dasd :as d] [esa390.vsam :as vs]))


(deftest ^{:doc "PF profiles survive ring changes, relogon and CP restart and remain independent for each user and application."} persistent-pf
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/profiles"))]
       (with-open [h (cp/open! home)]
         (let [tok (accounts/login h "MAIN") c #(cp/command! h tok %) x #(cp/xedit! h tok % nil)
               pf #(get-in @(:live h) [tok :editor :settings :pf])]
           (c "WRITE PFTEST DATA A Hello")
           (cp/interactive! h tok "FILELIST PFTEST DATA A")
           (is (= 0 (:rc (x "SET 'PF7' TYPE"))))
           (is (= 0 (:rc (x "SET PF 5 XEDIT"))))
           (is (= 0 (:rc (x "SET PF24 OFF"))))
           (is (= 0 (:rc (cp/editor-key! h tok 5))))
           (is (= "BACKWARD" (get (pf) 7)))
           (is (= 0 (:rc (x "SET PF9 MSG custom"))))
           (is (= 0 (:rc (x "SET 'PF7' TOP"))))
           (is (= 0 (:rc (x "SET F6 OFF"))))
           (is (pos? (:rc (x "SET PF25 bad"))))
           (is (= 0 (:rc (x "QUIT"))))
           (is (= "TYPE" (get (pf) 7)))
           (is (= 0 (:rc (x "QUIT"))))
           (c "XEDIT PFTEST DATA A")
           (is (= "MSG custom" (get (pf) 9)))
           (is (nil? (get (pf) 6)))
           (is (= "TOP" (get (pf) 7)))
           (is (= 0 (:rc (x "QUIT"))))
           (c "LOGOFF"))
         (let [tok (accounts/login h "MAIN")]
           (cp/interactive! h tok "FILELIST PFTEST DATA A")
           (is (= "TYPE" (get-in @(:live h) [tok :editor :settings :pf 7])))
           (cp/command! h tok "LOGOFF"))
         (cp/admin! h "CREATE USER OTHER 64K")
         (cp/admin! h "INSTALL CMS OTHER AB")
         (let [tok (accounts/login h "OTHER")]
           (cp/interactive! h tok "FILELIST *")
           (is (= "BACKWARD" (get-in @(:live h) [tok :editor :settings :pf 7])))
           (cp/xedit! h tok "QUIT" nil)
           (cp/command! h tok "XEDIT OTHER DATA A")
           (is (= "BACKWARD" (get-in @(:live h) [tok :editor :settings :pf 7])))))
       (with-open [h (cp/open! home)]
         (let [tok (accounts/login h "MAIN")]
           (cp/interactive! h tok "FILELIST PFTEST DATA A")
           (is (= "TYPE" (get-in @(:live h) [tok :editor :settings :pf 7])))
           (is (s/includes? (last (t/display (cp/screen h tok))) "7=TYPE"))
           (cp/xedit! h tok "QUIT" nil)
           (cp/command! h tok "XEDIT PFTEST DATA A")
           (is (= "MSG custom" (get-in @(:live h) [tok :editor :settings :pf 9])))
           (is (= "TOP" (get-in @(:live h) [tok :editor :settings :pf 7])))
           (is (nil? (get-in @(:live h) [tok :editor :settings :pf 6])))))))))


(deftest ^{:doc "Authenticated TSO and batch jobs really share named IPC; private TSO data access stays live while a peer waits."} tso-ipc
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/tsoipc"))
           pw (char-array "temporary-passphrase")]
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER MVSG 1M")
         (cp/admin! h "INSTALL MVS MVSG 250 MVS001 4 MAIN")
         (let [owner (accounts/login h "MVSG") main (accounts/login h "MAIN")
               mvs #(cp/command! h owner %) cms #(cp/command! h main %)
               call (fn [token line] (ispf/command! #(cp/tso! h "MVSG" :context token "" nil)
                                                       #(cp/tso! h "MVSG" :command token % nil)
                                                       #(cp/tso! h "MVSG" :spool token % nil) line))
               prepare (fn [token base path]
                         (call token (str "ALLOC " base ".C"))
                         (doseq [[i line] (map-indexed vector (s/split-lines (slurp path)))]
                           (call token (str (if (zero? i) "WRITE " "APPEND ") base ".C " line)))
                         (call token (str "CC " base ".C " base ".ASM")))
               poll (fn [id] (loop [left 1000]
                               (let [job (mvs (str "D JOB " id))]
                                 (if (and (:active job) (pos? left))
                                   (do (Thread/sleep 20) (recur (dec left))) job))))]
           (mvs "IPL 250")
           (cp/tso! h "MVSG" :init owner "ADMIN" pw)
           (let [a (:token (cp/tso! h "MVSG" :login nil "ADMIN" pw))
                 _ (cp/tso! h "MVSG" :command a "ADDUSER DEV" pw)
                 b (:token (cp/tso! h "MVSG" :login nil "DEV" pw))]
             (prepare a "SERVER" "MVS/NIPCSRV.C")
             (prepare b "CLIENT" "MVS/NIPCCLI.C")
             (let [server (future (call a "CRUN SERVER.ASM"))]
               (try
                 (Thread/sleep 150)
                 (is (not (realized? server)))
                 (let [job (cms "SUBMIT NIPCCLI JCL A TO MVSG")]
                   (is (= 0 (:rc (poll (:id job))))))
                 (let [r (deref server 20000 :timeout)]
                   (is (= 0 (:rc r)) (str r))
                   (is (some #{"NAMED IPC SERVER OK"} (:output r))))
                 (finally (future-cancel server))))
             (let [server (future (call a "CRUN SERVER.ASM"))
                   client (future (call b "CRUN CLIENT.ASM"))]
               (try
                 (is (= 0 (:rc (deref client 20000 :timeout))))
                 (is (= 0 (:rc (deref server 20000 :timeout))))
                 (is (s/includes? (call b "LISTDS") "CLIENT.C"))
                 (is (not (s/includes? (call b "LISTDS") "SERVER.C")))
                 (finally (future-cancel server) (future-cancel client))))
             (call a "ALLOC KEEP.C")
             (call a "WRITE KEEP.C int main(void){return mvs_mq_named_create(\"RESET.QUEUE\",1,4)<0;}")
             (call a "CC KEEP.C KEEP.ASM")
             (is (= 0 (:rc (call a "CRUN KEEP.ASM"))))
             (call b "ALLOC WAIT.C")
             (call b "WRITE WAIT.C int main(void){int q=mvs_mq_named_open(\"RESET.QUEUE\"); int v;")
             (call b "APPEND WAIT.C if(q<0)return 9;return mvs_mq_receive(q,&v,4,0);}")
             (call b "CC WAIT.C WAIT.ASM")
             (let [waiting (future (try (call b "CRUN WAIT.ASM") (catch Exception _ :cancelled)))]
               (try
                 (Thread/sleep 150)
                 (is (not (realized? waiting)))
                 (cp/tso! h "MVSG" :logout b "" nil)
                 (is (not= :timeout (deref waiting 5000 :timeout)))
                 (finally (future-cancel waiting))))
             (is (= :stopped (mvs "Z EOD")))
             (is (thrown? Exception (call a "LISTDS")))
             (mvs "IPL 250")
             (let [again (:token (cp/tso! h "MVSG" :login nil "ADMIN" pw))]
               (call again "ALLOC RESET.C")
               (call again "WRITE RESET.C int main(void){return mvs_mq_named_open(\"RESET.QUEUE\")!=-2;}")
               (call again "CC RESET.C RESET.ASM")
               (is (= 0 (:rc (call again "CRUN RESET.ASM"))))))))))))


(deftest ^{:doc "Exercise every REXX/VM DIAG code and every reader subfunction with positive, negative and authorization cases."} diag-all
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/diagnostics"))]
       (with-open [h (cp/open! home)]
         (let [tok (accounts/login h "MAIN") cmd #(cp/command! h tok %)
               rx (fn [expr] (cmd (str "WRITE VERIFY EXEC A /* REXX */\nsay " expr))
                    (first (:output (cmd "EXEC VERIFY"))))]
           (is (= "00 08 0C 14 24 5C 60 64 8C A0 BC C8 CC F8 210 218 270" (rx "diag('CODES')")))
           (is (= "40 32 64 13 13 6 8 4 277" (rx "length(diag(0)) length(diag('C')) length(diag(270)) length(diag(24,-1)) length(diag(210,191)) length(diag('8C')) length(diag(218)) length(diag(60)) length(diag('A0'))")))
           (is (= "MAIN" (rx "diag(8,'QUERY USERID')")))
           (is (= "DEDEU" (rx "diag('C8','DEDEU')")))
           (is (= "DEDEU" (cmd "QUERY LANGUAGE")))
           (cmd "SET EMSG TEXT")
           (is (= "text" (rx "diag('5C','ABCtext',3)")))
           (cmd "WRITE SAMPLE SEGMENT A hello")
           (is (= "1" (rx "substr(diagrc(64,'F','SAMPLE'),11,1)")))
           (is (= "0" (rx "substr(diagrc(64,'L','SAMPLE'),11,1)")))
           (let [addr (Long/parseLong (rx "c2d(left(diag(64,'F','SAMPLE'),4))"))]
             (is (= (t/ebcdic "hello") (cp/peek-memory h tok addr 5)))
             (is (= "1064" (rx "length(diag(64,'X','SAMPLE','FINDSEGA'))")))
             (is (= "0" (rx "substr(diagrc(64,'P','SAMPLE'),11,1)")))
             (is (= [0 0 0 0 0] (cp/peek-memory h tok addr 5))))
           (doseq [op ["O" "S"]]
             (is (= "0" (rx (str "substr(diagrc(64,'" op "','SAMPLE'),11,1)"))))
             (is (= "0" (rx "substr(diagrc(64,'P','SAMPLE'),11,1)"))))
           (is (= "2" (rx "substr(diagrc(64,'F','MISSING'),11,1)")))
           (is (thrown? Exception (rx "diag('CC','DEDEU','0000')")))
           (is (thrown? Exception (rx "diag('FFF')")))
           (cmd "SPOOL PUN TO MAIN")
           (cmd "PUNCH ABC|DEF")
           (let [id (:id (first (cmd "QUERY RDR")))
                 id4 (format "%04d" id)]
             (is (= "112" (rx "length(diag('BC','CHAR','00C'))")))
             (is (= "112" (rx "length(diag('BC','BIN','00C'))")))
             (is (= "20" (rx (str "length(diag('F8','" id4 "'))"))))
             (is (= "0" (rx (str "left(diag(14,'SF','00C'," id "),1)"))))
             (is (= "0" (rx "left(diag(14,'RPF','00C',4),1)")))
             (is (= 4 (:copies (first (cmd "QUERY RDR")))))
             (is (= "4104" (rx "length(diag(14,'RNSB','00C'))")))
             (is (= "4104" (rx "length(diag(14,'RSF','00C'))")))
             (is (= "4104" (rx "length(diag(14,'BS','00C'))")))
             (is (= "4104" (rx "length(diag(14,'RLSFB','00C'))")))
             (is (= "4104" (rx (str "length(diag(14,'SFPRNSB','00C'," id "))"))))
             (is (= "0" (rx (str "left(diag(14,'SF','00C'," id "),1)"))))
             (is (= "152" (rx "length(diag(14,'RNPRSFB','00C',18))")))
             (is (= "152" (rx "length(diag(14,'RNPUSFB','00C',18))")))
             (is (= "0" (rx "left(diag(14,'RSFD',0,18,3800),1)")))
             (is (= "0" (rx "left(diag(14,'RSFDNPR',1,18),1)")))
             (is (= "1" (rx "left(diag(14,'RSFDNPR',0,18),1)")))))
         (cp/admin! h "CREATE USER DIAGOP 64K")
         (cp/admin! h "INSTALL CMS DIAGOP AB")
         (cp/admin! h "SET PRIVILEGE DIAGOP OPERATOR")
         (let [tok (accounts/login h "DIAGOP") c #(cp/command! h tok %)]
           (cp/load! h tok 4096 [1 2 3])
           (c "WRITE SAVE EXEC A /* REXX */\nsay length(diag('CC','AMENG','1000'))")
           (is (= ["0"] (:output (c "EXEC SAVE"))))
           (is (= [1 2 3] (subvec (get-in @(:state h) [:language-repositories "AMENG" :data]) 0 3)))
           (c "WRITE BAD EXEC A /* REXX */\nsay diag('CC','AMENG','1001')")
           (is (thrown? Exception (c "EXEC BAD")))))))))


(deftest ^{:doc "CMS ISPF opens the 3270 menu, browses and edits CMS files, and returns to the same session."} cms-ispf
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/ispf")))]
       (let [tok (accounts/login h "MAIN") c #(cp/command! h tok %)
             replies (atom ["3.4 PF* DATA A" :row-b :pf3 :pf3 "2 NEW DATA A" :edit :pf3])
             seen (atom [])]
         (c "WRITE PFDEMO DATA A CMS browse")
         (binding [rx/*io* {:panel-driver
                            (fn [view send _]
                              (swap! seen conj (s/join "\n" (t/display (view))))
                              (let [a (first @replies)]
                                (swap! replies next)
                                (cond (= :row-b a) (do (send :tab) (send :text "B") (send :press :enter))
                                      (= :edit a) (do (send :text "Saved from ISPF") (send :press :pf12))
                                      (string? a) (do (send :text a) (send :press :enter))
                                      :else (send :press (or a :clear)))))}]
           (is (= :ok (c "ISPF"))))
         (is (s/includes? (first @seen) "Primary Option Menu"))
         (is (some #(s/includes? % "PFDEMO DATA A") @seen))
         (is (some #(s/includes? % "CMS browse") @seen))
         (is (= "Saved from ISPF" (c "TYPE NEW DATA A")))
         (is (= "MAIN" (c "QUERY USERID")))
         (c "WRITE LOCAL PANEL A FIELD ANSWER 4 5 20 CURSOR")
         (c "WRITE ISPTEST EXEC A /* REXX */\naddress ISPEXEC 'DISPLAY PANEL(LOCAL)'\nsay aid answer rc")
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :text "CMS") (send :press :enter))}]
           (is (= ["ENTER CMS 0"] (:output (c "EXEC ISPTEST"))))))))))


(deftest ^{:doc "Provision a second DOS VSAM pack, use IDCAMS and a VSE program on it, then reopen its data."} dos-vsam
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/dos"))]
       (with-open [h (cp/open! home)]
         (let [tok (accounts/login h "MAIN") c #(cp/command! h tok %)]
           (lab/vse-demo! h tok)
           (is (= 0 (:rc (c "MSG OPERATOR CREATE USER VSE 1M"))))
           (is (= 0 (:rc (c "MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN"))))
           (is (= 0 (:rc (c "MSG OPERATOR INSTALL VSAM VSE 151 VSAM01 4 DOS.CAT"))))
           (is (= 8 (:rc (c "MSG OPERATOR INSTALL VSAM VSE 151 VSAM01 4 DOS.CAT"))))
           (is (thrown? Exception (cp/admin! h "DROP DISK VSE 151")))
           (c (str "WRITE VSPACK JCL A // JOB VSPACK\n// EXEC IDCAMS,SIZE=AUTO\n"
                   " DEFINE CLUSTER (NAME(DOS.ORDERS) INDEXED KEYS(4 0) -\n"
                   " RECORDSIZE(32 32) CATALOG(DOS.CAT) VOLUMES(VSAM01))\n"
                   " LISTCAT VOLUMES(VSAM01)\n/*\n// DLBL CLIENTS,'DOS.ORDERS',,VSAM\n"
                   "// EXEC VCLIENT\n// DLBL INFILE,'DOS.ORDERS',,VSAM\n// EXEC VSLIST\n/&"))
           (let [r (c "SUBMIT VSPACK JCL A TO VSE")]
             (is (= 0 (:rc r)) (str r))
             (is (s/includes? (c "RECEIVE VSE") "0001HARRY GLAB")))
           (is (= "VSAM01" (:volume (first (filter #(= "DOS.ORDERS" (:name %)) (c "QUERY LISTCAT VSE"))))))))
       (with-open [h (cp/open! home)]
         (let [path (get-in @(:state h) [:volumes "VSAM01" :path])]
           (with-open [v (d/mount path false) cluster (vs/open v "DOS.ORDERS")]
             (is (= :vse (:system (d/label v))))
             (is (= "DOS.CAT" (:catalog (first (filter #(= "DOS.ORDERS" (:name %)) (vs/listcat v))))))
             (is (s/includes? (vs/text (vs/fetch cluster "0001")) "HARRY GLAB")))))))))
