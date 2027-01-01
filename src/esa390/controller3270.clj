;; controller3270.clj — ESA terminal transport and text printer. See EXTENSIONS.md.
(ns esa390.controller3270
  (:require [esa390.keyboard :as kb] [esa390.app-icon :as icon] [esa390.subsystem3270 :as t] [esa390.display :as display]
            [clojure.string :as s] [clojure.edn :as edn])
  (:import [java.net ServerSocket Socket InetAddress]
           [java.io DataInputStream DataOutputStream Closeable]
           [javax.net.ssl SSLServerSocketFactory SSLSocketFactory]
           [javax.swing JFrame JPanel SwingUtilities]
           [java.awt Dimension KeyboardFocusManager KeyEventDispatcher] [java.awt.event KeyEvent WindowAdapter]))


(defn ^{:static true :edit "2026-12-24"} report-failure!
  "Report connection failures without printing panel fields, passwords or exception data."
  [phase failure]
  (binding [*out* *err*]
    (println "3270:" phase (.getName (class failure)) (str (first (.getStackTrace failure))))))


(defn ^{:static true :edit "2026-12-21"} stream
  "Build an Erase/Write record. Replace non-display bytes before the record leaves the controller."
  [screen]
  (let [safe (assoc screen :reply nil :cells
                    (mapv (fn [i b] (t/masked-byte screen i b))
                          (range) (:cells screen)))]
    (into [245 (if (:locked? screen) 192 194)]
          (concat (drop 3 (t/read-buffer safe)) [17] (t/address (:cursor screen)) [19]))))


(defn ^{:static true :edit "2026-12-21"} printer
  "Apply a Write or Erase/Write record and return a text snapshot suitable for the CP printer spool."
  [old record]
  (let [screen (t/write-stream old record)]
    {:screen screen :lines (mapv s/trimr (t/display screen))}))


(defn ^{:static true :edit "2026-12-21"} daemon
  "Keep network waits off the Swing event thread."
  [f] (doto (Thread. ^Runnable f "ESA3270") (.setDaemon true) (.start)))


(defn ^{:static true :edit "2026-12-21"} serve
  "Poll one guest grid. Clients send bounded keyboard events, never serialized JVM objects."
  [socket {:keys [model handle closed close]}]
  (try
    (let [in (DataInputStream. (.getInputStream socket))
          out (DataOutputStream. (.getOutputStream socket))]
      (loop [last-screen nil]
        (let [code (.readInt in)]
          (when-not (closed)
            (when-not (= code -1)
              (let [c (.readChar in) shift (.readBoolean in) alt (.readBoolean in)]
                (when-not (<= 0 code 65535) (throw (java.io.IOException. "Invalid key")))
                (handle (if (zero? code) :text code) (when (zero? code) (str c)) shift alt)))
            (let [screen (t/host-clock (model))]
              (if (= screen last-screen) (.writeInt out 0)
                (let [payload (byte-array (map unchecked-byte (stream screen)))
                      graphics (.getBytes (pr-str (if (and (= "Cp037" (t/encoding)) (not (:status-clock screen)))
                                                   (:graphics screen)
                                                   (cond-> {:esa390/page (t/encoding) :graphics (:graphics screen)}
                                                     (string? (:status-clock screen)) (assoc :esa390/time (:status-clock screen))))) "UTF-8")]
                  (.writeInt out (alength payload)) (.write out payload)
                  (.writeBoolean out (boolean (:ins? screen)))
                  (.writeInt out (alength graphics)) (.write out graphics)))
              (.flush out)
              (recur screen))))))
    (finally (close))))


(defn ^{:static true :edit "2026-12-21"} reserve
  "Bind atomically, skipping occupied ports."
  [ip local]
  (let [lo (Integer/parseInt (System/getProperty "esa390.port.min" "5001"))
        hi (Integer/parseInt (System/getProperty "esa390.port.max" "5061"))]
    (when-not (<= 1 lo hi 65535) (throw (IllegalArgumentException. "Invalid 3270 port range")))
    (or (some (fn [port]
                (try (if local (ServerSocket. port 1 ip)
                       (doto (.createServerSocket (SSLServerSocketFactory/getDefault) port 1 ip)
                         (.setNeedClientAuth true)))
                     (catch java.net.BindException _ nil))) (range lo (inc hi)))
        (throw (java.net.BindException. "3270 range exhausted")))))


(defn ^{:static true :edit "2026-12-21"} handoff
  "Authenticate a single dedicated connection with a one-use ticket."
  [broker ip local clients create]
  (with-open [listener (reserve ip local)]
    (let [ticket (str (java.util.UUID/randomUUID))
          out (DataOutputStream. (.getOutputStream broker))]
      (.setSoTimeout listener 10000)
      (.writeInt out (.getLocalPort listener)) (.writeUTF out ticket) (.flush out)
      (with-open [data (.accept listener)]
        (swap! clients conj data)
        (try
          (.setSoTimeout data 15000) (.setTcpNoDelay data true)
          (when (and (= (.getInetAddress broker) (.getInetAddress data))
                     (= ticket (.readUTF (DataInputStream. (.getInputStream data)))))
            (.close broker)
            (serve data (create)))
          (finally (swap! clients disj data)))))))


(defn ^{:static true :edit "2026-12-21"} listen
  "Allow plain TCP only on loopback. LAN listeners require an explicit mutual TLS trust store."
  [host port create]
  (let [ip (InetAddress/getByName host) local (and (.isLoopbackAddress ip) (not (Boolean/getBoolean "esa390.tls")))
        _ (when (and (not local) (not (every? #(System/getProperty %) ["javax.net.ssl.keyStore" "javax.net.ssl.trustStore"])))
            (throw (ex-info "LAN requires mutual TLS keyStore and trustStore" {})))
        server (if local (ServerSocket. port 64 ip)
                 (doto (.createServerSocket (SSLServerSocketFactory/getDefault) port 64 ip)
                   (.setNeedClientAuth true)))
        clients (atom #{})]
    (daemon
     (fn []
       (try
         (while (not (.isClosed server))
           (let [sock (.accept server)]
             (if (or (.isClosed server) (>= (count @clients) 122)) (.close sock)
               (do (swap! clients conj sock)
                   (daemon
                    (fn []
                      (try
                        (with-open [socket sock]
                          (.setSoTimeout socket 15000)
                          (.setTcpNoDelay socket true)
                          (when-not local (.startHandshake socket))
                          (handoff socket ip local clients create))
                        (catch java.io.IOException _ nil)
                        (finally (swap! clients disj sock)))))))))
         (catch java.net.SocketException _ nil))))
    {:port (.getLocalPort server)
     :stop (fn [] (.close server) (doseq [sock @clients] (.close sock)))}))


(defn ^{:static true :edit "2026-12-21"} dial
  "Verify the LAN host name against its certificate before sending any terminal input."
  [host port]
  (let [ip (InetAddress/getByName host)
        raw (doto (Socket.) (.connect (java.net.InetSocketAddress. ip (int port)) 5000)
                          (.setSoTimeout 15000) (.setTcpNoDelay true))]
    (if (and (.isLoopbackAddress ip) (not (Boolean/getBoolean "esa390.tls"))) raw
      (let [socket (.createSocket (SSLSocketFactory/getDefault) raw host (int port) true)]
        (.setSSLParameters socket (doto (.getSSLParameters socket) (.setEndpointIdentificationAlgorithm "HTTPS")))
        (.startHandshake socket) socket))))


(defn ^{:static true :edit "2026-12-21"} connect
  "Follow the broker assignment and retain only the session socket."
  [host port]
  (with-open [broker (dial host port)]
    (let [in (DataInputStream. (.getInputStream broker))
          assigned (.readInt in) ticket (.readUTF in)
          socket (dial host assigned)]
      (try (.writeUTF (DataOutputStream. (.getOutputStream socket)) ticket)
           socket
           (catch Exception e (.close socket) (throw e))))))


(defn ^{:static true :edit "2026-12-21"} exchange
  "Send a poll or one keyboard event and decode a changed display on the client."
  [in out event]
  (if-let [[code c shift alt] event]
    (do (.writeInt out code) (.writeChar out (int c)) (.writeBoolean out shift) (.writeBoolean out alt))
    (.writeInt out -1))
  (.flush out)
  ;; An orderly shutdown may finish a poll without sending another frame.
  ;; Once any header byte arrives, a short read is a protocol error.
  (let [first-byte (.read in)
        _ (when (neg? first-byte) (throw (ex-info "Terminal disconnected" {::closed true})))
        n (reduce (fn [v _] (+ (* 256 v) (.readUnsignedByte in))) first-byte (range 3))
        read-frame (fn [size] (let [b (byte-array size)] (.readFully in b) b))]
    (when-not (<= 0 n 1048576) (throw (java.io.IOException. "Invalid record size")))
    (when (pos? n)
      (let [screen (t/write-stream (t/blank) (read-frame n))
            insert (.readBoolean in) length (.readInt in)]
        (when-not (<= 0 length 1048576) (throw (java.io.IOException. "Invalid graphics size")))
        (let [data (edn/read-string (String. ^bytes (read-frame length) "UTF-8"))
              page (when (map? data) (:esa390/page data))]
          (if page
            (do (when-not (#{"Cp037" "Cp273" "Cp1141" "Cp1047"} page)
                  (throw (java.io.IOException. "Unknown terminal code page")))
                (cond-> (assoc screen :ins? insert :graphics (:graphics data) :display-page page)
                  (and (string? (:esa390/time data))
                       (re-matches #"[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}" (:esa390/time data)))
                  (assoc :status-clock (:esa390/time data))))
            (assoc screen :ins? insert :graphics data)))))))


(defn ^{:static true :edit "2026-12-22"} foreground-event?
  "Route only events from the independently focused terminal frame; never from other windows."
  [frame focused source-window showing?]
  (and showing? (identical? frame focused) (identical? frame source-window)))


(defn ^{:static true :edit "2026-12-22"} terminal-key
  "Convert a desktop keyboard event to a 3270 packet, leaving system shortcuts untouched."
  [^KeyEvent e]
  (let [code (.getKeyCode e) c (.getKeyChar e)
        alt (t/shortcut-alt? e) shift (.isShiftDown e)]
    (when-not (or (.isMetaDown e) (and (.isControlDown e) (not (t/layout-text? e))))
      (cond
        (= (.getID e) KeyEvent/KEY_PRESSED)
        (let [k (kb/key-code code shift)]
          (when (if alt (kb/shortcuts k) (or (kb/editing k) (kb/pf-index k)))
            [code c shift alt]))
        (= (.getID e) KeyEvent/KEY_TYPED)
        (when-not (or alt (= c KeyEvent/CHAR_UNDEFINED) (Character/isISOControl c))
          [0 c shift alt])))))


(defn ^{:static true :edit "2026-12-22"} window!
  "Launch a dedicated terminal and return its frame promise, decoded screen reader and port."
  [host sock]
  (let [port (.getPort sock) keys (java.util.concurrent.ArrayBlockingQueue. 256)
        screen (atom (t/blank)) ready (promise) closing (atom false) stopped (promise)]
    (SwingUtilities/invokeLater
     (fn []
       (let [title (str "ESA/390  " host "  " port)
             frame (JFrame. title)
             view (proxy [JPanel] [] (paintComponent [g] (display/paint g @screen)))
             ;; Focus belongs to the foreground window, never to the last
             ;; session that received a network update.
             focus! (fn []
                      (SwingUtilities/invokeLater
                       (fn []
                         (when (and (.isShowing view) (.isFocused frame))
                           (.requestFocusInWindow view)))))
             manager (KeyboardFocusManager/getCurrentKeyboardFocusManager)
             dispatcher (reify KeyEventDispatcher
                          (dispatchKeyEvent [_ e]
                            (let [source (.getComponent e)
                                  owner (if (instance? java.awt.Window source) source
                                          (when source (SwingUtilities/getWindowAncestor source)))]
                              (if (and (not (.isClosed sock))
                                       (foreground-event? frame (.getFocusedWindow manager) owner (.isShowing view)))
                                (if-let [packet (terminal-key e)]
                                  (do (when-not (.offer keys packet)
                                        (.beep (java.awt.Toolkit/getDefaultToolkit)))
                                      (.consume e) true)
                                  false)
                                false))))]
         (.setPreferredSize view (Dimension. 926 582))
         (.setFocusable view true) (.setFocusTraversalKeysEnabled view false)
         (.addKeyEventDispatcher manager dispatcher)
         ;; Window focus events need addWindowFocusListener, not
         ;; addWindowListener. A mouse click also restores terminal focus.
         (.addWindowFocusListener frame
           (proxy [WindowAdapter] []
             (windowGainedFocus [_] (focus!))))
         (.addMouseListener view
           (proxy [java.awt.event.MouseAdapter] []
             (mousePressed [_] (focus!))))
         (.addWindowListener frame
           (proxy [WindowAdapter] []
             (windowOpened [_] (focus!))
             (windowActivated [_] (focus!))
             (windowDeiconified [_] (focus!))
             (windowClosed [_]
               (.removeKeyEventDispatcher manager dispatcher)
               ;; The polling thread owns the socket. Drain the pending reply before
               ;; close so the controller never writes into a discarded frame.
               (when (compare-and-set! closing false true)
                 (daemon (fn []
                           ;; Bound teardown even when a remote peer stops replying.
                           (when-not (deref stopped 3000 false) (.close sock))))))))
         (.setDefaultCloseOperation frame JFrame/DISPOSE_ON_CLOSE)
         (.setContentPane frame view) (.pack frame) (.setLocationByPlatform frame true)
         (icon/install! frame) (.setVisible frame true) (focus!)
         (deliver ready frame)
         (daemon
          (fn []
            (try
              (with-open [socket sock]
                (let [in (DataInputStream. (.getInputStream sock)) out (DataOutputStream. (.getOutputStream sock))]
                  (while (not (or @closing (.isClosed sock)))
                    (let [event (.poll keys 100 java.util.concurrent.TimeUnit/MILLISECONDS)]
                      (when-not @closing
                        (when-let [new (exchange in out event)]
                          (reset! screen new) (.repaint view)))))))
              (catch Exception e
                (when (and (.isDisplayable frame) (not (::closed (ex-data e)))) (report-failure! (str "terminal port " port) e)))
              (finally (deliver stopped true) (reset! screen (t/blank)) (.repaint view)
                       (SwingUtilities/invokeLater #(.setTitle frame (str title "  DISCONNECTED"))))))))))
    {:frame ready :screen #(deref screen) :port port :stopped stopped}))


(defn ^{:static true :edit "2026-12-21"} client!
  "Open a remote window through a broker."
  [host port]
  (window! host (connect host port)))


(defn ^{:static true :edit "2026-12-22"} local-connection!
  "Pair one independent loopback endpoint with a session; return its client socket."
  [create]
  (let [ip (InetAddress/getByName "127.0.0.1")
        server (reserve ip true)]
    (try
      (let [client (Socket. ip (.getLocalPort server))
            data (.accept server)]
        (if (not= (.getPort data) (.getLocalPort client))
          (do (.close client) (.close data) (throw (java.io.IOException. "Unexpected local peer")))
          (do (.setTcpNoDelay client true) (.setTcpNoDelay data true)
              (daemon (fn [] (with-open [s server d data]
                               (try (serve d (create))
                                    (catch java.io.EOFException _ nil)
                                    (catch Exception e
                                      (report-failure! (str "controller port " (.getLocalPort d)) e))))))
              client)))
      (catch Exception e (.close server) (throw e)))))


(defn ^{:static true :edit "2026-12-22"} local!
  "Open a local Swing window on a dedicated loopback session."
  [create]
  (window! "localhost" (local-connection! create)))
