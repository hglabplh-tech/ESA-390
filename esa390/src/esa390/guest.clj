;; guest.clj — Guest console with CP registration.
;; MAINTENANCE.md
(ns esa390.guest
  (:require [esa390.rexx.runtime :as rx] [esa390.cp :as cp] [esa390.console :as c] [esa390.display :as display]))


(defn- ^{:static true :edit "2026-12-20"} run-console
  "Leads the guest user's text session to LOGOFF."
  [dir uid]
  (with-open [host (cp/open! dir)]
    (when-let [tok (c/secret #(cp/logon! host uid %))]
      (loop []
        (print (str uid "> ")) (flush)
        (when-let [line (read-line)]
          (when-not (= "LOGOFF" (.toUpperCase (.trim line)))
            (try (if (= "SCREEN" (.toUpperCase (.trim line)))
                   (display/open! host tok :command) (println (rx/summary (cp/command! host tok line))))
                 (catch Exception e (println (.getMessage e))))
            (recur)))))))


(defn ^{:static true :edit "2026-12-20"} -main
  "Start the guest console."
  [& args]
  (binding [rx/*io* {:echo rx/print-line}] (apply run-console args)))
