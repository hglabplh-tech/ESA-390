;; translate.clj — Umsetzung von EXEC CICS in Assembler.
;; CICS/COMMANDS.md
(ns cics.translate
  (:require [esa390.host-io :as hio] [clojure.string :as s] [cics.tables :refer [check]]))


(def ^{:static true :edit "2026-12-20"} forms
  "Datenbindung forms für Umsetzung von EXEC CICS in Assembler."
   {"READ" 1 "WRITE" 2 "DELETE" 3 "WRITEQ TS" 4 "READQ TS" 5
            "WRITEQ TD" 6 "READQ TD" 7 "PUT CWA" 8 "GET CWA" 9
            "ENQ" 10 "DEQ" 11 "REWRITE" 12 "READ UPDATE" 13})


(defn- ^{:static true :edit "2026-12-20"} emit
  "Prüft Optionsnamen, Längen und Ressourcen und erzeugt Registeraufbau und Dienstaufruf für genau eine Anweisung. Siehe CICS/COMMANDS.md."
  [body pool prefix]
  (let [raw (s/upper-case (s/trim body))
        pattern #"([A-Z]+)\(('[A-Z0-9@$#]{1,8}'|[A-Z0-9@$#]+)\)"
        args (re-seq pattern raw)
        opts (into {} (map (fn [[_ k v]] [k v]) args))
        op (-> raw (s/replace pattern " ") s/trim (s/replace #"\s+" " "))
        id (forms op)
        buffer (or (opts "INTO") (opts "FROM") (opts "RIDFLD"))
        n (Integer/parseInt (or (opts "LENGTH") "32"))
        need (fn [required] (check (and (= (count args) (count opts)) (= (set required) (set (keys opts)))) (str "Bad operands " raw)))
        literal (fn [value]
                  (check (and value (s/starts-with? value "'")) "Quoted resource required")
                  (let [k (str prefix (count @pool))]
                    (swap! pool conj (str k " DC CL8" value)) k))]
    (doseq [x (keep opts ["FROM" "INTO" "RIDFLD" "PTR"])]
      (check (re-matches #"[A-Z@$#][A-Z0-9@$#]*" x) "Expected assembler symbol"))
    (check (<= 1 n 4095) "Length out of bounds")
    (cond
      (and (= op "ADDRESS") (= 1 (count opts)) (#{"COMMAREA" "EIB" "TWA"} (ffirst opts)))
      (emit (str "ADDRESS " (ffirst opts) " PTR(" (second (first opts)) ")") pool prefix)
      (and (#{"SET OPEN" "SET OPEN ENABLED" "SET ENABLED OPEN" "SET CLOSED"
              "SET CLOSED DISABLED" "SET DISABLED CLOSED" "SET DISABLED" "SET ENABLED"} op)
           (opts "FILE"))
      (do (need ["FILE"])
          [(str "LHI 0," (case op "SET OPEN" 14 "SET CLOSED" 15 "SET ENABLED" 16
                                 "SET DISABLED" 17 ("SET OPEN ENABLED" "SET ENABLED OPEN") 18 19))
           (str "LA 3," (literal (opts "FILE"))) "BAS 14,SERVICE"])
      (and (#{"RETURN" "RETURN IMMEDIATE"} op) (opts "TRANSID"))
      (let [tx (opts "TRANSID") area (opts "COMMAREA")]
        (need (if area ["TRANSID" "COMMAREA" "LENGTH"] ["TRANSID"]))
        (check (re-matches #"'[A-Z0-9]{4}'" tx) "Expected quoted four-character TRANSID")
        (into (if area (emit (str "PUT COMMAREA FROM(" area ") LENGTH(" n ")") pool prefix)
                        ["XC 28(4,9),28(9)"])
              [(str "MVC 36(4,9)," (literal tx))
               (str "MVI 40(9)," (if (= op "RETURN") 1 2)) "B RETURN"]))
      (re-matches #"(WRITE|READ) (COMMAREA|TWA|CWA)" op)
      (emit (s/replace-first raw #"^(WRITE|READ)" (if (s/starts-with? op "WRITE") "PUT" "GET")) pool prefix)
      (re-matches #"(PUT|GET|WRITE|READ) (TD|TS)" op)
      (emit (s/replace-first raw #"^(PUT|GET|WRITE|READ)"
                             (if (re-find #"^(PUT|WRITE)" op) "WRITEQ" "READQ")) pool prefix)
      (and (= op "RETURN") (opts "COMMAREA"))
      (do (need ["COMMAREA" "LENGTH"])
          (conj (emit (str "PUT COMMAREA FROM(" (opts "COMMAREA") ") LENGTH(" n ")") pool prefix) "B RETURN"))
      (#{"RETURN" "ABEND" "SYNCPOINT" "SYNCPOINT ROLLBACK"} op)
      (do (need []) [({"RETURN" "B RETURN" "ABEND" "B ABORT" "SYNCPOINT" "BAS 14,COMMIT"
                       "SYNCPOINT ROLLBACK" "BAS 14,BACKOUT"} op)])
      (and (#{"SEND" "DISPLAY"} op) (opts "PANEL"))
      (do (need (if (opts "INTO") ["PANEL" "INTO" "LENGTH"] ["PANEL"]))
          [(str "LA 1," (literal (opts "PANEL")))
           (if buffer (str "LA 2," buffer) "LHI 2,0")
           (str "LHI 3," (if buffer n 0)) "SVC 237"])
      (#{"SEND" "RECEIVE"} op)
      (do (need [(if (= op "SEND") "FROM" "INTO") "LENGTH"])
          [(str (if (= op "SEND") "PWRITE " "PWAIT ") buffer "," n)])
      (#{"ADDRESS COMMAREA" "ADDRESS TWA" "ADDRESS EIB"} op)
      (do (need ["PTR"]) [(str "LA 1," ({"ADDRESS COMMAREA" 128 "ADDRESS TWA" 384 "ADDRESS EIB" 0} op) "(9)")
                          (str "ST 1," (opts "PTR"))])
      (re-matches #"(GET|PUT) (COMMAREA|TWA)" op)
      (let [get? (s/starts-with? op "GET") ca? (s/ends-with? op "COMMAREA") p (if ca? 128 384)]
        (need [(if get? "INTO" "FROM") "LENGTH"])
        (check (<= n 256) "Task area overflow")
        (cond-> [(str "LHI 5," n) (if ca? "CHI 5,256" "C 5,TWASIZE") "BH INVALID"
                 (if get? (str "MVC " buffer "(" n ")," p "(9)")
                   (str "MVC " p "(" n ",9)," buffer))]
          (and ca? (not get?)) (conj "ST 5,28(11)")))
      id
      (let [file? (#{1 2 3 12 13} id) area? (#{8 9} id) lock? (#{10 11} id)
            res (cond file? "FILE" lock? "RESOURCE" :else "QUEUE")
            keys (cond lock? ["RESOURCE"] (= id 3) ["FILE" "RIDFLD"]
                       :else (cond-> ["LENGTH" (if (#{1 5 7 9 13} id) "INTO" "FROM")]
                               (not area?) (conj res) file? (conj "RIDFLD")))]
        (need keys)
        (check (if area? (<= n 256) (= n 32)) "Record length mismatch")
        [(str "LHI 0," id) (str "LA 1," (or buffer "0")) (str "LHI 2," n)
         (str "LA 3," (literal (if area? "'CWA'" (opts res))))
         (str "LA 4," (or (opts "RIDFLD") "0")) "BAS 14,SERVICE"])
      :else (throw (ex-info "Unknown EXEC CICS" {:body raw})))))


(defn ^{:static true :edit "2026-12-20"} translate
  "Sammelt mehrzeilige EXEC-CICS-Anweisungen bis END-EXEC und hängt den Literalpool an. Siehe CICS/COMMANDS.md."
  ([src] (translate src "ZC"))
  ([src prefix]
   (let [pool (atom [])
         lines (s/split-lines src)
         out (loop [xs lines out []]
               (if-let [line (first xs)]
                 (if-let [[_ label first-part] (re-matches #"(?i)^\s*(?:([A-Z@$#][A-Z0-9@$#]*)\s+)?EXEC\s+CICS\s+(.+)" line)]
                   (let [[body tail] (loop [a first-part more (next xs)]
                                      (if-let [[_ b] (re-matches #"(?i)(.*?)\s+END-EXEC\.?\s*" a)]
                                        [b more]
                                        (do (check (seq more) "Missing END-EXEC")
                                            (recur (str a " " (s/trim (first more))) (next more)))))
                         code (emit body pool prefix)]
                     (recur tail (conj out (str (or label "") " " (s/join "\n " code)))))
                   (recur (next xs) (conj out line)))
                 out))]
     (s/join "\n" (concat out @pool)))))


(defn ^{:static true :edit "2026-12-20"} -main
  "Übersetzt eine Quelldatei und schreibt das Assemblerergebnis auf die Konsole. Siehe CICS/COMMANDS.md."
  [file] (println (translate (hio/read-text file))))
