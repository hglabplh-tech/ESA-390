;; Five-window controller, password and XEDIT regression tests. See WINDOWS.md.
(ns esa390.terminal-focus-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.auth :as auth] [esa390.commands :as commands] [esa390.cp :as cp]
            [esa390.es9000 :as es] [esa390.controller3270 :as ctl] [esa390.lab :as lab]
            [esa390.subsystem3270 :as t] [esa390.cp-test :refer [sandbox]]
            [esa390.xedit.core :as x] [esa390.xedit.panel :as p])
  (:import [java.awt GraphicsEnvironment Robot]
           [java.awt.event InputEvent KeyEvent]
           [javax.swing JFrame]
           [java.io DataInputStream DataOutputStream]))


(defn ^{:static true :edit "2026-12-22"} eventually
  "Bound waits so a failed terminal cannot block the test indefinitely."
  [pred]
  (let [deadline (+ (System/nanoTime) 60000000000)]
    (loop []
      (cond (pred) true
            (> (System/nanoTime) deadline) false
            :else (do (Thread/sleep 25) (recur))))))


(defn ^{:static true :edit "2026-12-22"} await!
  "Stop a test scenario at its first unavailable prerequisite."
  [pred message]
  (when-not (eventually pred)
    (throw (ex-info message {}))))


(def ^{:private true} userids ["MAIN" "WIN2" "WIN3" "WIN4" "WIN5"])


(def ^{:private true} test-password "temporarypass123")


(def ^{:private true} replacement-password "replacementpass123")


(defn ^{:static true :edit "2026-12-22"} boot!
  "Create a disposable CP host with five independently authenticated VM users."
  [root]
  (let [m (es/machine (lab/create! (str root "/data")))]
    (try
      (es/issue! m "POWER ON" nil)
      (es/issue! m "IPL 249" nil)
      (doseq [id (concat userids ["PWUSER"])]
        (when-not (= id "MAIN")
          (cp/admin! (:cp @m) (str "CREATE USER " id " 64K")))
        (cp/password! (:cp @m) id (char-array test-password)))
      m
      (catch Exception e (es/stop! m) (throw e)))))


(defn ^{:static true :edit "2026-12-22"} socket-terminal
  "Operate a real controller socket and retain its last decoded screen."
  [sock]
  (let [in (DataInputStream. (.getInputStream sock))
        out (DataOutputStream. (.getOutputStream sock))
        screen (atom (t/blank))
        send! (fn [event] (when-let [v (ctl/exchange in out event)] (reset! screen v)))]
    {:screen #(deref screen)
     :poll #(send! nil)
     :key (fn [code & [alt]] (send! [code (char 0) false (boolean alt)]))
     :type (fn [text] (doseq [ch text] (send! [0 ch false false])))}))


(defn ^{:static true :edit "2026-12-22"} rows
  "Return the decoded 3270 rows of the given terminal."
  [terminal] (t/display ((:screen terminal))))


(defn ^{:static true :edit "2026-12-22"} contains-screen?
  "Check a phrase in the decoded screen."
  [terminal phrase] (s/includes? (s/join "\n" (rows terminal)) phrase))


(defn ^{:static true :edit "2026-12-22"} poll-until!
  "Refresh a headless client until it has the desired screen."
  [terminal pred message]
  (await! #(do ((:poll terminal)) (pred)) message))


(defn ^{:static true :edit "2026-12-22"} tokens
  "Return user-to-token mapping without exposing the login credential."
  [host] (into {} (map (fn [[tok session]] [(:uid session) tok]) @(:live host))))


(deftest ^{:doc "Verify actual sessions on five sockets, including resumable input, background output and a protected CP password prompt."} five-port-sessions
  (sandbox
   (fn [root]
     (let [m (boot! root) host (:cp @m) sockets (atom [])]
       (try
         (es/issue! m "NET3270 START 0" nil)
         (let [clients (mapv (fn [_] (let [sock (ctl/connect "127.0.0.1" (get-in @m [:listener :port]))]
                                       (swap! sockets conj sock)
                                       (socket-terminal sock))) userids)]
           (is (= 5 (count (set (map #(.getPort %) @sockets)))))
           (doseq [[client id] (map vector clients userids)]
             ;; All five sockets are already open. Refresh even those waiting for their first login.
             (doseq [peer clients :when (not (identical? peer client))] ((:poll peer)))
             (poll-until! client #(contains-screen? client "UserID") "Missing logon panel")
             ((:type client) id) ((:key client) 9) ((:type client) test-password) ((:key client) 10)
             (poll-until! client #(contains-screen? client (str id "  CMS READY")) (str "Logon failed: " id)))
           (let [before (tokens host)]
             (is (= (set userids) (set (keys before))))
             (doseq [client clients] ((:type client) "QUERY USER"))
             (let [snapshots (mapv #(dissoc ((:screen %)) :status-clock) clients)]
               (doseq [client (reverse clients)] ((:poll client)))
               (is (= snapshots (mapv #(dissoc ((:screen %)) :status-clock) clients))))
             (doseq [[client id] (reverse (map vector clients userids))]
               ((:type client) "ID") ((:key client) 10)
               (poll-until! client #(some #{id} (map s/trim (rows client))) (str "Missing own response: " id))
               (is (= before (tokens host))))
             ;; Send a message to another session while foreground input remains elsewhere.
             (cp/command! host (before "MAIN") "MSG WIN3 BackgroundMarker")
             (poll-until! (clients 2) #(contains-screen? (clients 2) "BackgroundMarker") "No background output")
             (is (not (contains-screen? (clients 0) "BackgroundMarker")))
             ((:key (clients 2)) 10)
             ;; Keep the other real sockets alive as the Swing poll loop would.
             (doseq [client (rest clients)] ((:poll client)))
             ;; Exercise the exact 2-argument grid / 3-argument password adapter through TCP.
             (let [main (clients 0)]
               ((:type main) "CP PASSWORD PWUSER") ((:key main) 10)
               (poll-until! main #(contains-screen? main "ES9000   /   Password") "Missing password prompt")
               ((:type main) replacement-password) ((:key main) 9) ((:type main) replacement-password)
               (is (not (contains-screen? main replacement-password)))
               ((:key main) 10)
               (poll-until! main #(contains-screen? main ":ok") "Password change did not complete")
               (is (auth/valid? (get-in @(:state host) [:users "PWUSER" :credential])
                                (char-array replacement-password)))
               (doseq [client (rest clients)] ((:poll client)))
               ((:type main) "PASSWORD PWUSER") ((:key main) 10)
               (poll-until! main #(contains-screen? main "ES9000   /   Password") "Missing bare password prompt")
               ((:key main) 27)
               (poll-until! main #(not (contains-screen? main "ES9000   /   Password")) "Cancel did not return to CMS")
               (is (auth/valid? (get-in @(:state host) [:users "PWUSER" :credential])
                                (char-array replacement-password)))
               (doseq [client (rest clients)] ((:poll client)))
               ((:type main) "CP MSG OPERATOR PASSWORD PWUSER") ((:key main) 10)
               (poll-until! main #(contains-screen? main "ES9000   /   Password") "Missing delegated password prompt")
               ((:type main) test-password) ((:key main) 9) ((:type main) test-password) ((:key main) 10)
               (poll-until! main #(and (s/includes? (first (rows main)) "READY")
                                        (contains-screen? main "CP MSG OPERATOR PASSWORD PWUSER")
                                        (not (contains-screen? main "ES9000   /   Password")))
                            "Delegated password operation did not complete")
               (is (auth/valid? (get-in @(:state host) [:users "PWUSER" :credential])
                                (char-array test-password)))
               (is (thrown-with-msg? Exception #"protected password prompt"
                                     (cp/command! host (before "MAIN") "CP PASSWORD PWUSER")))
               (doseq [client (rest clients)] ((:poll client)))
               ((:type main) "PASSWORD PWUSER ignored-inline-value") ((:key main) 10)
               (poll-until! main #(contains-screen? main "Usage: PASSWORD userid") "Missing operand error")
               (is (not (contains-screen? main "ignored-inline-value")))
               (is (= before (tokens host))))
             ;; Both physical and alternate toggle traverse the real 3270 grid, preserve
             ;; the full record, and remain local even while other sessions accept input.
             (let [main (clients 0) other (clients 1)]
               (doseq [client (rest clients)] ((:poll client)))
               ((:type main) "XEDIT DEMO DATA A") ((:key main) 10)
               (poll-until! main #(contains-screen? main "XEDIT") "XEDIT did not open")
               (is (contains-screen? main "INS"))
               (is (:ins? ((:screen main))))
               ((:key main) KeyEvent/VK_CAPS_LOCK)
               (is (contains-screen? main "Caps Lock/Alt+U ON"))
               ((:key main) KeyEvent/VK_U true)
               (is (contains-screen? main "Caps Lock/Alt+U OFF"))
               ((:key main) 80 true)
               (is (contains-screen? main "00001"))
               ((:key main) 80 true)
               ((:key main) 155)
               (is (contains-screen? main "OVR"))
               ((:key main) 155)
               (is (:ins? ((:screen main))))
               ((:type main) "x")
               (is (contains-screen? main "xAlpha"))
               (let [draft ((:screen main))]
                 ((:type other) "QUERY USERID") ((:key other) 10)
                 (poll-until! other #(some #{"WIN2"} (map s/trim (rows other))) "Other session did not respond")
                 ((:poll main))
                 (is (= (dissoc draft :status-clock) (dissoc ((:screen main)) :status-clock))))
               ((:key main) 79 true)
               (is (not (:ins? ((:screen main)))))
               ((:type main) "y")
               (is (contains-screen? main "xylpha"))
               ((:key main) 117)
               (poll-until! main #(contains-screen? main "saved") "PF6 did not save edited record")
               (is (s/starts-with? (cp/command! host (before "MAIN") "TYPE DEMO DATA A") "xylpha"))
               ((:key main) 115)
               (poll-until! main #(let [v ((:screen main))] (and (not (:locked? v)) (= 1766 (:cursor v)))) "PF4 command line not ready")
               (doseq [client (rest clients)] ((:poll client)))
               ((:type main) "SET INSERT ON") ((:key main) 10)
               (poll-until! main #(let [v ((:screen main))] (and (not (:locked? v)) (:ins? v))) "SET INSERT ON did not set mode")
               ((:key main) 115)
               (poll-until! main #(let [v ((:screen main))] (and (not (:locked? v)) (= 1766 (:cursor v)))) "PF4 command line not ready")
               ((:type main) "SET INSERT OFF") ((:key main) 10)
               (poll-until! main #(let [v ((:screen main))] (and (not (:locked? v)) (not (:ins? v)))) "SET INSERT OFF did not reset mode")
               (doseq [client (rest clients)] ((:poll client)))
               (cp/terminal! host (before "MAIN") :insert)
               (poll-until! main #(:ins? ((:screen main))) "CP terminal insert did not toggle")
               (cp/terminal! host (before "MAIN") :insert)
               (poll-until! main #(not (:ins? ((:screen main)))) "CP terminal second insert did not toggle back")
               (is (= before (tokens host))))
             (.close (@sockets 4))
             (await! #(= (dissoc before "WIN5") (tokens host)) "Closing one client affected other sessions")
             (is (= (dissoc before "WIN5") (tokens host)))))
         (finally (doseq [sock @sockets] (.close sock)) (es/stop! m)))))))


(deftest ^{:doc "Exercise both insert/overwrite modes and command-driven toggling without committing or losing the draft."} insert-overwrite
  (let [e (x/init "FILE DATA A" "abcd")
        initial (assoc (p/render e) :cursor 168)
        inserted (-> initial (p/stroke :text "X" false))
        replaced (-> inserted (p/stroke 155 nil false) (p/stroke :text "Y" false))
        committed (first (p/receive e replaced))]
    (is (:ins? inserted))
    (is (s/includes? (first (t/display inserted)) "INS"))
    (is (= "aXbcd" (x/current (first (p/receive e inserted)))))
    (is (not (:ins? replaced)))
    (is (s/includes? (first (t/display replaced)) "OVR"))
    (is (= "aXYcd" (x/current committed)))
    (is (= ["OFF"] (x/item committed "INSERT")))
    (is (= ["ON"] (x/item (x/settings committed "INSERT ON") "INSERT")))
    (is (= ["OFF"] (x/item (x/settings (x/settings committed "INSERT ON") "INSERT TOGGLE") "INSERT")))
    (is (thrown? Exception (x/settings e "INSERT extra")))
    (is (= {:userid "PWUSER" :route "MSG" :qualified true}
           (commands/password-request "cp msg operator password pwuser")))
    (is (nil? (:userid (commands/password-request "password pwuser extra"))))
    (is (= "PASSWORD [invalid operands]" (commands/safe-password-line "password pwuser extra")))))


(defn ^{:static true :edit "2026-12-22"} activate!
  "Bring the frame forward without requesting focus directly on its terminal panel."
  [^Robot robot ^JFrame frame]
  (let [[px py] (es/edt! #(do (.setState frame JFrame/NORMAL) (.toFront frame) (.requestFocus frame)
                               (let [loc (.getLocationOnScreen (.getContentPane frame))]
                                 [(+ 35 (.-x loc)) (+ 35 (.-y loc))])))]
    (.mouseMove robot (int px) (int py))
    (.mousePress robot InputEvent/BUTTON1_DOWN_MASK)
    (.mouseRelease robot InputEvent/BUTTON1_DOWN_MASK)
    (await! #(es/edt! (fn [] (and (.isFocused frame) (.isFocusOwner (.getContentPane frame)))))
            (str "No terminal focus: " (.getTitle frame)))))


(defn ^{:static true :edit "2026-12-22"} tap!
  "Send a real desktop keyboard event through the focused component."
  [^Robot robot key]
  (.keyPress robot key)
  (.keyRelease robot key))


(defn ^{:static true :edit "2026-12-22"} type!
  "Type ASCII letters, digits and spaces through Java Robot."
  [^Robot robot text]
  (doseq [ch text] (tap! robot (KeyEvent/getExtendedKeyCodeForChar (int ch)))))


(deftest ^{:doc "Test real foreground changes across five Swing windows connected to five authenticated CP sessions."} five-foreground-windows
  (if (GraphicsEnvironment/isHeadless)
    (println "SKIP five-foreground-windows: run on a graphical desktop with Java Robot access")
    (sandbox
     (fn [root]
       (let [robot (doto (Robot.) (.setAutoDelay 15))
             m (boot! root) host (:cp @m) windows (atom [])]
         (try
           (doseq [_ userids]
             (let [terminal (es/open-window! m "LOGIN")
                   frame (deref (:frame terminal) 5000 nil)]
               (when-not frame (throw (ex-info "Terminal frame not created" {})))
               (swap! windows conj (assoc terminal :window frame))))
           (is (= 5 (count (set (map :port @windows)))))
           (doseq [[terminal id] (map vector @windows userids)]
             (await! #(contains-screen? terminal "UserID") "Missing GUI logon panel")
             (activate! robot (:window terminal))
             (type! robot (s/lower-case id)) (tap! robot KeyEvent/VK_TAB)
             (type! robot test-password) (tap! robot KeyEvent/VK_ENTER)
             (await! #(contains-screen? terminal (str id "  CMS READY")) (str "GUI logon failed: " id))
             (is (contains-screen? terminal id)))
           (let [before (tokens host)]
             (is (= (set userids) (set (keys before))))
             ;; Leave a different live input line in every window, switch to the next.
             (doseq [[terminal n] (map vector @windows (range 1 6))]
               (activate! robot (:window terminal))
               (type! robot (str "query user" n))
               (await! #(contains-screen? terminal (str "query user" n)) "Input routed to wrong window"))
             (let [snapshots (mapv #(dissoc ((:screen %)) :status-clock) @windows)]
               (doseq [terminal (reverse @windows)]
                 (activate! robot (:window terminal))
                 (is (= before (tokens host))))
               (is (= snapshots (mapv #(dissoc ((:screen %)) :status-clock) @windows))))
             ;; Resume the exact previous line, replace its last character, then submit.
             (doseq [[terminal id] (reverse (map vector @windows userids))]
               (activate! robot (:window terminal))
               (tap! robot KeyEvent/VK_BACK_SPACE)
               (type! robot "id") (tap! robot KeyEvent/VK_ENTER)
               (await! #(some #{id} (map s/trim (rows terminal))) (str "GUI output missing: " id))
               (is (= before (tokens host))))
             ;; All sessions still poll independently while another has keyboard focus.
             (let [foreground (first @windows) background (@windows 3)]
               (activate! robot (:window foreground))
               (cp/command! host (before "MAIN") "MSG WIN4 BackgroundGuiMarker")
               (await! #(contains-screen? background "BackgroundGuiMarker") "Background window did not receive output")
               (is (es/edt! #(.isFocused ^JFrame (:window foreground))))
               (activate! robot (:window background))
               (tap! robot KeyEvent/VK_ENTER)
               (await! #(not (contains-screen? background "BackgroundGuiMarker")) "Message did not dismiss"))
             ;; Exercise XEDIT mode switching using actual keyboard events.
             (let [main (first @windows)]
               (activate! robot (:window main))
               (type! robot "xedit demo data a") (tap! robot KeyEvent/VK_ENTER)
               (await! #(contains-screen? main "XEDIT") "XEDIT did not open")
               (await! #(contains-screen? main "INS") "Initial insert mode missing")
               (tap! robot KeyEvent/VK_INSERT)
               (await! #(contains-screen? main "OVR") "Overwrite mode missing")
               (tap! robot KeyEvent/VK_INSERT)
               (await! #(:ins? ((:screen main))) "Insert key did not toggle mode")
               (type! robot "x")
               (await! #(contains-screen? main "xAlpha") "Insert did not shift record")
               ;; Option/Alt+O offers a physical-keyboard-independent mode toggle.
               (.keyPress robot KeyEvent/VK_ALT)
               (try (tap! robot KeyEvent/VK_O) (finally (.keyRelease robot KeyEvent/VK_ALT)))
               (await! #(not (:ins? ((:screen main))) ) "Alt+O did not toggle back")
               (type! robot "y")
               (await! #(contains-screen? main "xylpha") "Overwrite did not replace character"))
             (is (= before (tokens host)))
             (es/edt! #(.dispose ^JFrame (:window (last @windows))))
             (await! #(= (dissoc before "WIN5") (tokens host)) "Closing fifth window disrupted other tokens")
             (is (= (dissoc before "WIN5") (tokens host))))
           (finally
             (es/edt! #(doseq [terminal @windows] (.dispose ^JFrame (:window terminal))))
             (es/stop! m))))))))


(deftest ^{:doc "Check active-frame routing without requiring a panel focus owner, and filter system shortcuts."} foreground-dispatch
  (let [frames (vec (repeatedly 5 #(Object.)))
        panel (javax.swing.JPanel.)
        event (fn [id modifiers code ch]
                (KeyEvent. panel id 0 modifiers code ch))]
    (doseq [active frames source frames target frames]
      (is (= (and (identical? active source) (identical? active target))
             (ctl/foreground-event? target active source true))))
    (is (not (ctl/foreground-event? (frames 0) (frames 0) (frames 0) false)))
    (is (nil? (ctl/terminal-key (event KeyEvent/KEY_PRESSED 0 KeyEvent/VK_A \a))))
    (is (= [0 \a false false] (ctl/terminal-key (event KeyEvent/KEY_TYPED 0 KeyEvent/VK_UNDEFINED \a))))
    (is (= [10 \newline false false] (ctl/terminal-key (event KeyEvent/KEY_PRESSED 0 KeyEvent/VK_ENTER \newline))))
    (is (nil? (ctl/terminal-key (event KeyEvent/KEY_TYPED 0 KeyEvent/VK_UNDEFINED \newline))))
    (is (nil? (ctl/terminal-key (event KeyEvent/KEY_PRESSED InputEvent/META_DOWN_MASK KeyEvent/VK_TAB \tab))))
    (is (nil? (ctl/terminal-key (event KeyEvent/KEY_PRESSED InputEvent/ALT_DOWN_MASK KeyEvent/VK_TAB \tab))))
    (is (= 20 (first (ctl/terminal-key (event KeyEvent/KEY_PRESSED 0 KeyEvent/VK_CAPS_LOCK KeyEvent/CHAR_UNDEFINED)))))
    (is (= [85 (char 117) false true] (ctl/terminal-key (event KeyEvent/KEY_PRESSED InputEvent/ALT_DOWN_MASK KeyEvent/VK_U (char 117)))))
    (is (= [79 \o false true] (ctl/terminal-key (event KeyEvent/KEY_PRESSED InputEvent/ALT_DOWN_MASK KeyEvent/VK_O \o))))))


(deftest ^{:doc "Check the actual START SCREEN loopback transport with five authenticated sessions and the foreground routing rule."} five-local-connections
  (sandbox
   (fn [root]
     (let [m (boot! root) host (:cp @m) sockets (atom [])]
       (try
         (let [clients (mapv (fn [_]
                               (let [sock (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
                                 (swap! sockets conj sock)
                                 (socket-terminal sock))) userids)
               identities (vec (repeatedly 5 #(Object.)))
               route (fn [n f]
                       (doseq [[client frame] (map vector clients identities)]
                         (when (ctl/foreground-event? frame (identities n) (identities n) true)
                           (f client))))]
           (is (= 5 (count (set (map #(.getPort %) @sockets)))))
           (doseq [[n id] (map-indexed vector userids)]
             (poll-until! (clients n) #(contains-screen? (clients n) "UserID") "Missing local logon panel")
             (route n (fn [c] ((:type c) id) ((:key c) 9) ((:type c) test-password) ((:key c) 10)))
             (poll-until! (clients n) #(contains-screen? (clients n) (str id "  CMS READY")) "Local logon failed"))
           (let [before (tokens host)]
             (is (= (set userids) (set (keys before))))
             (doseq [n [0 4 1 3 2 4 0 2 1 3]]
               (route n #((:type %) "QUERY USER"))
               (is (s/includes? (nth (rows (clients n)) 22) "QUERY USER"))
               (route n (fn [c] ((:type c) "ID") ((:key c) 10)))
               (poll-until! (clients n) #(and (s/includes? (first (rows (clients n))) "READY")
                                             (some #{(userids n)} (map s/trim (rows (clients n)))))
                            "Local session did not respond")
               (is (= before (tokens host))))
             (cp/command! host (before "MAIN") "MSG WIN5 LocalBackground")
             (poll-until! (clients 4) #(contains-screen? (clients 4) "LocalBackground") "Local background output missing")
             (is (= before (tokens host)))))
         (finally (doseq [sock @sockets] (.close sock)) (es/stop! m)))))))


(deftest ^{:doc "Preserve draft records and prefix commands across Alt+P and Enter."} prefix-toggle
  (let [e (x/init "FILE DATA A" "Alpha\nBeta")
        draft (p/stroke (p/render e) :text "x" false)
        numbered (p/stroke draft :toggle-prefix nil false)
        prefixed (p/stroke (assoc numbered :cursor 241) :text "D" false)
        back (p/stroke prefixed :toggle-prefix nil false)]
    (is (= "=====" (subs ((t/display draft) 2) 1 6)))
    (is (= "00001" (subs ((t/display numbered) 2) 1 6)))
    (is (= "00002" (subs ((t/display numbered) 3) 1 6)))
    (is (= (:cursor draft) (:cursor numbered)))
    (is (get-in (first (p/receive e numbered)) [:settings :number]))
    (is (= ["xAlpha"] (:lines (first (p/receive e back)))))))


(deftest ^{:doc "Mask hidden input locally and on the wire while retaining the host value."} masked-input
  (let [panel (t/build-panel [{:id :pin :input true :hidden true :cursor true :row 1 :col 2 :width 8}])
        v (-> (t/blank) (t/write-stream (:stream panel)) (t/type-text "a B"))
        remote (t/write-stream (t/blank) (ctl/stream v))]
    (is (= "***     " (subs (first (t/display v)) 1 9) (subs (first (t/display remote)) 1 9)))
    (is (= (t/ebcdic "***") (subvec (:cells remote) 1 4)))
    (is (= "** " (subs (first (t/display (t/backspace v))) 1 4)))
    (is (= "a B" (get-in (t/panel-result panel (:reply (t/press v :enter))) [:values :pin])))))


(deftest ^{:doc "Check INS defaults and buffer-local case changes without submitting edits."} caps-and-footer
  (let [e (x/init "FILE DATA A" "Alpha")
        v (p/render e)
        upper (p/stroke v 20 nil false)
        typed (p/stroke upper :text "a1b" false)
        after (first (p/receive e typed))
        mixed (p/stroke typed 20 nil false)
        edited (p/stroke mixed :text "c" false)
        numbered (p/stroke edited :toggle-prefix nil false)
        over (p/stroke numbered 155 nil false)
        footer #(nth (t/display %) 21)]
    (is (= ["ON"] (x/item e "INSERT")))
    (is (:ins? v))
    (is (= (:cursor upper) (:cursor v)))
    (is (= (:fields upper) (:fields v)))
    (is (s/includes? (footer v) "Insert/Alt+O INS"))
    (is (s/includes? (footer upper) "Caps Lock/Alt+U ON"))
    (is (= ["ON"] (x/item after "CAPS")))
    (is (= ["OFF"] (x/item e "CAPS")))
    (is (= ["A1BAlpha"] (:lines after)))
    (is (= ["A1BcAlpha"] (:lines (first (p/receive e over)))))
    (is (s/includes? (footer over) "Alt+P 00001"))
    (is (s/includes? (footer over) "Insert/Alt+O OVR"))
    (is (s/includes? (footer over) "Caps Lock/Alt+U OFF"))
    (is (= (last (t/display v)) (last (t/display over))))))


(deftest ^{:doc "A stale panel must not close START SCREEN or alter the saved configuration."} stale-logon-screen
  (sandbox
   (fn [root]
     (let [m (boot! root) db (:state (:cp @m)) old @db]
       (try
         (swap! db assoc :login-screen "INVALID")
         (with-open [socket (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
           (.setSoTimeout socket 10000)
           (let [client (socket-terminal socket)]
             (poll-until! client #(contains-screen? client "UserID") "Missing fallback panel")
             (is (= "INVALID" (:login-screen @db)))
             (is (empty? (tokens (:cp @m))))
             ((:type client) "MAIN")
             ((:key client) 9)
             ((:type client) test-password)
             ((:key client) 10)
             (poll-until! client #(contains-screen? client "MAIN  CMS READY") "Fallback authentication failed")
             (is (= #{"MAIN"} (set (keys (tokens (:cp @m))))))))
         (finally
           (swap! db assoc :login-screen (:login-screen old))
           (es/stop! m)))))))


(deftest ^{:doc "Page through a hundred virtual rows and verify prefix edits and redraws."} numbered-pages
  (let [e (x/init "FILE DATA A" nil)
        numbered (:buffer (p/stroke (p/render e) :toggle-prefix nil false))
        labels #(mapv (fn [line] (subs line 1 6)) (subvec (vec (t/display (p/render %))) 2 21))
        pages (take 6 (iterate #(x/command % "FORWARD" "" {}) numbered))
        end (last pages)
        changed (first (p/receive end (p/stroke (assoc (p/render end) :cursor 1607) :text "Z" false)))
        first-page (x/command changed "TOP" "" {})
        insert (first (p/receive first-page (p/stroke (assoc (p/render first-page) :cursor 161) :text "I" false)))]
    (is (= (map #(format "%05d" %) (range 1 101)) (distinct (mapcat labels pages))))
    (is (zero? (x/size end)))
    (is (= "00064" (first (labels (x/command end "BACKWARD" "" {})))))
    (is (= "Z" (get-in changed [:lines 99])))
    (is (= "Z" (get-in insert [:lines 100])))
    (is (= "00101" (nth (labels (x/command insert "BOTTOM" "" {})) 8)))))


(deftest ^{:doc "Replay the legacy FILELIST profile through real 3270 keyboard packets on disposable files."} robot-filelist
  (if (GraphicsEnvironment/isHeadless)
    (println "SKIP robot-filelist: requires an AWT desktop")
    (sandbox
     (fn [root]
       (let [m (boot! root) host (:cp @m) robot (doto (Robot.) (.setAutoDelay 25))
             win (es/open-window! m "LOGIN") frame (deref (:frame win) 5000 nil)
             tap #(tap! robot %) visible #(contains-screen? win %)]
         (try
           (await! #(visible "UserID") "Missing logon panel")
           (activate! robot frame)
           (type! robot "main") (tap KeyEvent/VK_TAB)
           (type! robot test-password) (tap KeyEvent/VK_ENTER)
           (await! #(and (get (tokens host) "MAIN") (visible "CMS READY") (not (visible "UserID"))) "Login failed")
           (let [tok ((tokens host) "MAIN") c #(cp/command! host tok %)
                 buf #(get-in @(:live host) [tok :editor])
                 snapshot #(mapv (fn [id] [id (c (str "TYPE " id))]) (c "FILELIST B"))]
             (swap! (:state host) assoc-in [:users "MAIN" :pf-profiles :filelist]
                    {1 "HELP" 3 "QUIT" 4 "CMDLINE" 5 "REFRESH" 7 "ERASE" 8 "FORWARD"})
             (doseq [i (range 1 43)] (c (format "WRITE G%03d DATA B row%d" i i)))
             (let [before (snapshot)]
               (type! robot "filelist b") (tap KeyEvent/VK_ENTER)
               (await! #(visible "7=BACKWARD") "Legacy PF7 binding not repaired")
               (is (= ["XEDIT" "ERASE" "BACKWARD" "FORWARD"]
                      (mapv (get-in (buf) [:settings :pf]) [5 6 7 8])))
               (tap KeyEvent/VK_F8)
               (await! #(and (= 20 (:pos (buf))) (visible "G030")) "PF8 failed")
               (tap KeyEvent/VK_F7)
               (await! #(and (= 1 (:pos (buf))) (visible "G001")) "PF7 failed")
               (is (= before (snapshot)))
               (tap KeyEvent/VK_F5)
               (await! #(and (= "G001 DATA B" (:id (buf))) (visible "row1")) "PF5 failed")
               (tap KeyEvent/VK_F3)
               (await! #(and (visible "7=BACKWARD") (visible "G001") (= 42 (count (:lines (buf))))) "PF3 failed")
               (tap KeyEvent/VK_F6)
               (await! #(visible "Erase G001 DATA B?") "Missing confirmation")
               (is (= before (snapshot)))
               (type! robot "help") (tap KeyEvent/VK_ENTER)
               (await! #(not (visible "Erase G001 DATA B?")) "Cancel failed")
               (is (= before (snapshot)))
               (tap KeyEvent/VK_DOWN)
               (tap KeyEvent/VK_F6)
               (await! #(visible "Erase G001 DATA B?") "No second prompt")
               (type! robot "yes") (tap KeyEvent/VK_ENTER)
               (await! #(= 41 (count (:lines (buf)))) "YES did not remove exactly one file")
               (is (= (vec (rest before)) (snapshot)))))
           (finally
             (when frame
               (es/edt! #(.dispose ^JFrame frame))
               (is (true? (deref (:stopped win) 2000 false)) "FILELIST terminal drained"))
             (es/stop! m))))))))
