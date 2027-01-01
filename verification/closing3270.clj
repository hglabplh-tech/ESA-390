;; Hold a real loopback poll until after Swing dispatches WINDOW_CLOSED.
;; The previous implementation closed the peer before this reply was written.
(require '[esa390.controller3270 :as ctl] '[esa390.es9000 :as es]
         '[esa390.subsystem3270 :as term])
(let [faults (atom [])]
  (with-redefs [ctl/report-failure! (fn [phase e] (swap! faults conj [phase (class e)]))]
    (dotimes [i 4]
      (let [pending (promise) release (promise) ended (promise)
            w (ctl/local! (fn [] {:model #(do (deliver pending true)
                                               (assert (deref release 5000 false))
                                               (term/blank))
                                  :handle (fn [& _]) :closed (constantly false)
                                  :close #(deliver ended true)}))
            frame (deref (:frame w) 5000 nil)]
        (try
          (assert (deref pending 5000 false))
          (es/edt! #(.dispose frame))
          (es/edt! (fn [] nil))
          (deliver release true)
          (assert (deref ended 5000 false))
          (when-let [done (:stopped w)] (assert (deref done 2000 false)))
          (println "Drained" i "port" (:port w))
          (finally (deliver release true)))))
    ;; Allow the controller's outer exception handler to publish any failure.
    (Thread/sleep 250)
    (assert (empty? @faults) (str @faults))))
(shutdown-agents)
