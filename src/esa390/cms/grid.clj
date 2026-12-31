;; grid.clj — In-place 3270 terminal for CMS. See CMS-GRID.md.
(ns esa390.cms.grid
  (:require [esa390.keyboard :as kb] [clojure.string :as s] [esa390.commands :as commands] [esa390.cp :as cp] [esa390.display :as display]
            [esa390.subsystem3270 :as t] [esa390.rexx.runtime :as rx])
  (:import [javax.swing JPanel SwingUtilities Timer]
           [java.awt Dimension]
           [java.awt.event KeyAdapter KeyEvent ActionListener]))


(defn ^{:static true :edit "2026-12-20"} command-screen
  "Builds a 24 by 80 command screen with scrollback and a horizontally scrolling input line."
  [uid output {:keys [line pos scroll]} status]
  (let [rows (vec (mapcat #(or (seq (re-seq #".{1,80}" %)) [""]) (s/split-lines output)))
        end (max 0 (- (count rows) (min scroll (max 0 (- (count rows) 20)))))
        left (max 0 (- pos 73))
        page (subvec rows (max 0 (- end 20)) end)
        lines (concat [(str " " uid "       3278-2         " status
                            (when (pos? scroll) "   SCROLLBACK"))]
                      page (repeat (- 20 (count page)) "")
                      [status (str "===> " (subs line left))
                       (str " F3 Clear    F7/F8 Scroll    Up/Down History    Enter Submit    " (if (s/starts-with? uid "MVS/TSO") "ISPF" "HELP"))])
        cells (mapv #(max 64 %) (t/ebcdic (apply str (map #(format "%-80.80s" %) lines))))
        stream (concat [245 194 29 40] (subvec cells 1 79) [29 32]
                       (subvec cells 80 1764) [29 64] (subvec cells 1765 1839)
                       [29 32] (subvec cells 1840) [17] (t/address (+ 1765 (- pos left))) [19])]
    (assoc (t/write-stream (t/blank) stream) :status-clock true :locked? (= status "RUNNING"))))


(defn ^{:static true :edit "2026-12-21"} enter-line
  "Submit edited text as modified 3270 fields, reassembling long commands in order."
  [line]
  (apply str
    (for [part (partition-all 72 line)
          :let [panel (t/build-panel [{:row 23 :col 6 :width 73 :input true :cursor true :id :cmd}])
                v (apply str part)
                screen (-> (t/blank) (t/write-stream (:stream panel)) (t/type-text v) (t/press :enter))
                result (get-in (t/panel-result panel (:reply screen)) [:values :cmd])]]
      (if (= result v) result (throw (ex-info (str "Input cannot round-trip through " (t/encoding)) {}))))))


(defn ^{:static true :edit "2026-12-20"} edit-line
  "Changes the command text and cursor without altering protected output rows."
  [{:keys [line pos history index] :as state} key text]
  (let [a (subs line 0 pos) b (subs line pos)
        recall (fn [n] (let [v (get history n "")] (assoc state :index n :line v :pos (count v))))]
    (case (kb/key-code key)
      :text (assoc state :line (str a (t/check-input text) b) :pos (+ pos (count text)) :scroll 0)
      :BACKSPACE (if (zero? pos) state (assoc state :line (str (subs a 0 (dec pos)) b) :pos (dec pos)))
      :DELETE (assoc state :line (str a (apply str (next b))))
      :LEFT (assoc state :pos (max 0 (dec pos)))
      :RIGHT (assoc state :pos (min (count line) (inc pos)))
      :HOME (assoc state :pos 0)
      :END (assoc state :pos (count line))
      :UP (recall (max 0 (dec index)))
      :DOWN (recall (min (count history) (inc index)))
      (:ESC :PF3) (recall (count history))
      (:PF7 :PAGE-UP) (update state :scroll + 20)
      (:PF8 :PAGE-DOWN) (update state :scroll #(max 0 (- % 20)))
      state)))


(defn- ^{:static true :edit "2026-12-21"} message-pages
  "Builds protected 3270 pages without interpreting user-supplied bytes as orders."
  [{:keys [from text all]}]
  (let [lines (mapcat #(or (seq (re-seq #".{1,78}" %)) [""]) (s/split (s/replace text #"[\p{Cntrl}&&[^\n]]" " ") #"\n" -1))
        pages (vec (partition-all 21 lines))]
    (map (fn [n rows]
            (let [header (str (if all " MSG ALL FROM " " MSG FROM ") from "    " (inc n) "/" (count pages))
                  body (concat [header ""] rows (repeat (- 21 (count rows)) "") [" ENTER"])
                  cells (t/ebcdic (apply str (map #(format "%-80.80s" %) body)))]
              (t/write-stream (t/blank) (concat [245 194 29 40] (map #(max 64 %) (rest cells))))))
          (range) pages)))


(defn ^{:static true :edit "2026-12-20"} terminal
  "Enter advances the overlay without sending an AID to the pending panel, command line or editor."
  [machine output submit busy]
  (let [{:keys [cp tok uid worker]} @machine
        state (atom {:line "" :pos 0 :scroll 0 :history [] :index 0})
        request (atom nil) closed (atom false) pending (atom false) pending-screen (atom nil)
        visible (atom true) inbox (atom []) detach (atom nil)
        receive (fn [m]
                  (locking inbox
                    (cond (or @closed (not @visible)) :offline
                          (>= (count @inbox) 32) :full
                          :else (do (swap! inbox conj (delay (message-pages m))) :ok))))
        asm? #(when-let [job (:job @machine)] (not (.isDone job)))
        editor? #(boolean (get-in @(:live cp) [tok :editor]))
        model (fn [] (cond
                       (seq @inbox) (first @(first @inbox))
                       (:screen @request) ((:screen @request))
                       (and @pending @pending-screen (not @request) (not (asm?))) (assoc @pending-screen :locked? true)
                       (and (not @request) (or (editor?) (asm?))) (cp/screen cp tok)
                       :else (command-screen (str (if (:tso @machine) "MVS/TSO" (case (:system @machine) :mvs "MVS" :vse "DOS/VSE" "VM/CMS")) "  " (or (get-in @machine [:tso :id]) uid "LOGIN")) (.getText output) @state
                                             (cond @request "INPUT" @busy "RUNNING" :else "READY"))))
        view (proxy [JPanel] []
               (paintComponent [g] (when-not @closed (try (display/paint g (model))
                                                          (catch Exception _ nil)))))
        refresh #(.repaint view)
        timer (Timer. 300 (reify ActionListener (actionPerformed [_ _] (refresh))))
        ;; A break belongs to the running command in this window only.
        halt (atom false)
        finish (fn [value] (when-let [r @request] (reset! request nil) (deliver (:done r) value)))
        wait! (fn [req]
                (let [done (promise)]
                  (SwingUtilities/invokeLater
                   (fn [] (if @closed (deliver done nil)
                            (do (reset! request (assoc req :done done)) (refresh)))))
                  @done))
        handle (fn [k text shift alt]
                 (let [{:keys [screen terminal]} @request
                       ispf? (and screen (:ispf-editor (screen)))
                       directory? (and (editor?) (not screen) (get-in @(:live cp) [tok :editor :directory]))
                       record-editor? (or ispf? (and (editor?) (not screen) (not directory?)))
                       [k text] (kb/event k text shift alt record-editor?)
                       k (if record-editor? (get {:PAGE-UP (if shift :PF19 :PF7)
                                                  :PAGE-DOWN (if shift :PF20 :PF8)} k k) k)
                       pf (kb/pf-index k)
                       aid (kb/aid-names k)]
                   (cond
                     (seq @inbox)
                     (when (= aid :enter)
                       (locking inbox
                         (let [pages (next @(first @inbox))]
                           (swap! inbox #(if pages (assoc % 0 (delay pages)) (vec (rest %)))))))
                     (and @pending (not @request) (not (asm?))) nil
                     (or screen (and (not @request) (or (asm?) (and (editor?) (not @busy)))))
                     (when-not (and @pending (not screen) (not @request))
                       (let [send (or terminal #(apply cp/terminal! cp tok %&))]
                         (cond
                           (and ispf? (= k :PF4)) (send :stroke :HOME nil false)
                           (and ispf? (not aid)) (when-not (kb/printable k) (send :stroke k text shift))
                           (and (or screen (asm?)) aid) (do (send :press aid) (when (and screen (:reply (screen))) (finish true)))
                           (and (not screen) (= aid :enter)
                                (not (get-in @(:live cp) [tok :editor :directory]))
                                (let [v (cp/screen cp tok) p (:cursor v)]
                                  (and (<= 2 (quot p 80) 19) (>= (mod p 80) 7)
                                       (not-any? #(odd? (get-in v [:fields (* 80 %)] 0)) (range 2 21))
                                       (even? (get-in v [:fields 1765] 0)))))
                           (send :move (- 87 (mod (:cursor (cp/screen cp tok)) 80)))
                           (and (not screen) (or pf (= k :ENTER) (= k :ESC)))
                           (do (reset! pending-screen (cp/screen cp tok))
                               (reset! pending true)
                               (.execute worker
                                 (fn [] (try (binding [rx/*io* {:panel-driver (fn [s t _] (wait! {:screen s :terminal t}))
                                                                          :echo (fn [line] (SwingUtilities/invokeLater
                                                                                            #(.append output (str line "\n"))))
                                                                          :input #(wait! {})}]
                                               (if (= k :ESC) (cp/terminal! cp tok :home)
                                                 (cp/editor-key! cp tok (or pf :enter))))
                                             (finally (reset! pending false) (reset! pending-screen nil) (refresh))))))
                           (and (not screen) (editor?))
                           (when-not (kb/printable k) (send :stroke k text shift))
                           text (send :text text)
                           (= k :TAB) (send :tab)
                           (= k :BACKSPACE) (send :backspace)
                           (kb/arrows k) (send :move (kb/arrows k))
                           (and (not screen) (kb/actions k)) (send (kb/actions k)))))
                     (or @request (not @busy))
                     (if (= k :ENTER)
                       (let [{:keys [line history]} @state
                             line (enter-line line)
                             h (if (or @request (s/blank? line)) history (vec (take-last 100 (conj history (if (:tso @machine) line (commands/safe-password-line line))))))]
                         (reset! state {:line "" :pos 0 :scroll 0 :index (count h) :history h})
                         (if @request (finish line) (submit line)))
                       (swap! state edit-line k text)))
                   (refresh)))]
    (.setPreferredSize view (Dimension. 926 582))
    (.setFocusable view true)
    (.setFocusTraversalKeysEnabled view false)
    (.addKeyListener view
      (proxy [KeyAdapter] []
        (keyTyped [e]
          (let [c (.getKeyChar e)]
            (when-not (or (= c KeyEvent/CHAR_UNDEFINED) (Character/isISOControl c) (t/shortcut-alt? e))
              (try (handle :text (str c) false false) (catch Exception _ (.beep (java.awt.Toolkit/getDefaultToolkit)))))))
        (keyPressed [e]
          (try (if (and @busy (nil? @request) (.isControlDown e)
                        (#{KeyEvent/VK_PAUSE KeyEvent/VK_CANCEL} (.getKeyCode e)))
                 (reset! halt true)
                 (handle (.getKeyCode e) nil (.isShiftDown e) (t/shortcut-alt? e)))
               (catch Exception _ (.beep (java.awt.Toolkit/getDefaultToolkit)))))))
    {:halt halt :visible visible :view view :model model :handle handle :request request
     :start (fn [] (when tok (reset! detach (cp/attach-display! cp tok receive))) (.start timer) (.requestFocusInWindow view))
     :close (fn [] (locking inbox (reset! closed true) (when-let [f @detach] (f)) (reset! inbox [])) (.stop timer) (finish nil))
     :input #(wait! {}) :panel (fn [screen terminal] (wait! {:screen screen :terminal terminal}))}))
