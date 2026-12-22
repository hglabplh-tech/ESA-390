;; TCPIP.md — actual loopback TCP tests, no external service.
(ns esa390.tcpip-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.accounts :as accounts]
            [esa390.classic :as d] [esa390.tcpip :as tcp]
            [esa390.cdevices :as cd])
  (:import [java.net ServerSocket InetAddress] [esa390.c TcpConnection]))


(deftest ^{:doc "Check real loopback TCP transfers, operator admission and guest cleanup."} loopback
  (with-open [server (ServerSocket. 0 16 (InetAddress/getByName "127.0.0.1"))]
    (.setSoTimeout server 20000)
    (let [endpoint (str "127.0.0.1:" (.getLocalPort server))
          previous (System/getProperty "esa390.tcpip.allow")
          listener (future
                     (dotimes [_ 7]
                       (with-open [socket (.accept server)]
                         (.setSoTimeout socket 5000)
                         (let [in (.getInputStream socket) out (.getOutputStream socket) b (byte-array 1024)]
                           (loop []
                             (let [n (.read in b)]
                               (when (pos? n) (.write out b 0 n) (.flush out) (recur)))))))
                     :ok)]
      (try
        (System/setProperty "esa390.tcpip.allow" endpoint)
        (is (thrown-with-msg? Exception #"not enabled" (TcpConnection/open "127.0.0.1:1")))
        (is (thrown? Exception (TcpConnection/open "localhost:7000")))
        (is (= ["alpha" "beta"] (tcp/exchange endpoint ["alpha" "beta"])))
        (sandbox
         (fn [root]
           (with-open [h (cp/open! root)]
             (let [file (str root "/data")]
               (d/format! file :fba "SCR001" 256)
               (cp/register! h "SCR" :fba file)
               (cp/admin! h "CREATE USER USER 64K")
               (cp/admin! h "ASSIGN DISK USER 191 SCR 2 240 RW")
               (let [a (accounts/login h "USER") cmd #(cp/command! h a %)]
                 (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
                 (is (= "HELLO" (cmd (str "PIPE LITERAL hello | TCPIP " endpoint " | UPPER | CONSOLE"))))
                 (is (= "HELLO" (cmd (str "PIPE LITERAL hello | TCPCLIENT 127.0.0.1 " (.getLocalPort server) " TCPIP TCP | UPPER | CONSOLE"))))
                 (cmd (str "WRITE SOCKDEMO EXEC A " (.replace (slurp "CMS/SOCKDEMO.EXEC") "7000" (str (.getLocalPort server)))))
                 (let [r (cmd "EXEC SOCKDEMO")] (is (= 0 (:rc r))) (is (= ["hello"] (:output r))))
                 (cmd (str "WRITE TCP EXEC A /* REXX */\naddress TCPIP 'XFER " endpoint " ping' WITH OUTPUT STEM r.\nsay r.1\nexit rc"))
                 (let [r (cmd "EXEC TCP")] (is (= 0 (:rc r))) (is (= ["ping"] (:output r))))
                 (cmd (str "WRITE TCP EXEC A /* REXX */\naddress TCPIP 'CONNECT " endpoint "' WITH OUTPUT STEM h.\nif rc <> 0 then exit rc\naddress TCPIP 'SENDHEX' h.1 '00' WITH OUTPUT STEM sent.\naddress TCPIP 'RECVHEX' h.1 '1' WITH OUTPUT STEM got.\nsay got.1\nexit rc"))
                 (let [r (cmd "EXEC TCP")] (is (= 0 (:rc r))) (is (= ["00"] (:output r))))
                 (cmd (str "WRITE TCP C A " (.replace (slurp "CMS/TCPDEMO.C") "127.0.0.1:7000" endpoint)))
                 (cmd "CC TCP A")
                 (let [r (cmd "CRUN TCP")] (is (= 0 (:rc r))) (is (= ["hello"] (:response r)))))))))
        (is (= :ok (deref listener 10000 :timeout)))
        (finally
          (if previous (System/setProperty "esa390.tcpip.allow" previous) (System/clearProperty "esa390.tcpip.allow"))
          (future-cancel listener))))))
