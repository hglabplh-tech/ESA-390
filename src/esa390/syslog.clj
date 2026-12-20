;; syslog.clj — Geschützter CP-Dienst für Systemereignisse und Reader-Auszüge.
(ns esa390.syslog
  (:require [esa390.rights :as rights] [esa390.host-io :as io] [clojure.string :as s])
  (:import [java.nio.file Files Path StandardOpenOption StandardCopyOption]
           [java.time Instant]))


(def ^{:static true :edit "2026-12-20"} account
  "Reserviertes Dienstkonto ohne Kennwort, interaktive VM oder Programmplatte."
  {:role "SERVICE" :system :syslog :protected true :disks {}})


(defn- ^{:static true :edit "2026-12-20"} paths
  "Liefert das aktuelle Protokoll und die letzte Generation im CP-Verzeichnis."
  [cp] (mapv #(.resolveSibling ^Path (:path cp) ^String %) ["SYSLOG.LOG" "SYSLOG.1.LOG"]))


(defn ^{:static true :edit "2026-12-20"} record!
  "Schreibt nur feste Ereigniscodes und geprüfte IDs. Keine Eingaben, Passwörter oder Fehlertexte übernehmen."
  [cp uid level event]
  (let [[cur old] (paths cp)
        id (if (re-matches #"[A-Z0-9@$#]{1,8}" (or uid "")) uid "SYSTEM")
        line (str (.truncatedTo (Instant/now) java.time.temporal.ChronoUnit/SECONDS)
                  " " level " " id " " (subs event 0 (min 42 (count event))) "\n")]
    (try
      (io/call! (fn []
                  (when (and (Files/exists cur (make-array java.nio.file.LinkOption 0))
                             (>= (Files/size cur) 1048576))
                    (Files/move cur old (into-array StandardCopyOption [StandardCopyOption/REPLACE_EXISTING])))
                  (Files/writeString cur line (into-array StandardOpenOption
                                             [StandardOpenOption/CREATE StandardOpenOption/APPEND]))))
      (catch Exception _ (binding [*out* *err*] (println "SYSLOG write failed"))))))


(defn ^{:static true :edit "2026-12-20"} report
  "Liest beide Generationen in Zeitfolge. Benutzer erhalten nur ihre eigenen Ereignisse."
  [cp uid request]
  (let [[_ kind n] (re-matches #"(?:GET )?(LOG|ERRORS|ALL|MINE)(?: ([0-9]{1,4}))?"
                                (s/upper-case (s/trim request)))
        limit (Integer/parseInt (or n "100"))
        admin (rights/allowed? @(:state cp) uid "SYSLOG ALL" [] "DIRECT")]
    (when-not (and kind (<= 1 limit 1000) (or admin (not= kind "ALL")))
      (throw (ex-info "SMSG SYSLOG LOG|ERRORS|MINE [1..1000], ALL requires operator rights" {})))
    (let [lines (io/call! #(vec (mapcat (fn [p] (if (Files/exists p (make-array java.nio.file.LinkOption 0))
                                                   (Files/readAllLines p) [])) (reverse (paths cp)))))
          rows (filter (fn [line]
                         (let [[_ level actor] (s/split line #" " 4)]
                           (and (or (and admin (not= kind "MINE")) (= actor uid))
                                (or (not= kind "ERRORS") (= "ERROR" level))))) lines)]
      (vec (cons (str "SYSLOG " kind " UTC   REQUESTED BY " uid) (take-last limit rows))))))
