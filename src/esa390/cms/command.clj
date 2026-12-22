;; Command ownership, examples and supported operands are documented in COMMAND-LINES.md.
(ns esa390.cms.command
  "CMS command processor. Device operations use the current user's checked callbacks."
  (:require [clojure.string :as s] [esa390.commands :as cmd] [esa390.rexx.parse :as p]))


(def aliases
  {"ESTATE" "STATE" "ESTATEW" "STATEW" "ACC" "ACCESS" "REL" "RELEASE" "L" "LISTFILE" "LISTF" "LISTFILE" "FL" "FILELIST"
   "FLST" "FILELIST" "LISTDS" "FILELIST" "LISTDIR" "FILELIST" "DIRLIST" "FILELIST"
   "BROWSE" "TYPE" "EDIT" "XEDIT" "ER" "ERASE" "COPYF" "COPYFILE" "FORMAT" "CMSFORMAT"
   "EXECMAP" "EXECLIST" "EXECSTAT" "EXECLIST" "Q" "QUERY" "T" "TYPE" "DISCARD" "ERASE"
   "RDR" "RDRLIST" "XRDR" "RDRLIST" "XMITMSG" "TELL" "MOREHELP" "HELP"})


(def native
  (cmd/words "ISPF CICS FORTVS FORTRAN FORT77 CC CRUN LOGINPANEL CD DISK PWD COPY COPYFILE REN RENAME STATE DELETE TYPE ERASE WRITE ACCESS RELEASE CMSFORMAT FILELIST EXECLOAD EXECDROP EXECLIST NOTE TAPE LISTFILE LISTFILES LIST FILE FLVIEW PANELC PANELD X XEDIT EXEC EXEC2 REXX LOAD LOADMOD MODUL MODULE GENMOD ASSEMBLE START RUN SUBMIT RECEIVE"))


(def spool (cmd/words "PRINT PUNCH SPOOL READ HOLD FREE PURGE TRANSFER DRAIN"))


(def local
  (cmd/words "HELP QUERY SET USERID IDENTIFY TIME DATE VMSIZE GETFMADR DEVTYPE FILEDEF FINIS LISTIO GLOBALV GLOBAL SYNONYM COMPARE SORT MOVEFILE CREATE FILEATTR RDRLIST READCARD TELL EXECIO STATEW COPYAPP APPEND FIND COUNT DESBUF MAKEBUF DROPBUF SENTRIES PEEK FILESTCK STACK MODMAP PROGMAP PIPE SENDFILE DEFAULTS VALIDATE MACLIST LABELDEF SAVEFD FINDSTAK NAMEFIND NAMES STORMAP SUBPMAP NUCXLOAD NUCXDROP NUCXMAP PRELOAD CLRSCRN"))


(def supported (into (into (into native local) spool) (keys aliases)))


(def options {"IMPCP" "ON" "IMPEX" "ON" "ABBREV" "ON" "CMSTYPE" "RT" "RDYMSG" "ON"})


(def queries (into (cmd/words "CMSLEVEL CMSREL USERID IDENTIFY TIME DATE SYSTEM PROFILE ACCESSED DISKS DISK FILEDEF FILEATTR STORAGE VMSIZE SEARCH EXEC EXECLOAD SYNONYM GLOBAL LANGUAGE EMSG SMSG RDR PRT PUN PUNCH READER PRINTER") (keys options)))


(defn ^{:static true :edit "2026-12-21"} check
  "Validate complete syntax before requesting I/O."
  [v msg] (when-not v (throw (ex-info msg {:rc 8}))) v)


(defn ^{:static true :edit "2026-12-21"} id
  "Qualify a CMS file name in the active file mode."
  [tokens mode]
  (let [[n t m extra] tokens]
    (check (and (nil? extra) n t (re-matches #"[A-Z0-9@$#]{1,8}" n)
                (re-matches #"[A-Z0-9@$#]{1,8}" t) (re-matches #"[A-Z]1?" (or m mode)))
           "Expected name type [mode]")
    (str n " " t " " (first (or m mode)))))


(defn ^{:static true :edit "2026-12-21"} query
  "Resolve CMS query operands without consulting operator authority."
  [{:keys [me device native! stored]} a more]
  (let [state (:cms-options me)]
    (case a
      ("CMSLEVEL" "CMSREL") "ESA390 CMS 0.52.0"
      ("USERID" "IDENTIFY") (:uid me)
      "SYSTEM" (:system me)
      "PROFILE" (:profile me)
      "LANGUAGE" @(:language me)
      "EMSG" @(:emsg me)
      "SMSG" (:accept? me)
      "TIME" (str (java.time.Instant/now))
      "DATE" (str (java.time.LocalDate/now))
      ("STORAGE" "VMSIZE") (device "QUERY STORAGE")
      "DISK" (device "QUERY DISK")
      ("DISKS" "ACCESSED") (native! "QUERY DISKS")
      "SEARCH" (s/join " " (sort (keys (:modes me))))
      ("EXEC" "EXECLOAD") (native! "EXECLIST")
      "FILEDEF" (if more (get (:dd state) more) (:dd state {}))
      "FILEATTR" (let [name (id (s/split (or more "") #"\s+") (:current-mode me "A"))
                       member (stored name)]
                   (merge {:id name :recfm "F" :lrecl 80}
                          (when (map? member) (select-keys member [:recfm :lrecl]))))
      "SYNONYM" (:synonyms state {})
      "GLOBAL" (:global state {})
      ("RDR" "PRT" "PUN" "READER" "PRINTER" "PUNCH") (device (str "QUERY " a))
      (if (options a) (get state a (options a)) (cmd/unknown "CMS QUERY" a queries)))))


(defn ^{:static true :edit "2026-12-21"} file-op
  "Run record operations through CPFS. Never erase a source during MOVEFILE until the copy succeeds."
  [{:keys [me native! store stored assert-write]} op args]
  (let [mode (:current-mode me "A") words (s/split (s/upper-case (or args "")) #"\s+")
        source (id (take 3 words) mode)
        read! #(native! (str "TYPE " %))
        destination #(id (mapv (fn [a b] (if (= b "=") a b)) (take 3 words) (drop 3 words)) mode)]
    (case op
      "CREATE" (do (check (<= (count words) 3) "CREATE FILE name type [mode]")
                   (check (empty? (native! (str "FILELIST " source))) "Target exists") (store source ""))
      "COUNT" (count (s/split-lines (read! source)))
      "STATEW" (do (stored source) (assert-write source) (str source " writable"))
      "FIND" (let [pattern (nth (s/split args #"\s+" 4) 3 nil)]
               (check pattern "FIND name type mode text")
               (vec (keep-indexed (fn [i line] (when (s/includes? line pattern) [(inc i) line]))
                                  (s/split-lines (read! source)))))
      ("COMPARE" "MOVEFILE" "COPYAPP" "SORT")
      (let [_ (check (= 6 (count words)) "Expected two fully qualified file names")
            dest (destination)]
        (case op
          "COMPARE" (if (= (read! source) (read! dest)) {:rc 0 :equal true} {:rc 4 :equal false})
          "MOVEFILE" (do (assert-write source) (native! (str "COPYFILE " source " " dest))
                         (native! (str "ERASE " source)))
          "SORT" (do (check (empty? (native! (str "FILELIST " dest))) "Target exists")
                     (store dest (s/join "\n" (sort (s/split-lines (read! source))))))
          "COPYAPP" (let [old (read! dest)] (store dest (str old (when (seq old) "\n") (read! source))))))
      "APPEND" (let [text (nth (s/split args #"\s+" 4) 3 nil) old (read! source)]
                 (check text "APPEND name type mode text")
                 (store source (str old (when (seq old) "\n") text))))))


(defn ^{:static true :edit "2026-12-21"} stack-op
  "Use the REXX queue for terminal stack services within a session."
  [{:keys [queue me change! native!]} op tail]
  (let [marks (get-in me [:cms-options :marks] [])]
    (case op
      "SENTRIES" (count @queue)
      "PEEK" (first @queue)
      "STACK" (do (swap! queue conj (or tail "")) :ok)
      "FILESTCK" (do (swap! queue into (s/split-lines (native! (str "TYPE " tail)))) :ok)
      "DESBUF" (do (reset! queue []) (change! assoc :marks []) :ok)
      "MAKEBUF" (do (change! assoc :marks (conj marks (count @queue))) (inc (count marks)))
      "DROPBUF" (do (check (seq marks) "No buffer") (swap! queue #(vec (take (peek marks) %)))
                    (change! assoc :marks (pop marks)) :ok))))


(defn ^{:static true :edit "2026-12-21"} pipeline
  "Process a bounded sequence of CMS records without invoking a shell or the CP parser."
  [{:keys [me native! store queue vars]} text]
  (let [[source & stages] (map s/trim (s/split (or text "") #"\|"))
        [input spec] (cmd/split-line source)
        file #(id (s/split (s/upper-case (or % "")) #"\s+") (:current-mode me "A"))
        rows (case input
               ("<" "DISK") (s/split-lines (native! (str "TYPE " (file spec))))
               "LITERAL" [(or spec "")]
               "STACK" (let [[old _] (reset-vals! queue [])] old)
               "STEM" (let [name (s/upper-case spec)]
                        (check vars "REXX required")
                        (let [n (parse-long (p/value vars (str name "0")))]
                          (check (and n (<= 0 n 65536)) "Invalid stem size")
                          (mapv #(p/value vars (str name %)) (range 1 (inc n)))))
               (cmd/unknown "PIPE input" input #{}))]
    (loop [rows rows parts stages]
      (if-let [stage (first parts)]
        (let [[op arg] (cmd/split-line stage) rest (next parts)
              pat (s/replace (or arg "") #"^/|/$" "")]
          (case op
            "SORT" (recur (sort rows) rest)
            "REVERSE" (recur (reverse rows) rest)
            "UNIQUE" (recur (distinct rows) rest)
            "UPPER" (recur (map s/upper-case rows) rest)
            "LOWER" (recur (map s/lower-case rows) rest)
            "LOCATE" (recur (filter #(s/includes? % pat) rows) rest)
            "NLOCATE" (recur (remove #(s/includes? % pat) rows) rest)
            ("TAKE" "DROP") (let [n (parse-long (or arg "1"))]
                               (check (and n (<= 0 n)) "Invalid record count")
                               (recur ((if (= op "TAKE") take drop) n rows) rest))
            "COUNT" (recur [(str (count rows))] rest)
            (do (check (nil? rest) "Output must be the final stage")
                (case op
                  ("CONSOLE" "CONS") (s/join "\n" rows)
                  "STACK" (do (swap! queue into rows) :ok)
                  "STEM" (let [name (s/upper-case arg)]
                           (check vars "REXX required")
                           (p/assign vars (str name "0") (count rows))
                           (doseq [[i row] (map-indexed vector rows)] (p/assign vars (str name (inc i)) row)) :ok)
                  (">" "DISK") (let [dest (file arg)]
                                 (check (empty? (native! (str "FILELIST " dest))) "Target exists")
                                 (store dest (s/join "\n" rows)))
                  (cmd/unknown "PIPE" op #{})))))
        (s/join "\n" rows)))))


(defn ^{:static true :edit "2026-12-21"} filedd
  "Expand an EXECIO DD operand against the session's current FILEDEF table."
  [me line]
  (if-let [[_ head dd rest] (re-matches #"(?i)(EXECIO\s+(?:\*|\d+)\s+DISK[RW]\s+)(\S+)(\s*(?:\d+\s*)?(?:\(.*)?)" (s/trim line))]
    (str head (check (get-in me [:cms-options :dd (s/upper-case dd)]) "Undefined FILEDEF") rest)
    line))


(defn ^{:static true :edit "2026-12-21"} execute!
  "Dispatch a CMS line with a private option table and optional implicit EXEC search."
  [{:keys [me native! device change! program! vars store] :as ctx} line]
  (let [[raw tail] (cmd/split-line line)
        state (:cms-options me)
        verb (get-in state [:synonyms raw] raw)
        op (if (and (= "OFF" (get state "ABBREV")) (#{"ACC" "REL" "L" "LISTF" "FL" "ER" "COPYF" "Q" "T"} verb)) verb (aliases verb verb))
        [a more] (s/split (s/upper-case (s/trim (or tail ""))) #"\s+" 2)
        normalized (str op (when tail (str " " tail)))]
    (case op
      ("CP" "CMS" "MVS") (cmd/unknown "CMS" op #{})
      "CLRSCRN" ((:clear! ctx))
      "LABELDEF" (cond
                   (empty? a) (:labels state {})
                   (= more "CLEAR") (do (change! update :labels dissoc a) :ok)
                   more (do (change! assoc-in [:labels a] more) :ok)
                   :else (get-in state [:labels a]))
      "SAVEFD" (let [dest (id (s/split (s/upper-case (or tail "")) #"\s+") (:current-mode me "A"))]
                 (check (empty? (native! (str "FILELIST " dest))) "Target exists")
                 (store dest (s/join "\n" (for [[dd file] (sort (:dd state))] (str "FILEDEF " dd " DISK " file)))))
      "FINDSTAK" (or (some (fn [[i text]] (when (s/includes? (str text) (or tail "")) (inc i)))
                           (map-indexed vector @(:queue ctx))) 0)
      ("NAMES" "NAMEFIND")
      (let [book (str (:uid me) " NAMES A")
            entries (if (seq (native! (str "FILELIST " book))) (s/split-lines (native! (str "TYPE " book))) [])]
        (if (= op "NAMES") (vec entries)
          (vec (filter #(s/includes? (s/upper-case %) (s/upper-case (or tail ""))) entries))))
      ("STORMAP" "SUBPMAP") {:storage (device "QUERY STORAGE")
                             :module (select-keys (:loaded me) [:name :entry])
                             :bytes (count (get-in me [:loaded :bytes]))}
      ("NUCXLOAD" "PRELOAD") (let [obj ((:module ctx) a)]
                                (check (not (or (supported a) (cmd/cp-verbs a))) "Reserved name")
                                (check (< (count (:extensions state)) 32) "Too many extensions")
                                (change! assoc-in [:extensions a] obj) :ok)
      "NUCXDROP" (do (check (get-in state [:extensions a]) "Not loaded")
                     (change! update :extensions dissoc a) :ok)
      "NUCXMAP" (vec (sort (keys (:extensions state))))
      "PIPE" (pipeline ctx tail)
      "DEFAULTS" (merge options (select-keys state (keys options)))
      "VALIDATE" (id (s/split (s/upper-case (or tail "")) #"\s+") (:current-mode me "A"))
      "MACLIST" (native! (str "FILELIST * XEDIT " (or tail "*")))
      "SENDFILE" (let [[n t m to uid extra] (s/split (s/upper-case (or tail "")) #"\s+")]
                   (check (and (= to "TO") uid (nil? extra)) "SENDFILE name type mode TO userid")
                   ((:send-file ctx) (id [n t m] "A") uid))
      "HELP" (cmd/help "CMS" supported cmd/cms-reference tail)
      "QUERY" (if (s/blank? a) (s/join " " (sort queries)) (query ctx a more))
      ("USERID" "IDENTIFY" "TIME" "DATE" "VMSIZE") (query ctx op nil)
      ("GETFMADR" "DEVTYPE")
      (let [[addr disk] (check (or (get (:modes me) a) (some #(when (= a (first %)) %) (vals (:modes me)))) "Mode not accessed")]
        (if (= op "GETFMADR") addr
          (cond-> (select-keys disk [:kind :units :mode :volume])
            (contains? (:read-modes me) a) (assoc :mode "R"))))
      "SET" (cond
              (#{"EMSG" "SMSG"} a) (device normalized)
              (options a) (do (check (if (= a "CMSTYPE") (#{"RT" "HT"} more) (#{"ON" "OFF"} more)) "Invalid CMS setting")
                              (change! assoc a more) :ok)
              :else (cmd/unknown "CMS SET" a (set (keys options))))
      ("FILEDEF" "FINIS")
      (cond (s/blank? a) (:dd state {})
            (or (= op "FINIS") (= more "CLEAR"))
            (do (if (= a "*") (change! assoc :dd {}) (change! update :dd dissoc a)) :ok)
            (nil? more) (get-in state [:dd a])
            :else (let [[kind spec] (cmd/split-line more)]
                    (check (and (re-matches #"[A-Z0-9@$#]{1,8}" a) (= kind "DISK")) "FILEDEF dd DISK name type mode")
                    (change! assoc-in [:dd a] (id (s/split (or spec "") #"\s+") (:current-mode me "A"))) :ok))
      "LISTIO" (:dd state {})
      "GLOBAL" (if tail (do (change! assoc-in [:global a] more) :ok) (:global state {}))
      "GLOBALV" (let [[name value] (s/split (or (second (cmd/split-line tail)) "") #"\s+" 2)
                      k (s/upper-case name)]
                  (case a
                    "SET" (do (change! assoc-in [:values k] (or value "")) :ok)
                    "GET" (let [x (get-in state [:values k] "")] (if vars (do (p/assign vars k x) :ok) x))
                    "PUT" (do (check vars "REXX required") (change! assoc-in [:values k] (p/value vars k)) :ok)
                    "LIST" (:values state {})
                    "DELETE" (do (change! update :values dissoc k) :ok)
                    (cmd/unknown "GLOBALV" a #{})))
      "SYNONYM" (if (nil? tail) (:synonyms state {})
                  (do (check (and (seq a) (or (= more "OFF") (supported more))) "SYNONYM name command|OFF")
                      (if (= more "OFF") (change! update :synonyms dissoc a) (change! assoc-in [:synonyms a] more)) :ok))
      ("MOVEFILE" "COMPARE" "SORT" "COPYAPP" "COUNT" "STATEW" "FIND" "APPEND") (file-op ctx op tail)
      "CREATE" (if (= a "FILE") (file-op ctx op more) (cmd/unknown "CMS" normalized #{}))
      "FILEATTR" (query ctx op (s/upper-case (or tail "")))
      ("MODMAP" "PROGMAP") (select-keys (:loaded me) [:name :entry :symbols :size])
      ("PEEK" "MAKEBUF" "DROPBUF" "DESBUF" "FILESTCK" "STACK" "SENTRIES") (stack-op ctx op tail)
      "TELL" (device (str "MSG " tail))
      "RDRLIST" (device "QUERY RDR")
      "READCARD" (if tail ((:read-card ctx) (id (s/split (s/upper-case tail) #"\s+") (:current-mode me "A"))) (device "READ RDR"))
      "EXECIO" (throw (ex-info "Use EXECIO in REXX" {:rc 8}))
      (cond
        (or (spool op) (and (= op "START") (cmd/spool-devices a))) (device normalized)
        (or (native op) (s/ends-with? op ".EXEC") (s/ends-with? op ".XEDIT")) (native! normalized)
        (get-in state [:extensions op]) ((:invoke ctx) op (get-in state [:extensions op]) tail)
        (and program! (not= "OFF" (get state "IMPEX")) (program! op)) ((:run-program! ctx) op tail)
        (:fallback ctx) ((:fallback ctx))
        :else (cmd/unknown "CMS" op cmd/cms-reference)))))
