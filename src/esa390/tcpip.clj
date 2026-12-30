;; TCPIP.md — authorized outbound TCP device, REXX ADDRESS and PIPE stage.
(ns esa390.tcpip
  "Bounded outbound TCP connections with invocation-local handle ownership."
  (:require [clojure.string :as s])
  (:import [esa390.c TcpConnection] [java.io ByteArrayOutputStream]
           [java.nio.charset StandardCharsets] [java.util HexFormat]))


(defn ^{:static true :edit "2026-12-22"} check
  "Reject invalid operands before a host connection is opened."
  [v msg] (when-not v (throw (ex-info msg {:rc 8}))) v)


(defn ^{:static true :edit "2026-12-22"} raw
  "Encode one byte per guest character without silently replacing characters."
  [text]
  (let [data (.getBytes ^String text StandardCharsets/ISO_8859_1)]
    (check (= text (String. data StandardCharsets/ISO_8859_1)) "TCPIP expects ISO-8859-1 or HEX")
    data))


(defn ^{:static true :edit "2026-12-22"} text
  "Decode bytes using the guest stream codepage."
  [^bytes data] (String. data StandardCharsets/ISO_8859_1))


(defn ^{:static true :edit "2026-12-22"} make-context
  "Allocate a private connection table, never stored in guest-visible state."
  [] (atom {:next 1 :connections {}}))


(defn ^{:static true :edit "2026-12-22"} close-all!
  "Close every connection owned by this invocation, on normal or abnormal exit."
  [state]
  (doseq [[_ ^TcpConnection c] (:connections @state)] (.close c))
  (doseq [[_ {:keys [conn]}] (:sockets @state)] (when conn (.close ^TcpConnection conn)))
  (swap! state assoc :connections {} :sockets {} :socket-set nil))


(defn ^{:static true :edit "2026-12-22"} exchange
  "Send LF terminated logical input records, half-close, and read the complete response."
  [endpoint rows]
  (with-open [c (TcpConnection/open endpoint)
              out (ByteArrayOutputStream.)]
    (doseq [row rows]
      (let [data (raw (str row "\n"))]
        (.send c data)))
    (.shutdownOutput c)
    (let [deadline (+ (System/nanoTime) 10000000000)]
      (loop []
      (check (< (System/nanoTime) deadline) "TCPIP exchange time limit")
      (let [b (.receive c 65536)]
        (if (zero? (alength b))
          (let [response (text (.toByteArray out))]
            (if (empty? response) [] (s/split (s/replace-first response #"\r?\n$" "") #"\r?\n" -1)))
          (do (.writeBytes out b) (recur))))))))


(defn ^{:static true :edit "2026-12-22"} stage
  "PIPE TCPIP IPv4:port reads input lines and produces response lines."
  [arg rows]
  (check (and arg (not (s/blank? arg))) "TCPIP IPv4:port")
  (if (re-find #"^(HTTP|QUIC|QUICHEX) " arg)
    (do (check (empty? rows) "HTTP is a source stage")
        (let [answer (esa390.c.WebRequest/call (s/replace-first arg #"^HTTP " ""))]
          (check (not (s/starts-with? answer "ERROR ")) answer)
          (s/split-lines answer)))
    (exchange (s/trim arg) rows)))


(defn ^{:static true :edit "2026-12-22"} issue
  "Implement ADDRESS TCPIP. Each operation returns separate RC and output for REXX capture."
  [state line]
  (let [[op a b] (s/split (s/triml line) #"\s+" 3)
        op (s/upper-case op)
        handle (when a (parse-long a))
        connection #(check (get-in @state [:connections handle]) "Invalid TCPIP handle")
        no-extra #(check (nil? b) "Unexpected TCPIP operand")]
    (case op
      ("HTTP" "QUIC" "QUICHEX") (let [answer (esa390.c.WebRequest/call (str (when-not (= op "HTTP") (str op " ")) a " " b))]
               {:rc (if (s/starts-with? answer "ERROR ") 8 0) :output (s/split-lines answer)})
      "CONNECT" (do (no-extra) (check a "CONNECT IPv4:port")
                    (check (< (count (:connections @state)) 8) "TCPIP handle limit")
                    (let [c (TcpConnection/open a) id (:next @state)]
                      (swap! state #(-> % (update :next inc) (assoc-in [:connections id] c)))
                      {:rc 0 :output [(str id)]}))
      ("SEND" "SENDHEX") (let [^TcpConnection c (connection)
                              data (if (= op "SENDHEX")
                                     (.parseHex (HexFormat/of) (or b "")) (raw (or b "")))]
                          {:rc 0 :output [(str (.send c data))]})
      ("RECV" "RECVHEX") (let [^TcpConnection c (connection)
                               n (parse-long (or b "4096"))
                               _ (check (and n (<= 1 n 65536)) "RECV count 1..65536")
                               data (.receive c (int n))]
                           {:rc (if (.eof c) 4 0)
                            :output (if (zero? (alength data)) []
                                      [(if (= op "RECVHEX") (.formatHex (HexFormat/of) data) (text data))])})
      "SHUTDOWN" (do (no-extra) (.shutdownOutput ^TcpConnection (connection)) {:rc 0})
      "CLOSE" (do (no-extra) (.close ^TcpConnection (connection))
                  (swap! state update :connections dissoc handle) {:rc 0})
      "XFER" (do (check a "XFER IPv4:port [text]") {:rc 0 :output (exchange a (if b [b] []))})
      (throw (ex-info "Unknown TCPIP command" {:rc -3})))))


(defn ^{:static true :edit "2026-12-22"} socket-call
  "Implement the IBM-style REXX SOCKET external function for one outbound IPv4 socket set."
  [state [verb & args]]
  (try
    (let [op (s/upper-case (or verb "")) [a b c d] args
          upper #(s/upper-case (or % ""))
          argc (count args)
          need (fn [ok code message] (when-not ok (throw (ex-info message {:socket-code code}))))
          id (when a (parse-long a))
          entry #(let [v (get-in @state [:sockets id])] (need v "2009 ESOCKETNOTDEFINED" "Socket not defined") v)
          connected #(let [v (:conn (entry))] (need v "57 ENOTCONN" "Socket not connected") v)
          charset #(if (:ascii (entry)) "ISO-8859-1" "Cp037")
          flags #(need (or (nil? %) (= "" %) (= "0" %)) "22 EINVAL" "Unsupported message flags")]
      (when-not (= op "INITIALIZE") (need (:socket-set @state) "2005 ESUBTASKNOTACTIVE" "Initialize sockets first"))
      (case op
        "INITIALIZE"
        (let [limit (if b (parse-long b) 8)]
          (need (nil? (:socket-set @state)) "2004 ESUBTASKALREADYACTIVE" "Socket set already active")
          (need (and (<= 1 argc 3) (re-matches #"[A-Za-z0-9@$#]{1,8}" (or a ""))
                     limit (<= 1 limit 8) (or (nil? c) (= "TCPIP" (upper c))))
                "22 EINVAL" "INITIALIZE name [1..8 [TCPIP]]")
          (swap! state assoc :socket-set a :socket-limit limit :sockets {} :socket-next 0)
          (str "0 " a " " limit " TCPIP"))
        "SOCKET"
        (do (need (and (<= argc 3) (or (nil? a) (= "AF_INET" (upper a)))
                       (or (nil? b) (#{"STREAM" "SOCK_STREAM"} (upper b)))
                       (or (nil? c) (#{"0" "TCP" "IPPROTO_TCP"} (upper c))))
                  "22 EINVAL" "Only AF_INET stream TCP is supported")
            (need (< (count (:sockets @state)) (:socket-limit @state)) "2007 EMAXSOCKETSREACHED" "Socket limit")
            (let [fd (:socket-next @state)]
              (swap! state #(-> % (update :socket-next inc) (assoc-in [:sockets fd] {:ascii false})))
              (str "0 " fd)))
        "CONNECT"
        (let [[family port host & extra] (s/split (s/trim (or b "")) #"\s+")]
          (need (and (= argc 2) (= "AF_INET" (upper family)) port host (empty? extra))
                "22 EINVAL" "CONNECT socket, AF_INET port address")
          (need (nil? (:conn (entry))) "56 EISCONN" "Socket already connected")
          (swap! state assoc-in [:sockets id :conn] (TcpConnection/open (str host ":" port))) "0")
        "SETSOCKOPT"
        (do (entry)
            (need (and (= argc 4) (= "SOL_SOCKET" (upper b)) (= "SO_ASCII" (upper c))
                       (#{"ON" "OFF"} (upper d))) "22 EINVAL" "Supported option: SOL_SOCKET SO_ASCII ON/OFF")
            (swap! state assoc-in [:sockets id :ascii] (= "ON" (upper d))) "0")
        "GETSOCKOPT"
        (do (entry) (need (and (= argc 3) (= "SOL_SOCKET" (upper b)) (= "SO_ASCII" (upper c)))
                         "22 EINVAL" "Supported option: SOL_SOCKET SO_ASCII")
            (str "0 " (if (:ascii (entry)) "ON" "OFF")))
        ("SEND" "WRITE")
        (do (need (<= 2 argc 3) "22 EINVAL" "SEND socket, data [,flags]") (flags c)
            (let [^TcpConnection conn (connected) cs (charset) bytes (.getBytes ^String b ^String cs)]
              (need (= b (String. bytes ^String cs)) "22 EINVAL" "Unrepresentable data")
              (str "0 " (.send conn bytes))))
        ("RECV" "READ")
        (let [n (if b (parse-long b) 4096)]
          (need (and (<= 1 argc 3) n (<= 1 n 65536)) "22 EINVAL" "RECV socket [,maxlength [,flags]]") (flags c)
          (let [data (.receive ^TcpConnection (connected) (int n))]
            (str "0 " (alength data) " " (String. data ^String (charset)))))
        "SHUTDOWN"
        (do (need (and (<= 1 argc 2) (#{"1" "WRITE" "SEND"} (upper b))) "22 EINVAL" "Only output shutdown (1) is supported")
            (.shutdownOutput ^TcpConnection (connected)) "0")
        "CLOSE"
        (do (need (= argc 1) "22 EINVAL" "CLOSE socket")
            (when-let [conn (:conn (entry))] (.close ^TcpConnection conn))
            (swap! state update :sockets dissoc id) "0")
        "TERMINATE"
        (do (need (zero? argc) "22 EINVAL" "TERMINATE takes no arguments")
            (doseq [[_ {:keys [conn]}] (:sockets @state)] (when conn (.close ^TcpConnection conn)))
            (swap! state assoc :sockets {} :socket-set nil) "0")
        "45 EOPNOTSUPP Unsupported SOCKET subfunction"))
    (catch java.net.SocketTimeoutException _ "60 ETIMEDOUT Operation timed out")
    (catch java.net.ConnectException _ "61 ECONNREFUSED Connection refused")
    (catch java.io.IOException e (if (s/includes? (.getMessage e) "not enabled")
                                   "13 EACCES Endpoint denied by operator" "5 EIO TCP operation failed"))
    (catch clojure.lang.ExceptionInfo e (str (or (:socket-code (ex-data e)) "22 EINVAL") " " (.getMessage e)))
    (catch Exception _ "22 EINVAL Invalid socket argument")))
