;; display.clj — Graphical 3270 session.
;; MAINTENANCE.md
(ns esa390.display
  (:require [esa390.rexx.runtime :as rx] [esa390.app-icon :as icon] [esa390.login :as signin] [esa390.graphics :as graphics] [esa390.attributes3270 :as xa] [esa390.cp :as cp] [esa390.subsystem3270 :as t] [clojure.string :as s])
  (:import [javax.swing JFrame JPanel SwingUtilities Timer]
           [java.awt Font Color Dimension RenderingHints]
           [java.awt.event KeyAdapter KeyEvent ActionListener WindowAdapter]))


(def ^{:dynamic true :static false :edit "2026-12-20"} *owner*
  "Limits the modality of a 3270 dialogue to its own session window."
  nil)


(defn- ^{:static true :edit "2026-12-20"} paint-cell
  "Draws a 3270 cell with reversible colors, flashing phase and field frame."
  [g screen i ch blink-off]
  (let [x (+ 23 (* 11 (mod i 80))) y (+ 32 (* (quot i 80) 22))
        a (t/attribute screen i) attrs (t/style screen i)
        hilite (get attrs 65) outline (get attrs 194 0)
        palette (fn [native local default]
                  (get xa/rgb (or (get attrs local) (- (get attrs native 0) 240)) default))
        fg (palette 66 225 (cond (= 8 (bit-and a 12)) 0xbafed2 (bit-test a 5) 0x58cf9a :else 0x77f6fa))
        bg (palette 69 226 0x061312)
        [fg bg] (if (= hilite 242) [bg fg] [fg bg])]
    (when (and attrs (not= bg 0x061312))
      (.setColor g (Color. (int bg))) (.fillRect g x (- y 17) 11 22))
    (.setColor g (Color. (int fg)))
    (when-not (and (= hilite 241) blink-off)
      (.drawString g (str ch) (int x) (int y))
      (when (or (= hilite 244) (bit-test outline 0)) (.drawLine g x (+ y 2) (+ x 10) (+ y 2)))
      (when (bit-test outline 2) (.drawLine g x (- y 17) (+ x 10) (- y 17)))
      (when (and (bit-test outline 3) (contains? (:fields screen) (mod (dec i) 1920)))
        (.drawLine g x (- y 17) x (+ y 2)))
      (when (and (bit-test outline 1) (contains? (:fields screen) (mod (inc i) 1920)))
        (.drawLine g (+ x 10) (- y 17) (+ x 10) (+ y 2))))
    (when (= i (:cursor screen)) (.fillRect g x (+ y 3) 11 2))))


(defn ^{:static true :edit "2026-12-20"} paint
  "Draws the terminal from the current model."
  [g screen]
  (.setRenderingHint g RenderingHints/KEY_TEXT_ANTIALIASING RenderingHints/VALUE_TEXT_ANTIALIAS_ON)
  (.setColor g (Color. 6 19 18)) (.fillRect g 0 0 926 582)
  (.setFont g (Font. "Monospaced" Font/PLAIN 18))
  (let [lines (t/display screen) phase (odd? (quot (System/currentTimeMillis) 500))]
    (doseq [i (range 1920)]
      (paint-cell g screen i (nth (lines (quot i 80)) (mod i 80)) phase)))
  (when (:graphics screen) (graphics/paint g (:graphics screen)))
  (.setColor g (Color. 0x437567)) (.drawLine g 22 551 903 551)
  (.setFont g (Font. "Monospaced" Font/PLAIN 14))
  (.drawString g (format "3278-2     %-8s                                                           %02d/%02d"
                         (cond (:locked? screen) "LOCKED" (:ins? screen) "INSERT" :else "READY") (inc (quot (:cursor screen) 80))
                         (inc (mod (:cursor screen) 80))) 23 572))


(defn- ^{:static true :edit "2026-12-20"} submit
  "Passes the input to the session."
  [host tok]
  (let [t (cp/screen host tok)
        line (s/trim (subs ((t/display t) 2) 14 79))]
    (when (re-find #"(?i)^(DEFINE|LOGOFF|ADMIN)\b" line) (throw (ex-info "Use console" {})))
    (let [result (try (if (s/blank? line) "" (cp/interactive! host tok line))
                      (catch Exception e (.getMessage e)))
          lines (or (rx/program-lines result true) [(str (rx/summary result))])]
      (when-not (cp/editing? host tok)
       (cp/terminal! host tok :reset)
      (swap! (:live host) assoc-in [tok :say-lines] [])
      (doseq [line (take-last 17 lines)] (cp/screen-line! host tok line))))))


(defn ^{:static true :edit "2026-12-20"} open!
  "Opens the graphical terminal window."
  [host tok mode]
  (let [user (cp/command! host tok "QUERY USERID")]
    (SwingUtilities/invokeLater
     (fn []
       (let [frame (JFrame. (str "ESA/390  ·  3270  ·  " user))
             view (atom (cp/screen host tok))
             panel (proxy [JPanel] []
                     (paintComponent [g] (esa390.display/paint g @view)))
             refresh (fn [] (try (let [v (cp/screen host tok)]
                                   (when (or (not (identical? v @view)) (seq (:extended v)) (seq (:characters v))) (reset! view v) (.repaint panel)))
                                 (catch Exception _ (.dispose frame))))
             timer (Timer. 120 (reify ActionListener (actionPerformed [_ _] (refresh))))
             focus! (fn [] (SwingUtilities/invokeLater
                            (fn [] (when (and (.isShowing panel) (.isFocused frame))
                                     (.requestFocusInWindow panel)))))
             edit (fn [& args] (try (apply cp/terminal! host tok args) (catch Exception _ nil)) (refresh))]
         (when (and (= mode :command) (not (cp/editing? host tok))) (edit :reset))
         (.setPreferredSize panel (Dimension. 926 582))
         (.setFocusable panel true) (.setFocusTraversalKeysEnabled panel false)
         (.addKeyListener panel
           (proxy [KeyAdapter] []
             (keyTyped [e] (when (and (not= KeyEvent/CHAR_UNDEFINED (.getKeyChar e))
                                      (not (t/shortcut-alt? e))
                                      (not (Character/isISOControl (.getKeyChar e))))
                             (if (:buffer @view) (edit :stroke :text (str (.getKeyChar e)) false) (edit :text (str (.getKeyChar e))))))
             (keyPressed [e]
               (let [raw (.getKeyCode e) k (if (and (:buffer @view) (t/shortcut-alt? e)) (case raw 79 155 80 :toggle-prefix 85 20 raw) raw)]
                 (cond
                   (and (= mode :command) (cp/editing? host tok)
                        (or (= k 10) (= k 27) (and (number? k) (<= 112 k 123))))
                   (do (if (= k 27) (cp/xedit! host tok "RESET" nil)
                         (cp/editor-key! host tok (if (= k 10) :enter (+ (- k 111) (if (.isShiftDown e) 12 0)))))
                       (refresh))
                   (and (or (:buffer @view) (:filelist @view)) (#{8 9 20 33 34 35 36 37 38 39 40 127 155 :toggle-prefix} k))
                   (edit :stroke k nil (.isShiftDown e))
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
                   (cond (and (t/shortcut-alt? e) (<= 49 k 51)) (edit :press (keyword (str "pa" (- k 48))))
                         (= k 10) (edit :press :enter)
                         (= k 27) (edit :press :clear)
                         (and (number? k) (<= 112 k 123)) (edit :press (keyword (str "pf" (+ (- k 111) (if (.isShiftDown e) 12 0)))))))))))
         (.addWindowFocusListener frame (proxy [WindowAdapter] [] (windowGainedFocus [_] (focus!))))
         (.addMouseListener panel (proxy [java.awt.event.MouseAdapter] [] (mousePressed [_] (focus!))))
         (.addWindowListener frame (proxy [WindowAdapter] []
                                     (windowOpened [_] (focus!))
                                     (windowDeiconified [_] (focus!))
                                     (windowClosed [_] (.stop timer))))
         (.setDefaultCloseOperation frame JFrame/DISPOSE_ON_CLOSE)
         (.add frame panel) (.pack frame) (.setResizable frame false)
         (icon/install! frame) (.setVisible frame true) (focus!) (.start timer))))))


(defn ^{:static true :edit "2026-12-20"} panel-dialog!
  "Shows protected and editable fields and waits for an AID button."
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
                        (when-not (or (= c KeyEvent/CHAR_UNDEFINED) (Character/isISOControl c) (t/shortcut-alt? e))
                          (if (:ispf-editor (screen)) (edit :stroke :text (str c) false) (edit :text (str c))))))
        (keyPressed [e]
          (let [raw (.getKeyCode e) k (if (and (:ispf-editor (screen)) (t/shortcut-alt? e)) (case raw 79 155 80 :toggle-prefix 85 20 raw) raw)]
            (cond (and (:ispf-editor (screen)) (#{8 9 20 35 36 37 38 39 40 127 155 :toggle-prefix} k))
                  (edit :stroke k nil (.isShiftDown e))
                  (= k 9) (edit :tab)
                  (= k 8) (edit :backspace)
                  (#{37 38 39 40} k) (edit :move ({37 -1 38 -80 39 1 40 80} k))
                  (and (t/shortcut-alt? e) (<= 49 k 51)) (edit :press (keyword (str "pa" (- k 48))))
                  (= k 10) (edit :press :enter)
                  (= k 27) (edit :press :clear)
                  (and (number? k) (<= 112 k 123)) (edit :press (keyword (str "pf" (+ (- k 111) (if (.isShiftDown e) 12 0))))))))))
    (.add d view) (.pack d) (.setResizable d false) (.setLocationRelativeTo d *owner*)
    (let [timer (Timer. 250 (reify ActionListener (actionPerformed [_ _] (.repaint view))))]
      (.start timer)
      (try (.setVisible d true) (finally (.stop timer))))))


(defn ^{:static true :edit "2026-12-20"} login-panel
  "Creates the VM/CMS mask with a hidden password field."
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


(defn ^{:static true :edit "2026-12-20"} tso-panel
  "Defines the separate 3270 login with a non-display password field."
  [guest]
  (t/build-panel
   [{:row 4 :col 25 :width 30 :text "M V S   /   T S O" :bright true}
    {:row 7 :col 10 :width 40 :text (str "System  " guest)}
    {:row 11 :col 10 :width 10 :text "Userid"}
    {:row 11 :col 23 :width 8 :input true :cursor true :id :user}
    {:row 13 :col 10 :width 10 :text "Password"}
    {:row 13 :col 23 :width 54 :input true :hidden true :id :pass}
    {:row 21 :col 10 :width 58 :text "ENTER  Log on      ESC  Cancel"}]))


(defn ^{:static true :edit "2026-12-20"} login!
  "Submits the login data from the panel."
  [authenticate & [custom-panel]]
  (let [panel (or custom-panel (assoc (login-panel) :vm-login true))
        driver (fn [screen input _] (panel-dialog! screen input))]
    (when-let [values (signin/credentials! driver panel nil)]
      (let [secret (.toCharArray (get values :pass ""))]
        (try (authenticate (s/upper-case (s/trim (get values :user ""))) secret)
             (finally (java.util.Arrays/fill secret (char 0))))))))
