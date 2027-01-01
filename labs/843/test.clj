(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.es9000 :as es] '[clojure.string :as s] '[esa390.jdbc :as jdbc])
(def sql? (boolean (System/getenv "ESA843_SQL_TEST")))
(defn balance []
  (with-open [db (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
    (:amount (first (jdbc/statement! db "select amount from demo where id=?" [1])))))
(defn wait-job [c id]
  (loop [left 1000]
    (let [r (c (str "RECEIVE MVS MVSG " id))]
      (if (and (:active r) (pos? left)) (do (Thread/sleep 20) (recur (dec left))) r))))
(require '[esa390.controller3270 :as ctl] '[esa390.terminal-focus-test :as tt])
(defn screen-check [h root g]
  (let [m (atom {:dir root :phase :running :cp h :regions {} :region-cache (atom {})})]
    (with-open [sock (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
      (.setSoTimeout sock 10000)
      (let [c (tt/socket-terminal sock)
            wait-for (fn [text]
                       (loop [left 180]
                         ((:poll c))
                         (when-not (tt/contains-screen? c text)
                           (when (zero? left) (println (tt/rows c)) (throw (ex-info text {})))
                           (Thread/sleep 80) (recur (dec left)))))
            send-line (fn [line] ((:type c) line) ((:key c) 10))]
        (wait-for "UserID")
        ((:type c) g) ((:key c) 9) (send-line "Temporary test fixture")
        (if (= "MVSG" g)
          (do (wait-for "MVS IPL REQUIRED") (send-line "IPL 250") (wait-for "MVS READY"))
          (wait-for "DOS/VSE READY"))
        (send-line "CICS FULL")
        (wait-for "TRANSACTION ENTRY")
        (send-line "BLIP")
        (wait-for "Hello from CICS")
        (send-line "NEXT")
        (wait-for "Press ENTER to continue with BLIP")
        (send-line "")
        (wait-for "Hello from CICS")
        (send-line "FAST")
        (wait-for "Starting BLIP now")
        (wait-for "Hello from CICS")
        (println "3270" g (remove s/blank? (tt/rows c)))
        ((:key c) java.awt.event.KeyEvent/VK_F3)
        (wait-for "CICS command line")))))
(defn dial-check [h root g]
  (let [m (atom {:dir root :phase :running :cp h :regions {} :region-cache (atom {})})]
    (with-open [sock (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
      (.setSoTimeout sock 10000)
      (let [c (tt/socket-terminal sock)
            wait-for (fn [text]
                       (loop [left 180]
                         ((:poll c))
                         (when-not (tt/contains-screen? c text)
                           (when (zero? left) (println (tt/rows c)) (throw (ex-info text {})))
                           (Thread/sleep 80) (recur (dec left)))))
            send-line (fn [line] ((:type c) line) ((:key c) 10))]
        (wait-for "UserID")
        ((:type c) "MAIN") ((:key c) 9) (send-line "Temporary test fixture")
        (wait-for "CMS READY")
        (send-line (str "CP DIAL " g))
        (wait-for "TRANSACTION ENTRY")
        (send-line "BLIP")
        (wait-for "Hello from CICS")
        (send-line "NEXT")
        (wait-for "Press ENTER to continue with BLIP")
        (send-line "")
        (wait-for "Hello from CICS")
        (send-line "FAST")
        (wait-for "Starting BLIP now")
        (wait-for "Hello from CICS")
        ((:key c) java.awt.event.KeyEvent/VK_F3)
        (wait-for "ENDED - CMS READY")
        (send-line "CP QUERY USERID")
        (println "DIAL" g "ok")
        (send-line "LOGOFF")
        (wait-for "UserID")))))
(def programs (if sql? ["BLIPPGM" "NEXTPGM" "FASTPGM" "PREC" "PREB" "PREP" "PREF"] ["BLIPPGM" "NEXTPGM" "FASTPGM"]))
(defn transaction [n] (subs n 0 4))
(defn console [h root guest tok]
  (let [m (atom {:dir root :phase :running :cp h :tok tok :uid guest :guest? true
                 :system (get-in @(:state h) [:users guest :system]) :regions {}})
        issue #(es/issue! m % nil)]
    (println (issue "CICS"))
    issue))
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (doseq [cmd ["INSTALL CMS MAIN AB" "CREATE USER OTHER 1M" "INSTALL CMS OTHER AB" "CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 4 MAIN"
                  "INSTALL CICS MVSG" "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN" "INSTALL CICS VSE"]]
       (cp/admin! h cmd))
     (let [t (a/login h "MAIN") c #(cp/command! h t %) mv (a/login h "MVSG")
           put (fn [dir name ft] (cp/write-member! h t (str name " " ft " A") (slurp (str "labs/843/" dir "/" name "." ft))))]
       (cp/command! h mv "IPL 250")
       (put "CMS" "BLIPJOB" "EXEC")
       (doseq [n (take 3 programs)] (put "CMS" n "C"))
       (doseq [[os g] [["MVS" "MVSG"] ["VSE" "VSE"]]]
         (doseq [n programs]
           (let [b (= n "BLIPPGM") j (str (transaction n) (first os))]
             (put os j "JCL")
             (let [r (if b (c (str "EXEC BLIPJOB " g)) (c (str "SUBMIT " j " JCL A TO " g)))
                   result (if (= os "MVS") (wait-job c (if b 1 (:id r))) r)]
               (println j r result)
               (assert (= 0 (:rc result)))
               (assert (get-in @(:state h) [:users g :cics :loads n])))
             (c (str "ERASE " j " JCL A"))))
         (let [run (console h root g (if (= os "MVS") mv (a/login h g)))]
           (println (run "CEMT INQUIRE LOADLIB"))
           (doseq [n programs]
             (run (str "CEDA DEFINE PROGRAM(" n ") GROUP(LAB)"))
             (run (str "CEDA DEFINE TRANSACTION(" (transaction n) ") GROUP(LAB) PROGRAM(" n ")")))
           (assert (try (run "BLIP") false (catch Exception _ true)))
           (run "CEDA INSTALL GROUP(LAB)")
           (println (run "CEMT INQUIRE TRANSACTION(BLIP)"))
           (run "CEMT SET TRANSACTION(BLIP) DISABLED")
           (assert (try (run "BLIP") false (catch Exception _ true)))
           (run "CEMT SET TRANSACTION(BLIP) ENABLED")
           (run "QUIT")))
       (doseq [n (take 3 programs)] (c (str "ERASE " n " C A")))))
   (with-open [h (cp/open! root)]
     (doseq [g ["MVSG" "VSE"]]
       (let [tok (a/login h g)
             _ (when (= g "MVSG") (cp/command! h tok "IPL 250"))
             run (console h root g tok)]
         (doseq [n programs]
           (let [before (when sql? (balance)) result (run (transaction n))]
             (println g n result)
             (assert (= 0 (:rc result)))
             (case n
               "BLIPPGM" (assert (= "BLIP - Hello from CICS on ESA/390" (first (:output result))))
               "NEXTPGM" (do (assert (= "BLIP" (:next result))) (assert (= 0 (:rc (run "RESUME")))))
               "FASTPGM" (assert (some #{"BLIP - Hello from CICS on ESA/390"} (:output result)))
               (assert (= (inc before) (balance))))))
         (run "QUIT")
         (let [other (a/login h "OTHER")]
           (assert (try (cp/dial-cics h other g nil nil) false (catch Exception _ true)))
           (cp/command! h other "LOGOFF"))
         (let [main (a/login h "MAIN")]
           (assert (= 0 (:rc (cp/command! h main (str "CICS START BLIP TO " g)))))
           (cp/command! h main "LOGOFF"))
         (dial-check h root g)
         (assert (= g (cp/command! h tok "CP QUERY USERID")))
         (cp/command! h tok "LOGOFF")
         (screen-check h root g))))))

(shutdown-agents)
