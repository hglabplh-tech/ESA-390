;; es9000.clj — Startkonsole und Sitzungswechsel.
;; MAINTENANCE.md
(ns esa390.es9000
  (:gen-class)
  (:require [esa390.rights :as rights] [esa390.syslog :as log] [cics.session :as session] [esa390.transfer :as transfer] [esa390.lab :as lab] [esa390.assets :as assets] [esa390.rexx.runtime :as rx] [esa390.ipl :as ipl] [esa390.cp :as cp] [esa390.display :as display]
            [esa390.console :as console] [cics.region :as region] [clojure.string :as s])
  (:import [javax.swing JFrame JPanel JTextField JTextArea JScrollPane JButton JLabel JPasswordField
            JOptionPane SwingUtilities WindowConstants BorderFactory]
           [java.awt BorderLayout Color Font FlowLayout]
           [java.awt.event ActionListener WindowAdapter]))


(defn ^{:static true :edit "2026-12-20"} machine
  "Erzeugt den Konsolenzustand vor POWER ON."
  [dir] (atom {:dir dir :phase :off :image @assets/ipl-file}))


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} stop!
  "Schließt die laufende Instanz und ihre Geräte."
  [m]
  (locking m
    (when-let [cp (:cp @m)] (.close cp))
    (swap! m #(assoc (select-keys % [:dir :image :worker]) :phase :off))
    "POWER OFF"))


(def ^{:static true :edit "2026-12-20"} help-text
  "Datenbindung help-text für Startkonsole und Sitzungswechsel."
  (str "POWER ON   |   SYSTEM RESET   |   IPL 249   |   STATUS   |   POWER OFF\n"
       "PASSWORD MAIN   |   PASSWORD OPERATOR   |   LOGIN MAIN   |   LOGOFF\n"
       "XEDIT name type A  |  SCREEN   |   SCREEN GUEST   |   PANEL   |   CICS SAVE / SHOW / DEMO / AREA / STATUS\n"
       "SET SMSG ON|OFF   |   SMSG EPROP ONLINE   |   MSG ALL text   |   RECEIVE MSG\n"
       "QUERY IO   |   SMSG SYSLOG LOG 50   |   READ RDR L   |   QUERY RIGHTS   |   LOGON\n"
       "TAPE MOUNT path  |  TAPE READ [name type mode]  |  TAPE FSF / FSR / REWIND / STATUS / UNLOAD\n"
       "UPLOAD / DOWNLOAD name type mode [AUTO|TEXT|TEXT273|ASCII|BINARY|DECK|RAW] path\n"
       "ASSEMBLE name (TEXT|TXT|IR|BOTH  |  LOAD name (IR START  |  GENMOD name\n"
       "VSEDEMO  |  SUBMIT COPYJOB JCL A TO VSE  |  RECEIVE VSE  |  QUERY VTOC VSE\n"
       "EXEC CLIENT  |  PANEL CLIENT  |  PANELDEMO  |  EXEC RXPANEL   |   REXX COUNT 5   |   CP MSG OPERATOR QUERY NAMES"))


(defn ^{:static true :edit "2026-12-20"} issue!
  "Verteilt die Eingabe anhand der Bootphase und des aktiven CMS-, VSE- oder CICS-Kontexts."
  [m line secret]
  (locking m
    (let [{:keys [phase dir cp tok image cics]} @m
          input (s/trim line) cmd (s/upper-case input)
          [op a b] (s/split cmd #"\s+" 3)]
      (cond
        (and (:guest? @m) (or (#{"POWER" "IPL" "SYSRESET" "SYSTEM"} op)
                               (and (not tok) (not (#{"LOGIN" "LOGON"} op)))))
        (throw (ex-info "Operator console required" {}))
        (:transaction @m) (session/command! m cmd)
        (and tok cp (= op "CICS") (or (nil? a) (get-in @(:state cp) [:users a :cics])))
        (session/enter! m a secret)
        (and tok (re-matches #"(?:CP\s+)?(?:(?:MSG\s+OPERATOR|ADMIN)\s+)?PASSWORD\s+[A-Z0-9@$#]{1,8}" cmd))
        (do (check tok "LOGIN required")
            (secret #(cp/set-password! cp tok (last (s/split cmd #"\s+")) %
                                       (or (second (re-find #"(MSG)\s+OPERATOR" cmd)) "DIRECT"))))
        (and (= op "TAPE") (= a "MOUNT"))
        (do (check (and cp tok b) "CMS login and TAPE MOUNT path required")
            (cp/mount-het! cp tok (last (s/split input #"\s+" 3))))
        (#{"UPLOAD" "DOWNLOAD"} op) (transfer/command! cp tok input)
        (and tok (cp/editing? cp tok) (not= op "SCREEN")) (cp/interactive! cp tok line)
        (= "HELP" cmd) help-text
        (= "STATUS" cmd) (str "CPU 00    " (s/upper-case (name phase))
                              (when cp "\nDASD 0249  ONLINE    IPL COMPLETE    ENTRY 00000400\nCONTROL PROGRAM ACTIVE    3278-2 AVAILABLE")
                              (when tok (str "\nCMS USER  " (:uid @m))))
        (= "POWER OFF" cmd) (stop! m)
        (= "POWER ON" cmd) (do (check (= phase :off) "Already powered")
                               (swap! m assoc :phase :ready) "CHECKS COMPLETE  /  DEVICE 249 READY")
        (#{"SYSTEM RESET" "SYSRESET"} cmd)
        (do (check (not= phase :off) "POWER ON first") (stop! m)
            (swap! m assoc :phase :ready) "RESET COMPLETE")
        (or (= "IPL" op) (and (= "LOAD" op) (not tok)))
        (do (check (= phase :ready) "Power on or reset first")
            (check (#{"249" "0249"} a) "Only 249 is configured")
            (let [boot (ipl/load! image) host (cp/open! dir)]
              (swap! m assoc :cp host :region-cache (atom {}) :boot boot :phase :running :cics (delay (region/disk-region host (str dir "/cics.img"))))
              "IPL1  24 BYTES   /   IPL2  144 BYTES   /   PSW 00080000 00000400\nCP READY  /  CMS AVAILABLE"))
        :else
        (do
          (check cp "IPL 249 first")
          (case op
            "PASSWORD" (do (check (and (nil? tok) (#{"MAIN" "OPERATOR"} a)
                                       (get-in @(:state cp) [:users a :protected])
                                       (nil? (get-in @(:state cp) [:users a :credential])))
                                  "Initial password only. Use trusted CP console for changes")
                           (secret #(cp/password! cp a %)))
            ("LOGIN" "LOGON") (do (check (not tok) "Log off first")
                        (let [auth (fn [uid chars]
                                     (let [t (cp/logon! cp uid chars)
                                           system (cp/command! cp t "QUERY SYSTEM")]
                                       (swap! m assoc :tok t :uid uid :system system)
                                       (str uid (if (= :vse system) "  DOS/VSE READY" "  CMS READY"))))]
                          (if a (secret #(auth a %))
                            (cond (:login rx/*io*) ((:login rx/*io*) auth)
                              (SwingUtilities/isEventDispatchThread) (display/login! auth) :else
                              (do (print "Username> ") (flush)
                                  (let [uid (s/upper-case (read-line))] (secret #(auth uid %))))))))
            (do (check tok "LOGIN required")
                (case op
                  "LOGOFF" (do (try (cp/command! cp tok "LOGOFF")
                                    (finally (when-not (get @(:live cp) tok) (swap! m dissoc :tok :uid :system)))) "LOGOFF")
                  "SCREEN" (do (display/open! cp tok (if (= a "GUEST") :guest :command)) "3270 ATTACHED")
                  "RUNASM" (cp/execute! cp tok (assets/text (case a "FORTRAN" "examples/fortran.asm"
                                                           "OPERATOR" "examples/operator.asm")))
                  "VSEDEMO" (lab/vse-demo! cp tok)
                  "PANELDEMO" (lab/install-demo! cp tok)
                  "PANEL" (do (display/open! cp tok :guest)
                              (let [work (cp/launch! cp tok (if a (cp/command! cp tok (str "TYPE " a " ASSEMBLE A")) (assets/text "examples/panel.asm")))]
                                (swap! m assoc :job work) "PANEL STARTED   /   PF3 TO RETURN"))
                  "RESULT" (when-let [job (:job @m)] (if (.isDone job) (.get job) "WAITING"))
                  "CICS" (case a
                           "STATUS" (do (check (rights/allowed? @(:state cp) (:uid @m) "CICS STATUS" [] "DIRECT") "Operator required")
                                        (dissoc (region/snapshot @cics) :file :cwa))
                           "DEMO" (do (display/open! cp tok :guest)
                                      (swap! m assoc :job (future (region/run! @cics tok "T001" a)))
                                      "DEMO STARTED   /   PF3 TO RETURN")
                           (let [result (region/run! @cics tok "T001" a)]
                             (when (and (= a "SHOW") (zero? (:rc result))) (display/open! cp tok :guest))
                             result))
                  (cp/interactive! cp tok input)))))))))


(defn- ^{:static true :edit "2026-12-20"} field-dialog!
  "Hält nur das zugehörige Dokument an. Andere Gastfenster bleiben während der Eingabe bedienbar."
  [frame title field]
  (let [pane (JOptionPane. field JOptionPane/QUESTION_MESSAGE JOptionPane/OK_CANCEL_OPTION)
        dialog (.createDialog pane frame title)]
    (try
      (.setModalityType dialog java.awt.Dialog$ModalityType/DOCUMENT_MODAL)
      (.setVisible dialog true)
      (= JOptionPane/OK_OPTION (.getValue pane))
      (finally (.dispose dialog)))))


(defn- ^{:static true :edit "2026-12-20"} password
  "Erfasst das Passwort getrennt vom Kommandotext und löscht den Eingabepuffer auch bei Abbruch."
  [frame f]
  (let [field (JPasswordField. 24)]
    (try
      (when (field-dialog! frame "Password" field)
        (let [v (.getPassword field)]
          (try (f v) (finally (java.util.Arrays/fill ^chars v (char 0))))))
      (finally (.setText field "")))))


(defn- ^{:static true :edit "2026-12-20"} rexx-input
  "Liefert eine Eingabe an das aufrufende REXX-Programm der Sitzung."
  [frame]
  (let [field (JTextField. 32)]
    (when (field-dialog! frame "REXX input" field) (.getText field))))


(defn ^{:static true :edit "2026-12-20"} edt!
  "Erzeugt Swing-Komponenten nur auf dem Event Dispatch Thread. Der Gast wartet auf das Dialogergebnis."
  [f]
  (if (SwingUtilities/isEventDispatchThread) (f)
    (let [task (java.util.concurrent.FutureTask. ^java.util.concurrent.Callable f)]
      (SwingUtilities/invokeLater task)
      (try (.get task) (catch java.util.concurrent.ExecutionException e (throw (.getCause e)))))))


(defn ^{:static true :edit "2026-12-20"} worker
  "Ein serieller Befehlsstrom pro Fenster. Der CP-Prozessorpool bleibt für Gastprogramme verfügbar."
  [label]
  (java.util.concurrent.Executors/newSingleThreadExecutor
   (reify java.util.concurrent.ThreadFactory
     (newThread [_ runnable] (doto (Thread. runnable (str "ESA390-" label "-" (java.util.UUID/randomUUID)))
                               (.setDaemon true))))))


(defn ^{:static true :edit "2026-12-20"} guest-machine
  "Teilt CP, IPL und Region mit der Hauptkonsole. Anmeldung, Tokens und Dialogzustand bleiben privat."
  [root]
  (let [state @root]
    (check (and (:cp state) (= :running (:phase state))) "IPL 249 first")
    (atom (assoc (select-keys state [:dir :cp :image :phase :cics :region-cache])
                 :guest? true :worker (worker "Logon")))))


(defn ^{:static true :edit "2026-12-20"} disconnect!
  "Trennt nur die zum Fenster gehörenden Sitzungen, auch bei wartender Terminaleingabe."
  [m]
  (let [{:keys [cp tok transaction worker]} @m]
    (when cp
      (locking cp
        (doseq [t (distinct (remove nil? [tok (:tok transaction)]))]
          (when-let [uid (get-in @(:live cp) [t :uid])]
            (log/record! cp uid "INFO" "DISCONNECT")
            (swap! (:live cp) dissoc t)))
        (.notifyAll cp)))
    (swap! m dissoc :tok :uid :system :transaction)
    (when worker (.shutdown worker))))


(defn- ^{:static true :edit "2026-12-20"} secret!
  "Liest das Passwort im Fenster und führt die teure Prüfung auf dem Sitzungsworker aus."
  [frame f]
  (when-let [chars (edt! #(password frame aclone))]
    (try (f chars) (finally (java.util.Arrays/fill ^chars chars (char 0))))))


(defn- ^{:static true :edit "2026-12-20"} login-dialog!
  "Kopiert die verdeckte Eingabe nur bis zur Authentifizierung auf dem Sitzungsworker."
  [frame auth]
  (when-let [[uid chars] (edt! #(binding [display/*owner* frame]
                                  (display/login! (fn [id value] [id (aclone value)]))))]
    (try (auth uid chars) (finally (java.util.Arrays/fill ^chars chars (char 0))))))


(declare show-console!)


(defn ^{:static true :edit "2026-12-20"} console-panel
  "Gibt Befehle an den Fensterworker. Nur die Oberfläche und die Dialoge laufen auf dem Swing-Thread."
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
                     login? (try (show-console! (guest-machine m) (s/replace-first cmd #"^LOGON" "LOGIN"))
                                 (catch Exception e (append (.getMessage e))))
                     (or (s/blank? cmd) @busy) nil
                     :else
                     (do
                       (reset! busy true)
                       (.setEnabled input false)
                       (.execute worker
                        (fn []
                          (let [old (:tok @m)
                                before (and old (get-in @(:live (:cp @m)) [old :editor]))
                                reply (try
                                        (binding [rx/*io*
                                                  {:echo (fn [x] (SwingUtilities/invokeLater #(append x)))
                                                   :input (fn [] (edt! #(rexx-input frame)))
                                                   :panel-driver (fn [screen terminal _]
                                                                   (edt! #(binding [display/*owner* frame]
                                                                            (display/panel-dialog! screen terminal))))}]
                                          (cond
                                            (and guest? (#{"UPLOAD" "DOWNLOAD"} cmd))
                                            (when-let [params (edt! #(transfer/choose! frame (:cp @m) (:tok @m) cmd))]
                                              (apply transfer/transfer! params))
                                            :else (issue! m line #(secret! frame %))))
                                        (catch Exception e
                                          (when-let [host (:cp @m)]
                                            (log/record! host (:uid @m) "ERROR" (str "CONSOLE " (.getSimpleName (class e)))))
                                          (str "CHECK    " (.getMessage e))))
                                {:keys [tok uid phase system cp transaction]} @m]
                            (when (and tok (not before) (get-in @(:live cp) [tok :editor]))
                              (display/open! cp tok :command))
                            (SwingUtilities/invokeLater
                             (fn []
                               (reset! busy false)
                               (.setEnabled input true)
                               (append (str "\n==> " line "\n" (if (:language reply) (str "RC " (:rc reply)) reply)))
                               (.setText header (str (if guest? "  SESSION   " "  OPERATOR   ") uid "   "
                                                    (if transaction "CICS" (s/upper-case (name (or system phase))))))
                               (.setVisible buttons (and (nil? transaction) (not= :vse system)))
                               (when (and guest? old (nil? tok)) (.dispose frame))
                               (.requestFocusInWindow input))))))))))
        listener (fn [f] (reify ActionListener (actionPerformed [_ _] (f))))]
    (doseq [p [body bottom buttons input output header]]
      (.setBackground p bg) (.setFont p font) (.setForeground p cyan))
    (.setEditable output false) (.setLineWrap output true) (.setForeground output green)
    (.setCaretColor input cyan)
    (.setText output (if guest? "" (str "SYSTEM OPERATOR   •   POWER ON   /   IPL 249   /   LOGON\n\n" help-text "\n")))
    (.setBorder body (BorderFactory/createEmptyBorder 16 16 14 16))
    (.addActionListener input (listener #(submit (.getText input))))
    (doseq [label (if guest? ["SCREEN" "UPLOAD" "DOWNLOAD" "STATUS" "HELP" "LOGOFF"]
                      ["POWER ON" "SYSTEM RESET" "IPL 249" "STATUS" "LOGON" "HELP" "POWER OFF"])]
      (let [b (JButton. label)] (.addActionListener b (listener #(submit label))) (.add buttons b)))
    (.add bottom buttons BorderLayout/NORTH) (.add bottom input BorderLayout/CENTER)
    (.add body header BorderLayout/NORTH) (.add body (JScrollPane. output) BorderLayout/CENTER)
    (.add body bottom BorderLayout/SOUTH)
    {:body body :input input :output output :header header :buttons buttons :submit submit}))


(defn ^{:static true :edit "2026-12-20"} show-console!
  "Öffnet ein unabhängiges Gastfenster oder die Operator-Konsole. FORCE und Reset schließen ungültige Sitzungen."
  [m login]
  (let [guest? (:guest? @m)
        frame (JFrame. (if guest? "VM / CMS  ·  Logon" "ES/9000  ·  Operator"))
        {:keys [body input output header buttons]} (console-panel m frame)
        executor (:worker @m)
        ;; Der Watch kopiert jeden Rundruf in die EDT-Queue, auch bei direkt aufeinanderfolgenden Meldungen.
        live (when guest? (:live (:cp @m)))
        monitor (javax.swing.Timer. 250
                 (reify ActionListener
                   (actionPerformed [_ _]
                     (let [{:keys [tok cp]} @m]
                       (when (and guest? (or (not (.isOpen (:channel cp)))
                                             (and tok (not (get @(:live cp) tok)))))
                         (.dispose frame))))))]
    (when live
      (add-watch live frame
        (fn [_ _ old new]
          (when-let [tok (:tok @m)]
            (let [alert (get-in new [tok :notice])]
              (when (and alert (not (identical? alert (get-in old [tok :notice]))))
                (SwingUtilities/invokeLater
                 (fn []
                   (.append output (str "\n*** " (:from alert) " / ALL *** " (:text alert) "\n"))
                   (.setCaretPosition output (.getLength (.getDocument output)))))))))))
    (.setContentPane frame body)
    (.setDefaultCloseOperation frame WindowConstants/DISPOSE_ON_CLOSE)
    (.addWindowListener frame
      (proxy [WindowAdapter] []
        (windowClosed [_]
          (when live (remove-watch live frame))
          (.stop monitor)
          (.execute executor (fn [] (if guest? (disconnect! m) (do (stop! m) (.shutdown executor))))))))
    (.pack frame) (.setLocationByPlatform frame true) (.setVisible frame true)
    (if guest?
      (do
        (.setEnabled input false) (.setVisible buttons false) (.start monitor)
        (.execute executor
          (fn []
            (try
              (let [reply (binding [rx/*io* {:login #(login-dialog! frame %)
                                             :input #(edt! (fn [] (rexx-input frame)))
                                             :panel-driver (fn [screen terminal _]
                                                             (edt! #(binding [display/*owner* frame]
                                                                      (display/panel-dialog! screen terminal))))}]
                            (issue! m login #(secret! frame %)))]
                (SwingUtilities/invokeLater
                 (fn []
                   (if-not (:tok @m) (.dispose frame)
                     (let [title (str (if (= :vse (:system @m)) "DOS/VSE" "VM/CMS") "  ·  " (:uid @m))]
                       (.setTitle frame title) (.setText header (str "  " title))
                       (.append output (str reply "\n"))
                       (.setVisible buttons (not= :vse (:system @m)))
                       (.setEnabled input true) (.requestFocusInWindow input))))))
              (catch Exception e
                (SwingUtilities/invokeLater
                 (fn [] (when (.isDisplayable frame) (JOptionPane/showMessageDialog frame (.getMessage e)) (.dispose frame)))))))))
      (.requestFocusInWindow input))
    frame))


(defn ^{:static true :edit "2026-12-20"} desktop!
  "Startet das eigenständige Operatorfenster mit einem eigenen Befehlsworker."
  [m]
  (swap! m assoc :worker (worker "Operator"))
  (show-console! m nil))


(defn ^{:static true :edit "2026-12-20"} -main
  "Wählt grafische Konsole oder Textbetrieb und das CP-Verzeichnis."
  [& args]
  (let [explicit (first (remove #{"--text"} args))
        packaged (assets/resource "native/cp249.ckd")
        dir (or explicit (if packaged (str (System/getProperty "user.home") "/.esa390/cp-home") "cp-home"))
        _ (when (and packaged (not explicit) (not (.exists (java.io.File. dir))))
            (.mkdirs (.getParentFile (java.io.File. dir)))
            (lab/create! dir))
        m (machine dir)]
    (if (or (some #{"--text"} args) (java.awt.GraphicsEnvironment/isHeadless))
      (try (println help-text)
           (loop [] (print "==> ") (flush)
             (when-let [line (read-line)]
               (when-not (and (nil? (:transaction @m)) (= "EXIT" (s/upper-case line)))
                 (try (let [r (binding [rx/*io* {:echo rx/print-line}] (issue! m line console/secret))] (println (rx/summary r))) (catch Exception e (println (.getMessage e))))
                 (recur))))
           (finally (stop! m) (shutdown-agents)))
      (SwingUtilities/invokeLater #(desktop! m)))))
