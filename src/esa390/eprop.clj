;; eprop.clj — Geschützte REXX-Verarbeitung für Extended Programmable Operator.
(ns esa390.eprop
  (:require [clojure.string :as s] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [esa390.rights :as rights]))


(def ^{:static true :edit "2026-12-20"} account
  "Privilegierte CMS-Kennung. Keine Anmeldung ohne zuvor gesetztes Passwort."
  {:role "OPERATOR" :system :cms :delegate "OPERATOR" :service :eprop
   :storage 1048576 :max 67108864 :disks {} :protected true})


(defn ^{:static true :edit "2026-12-20"} request
  "Prüft Absender und expliziten EXEC-Namen. Eingabetext wird nie als REXX-Quelltext verwendet."
  [db actor body]
  (let [[_ member args] (re-matches #"(?i)(?:EXEC\s+)?([A-Z0-9@$#]{1,8})(?:[ \t]+([^\r\n]*))?" (s/trim body))
        id (some-> member s/upper-case)]
    (when-not (and id (<= (count body) 4096)
                   (rights/allowed? db actor "SMSG EPROP" [] "DIRECT")
                   (rights/allowed? db actor "EXEC EPROP" [id] "DIRECT"))
      (throw (ex-info "EPROP EXEC denied" {})))
    [id args]))


(defn ^{:static true :edit "2026-12-20"} execute
  "Führt die freigegebene A-Platten-Quelle ohne Gast-I/O aus. Der einzige Ausgang ist MSG OPERATOR."
  [id args source forward]
  (let [failed (atom false)
        route (fn [env line _]
                (let [[_ cmd] (re-matches #"(?i)MSG\s+OPERATOR\s+([^\r\n]+)" (s/trim line))]
                  (try
                    (when-not (and (= env "CP") cmd (<= (count line) 4096))
                      (throw (ex-info "Only ADDRESS CP MSG OPERATOR is allowed" {})))
                    (let [reply (forward cmd)]
                      (when-not (zero? (:rc reply)) (reset! failed true))
                      (if (zero? (:rc reply)) (:result reply) reply))
                    (catch Exception e (reset! failed true) (throw e)))))]
    (binding [rx/*io* {:initial-env "CP" :input (constantly nil)
                       :source-id (str "CMS COMMAND " id " EXEC A")
                       :arguments (if args [args] []) :route-command route}]
      (let [res (script/execute :rexx source [] (constantly {:rc 8}))]
        {:rc (if @failed 8 (:rc res)) :exec id :output (:output res)}))))
