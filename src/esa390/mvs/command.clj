;; Command ownership, examples and supported operands are documented in COMMAND-LINES.md.
(ns esa390.mvs.command
  "MVS console commands and TSO/E command vocabulary."
  (:require [clojure.string :as s] [esa390.commands :as cmd] [esa390.mvs.station :as station]))


(def supported (cmd/words "IPL SPAWN SETCPU SETSLICE S START D DISPLAY P STOP C CANCEL Z HELP TIME STATUS JOBS USERID LOG WRITLOG CMDS DEVSERV QUIESCE RESET HALT FORCE MONITOR STOPMN SET MODIFY F DUMP WRITELOG"))


(def tso-basic (cmd/words "ADDUSER ALTUSER DELUSER LISTUSER PASSWORD SUBMIT STATUS OUTPUT CANCEL TIME PROFILE"))


(def tso-alias {"ALLOCATE" "ALLOC" "LISTC" "LISTCAT" "LISTD" "LISTDS" "LISTA" "LISTALC"
                "DEL" "DELETE" "XMIT" "TRANSMIT" "REN" "RENAME" "SUB" "SUBMIT" "ST" "STATUS"
                "OUT" "OUTPUT" "CAN" "CANCEL" "EX" "EXEC" "LIST" "LISTDS" "E" "EDIT" "VIEW" "BROWSE"
                "PDF" "ISPF" "CALL" "ASM" "RUN" "ASM" "LOADGO" "ASM"})


(def tso-verbs
  (into (into tso-basic (keys tso-alias))
        (cmd/words "HELP CC CRUN PANELC PANELD LISTDS LISTCAT ALLOC FREE LISTALC DELETE WRITE APPEND COPY SORT COMPARE RENAME VSAM ASM EDIT TYPE BROWSE PRINTDS PUNCH PRINT READ QUERY SPOOL USERID ISPF EXEC REXXC RXRUN REXX EXECIO ATTRIB TERMINAL HOLD PURGE DRAIN LOGOFF SEND LISTBC RECEIVE TRANSMIT TSOLIB TSOEXEC")))


(defn ^{:static true :edit "2026-12-21"} console!
  "Resolve MVS system commands exclusively in the online guest."
  [state pool spec uid line]
  (let [[op a b c] (s/split (s/upper-case (s/trim line)) #"[ ,=]+")
        check (fn [v msg] (when-not v (throw (ex-info msg {}))) v)]
    (when-not (supported op) (cmd/unknown "MVS" op cmd/mvs-reference))
    (when-not (#{"HELP" "IPL" "USERID" "TIME" "CMDS"} op) (check (:ready @state) "IPL required"))
    (case op
      "HELP" (cmd/help "MVS" supported cmd/mvs-reference a)
      "CMDS" (cmd/help "MVS" supported cmd/mvs-reference nil)
      "DEVSERV" (station/command! state pool spec "D U")
      "QUIESCE" (do (swap! state assoc :quiesced true) :quiesced)
      "RESET" (do (check (= "RESUME" a) "RESET RESUME") (swap! state dissoc :quiesced) :ready)
      "HALT" (do (check (= "EOD" a) "HALT EOD") (station/command! state pool spec "Z EOD"))
      "FORCE" (do (check (and a (re-matches #"[0-9]+" a) (not b)) "FORCE numeric-job-id")
                  (station/command! state pool spec (str "C " a)))
      "MONITOR" (do (check (= a "JOBNAMES") "MONITOR JOBNAMES")
                    (swap! state assoc :monitor true :job-log []) :ok)
      "STOPMN" (do (check (= a "JOBNAMES") "STOPMN JOBNAMES") (swap! state dissoc :monitor) :ok)
      "DUMP" (let [snap (select-keys @state [:ipl :config :seq :quiesced :job-log])]
               (assoc snap :jobs (mapv #(select-keys % [:id :name :owner :active :rc]) (vals (:jobs @state)))))
      ("SET" "MODIFY" "F") (let [[key value] (if (= op "SET") [a b] (do (check (= a "DISPATCH") "F DISPATCH,CPU=n") [b c]))]
                              (check (#{"CPU" "SLICE"} key) "SET CPU=n or SET SLICE=n")
                              (station/command! state pool spec (str "SET" key " " value)))
      ("LOG" "WRITLOG" "WRITELOG") (let [[_ text] (cmd/split-line line)]
                          (if text
                            (do (when (> (count text) 256) (throw (ex-info "Log entry too long" {})))
                                (swap! state update :console-log #(vec (take-last 200 (conj (or % []) text)))) :ok)
                            (:console-log @state [])))
      "USERID" uid
      "TIME" (str (java.time.Instant/now))
      ("JOBS" "STATUS") (station/command! state pool spec "D JOBS")
      (if (supported op) (station/command! state pool spec line)
        (cmd/unknown "MVS" op cmd/mvs-reference)))))


(defn ^{:static true :edit "2026-12-21"} cp-query
  "TSO never borrows the logged-on guest console's administrative authority."
  [ctx line]
  (let [[op a] (cmd/split-line (cmd/cp-line line)) arg (s/upper-case (s/trim (or a "")))]
    (when-not (#{"Q" "QUERY"} op) (throw (ex-info "CP command not authorized from TSO" {:rc 8})))
    (case arg
      "USERID" (:guest ctx)
      "SYSTEM" "MVS"
      "TIME" (str (java.time.Instant/now))
      "STORAGE" {:bytes (:storage ctx)}
      (throw (ex-info "CP query not authorized from TSO" {:rc 8})))))


(defn ^{:static true :edit "2026-12-21"} decode
  "Decode one guest command after environment selection."
  [line]
  (let [[op tail] (cmd/split-line line)
        [id args] (cmd/split-line tail)]
    [(tso-alias op op) (not-empty id) args tail]))


(defn ^{:static true :edit "2026-12-21"} allocation
  "Parse the short lab form or a DD allocation. Unknown attributes fail before creating a data set."
  [text]
  (let [raw (s/upper-case (s/trim (or text "")))
        [_ dd name disposition opts]
        (re-matches #"(?:FI|FILE|DDNAME)\(([A-Z@$#][A-Z0-9@$#]{0,7})\)\s+(?:DA|DATASET|DSNAME)\('?([A-Z0-9@$#.]+)'?\)\s+(NEW|SHR|OLD|MOD)(.*)" raw)
        [_ short fmt length] (re-matches #"(\S+)(?:\s+([FV])\s+(\d{1,5}))?" raw)
        parts (when opts (remove empty? (s/split opts #"\s+")))
        option (fn [pattern] (some #(second (re-matches pattern %)) parts))]
    (when-not (and (or name short)
                   (every? #(re-matches #"(?:CATALOG|RECFM\([FV]B?\)|LRECL\(\d{1,5}\)|TRACKS\(\d{1,4}\)|USING\([A-Z0-9@$#]+\))" %) parts))
      (throw (ex-info "ALLOC name [F|V length] or ALLOC FI(dd) DA(name) NEW|SHR|OLD|MOD [RECFM(F) LRECL(80)]" {})))
    {:dd dd :name (or name short) :disp (or disposition "NEW")
     :using (option #"USING\((.+)\)")
     :attrs (cond-> {}
              (or fmt (option #"RECFM\(([FV])B?\)")) (assoc :recfm (or fmt (option #"RECFM\(([FV])B?\)")))
              (or length (option #"LRECL\((\d+)\)")) (assoc :lrecl (parse-long (or length (option #"LRECL\((\d+)\)"))))
              (option #"TRACKS\((\d+)\)") (assoc :tracks (parse-long (option #"TRACKS\((\d+)\)"))))}))
