;; Start the real controller and the independent client JVM with distinct mTLS identities.
(require '[esa390.controller3270 :as ctrl] '[esa390.subsystem3270 :as t])
(let [key (promise) polls (atom 0)
      srv (ctrl/listen "127.0.0.1" 0
            (fn [] {:model #(do (swap! polls inc) (t/blank))
                    :handle (fn [code & _] (deliver key code))
                    :closed (constantly false) :close (fn [] nil)}))
      client (-> (ProcessBuilder. ["sh" "lan/connect.sh" "127.0.0.1" (str (:port srv))])
                 (.inheritIO) (.start))]
  (try
    (dotimes [_ 600] (when (< @polls 2) (Thread/sleep 100)))
    (assert (>= @polls 2) "No authenticated screen exchange")
    (let [r (java.awt.Robot.)]
      (.keyPress r java.awt.event.KeyEvent/VK_F7)
      (.keyRelease r java.awt.event.KeyEvent/VK_F7)
      (assert (= java.awt.event.KeyEvent/VK_F7 (deref key 5000 nil)))
      (println "TLS broker, handoff, screen polling and PF7 passed"))
    (finally (.destroy client) (.waitFor client) ((:stop srv)))))
(shutdown-agents)
