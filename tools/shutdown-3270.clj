;; See SVC202.md and REGRESSION-SVC202.md for the two-terminal shutdown check.
(require '[esa390.controller3270 :as controller]
         '[esa390.subsystem3270 :as screen])
(import '[javax.swing SwingUtilities])

;; Both sockets must have delivered a frame before CP closes the sessions.
(let [stop (atom false) sent (atom 0) failures (atom [])
      create (fn [] {:model #(do (swap! sent inc) (screen/blank))
                     :closed #(deref stop) :handle (fn [& _]) :close (fn [])})
      wait-until (fn [ready]
                   (loop [left 200]
                     (cond (ready) true
                           (zero? left) (throw (ex-info "Terminal timeout" {}))
                           :else (do (Thread/sleep 50) (recur (dec left))))))]
  (with-redefs [controller/report-failure! (fn [phase e] (swap! failures conj [phase e]))]
    (let [clients [(controller/local! create) (controller/local! create)]
          frames (mapv #(deref (:frame %) 10000 nil) clients)]
      (try
        (assert (every? some? frames))
        (assert (apply distinct? (map :port clients)))
        (wait-until #(>= @sent 4))
        (reset! stop true)
        (wait-until
          (fn []
            (let [titles (promise)]
              (SwingUtilities/invokeAndWait #(deliver titles (mapv (fn [f] (.getTitle f)) frames)))
              (every? #(clojure.string/ends-with? % "DISCONNECTED") @titles))))
        (assert (empty? @failures) (pr-str @failures))
        (println "Two terminals disconnected without errors" (mapv :port clients))
        (finally
          (reset! stop true)
          (SwingUtilities/invokeAndWait #(doseq [f frames :when f] (.dispose f))))))))
(shutdown-agents)
