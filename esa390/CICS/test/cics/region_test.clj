;; region_test.clj — Regression tests for region.
;; CICS/COMMANDS.md
(ns cics.region-test
  (:require [cics.session] [esa390.accounts :as accounts] [clojure.test :refer :all] [cics.region :as r] [cics.tables :as t]
            [cics.translate :as tr] [esa390.cp :as cp] [esa390.cp-test :refer [sandbox]]
            [esa390.assembly :as asm] [esa390.terminal :as term]))


(deftest ^{:doc "Compare assembled CICS offsets with the region layout."} layouts
  (let [a (asm/assemble (str (slurp "CICS/copy/TABLES.mac") "CHECK CSECT\n END"))]
    (doseq [[k fields] t/layout]
      (is (= (t/width k) ((:dsects a) k)))
      (doseq [[field p] fields]
        (is (= p ((:symbols a) (keyword (.toUpperCase (str (name k) (name field))))))))))
  (doseq [x [" EXEC CICS ABEND" " EXEC CICS WRONG END-EXEC"
             " EXEC CICS READ FILE('F') END-EXEC" " EXEC CICS GET TWA INTO(X) LENGTH(300) END-EXEC"]]
    (is (thrown? Exception (tr/translate x)))))


(deftest ^{:doc "Exercise transaction execution against a temporary region."} transactions
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (.toCharArray (str (java.util.UUID/randomUUID)))
             _ (cp/password! h "MAIN" pw)
             _ (cp/admin! h "CREATE USER TELLER 64K")
             main (cp/logon! h "MAIN" pw) viewer (accounts/login h "TELLER")
             reg (r/open-region h) call #(r/run! reg main "T001" %)]
         (is (= 8 (:rc (r/run! reg viewer "T002" "SAVE"))))
         (is (= 8 (:rc (call "NONE"))))
         (is (= 0 (:rc (call "SAVE"))))
         (is (= "0001HARRY GLAB" (t/text (:commarea (call "AREA")))))
         (is (= 12 (:rc (call "FAIL"))))
         (is (= 14 (:rc (call "SAVE"))))
         (is (= 0 (:rc (r/run! reg viewer "T002" "SHOW"))))
         (is (.contains (first (term/display (cp/screen h viewer))) "HARRY GLAB"))
         (let [{:keys [file td ts locks tasks journal]} (r/snapshot reg)]
           (is (= ["0001"] (keys file))) (is (= 1 td ts))
           (is (empty? locks)) (is (empty? tasks)) (is (= "COMMIT" (:event (first journal)))))
         (let [image (r/build {"panel" (str "HOLD EXEC CICS ENQ RESOURCE('CUSTOMER') END-EXEC\n"
                                             " EXEC CICS RECEIVE INTO(REPLY) LENGTH(64) END-EXEC\n"
                                             " EXEC CICS DEQ RESOURCE('CUSTOMER') END-EXEC\n"
                                             " EXEC CICS RETURN END-EXEC\nREPLY DS CL64")})
               held (assoc reg :image image)
               work (java.util.concurrent.FutureTask. ^java.util.concurrent.Callable #(r/run! held main "T001" "DEMO"))]
           (.start (Thread. work))
           (try
             (loop [left 150]
               (when (and (pos? left) (empty? (:locks (r/snapshot reg))))
                 (Thread/sleep 10) (recur (dec left))))
             (is (= 1 (count (:locks (r/snapshot reg)))))
             (is (= 16 (:rc (r/run! reg viewer "T002" "SHOW"))))
             (is (= 16 (:rc (call "SHOW"))))
             (finally (cp/terminal! h main :press :pf3)))
           (is (= 0 (:rc (.get work 3 java.util.concurrent.TimeUnit/SECONDS))))
           (is (empty? (:locks (r/snapshot reg))))))))))


(deftest ^{:doc "Verify commit and rollback at work-unit boundaries."} work-unit-boundaries
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (.toCharArray (str (java.util.UUID/randomUUID)))
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             reg (r/disk-region h (str root "/data.img"))
             run (fn [s] (r/run! (assoc reg :image (r/build {"panel" s})) tok "T001" "DEMO"))]
         (is (= 0 (:rc (r/run! reg tok "T001" "SAVE"))))
         (is (= 0 (:rc (run "MODIFY EXEC CICS READ FILE('CUSTOMER') UPDATE INTO(REC) RIDFLD(REC) LENGTH(32) END-EXEC
 MVC REC+4(4),NEWVAL
 EXEC CICS REWRITE FILE('CUSTOMER') FROM(REC) RIDFLD(REC) LENGTH(32) END-EXEC
 EXEC CICS SYNCPOINT END-EXEC
 EXEC CICS DELETE FILE('CUSTOMER') RIDFLD(REC) END-EXEC
 EXEC CICS SYNCPOINT ROLLBACK END-EXEC
 EXEC CICS RETURN END-EXEC
REC DC CL32'0001'
NEWVAL DC CL4'TEST'"))))
         (is (.startsWith (t/text (get-in (r/snapshot reg) [:file "0001"])) "0001TEST"))
         (is (= "PASS" (t/text (:commarea (run "CA EXEC CICS ADDRESS COMMAREA(ADDR) END-EXEC
 EXEC CICS RETURN COMMAREA(TEXT) LENGTH(4) END-EXEC
ADDR DS F
TEXT DC C'PASS'")))))
         (is (= 22 (:rc (run "SIZETEST EXEC CICS PUT TWA FROM(TEXT) LENGTH(65) END-EXEC
 EXEC CICS RETURN END-EXEC
TEXT DS CL65"))))
         (is (thrown? Exception (run "FAILURE EXEC CICS ENQ RESOURCE('OUTPUT') END-EXEC
 SR 2,2
 DR 4,2
 EXEC CICS RETURN END-EXEC")))
         (is (empty? (:locks (r/snapshot reg))))
         (is (empty? (:tasks (r/snapshot reg))))
         (is (= 0 (:rc (run "DELETER EXEC CICS DELETE FILE('CUSTOMER') RIDFLD(IDENT) END-EXEC
 EXEC CICS RETURN END-EXEC
IDENT DC C'0001'"))))
         (is (empty? (:file (r/snapshot (r/disk-region h (str root "/data.img")))))))))))


(deftest ^{:doc "Drive CICS from a terminal session."} cics-terminal
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (.toCharArray (str (java.util.UUID/randomUUID)))
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             reg (r/open-region h)
             work (java.util.concurrent.FutureTask. ^java.util.concurrent.Callable #(r/run! reg tok "T001" "DEMO"))
             wait-for (fn [pred] (loop [i 300] (cond (pred (cp/screen h tok)) true
                                                      (zero? i) false
                                                      :else (do (Thread/sleep 10) (recur (dec i))))))]
         (.start (Thread. work))
         (is (wait-for #(= 89 (:cursor %))))
         (cp/terminal! h tok :text "CICS")
         (cp/terminal! h tok :press :enter)
         (is (wait-for #(and (not (:locked? %)) (.contains ((term/display %) 2) "CICS"))))
         (cp/terminal! h tok :press :pf3)
         (is (= 0 (:rc (.get work 4 java.util.concurrent.TimeUnit/SECONDS))))
         (is (empty? (:tasks (r/snapshot reg)))))))))


(deftest ^{:doc "Check file state and the lifetime of shared areas."} file-and-area-lifetime
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (char-array "Only a test password")
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             reg (r/open-region h)
             task (fn [body]
                    (let [source (str "FTEST " body "\n EXEC CICS RETURN END-EXEC\n"
                                      "FROW DC CL32'0007TEST'\nFBUF DS CL32")]
                      (r/run! (assoc reg :image (r/build {"panel" source})) tok "T001" "DEMO")))
             set-state #(task (str "EXEC CICS SET FILE('CUSTOMER') " % " END-EXEC"))]
         (is (= 0 (:rc (set-state "CLOSED"))))
         (is (= 19 (:rc (r/run! reg tok "T001" "SAVE"))))
         (is (= 0 (:rc (set-state "OPEN ENABLED"))))
         (is (= 0 (:rc (r/run! reg tok "T001" "SAVE"))))
         (is (= 0 (:rc (set-state "DISABLED"))))
         (is (= 19 (:rc (r/run! reg tok "T001" "SHOW"))))
         (is (= 0 (:rc (set-state "ENABLED"))))
         (is (= 16 (:rc (task (str "EXEC CICS ENQ RESOURCE('CUSTOMER') END-EXEC\n"
                                   " EXEC CICS SET FILE('CUSTOMER') CLOSED END-EXEC")))))
         (is (:open? (:file-state (r/snapshot reg))))
         (is (= 22 (:rc (task "EXEC CICS SET FILE('UNKNOWN') OPEN END-EXEC"))))
         (let [result (task (str "EXEC CICS WRITE CWA FROM(FROW) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS READ CWA INTO(FBUF) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS PUT TS QUEUE('MESSAGE') FROM(FBUF) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS WRITE TD QUEUE('OUTPUT') FROM(FBUF) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS WRITE TWA FROM(FBUF) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS READ TWA INTO(FROW) LENGTH(32) END-EXEC\n"
                                 " EXEC CICS WRITE COMMAREA FROM(FROW) LENGTH(32) END-EXEC"))]
           (is (= "0007TEST" (t/text (:commarea result))))
           (is (= [2 2] ((juxt :ts :td) (r/snapshot reg)))))
         (is (empty? (:locks (r/snapshot reg)))))))))


(deftest ^{:doc "Resume suspended tasks after terminal input."} task-continuations
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (char-array "Only a test password")
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             m (atom {:cp h :regions {"MAIN" (r/open-region h)}
                      :transaction {:tok tok :user "MAIN"}})
             compile-phase #(get (cics.compiler/application "MAIN" "MYAPP" % nil) :image)
             phase (fn [option] (compile-phase
                       (str "MYENTRY EXEC CICS RETURN TRANSID('NEXT') " option
                            " COMMAREA(MYDATA) LENGTH(4) END-EXEC\nMYDATA DC CL4'TEST'")))
             directory {"WAIT" (phase "") "FAST" (phase "IMMEDIATE")
                        "NEXT" (compile-phase (str "MYENTRY EXEC CICS READ COMMAREA INTO(MYBUF) LENGTH(4) END-EXEC\n"
                                                   " CLC MYBUF(4),EXPECT\n BNE BADVAL\n EXEC CICS RETURN END-EXEC\n"
                                                   "BADVAL EXEC CICS ABEND END-EXEC\nMYBUF DS CL4\nEXPECT DC CL4'TEST'"))}
             issue #(cics.session/command! m %)]
         (with-redefs [cp/cics-directory! (fn [_ _ _ id _] (directory id))]
           (is (= "NEXT" (:next (issue "WAIT"))))
           (is (= 0 (:rc (issue "RESUME"))))
           (is (thrown? Exception (issue "RESUME")))
           (let [res (issue "FAST")]
             (is (= "NEXT" (get-in res [:eib :trnid])))
             (is (= 0 (:rc res))))
           (is (empty? (:tasks (r/snapshot (get-in @m [:regions "MAIN"])))))))))))


(deftest ^{:doc "Check response codes and isolation between transactions."} response-and-isolation
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [tok (accounts/login host "MAIN")
             reg (r/open-region host)
             prepare (fn [body]
                       (assoc reg :image (r/build {"panel" (str "FTEST " body
                              "\n EXEC CICS RETURN END-EXEC\nFROW DC CL32'0007TEST'\nFBUF DS CL32\nFRC DS F")})))
             task #(r/run! (prepare %) tok "T001" "DEMO")
             read-op "EXEC CICS READ FILE('CUSTOMER') INTO(FBUF) RIDFLD(FROW) LENGTH(32) "
             write-op "EXEC CICS WRITE FILE('CUSTOMER') FROM(FROW) RIDFLD(FROW) LENGTH(32) END-EXEC\n "]
         (is (= 0 (:rc (task (str read-op "RESP(FRC) END-EXEC\n L 5,FRC\n CHI 5,13\n BNE ABORT")))))
         (doseq [kind ["ON" "HANDLE CONDITION"]]
           (is (= 0 (:rc (task (str "EXEC CICS " kind " NOTFND(MISS) END-EXEC\n "
                                      read-op "END-EXEC\n B ABORT\nMISS CHI 15,13\n BNE ABORT"))))))
         (is (= 0 (:rc (task "EXEC CICS SET FILE('CUSTOMER') CLOSED END-EXEC\n EXEC CICS SYNCPOINT ROLLBACK END-EXEC"))))
         (is (:open? (:file-state (r/snapshot reg))))
         (is (= "0007" (t/text (:commarea (task (str
                     "EXEC CICS PUT COMMAREA FROM(FROW) LENGTH(4) END-EXEC\n "
                     "EXEC CICS SYNCHPOINT COMMIT END-EXEC\n "
                     "EXEC CICS PUT COMMAREA FROM(FBUF) LENGTH(4) END-EXEC\n "
                     "EXEC CICS SYNCPOINT ROLLBACK END-EXEC"))))))
         (let [before (select-keys (r/snapshot reg) [:file :ts :td :cwa])]
           (is (= 0 (:rc (task (str write-op
                  "EXEC CICS WRITEQ TS QUEUE('MESSAGE') FROM(FROW) LENGTH(32) END-EXEC\n "
                  "EXEC CICS WRITEQ TD QUEUE('OUTPUT') FROM(FROW) LENGTH(32) END-EXEC\n "
                  "EXEC CICS PUT CWA FROM(FROW) LENGTH(32) END-EXEC\n "
                  "EXEC CICS SYNCPOINT ROLLBACK END-EXEC")))))
           (is (= before (select-keys (r/snapshot reg) [:file :ts :td :cwa]))))
         (let [held (prepare (str write-op "EXEC CICS RECEIVE INTO(FBUF) LENGTH(32) END-EXEC\n "
                                  "EXEC CICS SYNCPOINT COMMIT END-EXEC"))
               reader (prepare (str read-op "END-EXEC"))
               worker (java.util.concurrent.FutureTask. ^java.util.concurrent.Callable
                                                        #(r/run! held tok "T001" "DEMO"))]
           (.start (Thread. worker))
           (try
             (loop [left 300]
               (when (and (pos? left) (zero? (nth @(:page reg) 680)))
                 (Thread/sleep 10) (recur (dec left))))
             (is (= 1 (nth @(:page reg) 680)))
             (is (= 13 (:rc (r/run! reader tok "T002" "DEMO"))))
             (finally (cp/terminal! host tok :press :enter)))
           (is (= 0 (:rc (.get worker 5 java.util.concurrent.TimeUnit/SECONDS))))
           (is (= 0 (:rc (r/run! reader tok "T002" "DEMO"))))))))))
