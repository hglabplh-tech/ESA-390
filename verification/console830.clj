;; GUEST-830.md
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.lab :as lab]
         '[esa390.cp-test :refer [sandbox]] '[esa390.subsystem3270 :as term])
(sandbox
 (fn [root]
  (with-open [h (cp/open! (lab/create! (str root "/state")))]
    (cp/admin! h "CREATE USER IVORY 1M")
    (cp/register! h "SHELL" :fba (str (first *command-line-args*) "/SHELL.fba"))
    (cp/admin! h "ASSIGN DISK IVORY 280 SHELL 2 4094 R")
    (let [t (a/login h "IVORY") result (future (cp/command! h t "CP IPL 280"))
          wait-ready (fn []
                       (loop [left 600]
                         (when (realized? result) (throw (ex-info "Unexpected stop" @result)))
                         (let [s (cp/screen h t)]
                           (when-not (and (not (:locked? s)) (.contains (first (term/display s)) "EDU OS"))
                             (assert (pos? left)) (Thread/sleep 50) (recur (dec left))))))]
      (try
        (wait-ready)
        (cp/terminal! h t :press :enter)
        (wait-ready)
        (cp/terminal! h t :press :pf3)
        (let [r (deref result 30000 nil)] (println "Console" r) (assert (= 0 (:rc r))))
        (finally (future-cancel result)))))))
(shutdown-agents)
