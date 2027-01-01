(ns esa390.client
  "Remote UI only. Both connections use the existing controller's authenticated handoff."
  (:require [esa390.controller3270 :as ctrl])
  (:gen-class))

(defn -main [& args]
  (try
    (let [[host port extra] args]
      (when (or (not host) extra)
        (throw (IllegalArgumentException. "Usage: java -jar ESA3270.jar host [port]")))
      (ctrl/client! host (Integer/parseInt (or port "3270"))))
    (catch Exception e
      (binding [*out* *err*] (println "3270 connection failed:" (.getMessage e)))
      (System/exit 1))))
