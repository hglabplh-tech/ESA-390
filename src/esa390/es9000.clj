;; es9000.clj — Start console and session change.
;; MAINTENANCE.md
(ns esa390.es9000
  (:gen-class)
  (:require [esa390.os-phases] [esa390.vm-version :as version] [esa390.app-icon :as icon] [esa390.controller3270 :as ctrl] [esa390.commands :as commands] [esa390.host-io :as hio] [clojure.java.io :as io] [esa390.state :as store] [esa390.mvs.ispf :as ispf] [esa390.login :as signin] [esa390.cms.grid :as grid] [esa390.rights :as rights] [esa390.syslog :as log] [cics.session :as session] [esa390.transfer :as transfer] [esa390.lab :as lab] [esa390.assets :as assets] [esa390.rexx.runtime :as rx] [esa390.ipl :as ipl] [esa390.cp :as cp] [esa390.display :as display]
            [esa390.host-transfer] [esa390.console :as console] [cics.region :as region] [clojure.string :as s])
  (:import [javax.swing JFrame JPanel JTextField JTextArea JScrollPane JButton JLabel JPasswordField
            JOptionPane SwingUtilities WindowConstants BorderFactory]
           [java.awt BorderLayout Color Font FlowLayout]
           [java.awt.event ActionListener WindowAdapter]))


(defn ^{:static true :edit "2026-12-20"} machine
  "Creates the console state before POWER ON."
  [dir] (atom {:dir dir :phase :off :image (str (io/file dir "cp249.ckd"))}))


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} stop!
  "Wait for the CP to finish writing shutdown.zip before switching off."
  [m]
  (locking m
    (when-let [stop (get-in @m [:listener :stop])] (stop))
    (when-let [cp (:cp @m)] (.close cp))
    (swap! m #(assoc (select-keys % [:dir :image :worker]) :phase :off))
    "POWER OFF"))


(def ^{:static true :edit "2026-12-20"} help-text
  "Defines help-text for start console and session change."
  (str "NET3270 START 3270 / STATUS / STOP   |   START SCREEN 1-30   |   LOGON   |   TSO guest\n"
       "POWER ON   |   SYSTEM RESET   |   IPL 249   |   STATUS   |   QUERY STATE   |   POWER OFF / SHUTDOWN\n"
       "TSO guest  |  MVSINIT userid (MVS guest console)\n"
       "PASSWORD MAIN   |   PASSWORD OPERATOR   |   LOGIN MAIN   |   CP DISCONNECT   |   LOGOFF\n"
       "FORTVS name A  |  LOAD name  |  START  |  RUN name\n"
       "CC name A / CRUN name A  |  TSO CC src dst / CRUN dst  |  VSE CSOURCE name text / CC name / RUN name\n"
       "XEDIT name type A  |  SCREEN   |   SCREEN GUEST   |   PANEL   |   CICS RUN member [TO VSE] | CICSDEMO SAVE / SHOW / DEMO / AREA / STATUS\n"
       "MSG userid text   |   MSG OPERATOR command   |   SET SMSG ON|OFF   |   SMSG EPROP ONLINE   |   MSG ALL text   |   RECEIVE MSG\n"
       "QUERY IO   |   SMSG SYSLOG LOG 50   |   READ RDR L   |   QUERY RIGHTS   |   LOGON\n"
       "EXEC HETUNZIP A  |  NOTE [user]  |  EXECLOAD name EXEC A  |  EXECLIST  |  EXECDROP name\n"
       "TAPE MOUNT path  |  TAPE READ [name type mode]  |  TAPE FSF / FSR / REWIND / STATUS / UNLOAD\n"
       "UPLOAD / DOWNLOAD name type mode [AUTO|UTF8|UTF-8|TEXT|TEXT273|ASCII|BINARY|DECK|RAW] path\n"
       "ASSEMBLE name (TEXT|TXT|IR|BOTH  |  LOAD name (IR START  |  GENMOD name\n"
       "VSEDEMO  |  SUBMIT COPYJOB JCL A TO VSE  |  RECEIVE VSE  |  QUERY VTOC VSE\n"
       "EXEC CLIENT  |  PANEL CLIENT  |  PANELDEMO  |  EXEC RXPANEL   |   REXX COUNT 5   |   CP MSG OPERATOR QUERY NAMES"))


(defn- ^{:static true :edit "2026-12-28"} confirm-password!
  "Use the active terminal for both fields before committing CP or TSO credentials."
  [secret uid setter]
  (if-let [driver (:panel-driver rx/*io*)]
    (signin/new-password! driver uid setter)
    (console/confirmed! secret setter)))


(defn- ^{:static true :edit "2026-12-20"} tso-command!
  "Holds the TSO input in the guest and requests passwords separately from the command text."
  [m input secret]
  (let [original input input (s/replace-first input #"(?i)^(?:TSO|MVS)\s+" "")
        cmd (s/upper-case input) {:keys [cp tso]} @m {:keys [guest token]} tso
        send #(cp/tso! cp guest :command token cmd %)]
    (if (= cmd "LOGOFF")
      (do (try (cp/tso! cp guest :logout token "" nil) (catch Exception _ nil))
          (swap! m dissoc :tso) "TSO LOGOFF")
      (let [r (if (re-matches #"(?:ADDUSER\s+\S+(?:\s+SPECIAL)?|ALTUSER\s+\S+\s+PASSWORD|PASSWORD)" cmd)
                (confirm-password! secret "TSO" send)
                (ispf/command! #(cp/tso! cp guest :context token "" nil)
                               #(cp/tso! cp guest :command token % nil)
                               #(cp/tso! cp guest :spool token % nil) original))]
        (when (and (= cmd "PASSWORD") r) (swap! m dissoc :tso))
        (str r (when (:tso @m) "\nREADY"))))))


(declare remote-session edt!)


(defn ^{:static true :edit "2026-12-20"} issue!
  "Distributes the input based on the boot phase and the active CMS, VSE or CICS context."
  [m line secret]
  (locking m
    (let [{:keys [tok cp lease]} @m]
      (when (and tok lease (not (cp/attached? cp tok lease)))
        (swap! m dissoc :tok :lease :uid :system :transaction :vse-login)
        (throw (ex-info "Console disconnected" {}))))
    (let [{:keys [phase dir cp tok image cics]} @m
          input (s/trim line) cmd (s/upper-case input)
          [op a b] (s/split cmd #"\s+" 3)
          pwd (commands/password-request cmd)
          new-pass (partial confirm-password! secret)]
      (cond
        (:vse-login @m)
        (let [send #(cp/vse-access! cp tok (:vse-login @m) cmd %)]
          (case cmd
            "LOGOFF" (do (swap! m dissoc :vse-login) "VSE LOGOFF")
            "PASSWORD" (let [r (new-pass "VSE" send)] (swap! m dissoc :vse-login) r)
            (send nil)))
        (and tok (not (:tso @m)) (not (:transaction @m)) (#{"RESETTSO" "RESETVSE"} op))
        (do (check (and secret a b (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" b))
                   "Use RESETTSO or RESETVSE guest userid")
            (new-pass b #(cp/reset-local-password! cp tok op a b %)))
        (and tok (not (:tso @m)) (not (:transaction @m)) (= op "VSELOGON"))
        (do (check (and a b secret) "VSELOGON guest userid")
            (let [login (secret #(cp/vse-access! cp tok {:guest a :id b} nil %))]
              (swap! m assoc :vse-login login)
              (str "VSE " a "/" b " READY")))
        (and tok (not (:tso @m)) (not (:transaction @m)) (= op "VSEUSER"))
        (let [send #(cp/vse-user! cp tok a b %)]
          (if (#{"ADD" "RESET"} a) (new-pass b send) (send nil)))
        (and (not (:guest? @m)) (= op "NET3270"))
        (do (check (and cp (nil? tok)) "Use the operator console after IPL")
            (case a
              "STOP" (do (when-let [f (get-in @m [:listener :stop])] (f))
                         (swap! m dissoc :listener) "3270 OFFLINE")
              "START" (let [[port host] (s/split (or (nth (s/split input #"\s+" 3) 2 nil) "3270") #"\s+")]
                        (check (nil? (:listener @m)) "Already listening")
                        (let [l (ctrl/listen (or host "127.0.0.1") (Integer/parseInt port) #(remote-session m))]
                          (swap! m assoc :listener l)
                          (str "3270 LISTENING " (:port l))))
              (str "3270 " (or (get-in @m [:listener :port]) "OFFLINE"))))
        (and (:remote @m) (not (:local-window @m)) tok (#{"UPLOAD" "DOWNLOAD" "SCREEN" "TAPE" "LOGIN" "LOGON"} op))
        (throw (ex-info "Local console required" {}))
        (:tso @m) (tso-command! m input secret)
        (and (= op "MVSINIT") tok (= :mvs (:system @m)) a (nil? b))
        (confirm-password! secret a #(cp/tso! cp (:uid @m) :init tok a %))
        (= op "TSO")
        (let [guest (or a (when (= :mvs (:system @m)) (:uid @m)))
              _ (check (and cp guest) "TSO guest [userid]")
              auth (fn [id chars]
                     (let [session (cp/tso! cp guest :login nil id chars)]
                       (swap! m assoc :tso (assoc session :guest guest))
                       (str guest " TSO " (:id session) "\nREADY")))]
          (cond (:tso-login rx/*io*) ((:tso-login rx/*io*) guest auth)
                b (secret #(auth b %))
                :else (do (print "Userid> ") (flush)
                          (let [id (read-line)] (secret #(auth id %))))))
        (and tok (= :mvs (:system @m)) (#{"IPL" "SETCPU" "SETSLICE"} op)) (cp/command! cp tok input)
        (and (:guest? @m) (or (#{"POWER" "IPL" "SYSRESET" "SYSTEM" "SHUTDOWN"} op)
                               (and (not tok) (not (#{"LOGIN" "LOGON"} op)))))
        (throw (ex-info "Operator console required" {}))
        pwd
        (let [{:keys [userid route qualified]} pwd]
          (check userid "Usage: PASSWORD userid (enter the password in the separate protected prompt)")
          (check cp "IPL 249 first")
          (check secret "Password prompt required")
          (if tok
            (new-pass userid #(cp/set-password! cp tok userid % route))
            (do (check (and (not qualified) (#{"MAIN" "OPERATOR"} userid)
                            (get-in @(:state cp) [:users userid :protected])
                            (nil? (get-in @(:state cp) [:users userid :credential])))
                       "Initial password only. Use trusted CP console for changes")
                (new-pass userid #(cp/password! cp userid %)))))
        (and tok (= op "CP") (= a "MSG"))
        (cp/command! cp tok input)
        (:transaction @m) (session/command! m cmd)
        (and tok (= :cms (:system @m)) (re-matches #"(?:CP )?DIAL [A-Z0-9@$#]{1,8}" cmd))
        (session/dial! m (last (s/split cmd #"\s+")))
        (and tok cp (= op "CICS") (= a "FULL"))
        (when (session/enter! m b secret) (session/fullscreen! m))
        (and tok cp (= op "CICS") (nil? b) (or (nil? a) (get-in @(:state cp) [:users a :cics])))
        (session/enter! m a secret)
        (and (= op "TAPE") (= a "MOUNT"))
        (do (check (and cp tok b) "CMS login and TAPE MOUNT path required")
            (cp/mount-het! cp tok (last (s/split input #"\s+" 3))))
        (#{"UPLOAD" "DOWNLOAD"} op) (transfer/command! cp tok input)
        (and tok (cp/editing? cp tok) (not= op "SCREEN")) (cp/interactive! cp tok line)
        (and (= "HELP" cmd) (nil? tok)) help-text
        (and (= "STATUS" cmd) (not= :mvs (:system @m))) (str "CPU 00    " (s/upper-case (name phase))
                              (when cp "\nDASD 0249  ONLINE    IPL COMPLETE    ENTRY 00000400\nCONTROL PROGRAM ACTIVE    3278-2 AVAILABLE")
                              (when tok (str "\nCMS USER  " (:uid @m))))
        (and (not (:guest? @m)) (nil? tok) (= "QUERY STATE" cmd))
        (str dir (when cp (str "    Generation " @(:saved (:runtime cp)))))
        (#{"SHUTDOWN" "POWER OFF"} cmd) (stop! m)
        (= "POWER ON" cmd) (do (check (= phase :off) "Already powered")
                               (swap! m assoc :phase :ready) "CHECKS COMPLETE  /  DEVICE 249 READY")
        (#{"SYSTEM RESET" "SYSRESET"} cmd)
        (do (check (not= phase :off) "POWER ON first") (stop! m)
            (swap! m assoc :phase :ready) "RESET COMPLETE")
        (or (= "IPL" op) (and (= "LOAD" op) (not tok)))
        (do (check (= phase :ready) "Power on or reset first")
            (check (and (not (:guest? @m)) (nil? tok) (nil? cp)) "Local offline operator only")
            (check (#{"249" "0249"} a) "Only 249 is configured")
            (let [host (cp/open! dir image) boot (:boot host)]
              (reset! (:archive (:runtime host)) true)
              (swap! m assoc :cp host :region-cache (atom {}) :boot boot :phase :running :cics (delay (region/disk-region host (str dir "/cics.img"))))
              (let [{:keys [rc output error]} (:sysprof host)]
                (str "IPL1  24 BYTES   /   IPL2  144 BYTES   /   PSW 00080000 00000400\nCP READY  /  CMS AVAILABLE"
                     (when rc (str "\nSYSPROF EXEC A RC " rc "\n" (or error (s/join "\n" output))))))))
        :else
        (do
          (check cp "IPL 249 first")
          (case op
            ("LOGIN" "LOGON") (do (check (not tok) "Log off first")
                        (let [authenticate (fn [uid chars]
                                     (let [[t lease resumed?] (cp/logon-console! cp uid chars (:console-id @m))
                                           system (get-in @(:live cp) [t :system])]
                                       (swap! m assoc :tok t :lease lease :uid uid :system system)
                                       (str uid (if resumed? "  RECONNECTED" (case system :mvs "  MVS IPL REQUIRED" :vse "  DOS/VSE READY" "  CMS READY")))))
                              pending (fn [uid]
                                        (when (or (not (:remote @m)) (:local-window @m))
                                          (cp/initial-login cp uid)))
                              auth (fn [uid chars]
                                     (if-let [ticket (and (zero? (alength ^chars chars)) (pending uid))]
                                       (new-pass uid (fn [value]
                                                       (cp/enroll! cp uid ticket value)
                                                       (authenticate uid value)))
                                       (authenticate uid chars)))
                              named (fn [uid] (if (pending uid) (auth uid (char-array 0))
                                                (secret #(auth uid %))))]
                          (if a (named a)
                            (cond (:login rx/*io*) ((:login rx/*io*) auth)
                              (SwingUtilities/isEventDispatchThread) (display/login! auth) :else
                              (do (print "Username> ") (flush)
                                  (let [uid (s/upper-case (read-line))] (named uid)))))))
            (do (check tok "LOGIN required")
                (case op
                  "LOGOFF" (do (try (cp/command! cp tok "LOGOFF")
                                    (finally (when-not (get @(:live cp) tok) (swap! m dissoc :tok :uid :system)))) "LOGOFF")
                  "PRINT3270" (let [screen (if-let [f (get-in @m [:grid :model])] (edt! f) (cp/screen cp tok))
                                    record (ctrl/stream screen)]
                                (cp/print-stream! cp tok record))
                  "SCREEN" (do (display/open! cp tok (if (= a "GUEST") :guest :command)) "3270 ATTACHED")
                  "RUNASM" (cp/execute! cp tok (assets/text (case a "FORTRAN" "examples/fortran.asm"
                                                           "OPERATOR" "examples/operator.asm")))
                  "VSEDEMO" (lab/vse-demo! cp tok)
                  "PANELDEMO" (if (= a "LIST") (lab/install-list-examples! cp tok) (lab/install-demo! cp tok))
                  "PANEL" (do (when-not (:grid @m) (display/open! cp tok :guest))
                              (let [work (cp/launch! cp tok (if a (cp/command! cp tok (str "TYPE " a " ASSEMBLE A")) (assets/text "examples/panel.asm")))]
                                (swap! m assoc :job work) "PANEL STARTED   /   PF3 TO RETURN"))
                  "RESULT" (when-let [job (:job @m)] (if (.isDone job) (.get job) "WAITING"))
                  "CICSDEMO" (case a
                           "STATUS" (do (check (rights/allowed? @(:state cp) (:uid @m) "CICS STATUS" [] "DIRECT") "Operator required")
                                        (dissoc (region/snapshot @cics) :file :cwa))
                           "DEMO" (do (display/open! cp tok :guest)
                                      (swap! m assoc :job (future (region/run! @cics tok "T001" a)))
                                      "DEMO STARTED   /   PF3 TO RETURN")
                           (let [result (region/run! @cics tok "T001" a)]
                             (when (and (not (:remote @m)) (= a "SHOW") (zero? (:rc result))) (display/open! cp tok :guest))
                             result))
                  (try (cp/interactive! cp tok input)
                       (finally
                         (when (and (:lease @m) (not (cp/attached? cp tok (:lease @m))))
                           (swap! m dissoc :tok :lease :uid :system))))))))))))


(defn- ^{:static true :edit "2026-12-20"} field-dialog!
  "Only holds the associated document. Other guest windows remain operable during input."
  [frame title field]
  (let [pane (JOptionPane. field JOptionPane/QUESTION_MESSAGE JOptionPane/OK_CANCEL_OPTION)
        dialog (.createDialog pane frame title)]
    (try
      (.setModalityType dialog java.awt.Dialog$ModalityType/DOCUMENT_MODAL)
      (.setVisible dialog true)
      (= JOptionPane/OK_OPTION (.getValue pane))
      (finally (.dispose dialog)))))


(defn- ^{:static true :edit "2026-12-20"} password
  "Captures the password separately from the command text and deletes the input buffer even when it is canceled."
  [frame f]
  (let [field (JPasswordField. 24)]
    (try
      (when (field-dialog! frame "Password" field)
        (let [v (.getPassword field)]
          (try (f v) (finally (java.util.Arrays/fill ^chars v (char 0))))))
      (finally (.setText field "")))))


(defn- ^{:static true :edit "2026-12-20"} rexx-input
  "Delivers an input to the calling REXX program of the session."
  [frame]
  (let [field (JTextField. 32)]
    (when (field-dialog! frame "REXX input" field) (.getText field))))


(defn ^{:static true :edit "2026-12-20"} edt!
  "Creates swing components only on the Event Dispatch Thread."
  [f]
  (if (SwingUtilities/isEventDispatchThread) (f)
    (let [task (java.util.concurrent.FutureTask. ^java.util.concurrent.Callable f)]
      (SwingUtilities/invokeLater task)
      (try (.get task) (catch java.util.concurrent.ExecutionException e (throw (.getCause e)))))))


(defn ^{:static true :edit "2026-12-20"} worker
  "One serial command stream per window. The CP processor pool remains available for guest programs."
  [label]
  (java.util.concurrent.Executors/newSingleThreadExecutor
   (reify java.util.concurrent.ThreadFactory
     (newThread [_ runnable] (doto (Thread. runnable (str "ESA390-" label "-" (java.util.UUID/randomUUID)))
                               (.setDaemon true))))))


(defn ^{:static true :edit "2026-12-20"} guest-machine
  "Shares CP, IPL and region with the main console. login, tokens and dialog state remain private."
  [root]
  (let [state @root]
    (check (and (:cp state) (= :running (:phase state))) "IPL 249 first")
    (atom (assoc (select-keys state [:dir :cp :image :phase :cics :region-cache])
                 :guest? true :worker (worker "Logon")))))


(defn ^{:static true :edit "2026-12-20"} disconnect!
  "Separates only the sessions belonging to the window, even with waiting terminal input."
  [m]
  (let [{:keys [cp tok transaction worker]} @m]
    (swap! m dissoc :vse-login)
    (when (:tso @m) (tso-command! m "LOGOFF" nil))
    (when cp
      (locking cp
        (doseq [t (distinct (remove nil? [tok (:tok transaction)]))]
          (when-let [uid (when (or (not= t tok) (cp/attached? cp t (:lease @m)))
                           (get-in @(:live cp) [t :uid]))]
            (log/record! cp uid "INFO" "DISCONNECT")
            (when-let [state (get-in @(:live cp) [t :mvs-state])] (swap! state assoc :ready false))
            (swap! (:live cp) dissoc t)))
        (.notifyAll cp)))
    (swap! m dissoc :tok :uid :system :transaction)
    (when worker (.shutdown worker))))


(defn- ^{:static true :edit "2026-12-20"} secret!
  "Read the password in the window and perform the expensive check on the session worker."
  [frame f]
  (when-let [chars (edt! #(password frame aclone))]
    (try (f chars) (finally (java.util.Arrays/fill ^chars chars (char 0))))))


(defn- ^{:static true :edit "2026-12-20"} login-dialog!
  "Copies the hidden input only until authentication on the session worker."
  [frame auth & [panel]]
  (when-let [[uid chars] (edt! #(binding [display/*owner* frame]
                                  (display/login! (fn [id value] [id (aclone value)]) panel)))]
    (try (auth uid chars) (finally (java.util.Arrays/fill ^chars chars (char 0))))))


(declare show-console! open-window!)


(defn ^{:static true :edit "2026-12-20"} console-panel
  "Gives commands to the windowworker, only the interface and the dialogs run on the swing thread."
  [m frame]
  (let [{:keys [guest? worker]} @m
        output (JTextArea. 23 84) input (JTextField.)
        header (JLabel. (if guest? "  VM / CMS      LOGON" "  PROCESSOR 00       ESA/390       DASD 249       POWER OFF"))
        body (JPanel. (BorderLayout. 0 10)) bottom (JPanel. (BorderLayout. 0 8))
        buttons (JPanel. (FlowLayout. FlowLayout/LEFT))
        bg (Color. 7 22 26) cyan (Color. 127 222 232) green (Color. 155 245 172)
        font (Font. "Monospaced" Font/PLAIN 16)
        busy (atom false)
        append (fn [txt] (.append output (str txt "\n"))
                 (.setCaretPosition output (.getLength (.getDocument output))))
        submit (fn [line]
                 (let [cmd (s/upper-case (s/trim line)) login? (re-matches #"LOG(?:IN|ON)(?:\s+\S+)?" cmd)]
                   (.setText input "")
                   (cond
                     (and (not guest?) (re-matches #"(?:START +)?SCREEN(?: +[0-9]+)?" cmd))
                     (try (let [n (or (some-> (re-find #"[0-9]+" cmd) parse-long) 1)]
                            (check (<= 1 n 30) "START SCREEN [1-30]")
                            (dotimes [_ n] (open-window! m "LOGIN")))
                          (catch Exception e (append (.getMessage e))))
                     (and (not (:remote @m)) (not (:tso @m)) (re-matches #"TSO(?:\s+\S+)?" cmd))
                     (try (open-window! m
                                         (if (and (= cmd "TSO") (= :mvs (:system @m))) (str "TSO " (:uid @m)) cmd))
                          (catch Exception e (append (.getMessage e))))
                     (and (not (:remote @m)) login? (not (:tso @m))) (try (open-window! m (s/replace-first cmd #"^LOGON" "LOGIN"))
                                 (catch Exception e (append (.getMessage e))))
                     (or (s/blank? cmd) @busy) nil
                     :else
                     (do
                       (when-let [flag (get-in @m [:grid :halt])] (reset! flag false))
                       (reset! busy true)
                       (.setEnabled input false)
                       (.execute worker
                        (fn []
                          (let [old (or (:tok @m) (:tso @m))
                                before (and old (get-in @(:live (:cp @m)) [old :editor]))
                                reply (try
                                        (binding [rx/*io*
                                                  {:halt-requested? (when-let [flag (get-in @m [:grid :halt])]
                                                                      #(compare-and-set! flag true false))
                                                   :echo (fn [x] (SwingUtilities/invokeLater #(append x)))
                                                   :tso-login (when (:remote @m)
                                                                (fn [guest auth]
                                                                  (let [driver (fn [screen input _] ((get-in @m [:grid :panel]) screen input))]
                                                                    (when-let [v (signin/ask! driver (display/tso-panel guest) nil)]
                                                                      (let [chars (.toCharArray (get v :pass ""))]
                                                                        (try (auth (s/upper-case (:user v)) chars)
                                                                             (finally (java.util.Arrays/fill chars (char 0)))))))))
                                                   :input (or (get-in @m [:grid :input]) (fn [] (edt! #(rexx-input frame))))
                                                   :panel-driver (fn [screen terminal _]
                                                                   (if-let [show (get-in @m [:grid :panel])]
                                                                     (show screen terminal)
                                                                     (edt! #(binding [display/*owner* frame]
                                                                              (display/panel-dialog! screen terminal)))))}]
                                          (cond
                                            (and guest? (not (:grid @m)) (not (:tso @m)) (#{"UPLOAD" "DOWNLOAD"} cmd))
                                            (when-let [params (edt! #(transfer/choose! frame (:cp @m) (:tok @m) cmd))]
                                              (apply transfer/transfer! params))
                                            :else (issue! m line (if-let [panel (get-in @m [:grid :panel])]
                                                                  #(signin/password! (fn [screen terminal _] (panel screen terminal)) %)
                                                                  #(secret! frame %)))))
                                        (catch Exception e
                                          (when-let [host (:cp @m)]
                                            (log/record! host (:uid @m) "ERROR" (str "CONSOLE " (.getSimpleName (class e)))))
                                          (str "CHECK    " (.getMessage e))))
                                {:keys [tok uid phase system cp transaction]} @m]
                            (when (and (not (:grid @m)) tok (not before) (get-in @(:live cp) [tok :editor]))
                              (display/open! cp tok :command))
                            (SwingUtilities/invokeLater
                             (fn []
                               (reset! busy false)
                               (.setEnabled input true)
                               (if (= :clear-screen reply) (.setText output "")
                                (if-let [status (first (rx/program-lines reply false))]
                                 (append status)
                                 (append (str "\n==> " (if (:tso @m) line (commands/safe-password-line line)) "\n" (cond
                                                             (and (:grid @m) (re-find #"^(LIST\s+FILES?|LISTFILES?|FILELIST)(?:\s|$)" cmd) (vector? reply))
                                                             (if (seq reply) (s/join "\n" reply) "No files")
                                                             (and (:grid @m) tok (get-in @(:live cp) [tok :editor])) ""
                                                             :else (rx/summary reply))))))
                               (.setText header (if-let [t (:tso @m)] (str "TSO  " (:guest t) "  " (:id t)) (str (if guest? "  SESSION   " "  OPERATOR   ") uid "   "
                                                    (if transaction "CICS" (s/upper-case (name (or system phase)))))))
                               (.setVisible buttons (and (not (:tso @m)) (nil? transaction) (not (#{:vse :mvs} system))))
                               (when (and frame guest? old (nil? tok) (not (:tso @m))) (.dispose frame))
                               (.requestFocusInWindow (or (get-in @m [:grid :view]) input)))))))))))
        listener (fn [f] (reify ActionListener (actionPerformed [_ _] (f))))]
    (doseq [p [body bottom buttons input output header]]
      (.setBackground p bg) (.setFont p font) (.setForeground p cyan))
    (.setEditable output false) (.setLineWrap output true) (.setForeground output green)
    (.setCaretColor input cyan)
    (.setText output (if guest? "" (str "SYSTEM OPERATOR   •   POWER ON   /   IPL 249   /   LOGON\n\n" help-text "\n")))
    (.setBorder body (BorderFactory/createEmptyBorder 16 16 14 16))
    (.addActionListener input (listener #(submit (.getText input))))
    (doseq [label (if guest? ["SCREEN" "UPLOAD" "DOWNLOAD" "STATUS" "HELP" "LOGOFF"]
                      ["POWER ON" "SYSTEM RESET" "IPL 249" "STATUS" "LOGON" "SCREEN 5" "HELP" "POWER OFF"])]
      (let [b (JButton. label)] (.addActionListener b (listener #(submit label))) (.add buttons b)))
    (.add bottom buttons BorderLayout/NORTH) (.add bottom input BorderLayout/CENTER)
    (.add body header BorderLayout/NORTH) (.add body (JScrollPane. output) BorderLayout/CENTER)
    (.add body bottom BorderLayout/SOUTH)
    {:body body :input input :output output :header header :buttons buttons :submit submit :busy busy}))


(defn ^{:static true :edit "2026-12-21"} connection-cycle
  "Bind one controller connection to an ordinary guest grid and the existing authentication route."
  [root login-cmd local? & [console-id]]
  (let [m (guest-machine root) {:keys [worker cp]} @m
        closed (atom false)
        ui (edt! #(console-panel m nil))
        make-grid (fn [] (grid/terminal m (:output ui) (:submit ui) (:busy ui)))
        login (edt! make-grid)
        driver (fn [screen input _] ((:panel login) screen input))
        ask (fn [panel preset auth]
              (loop []
                (when-let [values (signin/credentials! driver panel preset)]
                  (let [chars (.toCharArray (get values :pass ""))
                        result (try (auth (s/upper-case (s/trim (get values :user ""))) chars)
                                    (catch Exception _ nil)
                                    (finally (java.util.Arrays/fill chars (char 0))))]
                    (or result (when-not @closed (recur)))))))]
    (swap! m assoc :grid login :console-id console-id :remote true :local-window local?)
    (.execute worker
      (fn []
        (try
          (let [reply (binding [rx/*io* {:login #(ask (signin/session-panel (:login-screen @(:state cp))) (second (s/split login-cmd #"\s+")) %)
                                         :tso-login (fn [guest auth] (ask (display/tso-panel guest) nil auth))
                                         :panel-driver driver}] (issue! m (if (s/starts-with? login-cmd "TSO") login-cmd "LOGIN") nil))]
            (if-not (or (:tok @m) (:tso @m)) (reset! closed true)
              (edt! (fn []
                      (when-not @closed
                        ((:close login))
                        (let [v (make-grid)]
                          (.append (:output ui) (str reply "\n"))
                          (swap! m assoc :grid v :connected true)
                          ((:start v))))))))
          (catch Exception e
            (when-not @closed (ctrl/report-failure! "logon worker" e))
            (reset! closed true)))))
    {:model #(edt! (fn [] ((:model (:grid @m)))))
     :handle (fn [& args] (edt! #(try (apply (:handle (:grid @m)) args) (catch Exception _ nil))))
     :closed #(or @closed (not (.isOpen (:channel cp))))
     :again #(and (:connected @m) (not (:tso @m)) (not (cp/attached? cp (:tok @m) (:lease @m))))
     :close (fn [] (reset! closed true)
              (edt! #((:close (:grid @m))))
              (.execute worker #(disconnect! m)))}))


(defn ^{:static true :edit "2026-12-21"} remote-session
  "Recycle the guest after logout while retaining the window and TCP connection."
  ([root] (remote-session root "LOGIN" false))
  ([root cmd local?]
   (let [console-id (atom nil)
         cycle! #(connection-cycle root % local? console-id)
         current (atom (cycle! cmd))]
     {:closed (fn []
                (when ((:again @current))
                  ((:close @current))
                  (reset! current (cycle! (if (s/starts-with? cmd "TSO") cmd "LOGIN"))))
                ((:closed @current)))
      :model #((:model @current))
      :handle (fn [& args] (apply (:handle @current) args))
      :close #((:close @current))})))


(defn ^{:static true :edit "2026-12-21"} open-window!
  "Create a controller-backed local guest."
  [root cmd]
  (check (= :running (:phase @root)) "IPL 249 first")
  (ctrl/local! #(remote-session root cmd true)))


(defn ^{:static true :edit "2026-12-20"} show-console!
  "Opens an independent guest window or the Operator console. FORCE and Reset close invalid sessions."
  [m login]
  (let [guest? (:guest? @m)
        frame (JFrame. (if guest? "VM / CMS  ·  Logon" "ES/9000  ·  Operator"))
        {:keys [body input output header buttons submit busy]} (console-panel m frame)
        executor (:worker @m)
        monitor (javax.swing.Timer. 250
                 (reify ActionListener
                   (actionPerformed [_ _]
                     (let [{:keys [tok cp]} @m]
                       (when (and guest? (or (not (.isOpen (:channel cp)))
                                             (and tok (not (get @(:live cp) tok)))))
                         (.dispose frame))))))]
    (.setContentPane frame body)
    (.setDefaultCloseOperation frame WindowConstants/DISPOSE_ON_CLOSE)
    (.addWindowListener frame
      (proxy [WindowAdapter] []
        (windowIconified [_] (when-let [v (get-in @m [:grid :visible])] (reset! v false)))
        (windowDeiconified [_] (when-let [v (get-in @m [:grid :visible])] (reset! v true)))
        (windowClosed [_]
          (when-let [close (get-in @m [:grid :close])] (close))

          (.stop monitor)
          (.execute executor (fn [] (if guest? (disconnect! m) (do (stop! m) (.shutdown executor))))))))
    (.pack frame) (.setLocationByPlatform frame true) (icon/install! frame) (.setVisible frame true)
    (if guest?
      (do
        (.setEnabled input false) (.setVisible buttons false) (.start monitor)
        (.execute executor
          (fn []
            (try
              (let [terminal (edt! (fn []
                                      (let [v (grid/terminal m output submit busy)]
                                        (swap! m assoc :grid v)
                                        (.setContentPane frame (:view v)) (.pack frame) (if (.isDisplayable frame) ((:start v)) ((:close v))) v)))
                    driver (fn [screen input _] ((:panel terminal) screen input))
                    ask (fn [panel preset auth]
                          (loop [error? false]
                            (let [_ (when error? (edt! #(.setTitle frame "Logon failed  /  Retry or ESC")))]
                              (when-let [values (signin/credentials! driver panel (when-not error? preset))]
                                (let [chars (.toCharArray (get values :pass ""))
                                      result (try (auth (s/upper-case (s/trim (get values :user ""))) chars)
                                                  (catch Exception _ nil)
                                                  (finally (java.util.Arrays/fill chars (char 0))))]
                                  (if result result (recur true)))))))
                    tso? (s/starts-with? login "TSO")
                    preset (when-not tso? (second (s/split login #"\s+")))
                    reply (binding [rx/*io* {:login #(ask (signin/session-panel (:login-screen @(:state (:cp @m)))) preset %)
                                             :tso-login (fn [guest auth] (ask (display/tso-panel guest) nil auth))
                                             :input (:input terminal) :panel-driver driver}]
                            (issue! m (if tso? login "LOGIN") #(signin/password! driver %)))]
                (SwingUtilities/invokeLater
                 (fn []
                   (if-not (or (:tok @m) (:tso @m)) (.dispose frame)
                     (let [title (if-let [t (:tso @m)] (str "TSO  " (:guest t) "  " (:id t)) (str (case (:system @m) :mvs "MVS" :vse "DOS/VSE" "VM/CMS") "  ·  " (:uid @m)))]
                       (.setTitle frame title) (.setText header (str "  " title))
                       (.append output (str reply "\n"))
                       (.setVisible buttons (and (not (:tso @m)) (not (#{:vse :mvs} (:system @m)))))
                       (.setEnabled input true)
                       (if (.isDisplayable frame)
                         (let [_ ((:close terminal)) terminal (grid/terminal m output submit busy)]
                           (swap! m assoc :grid terminal)
                           (.setContentPane frame (:view terminal))
                           (.pack frame)
                           (reset! (:visible terminal) (zero? (bit-and JFrame/ICONIFIED (.getExtendedState frame))))
                           ((:start terminal)))
                         (.requestFocusInWindow input)))))))
              (catch Exception e
                (SwingUtilities/invokeLater
                 (fn [] (when (.isDisplayable frame) (JOptionPane/showMessageDialog frame (.getMessage e)) (.dispose frame)))))))))
      (.requestFocusInWindow input))
    frame))


(defn ^{:static true :edit "2026-12-20"} desktop!
  "Starts the standalone operator window with its own command worker."
  [m]
  (swap! m assoc :worker (worker "Operator"))
  (show-console! m nil))


(defn ^{:static true :edit "2026-12-20"} -main
  "Selects graphical console or text operation and the CP directory."
  [& args]
  (if (= "--terminal" (first args))
    (ctrl/client! (or (second args) "127.0.0.1") (Integer/parseInt (nth args 2 "3270")))
    (let [dir (store/location args (if (assets/resource "native/cp249.ckd")
                                    (str (System/getProperty "user.home") "/.esa390/cp-home") "cp-home"))
        root (java.io.File. dir)
        _ (when-let [message (version/config-conflict root)]
            (binding [*out* *err*] (println message))
            (when-not (or (some #{"--text"} args) (java.awt.GraphicsEnvironment/isHeadless))
              (JOptionPane/showMessageDialog nil message "ESA/390 migration required" JOptionPane/WARNING_MESSAGE))
            (System/exit 12))
        _ (when-not (.isFile (java.io.File. root "cp.edn"))
            (.mkdirs (.getParentFile root))
            (lab/create! dir))
        image (io/file root "cp249.ckd")
        _ (check (not (.exists (io/file root ".initializing"))) "Incomplete state directory")
        m (machine dir)]
    (swap! m assoc :image (str image))
    (.addShutdownHook (Runtime/getRuntime) (Thread. (fn [] (when-let [host (:cp @m)] (.close host))) "CP-shutdown"))
    (if (or (some #{"--text"} args) (java.awt.GraphicsEnvironment/isHeadless))
      (console/utf8-console (fn [] (try (println help-text)
           (loop [] (print "==> ") (flush)
             (when-let [line (read-line)]
               (when-not (and (nil? (:transaction @m)) (= "EXIT" (s/upper-case line)))
                 (try (let [r (binding [rx/*io* {:echo rx/print-line :input read-line}] (issue! m line console/secret))] (println (rx/summary r))) (catch Exception e (println (.getMessage e))))
                 (recur))))
           (finally (stop! m) (shutdown-agents)))))
      (SwingUtilities/invokeLater #(desktop! m))))))
