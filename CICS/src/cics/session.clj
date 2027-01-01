;; session.clj — CICS application and subsequent transactions.
;; CICS/COMMANDS.md
(ns cics.session
  (:require [cics.cguest :as cg] [esa390.panel-stream :as ps] [esa390.subsystem3270 :as term]
            [esa390.rexx.panel :as rp] [cics.tables :refer [check]] [cics.region :as region] [cics.compiler :as compiler] [esa390.cp :as cp]
            [clojure.string :as s] [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-20"} enter!
  "Checks CICS installation and performs the VSE session or authenticates the target user."
  [m target secret]
  (let [{:keys [cp tok dir uid]} @m
        user (or target (when (= :vse (:system @m)) uid) "VSE")
        _ (when-not (get-in @(:state cp) [:users user :cics]) (throw (ex-info "Install CICS on this VSE user first" {})))
        own? (= user uid)
        t (if own? tok (secret #(cp/logon! cp user %)))]
    (when t
      (try
        (let [cache (or (:region-cache @m) (atom (:regions @m)))
              r (locking cache
                  (or (get @cache user)
                      (let [created (region/disk-region cp (str (io/file dir (str user "-CICS.img"))) :vse)]
                        (swap! cache assoc user created)
                        created)))]
          (swap! m #(-> % (assoc-in [:regions user] r)
                        (assoc :transaction {:tok t :own? own? :user user})))
          (str "CICS " user " READY   CEDA | CEMT | LIST | CREATE txid phase | START txid | QUIT"))
        (catch Exception e (when-not own? (cp/command! cp t "LOGOFF")) (throw e))))))


(defn- ^{:static true :edit "2026-12-21"} administer!
  "Parse CEDA and CEMT operand lists. Import only from the caller's authenticated CMS disk."
  [m cmd]
  (let [{:keys [cp transaction tok]} @m
        manage (fn [& args] (apply cp/cics-directory! cp (:tok transaction) args))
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
        result (if c-source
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
                   (region/run! (assoc region :image bound) tok "T001" id comm)))]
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
        (loop [id first-id comm (if resume? (:commarea pending) []) depth 0]
          (when (>= depth 32) (throw (ex-info "Immediate chain exceeds 32 tasks" {:next id})))
          (let [member (cp/cics-directory! cp tok "START" id nil)
                _ (swap! m update :transaction dissoc :pending)
                result (with-open [scope (esa390.sql.Sql/enter user)] (run-member! cp tok (regions user) id comm member))
                target (:next result)]
            (if (and target (:immediate? result))
              (recur target (:commarea result) (inc depth))
              (do
                (when target
                  (swap! m assoc-in [:transaction :pending] {:id target :commarea (:commarea result)}))
                (select-keys result [:rc :panel :eib :steps :next :immediate? :output])))))))))


(defn ^{:static true :edit "2026-12-21"} command!
  "Route resource management and transaction entry inside the current DOS/VSE CICS login."
  [m cmd]
  (if (re-find #"^(CEDA|CEMT|PANELC) " cmd)
    (administer! m cmd)
    (launch! m cmd)))
