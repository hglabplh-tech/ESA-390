;; See WINDOWS.md in the project root.
;; windows_test.clj — Simultaneous users with common CP and independent swing models.
(ns esa390.windows-test
  (:require [esa390.cms.grid :as grid] [esa390.subsystem3270 :as t] [clojure.test :refer :all] [esa390.es9000 :as es] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.lab :as lab]))


(deftest ^{:doc "Keep concurrent guest execution isolated."} parallel-guests
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           issue (fn [session line] (es/issue! session line (fn [f] (f (char-array "temporary-passphrase")))))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN" "PASSWORD OPERATOR"]] (issue m line))
         (let [a (es/guest-machine m) b (es/guest-machine m)
               send-job (fn [g line] (.submit (:worker @g) ^java.util.concurrent.Callable
                                             (fn [] [(Thread/currentThread) (issue g line)])))]
           (try
             (let [x (send-job a "LOGON MAIN") y (send-job b "LOGIN OPERATOR")]
               (is (not= (first (.get x)) (first (.get y))))
               (is (nil? (:tok @m)))
               (is (= 2 (count @(:live (:cp @m)))))
               (is (thrown? Exception (issue a "POWER OFF")))
               (is (identical? (:cp @a) (:cp @b)))
               (is (not= (:tok @a) (:tok @b)))
               (let [p (es/edt! #(es/console-panel a nil))]
                 (es/edt! #((:submit p) "QUERY USERID"))
                 (.get (send-job a "STATUS"))
                 (is (.contains (es/edt! #(.getText (:output p))) "MAIN")))
           (let [received (atom nil)]
             (cp/attach-display! (:cp @a) (:tok @a) (fn [msg] (reset! received msg) :ok))
               (issue b "MSG MAIN Test")
               (is (= "Test" (:text @received))))
               (es/disconnect! b)
               (is (= "MAIN" (issue a "QUERY USERID")))
               (is (= :running (:phase @m))))
             (finally (es/disconnect! a) (es/disconnect! b))))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Select the correct login dialog for a new window."} login-dialog-dispatch
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           secret (fn [f] (f (char-array "temporary-passphrase")))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN"]] (es/issue! m line secret))
         (let [g (es/guest-machine m)]
           (try
             (binding [esa390.rexx.runtime/*io* {:login (fn [auth] (auth "MAIN" (char-array "temporary-passphrase")))}]
               (is (= "MAIN  CMS READY" (es/issue! g "LOGON" secret))))
             (is (= "MAIN" (:uid @g)))
             (is (nil? (:tok @m)))
             (es/issue! m "SYSTEM RESET" secret)
             (is (thrown? Exception (es/issue! g "QUERY USERID" secret)))
             (finally (es/disconnect! g))))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Exercise CMS field editing on the terminal grid."} cms-grid
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           issue #(es/issue! %1 %2 (fn [f] (f (char-array "temporary-passphrase"))))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN"]] (issue m line))
         (let [g (es/guest-machine m)
               _ (issue g "LOGIN MAIN")
               p (es/edt! #(es/console-panel g nil))
               v (es/edt! #(grid/terminal g (:output p) (:submit p) (:busy p)))
               key! (fn [k text] (es/edt! #((:handle v) k text false false)))
               send! (fn [text] (key! :text text) (key! 10 nil))
               rows #(es/edt! (fn [] (t/display ((:model v)))))
               wait-for (fn [pred] (loop [n 300] (cond (pred) true (zero? n) false
                                                       :else (do (Thread/sleep 10) (recur (dec n))))))]
           (swap! g assoc :grid v)
           (try
             (is (thrown-with-msg? Exception #"not logged on" (issue g "MSG MAIN Before")))
             (es/edt! (:start v))
             (is (.contains (first (rows)) "READY"))
             (reset! (:visible v) false)
             (is (thrown-with-msg? Exception #"not logged on" (issue g "MSG MAIN Hidden")))
             (reset! (:visible v) true)
             (key! :text "A")
             (let [before ((:model v))]
               (issue g "CP MSG MAIN MessageOne")
               (issue g "MSG MAIN MessageTwo")
               (is (.contains (str (rows)) "MessageOne"))
               (key! :text "Z")
               (key! 10 nil)
               (is (.contains (str (rows)) "MessageTwo"))
               (key! 10 nil)
               (is (= before ((:model v))))
               (let [log (slurp (str root "/data/SYSLOG.LOG"))]
                 (is (.contains log "MAIN DIRECT TO=MAIN DELIVERED"))
                 (is (.contains log "MAIN DIRECT TO=MAIN OFFLINE"))
                 (is (not (.contains log "MessageOne")))))
             (key! 8 nil)
             (send! "LIST FILES C1")
             (is (wait-for #(not @(:busy p))))
             (is (.contains (str (rows)) "FILELIST EXEC C"))
             (send! "EXEC RXPANEL")
             (is (wait-for #(some? @(:request v))))
             (when @(:request v)
               (is (.contains (str (rows)) "CMS Directory"))
               (key! :text "Harry")
               (let [before ((:model v))]
                 (cp/command! (:cp @g) (:tok @g) "MSG MAIN Hold")
                 (is (.contains (str (rows)) "Hold"))
                 (key! 10 nil)
                 (is (= before ((:model v)))))
               (key! 9 nil) (key! :text "1234") (key! 10 nil)
               (is (wait-for #(not @(:busy p))))
               (is (.contains (str (rows)) "Harry"))
               (is (.contains (str (rows)) "1234")))
             (send! "FILE LIST C1")
             (is (wait-for #(not @(:busy p))))
             (is (.contains (first (rows)) "FILE LIST C"))
             (let [before ((:model v))]
               (cp/command! (:cp @g) (:tok @g) "MSG MAIN Interrupted")
               (is (.contains (str (rows)) "Interrupted"))
               (key! 10 nil)
               (is (= before ((:model v)))))
             (key! 114 nil)
             (is (wait-for #(.contains (first (rows)) "READY")))
             (finally (es/edt! (:close v)) (es/disconnect! g))))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Drive FILELIST through real grid key events including safe paging, editor return and a REXX INPUT request."} filelist-grid
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           secret (fn [f] (f (char-array "temporary-passphrase")))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN" "PASSWORD OPERATOR"]] (es/issue! m line secret))
         (let [g (es/guest-machine m)
               _ (es/issue! g "LOGIN MAIN" secret)
               host (:cp @g) tok (:tok @g)
               other (cp/logon! host "OPERATOR" (char-array "temporary-passphrase"))
               c #(cp/command! host tok %)
               p (es/edt! #(es/console-panel g nil))
               v (es/edt! #(grid/terminal g (:output p) (:submit p) (:busy p)))
               key! (fn [k text] (es/edt! #((:handle v) k text false false)))
               send! (fn [text] (key! :text text) (key! 10 nil))
               b #(get-in @(:live host) [tok :editor])
               barrier! #(.get (.submit (:worker @g) ^java.util.concurrent.Callable (fn [] true)) 5 java.util.concurrent.TimeUnit/SECONDS)
               wait-for (fn [pred] (loop [n 500] (cond (pred) true (zero? n) false
                                                       :else (do (Thread/sleep 10) (recur (dec n))))))]
           (swap! g assoc :grid v)
           (try
             (es/edt! (:start v))
             (doseq [i (range 1 24)] (c (format "WRITE G%03d DATA B row%d" i i)))
             (c "WRITE PROMPT EXEC B /* REXX */\nsay 'Enter text';pull v;say v;exit 0")
             ;; Reproduce a saved 0.82.4 profile on an isolated test account.
             (swap! (:state host) assoc-in [:users "MAIN" :pf-profiles :filelist]
                    {1 "HELP" 3 "QUIT" 4 "CMDLINE" 5 "REFRESH" 7 "ERASE" 8 "FORWARD"})
             (send! "FILELIST G* DATA B")
             (is (wait-for #(and (:directory (b)) (not @(:busy p)))))
             (key! 34 nil) (is (= 20 (:pos (b))))
             (key! 33 nil) (is (= 1 (:pos (b))))
             (is (= 23 (count (c "FILELIST G* DATA B"))))
             (key! 116 nil) (barrier!)
             (is (wait-for #(= "G001 DATA B" (:id (b)))))
             (key! 114 nil) (barrier!)
             (is (wait-for #(= "G* DATA B" (:directory (b)))))
             (is (= ["XEDIT" "ERASE" "BACKWARD" "FORWARD"]
                    (mapv (get-in (b) [:settings :pf]) [5 6 7 8])))
             (let [snapshot #(mapv (fn [id] [id (c (str "TYPE " id))]) (c "FILELIST G* DATA B"))
                   before (snapshot)]
               (doseq [_ (range 3)]
                 (key! 119 nil) (barrier!)
                 (is (= 20 (:pos (b))))
                 (key! 118 nil) (barrier!)
                 (is (= 1 (:pos (b)))))
               (key! 118 nil) (barrier!)
               (is (= before (snapshot)))
               (key! 117 nil) (barrier!)
               (is (= "G001 DATA B" (:erase-target (b))))
               (is (= before (snapshot)))
               (send! "HELP") (barrier!)
               (is (nil? (:erase-target (b))))
               (is (= before (snapshot)))
               (key! 40 nil) (barrier!)
               (key! 38 nil) (barrier!)
               (key! 117 nil) (barrier!)
               (is (= "G001 DATA B" (:erase-target (b)))))
             (send! "YES") (barrier!)
             (is (wait-for #(= 22 (count (:lines (b))))))
             (is (empty? (c "FILELIST G001 DATA B")))
             (is (= "row2" (c "TYPE G002 DATA B")))
             (key! 114 nil) (barrier!)
             (is (wait-for #(nil? (b))))
             (send! "FILELIST PROMPT EXEC B")
             (is (wait-for #(and (= "PROMPT EXEC B" (:directory (b))) (not @(:busy p)))))
             (send! "EXEC")
             (is (wait-for #(some? @(:request v))))
             (is (wait-for #(clojure.string/includes? (str (es/edt! (fn [] (t/display ((:model v)))))) "Enter text")))
             ;; The CP monitor must not be held across the program's input wait.
             (let [probe (future (cp/command! host other "QUERY USERID"))]
               (is (= "OPERATOR" (deref probe 2000 :blocked)))
               (future-cancel probe))
             (send! "HELLO") (barrier!)
             (is (wait-for #(and (nil? @(:request v)) (= ["Enter text" "HELLO"] (:last-output (b))))))
             (is (= "PROMPT EXEC B" (:directory (b))))
             (key! 114 nil) (barrier!)
             (is (wait-for #(nil? (b))))
             (finally (es/edt! (:close v)) (es/disconnect! g))))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Check enrollment, mismatch, cancellation, stale forms and ordinary login."} initial-password
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [m (atom {:cp host :phase :running :local-window true :remote true})
             accepted "temporary-passphrase"
             login (fn [uid driver]
                     (binding [esa390.rexx.runtime/*io*
                               {:login (fn [auth] (auth uid (char-array 0))) :panel-driver driver}]
                       (es/issue! m "LOGIN" nil)))]
         (is (nil? (cp/initial-login host "MAIN")))
         (doseq [uid ["FIRSTCP" "FIRSTCMS"]]
           (cp/admin! host (str "CREATE USER " uid " 1M"))
           (when (= uid "FIRSTCMS") (cp/admin! host "INSTALL CMS FIRSTCMS AB"))
           (let [ticket (cp/initial-login host uid) tries (atom 0)]
             (is (string? ticket))
             (is (nil? (login uid (fn [_ term _] (term :press :pf3)))))
             (is (nil? (:tok @m)))
             (is (= ticket (cp/initial-login host uid)))
             (is (string?
                  (login uid (fn [screen term _]
                               (let [n (swap! tries inc)]
                                 (assert (<= n 2))
                                 (when (= n 2)
                                   (is (.contains (str (t/display (screen))) "do not match"))
                                   (is (nil? (:tok @m))))
                                 (term :text accepted)
                                 (term :tab)
                                 (term :text (if (= n 1) "different-value" accepted))
                                 (is (not (.contains (str (t/display (screen))) accepted)))
                                 (term :press :enter))))))
             (is (= 2 @tries))
             (is (= uid (:uid @m)))
             (is (nil? (cp/initial-login host uid)))
             (es/issue! m "LOGOFF" nil)
             (is (thrown? Exception (cp/enroll! host uid ticket (char-array "different-value"))))
             (is (thrown? Exception (cp/logon! host uid (char-array 0))))
             (cp/command! host (cp/logon! host uid (char-array accepted)) "LOGOFF"))))))))


(deftest ^{:doc "Remote guests cannot claim new accounts. An admin reset invalidates outstanding enrollment."} enrollment-boundary
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [m (atom {:cp host :phase :running :remote true})
             reader (fn [f] (f (char-array 0)))]
         (cp/admin! host "CREATE USER NEWUSER 1M")
         (let [ticket (cp/initial-login host "NEWUSER")]
           (is (string? ticket))
           (is (thrown-with-msg? Exception #"Authentication failed" (es/issue! m "LOGIN NEWUSER" reader)))
           (is (nil? (:tok @m)))
           (is (= ticket (cp/initial-login host "NEWUSER")))
           (cp/password! host "NEWUSER" (char-array "temporary-passphrase"))
           (is (nil? (cp/initial-login host "NEWUSER")))
           (is (thrown? Exception (cp/enroll! host "NEWUSER" ticket (char-array "different-value"))))
           (is (thrown? Exception (cp/logon! host "NEWUSER" (char-array "different-value"))))
           (cp/command! host (cp/logon! host "NEWUSER" (char-array "temporary-passphrase")) "LOGOFF")))))))
