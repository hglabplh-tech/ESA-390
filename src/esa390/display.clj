;; display.clj — grafische 3270-Sitzung.
;; MAINTENANCE.md
(ns esa390.display
  (:require [esa390.cp :as cp] [esa390.subsystem3270 :as t] [clojure.string :as s])
  (:import [javax.swing JFrame JPanel SwingUtilities Timer]
           [java.awt Font Color Dimension RenderingHints]
           [java.awt.event KeyAdapter KeyEvent ActionListener WindowAdapter]))


(def ^{:dynamic true :static false :edit "2026-12-20"} *owner*
  "Begrenzt die Modalität eines 3270-Dialogs auf sein eigenes Sitzungsfenster."
  nil)


(defn ^{:static true :edit "2026-12-20"} paint
  "Zeichnet das Terminal aus dem aktuellen Modell."
  [g screen]
  (.setRenderingHint g RenderingHints/KEY_TEXT_ANTIALIASING RenderingHints/VALUE_TEXT_ANTIALIAS_ON)
  (.setColor g (Color. 6 19 18)) (.fillRect g 0 0 926 582)
  (.setFont g (Font. "Monospaced" Font/PLAIN 18))
  (let [lines (t/display screen)]
    (doseq [i (range 1920)
            :let [r (quot i 80) c (mod i 80) x (+ 23 (* 11 c)) y (+ 32 (* r 22))
                  a (t/attribute screen i)]]
      (.setColor g (Color. (cond (= 8 (bit-and a 12)) 0xbafed2 (bit-test a 5) 0x58cf9a :else 0x77f6fa)))
      (.drawString g (str (nth (lines r) c)) (int x) (int y))
      (when (= i (:cursor screen)) (.fillRect g x (+ y 3) 11 2))))
  (.setColor g (Color. 0x437567)) (.drawLine g 22 551 903 551)
  (.setFont g (Font. "Monospaced" Font/PLAIN 14))
  (.drawString g (format "3278-2     %-8s                                                           %02d/%02d"
                         (if (:locked? screen) "LOCKED" "READY") (inc (quot (:cursor screen) 80))
                         (inc (mod (:cursor screen) 80))) 23 572))


(defn- ^{:static true :edit "2026-12-20"} submit
  "Übergibt die Eingabe an die Sitzung."
  [host tok]
  (let [t (cp/screen host tok)
        line (s/trim (subs ((t/display t) 2) 14 79))]
    (when (re-find #"(?i)^(DEFINE|LOGOFF|ADMIN)\b" line) (throw (ex-info "Use console" {})))
    (let [result (try (if (s/blank? line) "" (cp/command! host tok line))
                      (catch Exception e (.getMessage e)))
          lines (if (:language result) (conj (:output result) (str "RC " (:rc result))) [(str result)])]
      (when-not (cp/editing? host tok)
       (cp/terminal! host tok :reset)
      (swap! (:live host) assoc-in [tok :say-lines] [])
      (doseq [line (take-last 17 lines)] (cp/screen-line! host tok line))))))


(defn ^{:static true :edit "2026-12-20"} open!
  "Öffnet das grafische Terminalfenster."
  [host tok mode]
  (let [user (cp/command! host tok "QUERY USERID")]
    (SwingUtilities/invokeLater
     (fn []
       (let [frame (JFrame. (str "ESA/390  ·  3270  ·  " user))
             view (atom (cp/screen host tok))
             panel (proxy [JPanel] []
                     (paintComponent [g] (esa390.display/paint g @view)))
             refresh (fn [] (try (let [v (cp/screen host tok)]
                                   (when-not (identical? v @view) (reset! view v) (.repaint panel)))
                                 (catch Exception _ (.dispose frame))))
             timer (Timer. 120 (reify ActionListener (actionPerformed [_ _] (refresh))))
             edit (fn [& args] (try (apply cp/terminal! host tok args) (catch Exception _ nil)) (refresh))]
         (when (and (= mode :command) (not (cp/editing? host tok))) (edit :reset))
         (.setPreferredSize panel (Dimension. 926 582))
         (.setFocusable panel true) (.setFocusTraversalKeysEnabled panel false)
         (.addKeyListener panel
           (proxy [KeyAdapter] []
             (keyTyped [e] (when (and (not= KeyEvent/CHAR_UNDEFINED (.getKeyChar e))
                                      (not (Character/isISOControl (.getKeyChar e))))
                             (edit :text (str (.getKeyChar e)))))
             (keyPressed [e]
               (let [k (.getKeyCode e)]
                 (cond
                   (and (= mode :command) (cp/editing? host tok)
                        (or (= k 10) (= k 27) (<= 112 k 123)))
                   (do (if (= k 27) (cp/xedit! host tok "RESET" nil)
                         (cp/editor-key! host tok (if (= k 10) :enter (+ (- k 111) (if (.isShiftDown e) 12 0)))))
                       (refresh))
                   (and (= mode :command) (cp/editing? host tok) (#{36 35 155 127} k))
                   (edit ({36 :home 35 :erase 155 :insert 127 :delete} k))
                   (= k 9) (edit :tab)
                   (= k 8) (edit :backspace)
                   (#{37 38 39 40} k) (edit :move ({37 -1 38 -80 39 1 40 80} k))
                   (and (= mode :command) (= k 114)) (.dispose frame)
                   (and (= mode :command) (= k 10))
                   (try (submit host tok) (refresh) (catch Exception _ (edit :reset)))
                   (and (= mode :command) (= k 27)) (edit :reset)
                   (= mode :guest)
                   (cond (and (.isAltDown e) (<= 49 k 51)) (edit :press (keyword (str "pa" (- k 48))))
                         (= k 10) (edit :press :enter)
                         (= k 27) (edit :press :clear)
                         (<= 112 k 123) (edit :press (keyword (str "pf" (+ (- k 111) (if (.isShiftDown e) 12 0)))))))))))
         (.addWindowListener frame (proxy [WindowAdapter] [] (windowClosed [_] (.stop timer))))
         (.setDefaultCloseOperation frame JFrame/DISPOSE_ON_CLOSE)
         (.add frame panel) (.pack frame) (.setResizable frame false)
         (.setVisible frame true) (.requestFocusInWindow panel) (.start timer))))))


(defn ^{:static true :edit "2026-12-20"} panel-dialog!
  "Zeigt geschützte und editierbare Felder und wartet auf eine AID-Taste."
  [screen terminal]
  ;; Modal Swing dispatch continues handling key events during a REXX DISPLAY.
  (let [d (javax.swing.JDialog. ^java.awt.Window *owner*)
        view (proxy [JPanel] [] (paintComponent [g] (esa390.display/paint g (screen))))
        edit (fn [& args] (try (apply terminal args)
                              (when (:reply (screen)) (.dispose d))
                              (catch Exception _ (.beep (java.awt.Toolkit/getDefaultToolkit))))
               (.repaint view))]
    (.setTitle d "ESA/390   ·   REXX   ·   3278-2")
    (.setModalityType d (if *owner* java.awt.Dialog$ModalityType/DOCUMENT_MODAL java.awt.Dialog$ModalityType/APPLICATION_MODAL))
    (.setDefaultCloseOperation d JFrame/DO_NOTHING_ON_CLOSE)
    (.addWindowListener d (proxy [WindowAdapter] [] (windowClosing [_] (edit :press :clear))
                            (windowOpened [_] (.requestFocusInWindow view))))
    (.setPreferredSize view (Dimension. 926 582))
    (.setFocusable view true)
    (.setFocusTraversalKeysEnabled view false)
    (.addKeyListener view
      (proxy [KeyAdapter] []
        (keyTyped [e] (let [c (.getKeyChar e)]
                        (when-not (or (= c KeyEvent/CHAR_UNDEFINED) (Character/isISOControl c) (.isAltDown e))
                          (edit :text (str c)))))
        (keyPressed [e]
          (let [k (.getKeyCode e)]
            (cond (= k 9) (edit :tab)
                  (= k 8) (edit :backspace)
                  (#{37 38 39 40} k) (edit :move ({37 -1 38 -80 39 1 40 80} k))
                  (and (.isAltDown e) (<= 49 k 51)) (edit :press (keyword (str "pa" (- k 48))))
                  (= k 10) (edit :press :enter)
                  (= k 27) (edit :press :clear)
                  (<= 112 k 123) (edit :press (keyword (str "pf" (+ (- k 111) (if (.isShiftDown e) 12 0))))))))))
    (.add d view) (.pack d) (.setResizable d false) (.setLocationRelativeTo d *owner*) (.setVisible d true)))


(defn ^{:static true :edit "2026-12-20"} login-panel
  "Erzeugt die VM/CMS-Maske mit verdecktem Passwortfeld."
  []
  (t/build-panel
   (into (mapv (fn [n line] {:row n :col 17 :width (count line) :text line :bright true})
              (range 4 9)
              ["V   V  M   M    /    CCC   M   M   SSSS"
               "V   V  MM MM   /    C      MM MM  S    "
               "V   V  M M M  /     C      M M M   SSS "
               " V V   M   M /      C      M   M      S"
               "  V    M   M/        CCC   M   M  SSSS "])
         [{:row 10 :col 32 :width 10 :text "VM/CMS"}
          {:row 13 :col 10 :width 10 :text "Username"}
          {:row 13 :col 23 :width 8 :input true :cursor true :id :user}
          {:row 15 :col 10 :width 10 :text "Password"}
          {:row 15 :col 23 :width 54 :input true :hidden true :id :pass}
          {:row 21 :col 10 :width 58 :text "ENTER  Log on      ESC  Cancel       CMS / DOS-VSE"}])))


(defn ^{:static true :edit "2026-12-20"} login!
  "Übermittelt die Anmeldedaten aus dem Panel."
  [authenticate]
  (let [panel (login-panel) state (atom (t/write-stream (t/blank) (:stream panel)))
        input (fn [op & args] (apply swap! state (case op :text t/type-text :move t/move
                                                 :backspace t/backspace :press t/press :tab t/tab) args))]
    (try
      (panel-dialog! #(deref state) input)
      (when-let [reply (:reply @state)]
        (let [{:keys [key values]} (t/panel-result panel reply)]
          (when (= key :enter)
            (let [secret (.toCharArray (get values :pass ""))]
              (try (authenticate (s/upper-case (s/trim (get values :user ""))) secret)
                   (finally (java.util.Arrays/fill secret (char 0))))))))
      (finally (reset! state nil)))))
