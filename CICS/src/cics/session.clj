;; session.clj — CICS application and subsequent transactions.
;; CICS/COMMANDS.md
(ns cics.session
  (:require [esa390.racf :as racf] [cics.control :as control] [cics.loadlib :as lib] [cics.cguest :as cg] [esa390.panel-stream :as ps] [esa390.subsystem3270 :as term]
            [esa390.rexx.panel :as rp] [cics.tables :refer [check]] [cics.region :as region] [cics.compiler :as compiler] [esa390.cp :as cp]
            [clojure.string :as s] [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-20"} enter!
  "Checks CICS installation and performs the VSE session or authenticates the target user."
  [m target secret]
  (let [{:keys [cp tok dir uid]} @m
        user (or target (when (#{:vse :mvs} (:system @m)) uid) "VSE")
        _ (when-not (get-in @(:state cp) [:users user :cics]) (throw (ex-info "Install CICS on this guest first" {})))
        own? (= user uid)
        t (if own? tok (secret #(cp/logon! cp user %)))]
    (when t
      (try
        (let [cache (or (:region-cache @m) (atom (:regions @m)))
              r (locking cache
                  (or (get @cache user)
                      (let [created (region/disk-region cp (str (io/file dir (str user "-CICS.img"))) (get-in @(:state cp) [:users user :system]))]
                        (swap! cache assoc user created)
                        created)))]
          (swap! m #(-> % (assoc-in [:regions user] r)
                        (assoc :transaction {:tok t :own? own? :user user})))
          (str "CICS " user " READY   CEDA | CEMT | LIST | CREATE txid phase | START txid | FULL | QUIT"))
        (catch Exception e (when-not own? (cp/command! cp t "LOGOFF")) (throw e))))))


(defn- ^{:static true :edit "2026-12-21"} administer!
  "Parse CEDA and CEMT operand lists. Import only from the caller's authenticated CMS disk."
  [m cmd]
  (let [{:keys [cp transaction tok]} @m
        manage (fn [& args] (apply cp/cics-directory! cp (:tok transaction) args))
        _ (when-let [verb (re-find #"^(?:CEDA|CEMT)" cmd)]
            (manage "ADMIN-CHECK" verb nil))
        cmd (-> cmd (s/replace #"\s+" " ") (s/replace #"\bTRANS\(" "TRANSACTION(")
                (s/replace #"(TRANSACTION\([A-Z0-9]{4}\)(?: PROGRAM\([A-Z0-9@$#]{1,8}\))? )PANEL\(" "$1MAPSET(")
                (s/replace #"(CEDA (?:DEFINE|ALTER|DELETE|VIEW) )PANEL\(" "$1MAPSET("))
        read! (fn [id type mode]
                (if (:own? transaction)
                  (do (check (nil? mode) "VSE library has no CMS file mode")
                      (cp/command! cp (:tok transaction)
                                   (str (if (= type "C") "CLIST " "PANELGET ") id " " type)))
                  (do (check (= :cms (:system @m)) "Import from a linked CMS session")
                      (cp/command! cp tok (str "TYPE " id " " type " " (or mode "A"))))))]
    (or
     (when-let [[_ member mode target] (re-matches #"PANELC ([A-Z0-9@$#]{1,8})(?: ([A-Z]))?(?: AS ([A-Z0-9@$#]{1,8}))?" cmd)]
       (manage "DEFINE" (or target member) "MAPSET" (ps/encode (ps/parse-source (read! member "PANEL" mode)))))
     (when-let [[_ n] (re-matches #"CEMT INQUIRE TASK(?:\(([0-9]+|\*)\))?" cmd)]
       (let [rows (control/tasks cp (:user transaction))]
         (if (or (nil? n) (= n "*")) rows (check (get rows (parse-long n)) "Unknown task"))))
     (when (= cmd "CEMT INQUIRE LOADLIB") (manage "LOADS" nil nil))
     (when-let [[_ p g] (re-matches #"CEDA DEFINE PROGRAM\(([A-Z0-9@$#]{1,8})\) GROUP\(([A-Z0-9@$#]{1,8})\)" cmd)]
       (manage "PROGRAM" g p))
     (when-let [[_ t g p] (re-matches #"CEDA DEFINE TRANSACTION\(([A-Z0-9]{4})\) GROUP\(([A-Z0-9@$#]{1,8})\) PROGRAM\(([A-Z0-9@$#]{1,8})\)" cmd)]
       (manage "TRANSACTION" g t p))
     (when-let [[_ g] (re-matches #"CEDA INSTALL GROUP\(([A-Z0-9@$#]{1,8})\)" cmd)]
       (manage "INSTALL" g nil))
     (when-let [[_ kind id] (re-matches #"(?:CEMT INQUIRE|CEDA VIEW) (TRANSACTION|PROGRAM|MAPSET)(?:\(([A-Z0-9@$#]{1,8}|\*)\))?" cmd)]
       (manage "INQUIRE" (when-not (= id "*") id) kind))
     (when-let [[_ tx state] (re-matches #"CEMT SET TRANSACTION\(([A-Z0-9]{4})\) (ENABLED|DISABLED)" cmd)]
       (manage (if (= state "ENABLED") "ENABLE" "DISABLE") tx nil))
     (when-let [[_ action kind name from member mode]
                (re-matches #"CEDA (DEFINE|ALTER) (PROGRAM|MAPSET)\(([A-Z0-9@$#]{1,8})\)(?: (SOURCE|STREAM|PANEL)\(([A-Z0-9@$#]{1,8})\))?(?: MODE\(([A-Z])\))?" cmd)]
       (check (or (nil? from) (if (= kind "PROGRAM") (= from "SOURCE") (#{"STREAM" "PANEL"} from))) "Wrong source type")
       (let [data (read! (or member name) (if (= kind "PROGRAM") "C" (or from "STREAM")) mode)]
         (manage action name kind (if (= from "PANEL") (ps/encode (ps/parse-source data)) data))))
     (when-let [[_ action tx program panel]
                (re-matches #"CEDA (DEFINE|ALTER) TRANSACTION\(([A-Z0-9]{4})\)(?: PROGRAM\(([A-Z0-9@$#]{1,8})\))?(?: MAPSET\(([A-Z0-9@$#]{1,8})\))?" cmd)]
       (check (or program (and (= action "ALTER") panel)) "Specify PROGRAM or change MAPSET")
       (manage (if (= action "DEFINE") "CREATE" "CHANGE") tx program panel))
     (when-let [[_ kind id] (re-matches #"CEDA DELETE (TRANSACTION|PROGRAM|MAPSET)\(([A-Z0-9@$#]{1,8})\)" cmd)]
       (manage (if (= kind "TRANSACTION") "DELETE" "REMOVE") id kind))
     (throw (ex-info "Invalid CEDA or CEMT syntax. See CICS-C.md" {})))))


(defn- ^{:static true :edit "2026-12-21"} run-member!
  "Show a bound entry map once. Supply its values to C or pass the bound stream to an assembler panel call."
  [cp tok region id comm {:keys [c-source storage entry-map entry-stream panels] :as member}]
  (let [embedded? (and entry-stream (seq panels))
        form (when (and entry-stream (not embedded?)) (ps/decode entry-stream))
        fields (:fields form)
        screen (when form (term/build-panel fields))
        answer (when form (term/panel-result screen (cp/panel-dialog! cp tok screen fields)))
        result (if-let [module (:module member)] (lib/execute module id {:cp cp :guest (get-in @(:live cp) [tok :uid]) :comm comm})
                 (if c-source
                 (let [panel (fn [name]
                               (check (and answer (or (= name "ENTRY") (= name entry-map))) "No assigned entry map")
                               (rp/filled fields (:values answer) false))
                       r (cg/execute c-source storage id panel)]
                   (assoc r :output (:spool r) :eib {:trnid id}))
                 (let [image (compiler/bind-transaction member id)
                       bound (if embedded?
                               (let [name (if (contains? panels entry-map) entry-map
                                            (do (check (= 1 (count panels)) "Ambiguous mapset") (first (keys panels))))]
                                 (assoc-in image [:panels name] entry-stream)) image)]
                   (region/run! (assoc region :image bound) tok "T001" id comm))))]
    (cond-> result
      answer (assoc :panel {:panel entry-map :key (:key answer)
                            :command (get (:bindings form) (s/upper-case (name (:key answer))) "")}))))


(defn- ^{:static true :edit "2026-12-21"} launch!
  "Processes the CICS directory and starts fresh or pre-registered tasks; limits immediate chains to 32 tasks; see CICS/COMMANDS.md."
  [m cmd]
  (let [{:keys [cp transaction regions]} @m
        {:keys [tok user own?]} transaction
        [op tx phase more] (s/split cmd #"\s+" 4)]
    (when more (throw (ex-info "Wrong CICS operands" {})))
    (case op
      ("ICVA" "ICVP")
      (let [app (or tx user) r (regions user) registry (:vsam-servers cp)]
        (check (and r (nil? phase) (re-matches #"[A-Z0-9]{1,8}" app)) "Invalid CICS application")
        (swap! registry
               (fn [servers]
                 (let [entry (get servers app)]
                   (check (or (and (= op "ICVA") (nil? entry))
                              (identical? r (:region (meta entry)))) "Application unavailable")
                   (if (= op "ICVP") (dissoc servers app)
                     (assoc servers app (with-meta (partial region/vsam-request r) {:region r}))))))
        (str op " " app " OK"))
      ("QUIT" "EXIT" "CESF" "LOGOFF") (do (when-not own? (cp/command! cp tok "LOGOFF"))
                                         (swap! m dissoc :transaction) "CICS session ended")
      ("CREATE" "CHANGE" "DROP" "DELETE" "LIST") (cp/cics-directory! cp tok op tx phase)
      (let [pending (:pending transaction)
            resume? (or (= op "RESUME") (empty? op) (= op (:id pending)))
            first-id (cond resume? (:id pending) (= op "START") tx :else op)]
        (when-not (re-matches #"[A-Z0-9]{4}" (or first-id ""))
          (throw (ex-info "Use START txid or RESUME with a pending transaction" {})))
        (loop [id first-id comm (if resume? (:commarea pending) []) depth 0 printed []]
          (when (>= depth 32) (throw (ex-info "Immediate chain exceeds 32 tasks" {:next id})))
          (let [member (cp/cics-directory! cp tok "START" id nil)
                _ (swap! m update :transaction dissoc :pending)
                result (with-open [scope (esa390.sql.Sql/enter user)] (run-member! cp tok (regions user) id comm member))
                printed (into printed (:output result))
                target (:next result)]
            (if (and target (:immediate? result))
              (recur target (:commarea result) (inc depth) printed)
              (do
                (when target
                  (swap! m assoc-in [:transaction :pending] {:id target :commarea (:commarea result)}))
                (cond-> (select-keys result [:rc :panel :eib :steps :next :immediate? :output]) (seq printed) (assoc :output printed))))))))))


(defn- dial-run!
  "Run only published transactions on the caller's terminal. No CEDA or guest console access."
  [m connection id]
  (let [{:keys [cp tok uid transaction]} @m]
    (swap! m update :transaction dissoc :pending)
    (with-open [scope (esa390.sql.Sql/enter uid)]
      (loop [tx id depth 0 out []]
        (check (< depth 32) "Too many immediate transactions")
        (let [module (cp/dial-cics cp tok (:user transaction) connection tx)
              r (lib/execute module tx {:cp cp :guest (:user transaction)})
              rows (into out (:output r))]
          (if (and (:next r) (:immediate? r))
            (recur (:next r) (inc depth) rows)
            (do (when (:next r) (swap! m assoc-in [:transaction :pending] {:id (:next r)}))
                (assoc r :output rows))))))))

(declare command!)

(defn fullscreen!
  "Enter a four-character transaction on a 24 by 80 screen. Keep continuations local to the authenticated session."
  [m]
  (let [{:keys [cp transaction]} @m
        {:keys [user tok]} transaction
        label (fn [row color text]
                {:row row :col 3 :width 76 :xa {66 color} :text (apply str (take 76 (str text)))})]
    (loop [rows []]
      (let [pending (get-in @m [:transaction :pending :id])
            fields (into [(label 1 245 (str "CICS   /   " user "                                 TRANSACTION ENTRY"))
                          {:row 3 :col 3 :width 16 :text "Transaction ===>" :xa {66 246}}
                          {:id :tx :row 3 :col 22 :width 4 :cursor true :input true :xa {66 244 194 1}}
                          (label 5 247 (if pending (str "Press ENTER to continue with " pending) "Enter a four-character transaction code."))
                          (label 23 245 (if (:dial transaction) "ENTER = Start or continue       PF3 = CMS                PF12 = Clear"
                                         "ENTER = Start or continue       PF3 = Command line       PF12 = Clear"))]
                         (map-indexed #(label (+ 7 %1) 244 %2) (take-last 15 rows)))
            panel (term/build-panel fields)
            answer (term/panel-result panel (cp/panel-dialog! cp tok panel fields))
            code (s/upper-case (s/trim (get-in answer [:values :tx] "")))]
        (case (:key answer)
          :pf3 "CICS command line"
          (:clear :pf12) (do (swap! m update :transaction dissoc :pending) (recur []))
          :enter
          (cond
            (and pending (seq code)) (recur ["Press ENTER without a code, or PF12 to cancel the continuation."])
            (not (or pending (re-matches #"[A-Z0-9]{4}" code))) (recur ["Four letters or digits required."])
            (and (not (:dial transaction)) (#{"CEDF" "CECI" "CECS"} code))
            (recur [(try (command! m (if (and (= code "CEDF") (get-in @m [:transaction :edf])) "CEDF OFF" code))
                         (catch Exception e (.getMessage e)))])
            :else (recur (try
                           (let [id (or pending code)
                                 r (if-let [connection (:dial transaction)]
                                     (dial-run! m connection id)
                                     (do (cp/cics-directory! cp tok "START" id nil)
                                         (command! m (if pending "RESUME" (str "START " id)))))]
                             (or (seq (:output r)) [(str id " RC=" (:rc r))]))
                           (catch Exception e [(str "CICS " (.getMessage e))]))))
          (recur rows))))))

(defn- diagnostic-panel
  "Use the existing field driver, including remote 3270 connections."
  [m title rows prompt?]
  (let [label (fn [n color text] {:row n :col 3 :width 76 :xa {66 color} :text (apply str (take 76 (str text)))})
        fields (into [(label 1 245 title)
                      (if prompt? {:row 3 :col 3 :width 76 :id :cmd :input true :cursor true :xa {66 244 194 1}}
                          (label 3 246 "Execution stopped"))
                      (label 23 245 (if prompt? "ENTER = Submit    PF3 = Exit" "ENTER = Step    PF3 = Continue without EDF"))]
                     (map-indexed #(label (+ 5 %1) 244 %2) (take 17 rows)))
        panel (term/build-panel fields)]
    (term/panel-result panel (cp/panel-dialog! (:cp @m) (:tok @m) panel fields))))

(defn- debugger [m]
  (fn [{:keys [phase member tx op depth length buffers]}]
    (when (get-in @m [:transaction :edf])
      (let [reply (diagnostic-panel m (str "CEDF   " phase "   EXEC CICS " (s/upper-case (name op)))
                    (concat [(str "Transaction " tx "    Program " member)
                             (str "LINK depth " depth "    EIBCALEN " length)]
                            (for [[k v] buffers] (str k " = " v))) false)]
        (when (not= :enter (:key reply)) (swap! m update :transaction dissoc :edf))))))

(defn- ceci! [m cmd]
  (let [[op text] (s/split cmd #"\s+" 2)
        {:keys [cp transaction]} @m
        invoke (fn [line] (with-open [scope (esa390.sql.Sql/enter (:user transaction))]
                            (control/interpret line (= "CECS" op) {:cp cp :guest (:user transaction)})))]
    (if (seq text) (invoke text)
      (loop [rows ["Enter a command, for example LINK PROGRAM('LKC') COMMAREA('REQUEST1') LENGTH(8)"]]
        (let [answer (diagnostic-panel m (str op "   CICS COMMAND INTERPRETER") rows true)]
          (if (= :enter (:key answer))
            (recur (try (:output (invoke (s/upper-case (s/trim (get-in answer [:values :cmd] "")))))
                        (catch Exception e [(.getMessage e)])))
            "CICS command line"))))))

(defn ^{:static true :edit "2026-12-21"} command!
  "Route resource management and transaction entry inside the current DOS/VSE CICS login."
  [m cmd]
  (binding [control/*edf* (when (get-in @m [:transaction :edf]) (debugger m))]
   (cond
    (#{"CEDF" "CEDF ON" "CEDF OFF"} cmd)
    (let [on (not= cmd "CEDF OFF")]
      (when on (racf/authorize! @(:state (:cp @m)) (get-in @m [:transaction :user]) "TCICSTRN" "CEDF" "READ"))
      (swap! m assoc-in [:transaction :edf] on)
      (if on "CEDF ON" "CEDF OFF"))
    (re-find #"^CEC[IS](?: |$)" cmd) (do (racf/authorize! @(:state (:cp @m)) (get-in @m [:transaction :user]) "TCICSTRN" (subs cmd 0 4) "READ") (ceci! m cmd))
    (= cmd "FULL") (fullscreen! m)
    (re-find #"^(CEDA|CEMT|PANELC) " cmd) (administer! m cmd)
    :else (launch! m cmd))))

(defn dial!
  "Attach a temporary transaction-only screen to an authenticated CMS session."
  [m target]
  (let [{:keys [cp tok]} @m
        connection (cp/dial-cics cp tok target nil nil)]
    (fullscreen! (atom (assoc @m :transaction {:tok tok :user target :dial connection})))
    (str "DIAL " target " ENDED - CMS READY")))
