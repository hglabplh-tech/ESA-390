;; cp.clj — Users, sessions and virtual devices.
;; MAINTENANCE.md
(ns esa390.cp
  "Local CP for a trusted host. Session handles are handed to guest front ends."
  (:refer-clojure :exclude [run! io!])
  (:require [esa390.racf :as racf] [cics.loadlib :as lib] [esa390.tdisk :as td] [esa390.vse.rexx :as vrx] [esa390.vsam :as vsam] [esa390.rexx.vsamio :as vio] [esa390.cards :as cards] [esa390.os-phases :as phases] [esa390.live-admin :as live-admin] [esa390.host-policy :as hp] [esa390.rexx.compiler :as rxc] [esa390.keyboard :as kb] [esa390.cc :as guest-cc] [esa390.rxenv :as env] [esa390.pli :as pli] [esa390.vm-version :as ver] [esa390.ipl :as ipl] [cics.cguest :as cg] [esa390.panel-stream :as cstream] [esa390.cdevices :as cd] [esa390.mvs.storage :as space] [esa390.commands :as cmd] [esa390.cms.command :as cli] [esa390.tcpip :as tcp] [esa390.mvs.command :as mvs-console] [esa390.c90 :as c90] [esa390.state :as store] [esa390.login :as signin] [esa390.mvs.tso :as tso] [esa390.mvs.ispf :as ispf] [esa390.mvs.station :as mvs] [esa390.eprop :as eprop] [esa390.rights :as rights] [esa390.host-io :as hio] [esa390.syslog :as log] [esa390.xedit.filelist :as fl] [esa390.cms.disks :as disks] [esa390.vse.station :as station] [esa390.panel-stream :as ps] [esa390.rexx.panel :as rp] [esa390.assets :as assets] [esa390.xedit.host :as xh] [esa390.xedit.core :as xe] [esa390.xedit.panel :as xp]
            [esa390.os-monitor :as os] [esa390.cms.het :as het] [esa390.cms.module :as module] [esa390.cms.decode :as decode]
            [esa390.rexx.runtime :as rx] [esa390.rexx.parse :as rparse] [esa390.rexx.diag :as diag] [esa390.cms.script :as script] [esa390.assembly :as asm] [esa390.subsystem3270 :as term] [esa390.cmsfs :as fs] [esa390.spool :as spool] [esa390.auth :as auth]
            [clojure.edn :as edn] [clojure.string :as s] [clojure.java.io :as io]
            [esa390.classic :as disk] [esa390.dasd :as dasd] [esa390.jcl :as jcl]
            [esa390.interpreter :as vm] [esa390.cms :as cms] [esa390.svc :as svc])
  (:import [esa390.cobol Cobol72 Cobol72$Devices] [esa390.fortran Fortran77 Fortran77$Devices] [java.nio.file Files StandardCopyOption] [esa390.dasd HostIO]
           [java.nio.file StandardOpenOption] [java.util UUID] [java.io Closeable]))


(defn- ^{:static true :edit "2026-12-20"} ensure!
  "Rejects an invalid access before further processing."
  [x msg] (when-not x (throw (ex-info msg {}))) x)


(defn- ^{:static true :edit "2026-12-20"} name!
  "Checks the name before inclusion in the list."
  [x] (ensure! (and x (re-matches #"[A-Z0-9@$#]{1,8}" x)) "Invalid ID") x)


(defn- ^{:static true :edit "2026-12-20"} dev
  "Interprets the virtual device address."
  [x] (ensure! (and x (re-matches #"[A-F0-9]{1,4}" x)) "Invalid virtual address")
  (format "%03X" (Integer/parseInt x 16)))


(defn- ^{:static true :edit "2026-12-20"} size
  "Converts the memory data to bytes."
  [x]
  (let [[_ n unit] (re-matches #"([0-9]{1,6})(K|M)" (or x ""))]
    (ensure! n "Use nK or nM")
    (let [v (* (Long/parseLong n) (if (= unit "K") 1024 1048576))]
      (ensure! (<= 65536 v 67108864) "Storage range 64K..64M") v)))


(declare c-driver environment-control)


;; CP has the directory lock and the execution pool.
(defrecord CP [path state live channel lock pool runtime]
  Closeable
  ;; Stop guest workers and release the CP directory lock once.
  (close [cp]
    (locking (:closing runtime)
      (when (locking cp
              (when (compare-and-set! (:closing runtime) false true)
                (log/record! cp nil "INFO" "CP-STOP")
                (doseq [session (vals @live) :let [m (:mvs-state session)] :when m]
                  (mvs/stop! m))
                (.shutdownNow ^java.util.concurrent.ExecutorService pool)
                (locking (:system-environments cp)
                  (reset! (:system-environments cp) {})
                  (.notifyAll ^Object (:system-environments cp)))
                (reset! live {})
                (.notifyAll cp)
                true))
        (try
          (when-not (.awaitTermination pool 30 java.util.concurrent.TimeUnit/SECONDS)
            (reset! (:archive runtime) false)
            (throw (ex-info "Workers still active, backup cancelled" {})))
          (store/finish! runtime @state)
          (finally (esa390.GuestClock/close) (esa390.CodePage/close) (.close ^HostIO channel)))))))


(def ^{:static true :edit "2026-12-20"} defaults
  "Defines defaults for users, sessions and virtual devices."
  {"MAIN" {:role "USER" :system :cms :delegate "OPERATOR" :storage 1048576 :max 67108864 :disks {} :protected true}
   "OPERATOR" {:role "OPERATOR" :storage 1048576 :max 67108864 :disks {} :protected true}})


(declare system-profile!)


(defn ^{:static true :edit "2026-12-20"} open!
  "Opens the persistent CP directory and initializes the fleeting session structures."
  ([dir] (open! dir nil))
  ([dir image]
  (let [root (.toPath (.getCanonicalFile (io/file dir)))
        _ (hio/call! (fn [] (Files/createDirectories root (make-array java.nio.file.attribute.FileAttribute 0))))
        file (.resolve root "cp.edn")
        ch (HostIO/open (.resolve root "directory.lock")
                             (into-array java.nio.file.OpenOption [StandardOpenOption/CREATE StandardOpenOption/WRITE]))]
    (try
      (let [lock (ensure! (.tryLock ch) "CP already active")
            local (io/file (.toFile root) "cp249.ckd")
            install? (and image (= (.getCanonicalFile (io/file image)) (.getCanonicalFile local))
                          (not (.exists local)))
            selected (if install? @assets/ipl-file image)
            {:keys [directory marker]} (ver/preflight! (.toFile root) selected)
            data (or directory (ver/stamp {:version 1 :users defaults :volumes {} :notes {}}))]
        (ensure! (or (nil? (get-in data [:users "SYSLOG"])) (= log/account (get-in data [:users "SYSLOG"])))
                 "SYSLOG is reserved. Rename the existing account before upgrade")
        (let [existing (get-in data [:users "EPROP"])
              _ (ensure! (or (nil? existing) (= :eprop (:service existing)))
                         "EPROP is reserved. Migrate the existing account before upgrade")
              data (-> data (store/relocate root) rights/retire-smsg (assoc-in [:users "SYSLOG"] log/account)
                       (assoc-in [:users "EPROP"] (or existing eprop/account)))
              _ (esa390.CodePage/validate (get data :codepage "037"))
              ;; No image creation, instruction fetch, checkpoint or log before validation.
              _ (when install?
                  (let [tmp (Files/createTempFile root ".ipl-" ".tmp" (make-array java.nio.file.attribute.FileAttribute 0))]
                    (try (Files/copy (.toPath (io/file selected)) tmp
                                     (into-array java.nio.file.CopyOption [StandardCopyOption/REPLACE_EXISTING]))
                         (store/replace! tmp (.toPath local))
                         (finally (Files/deleteIfExists tmp)))))
              boot (when image (ipl/load! image))
              data (cond-> data
                     (.isFile local) (assoc :ipl-installed true)
                     ;; Adopt once under directory.lock. Never override an explicit policy.
                     (not (contains? data :host-transfer))
                     (assoc :host-transfer {:enabled true :users #{"MAIN" "OPERATOR"}
                                            :upload-root "host-upload" :download-root "host-download"
                                            :allow-replace false}))
              data (if (map? (:host-transfer data))
                     (update data :host-transfer #(merge {:upload-dirs {} :download-dirs {}} %))
                     data)]
          (esa390.CodePage/open (get data :codepage "037"))
          (try (esa390.GuestClock/open (get data :clock-zone "HOST"))
               (catch Exception e (esa390.CodePage/close) (throw e)))
          (try
            (when (or (not= (:host-transfer directory) (:host-transfer data)) (not= (:ipl-installed directory) (:ipl-installed data)))
              (store/write! file data))
            (let [runtime (store/start! root data marker)
                  host (->CP file (atom data) (atom {}) ch lock
                             (java.util.concurrent.Executors/newFixedThreadPool 4) runtime)]
              (log/record! host nil "INFO" "CP-START")
              (let [host (assoc host :system-environments (atom {}) :vsam-servers (atom {}) :cics-tasks (atom {}))]
                (td/watch! (:live host))
                (if boot (assoc host :boot boot :sysprof (system-profile! host)) host)))
            (catch Exception e (esa390.GuestClock/close) (esa390.CodePage/close) (throw e)))))
      (catch Exception e (.close ch) (throw e))))))


(defn- ^{:static true :edit "2026-12-20"} active
  "Checks the availability of the running CP instance."
  [cp] (ensure! (and (.isOpen ^HostIO (:channel cp)) (not @(:closing (:runtime cp)))) "CP closed"))


(defn- ^{:static true :edit "2026-12-20"} commit!
  "Releases cp.edn atomar before switching to RAM and marks the next generation."
  [cp db]
  (active cp)
  (store/write! (:path cp) db)
  (reset! (:state cp) db)
  (store/mark! (:runtime cp))
  :ok)


(defn ^{:static true :edit "2026-12-20"} register!
  "Register the resource at CP."
  [cp id kind path]
  (locking cp
    (active cp)
    (let [db @(:state cp) id (name! (s/upper-case id))
          path (.getCanonicalPath (io/file path))
          n (if (= kind :jcl) (with-open [v (dasd/mount path)] 1)
              (with-open [v (disk/mount path kind false)] (disk/units v)))]
      (ensure! (not (get-in db [:volumes id])) "Volume ID exists")
      (doseq [v (vals (:volumes db))]
        (ensure! (not (Files/isSameFile (.toPath (io/file path)) (.toPath (io/file (:path v)))))
                 "Image already registered"))
      (commit! cp (assoc-in db [:volumes id] {:path path :kind kind :units n :vm-version ver/current})))))


(defn- ^{:static true :edit "2026-12-20"} user
  "Finds the user definition in the persistent directory."
  [db u] (ensure! (get-in db [:users u]) "Unknown user"))


(defn- ^{:static true :edit "2026-12-20"} online
  "Searches for the active session of a user ID."
  [cp u] (some (fn [[k v]] (when (= u (:uid v)) k)) @(:live cp)))


(defn- ^{:static true :edit "2026-12-20"} arity!
  "Check the number of command arguments."
  [args n] (ensure! (= n (count args)) "Wrong command operands"))


(defn- ^{:static true :edit "2026-12-20"} unlink
  "Removes the device linkage."
  [db owner address]
  (update db :users
          (fn [users]
            (into {} (for [[u spec] users]
                       [u (update spec :disks
                                  #(into {} (remove (fn [[_ m]] (= [owner address] (:source m))) %)))])))))


(defn- ^{:static true :edit "2026-12-20"} assign!
  "Assigns a disk to the virtual machine."
  [cp db [u a vol start length mode :as args]]
  (arity! args 6)
  (let [a (dev a) v (ensure! (get-in db [:volumes vol]) "Unknown volume")
        p (Long/parseLong start) n (Long/parseLong length)]
    (ensure! (not (get-in (user db u) [:disks a])) "Address already defined")
    (ensure! (and (#{"R" "RW"} mode) (<= 0 p) (pos? n) (<= (+ p n) (:units v))) "Invalid minidisk")
    (doseq [spec (vals (:users db)) m (vals (:disks spec))
            :when (= vol (:volume m))]
      (ensure! (or (<= (+ p n) (:start m)) (<= (+ (:start m) (:length m)) p))
               "Minidisk overlap. Use LINK for sharing"))
    (commit! cp (assoc-in db [:users u :disks a]
                          {:volume vol :start p :length n :mode mode :source [u a]}))))


(defn- ^{:static true :edit "2026-12-27"} session-line
  "Use the same console address and disconnect marker for both status commands."
  [{:keys [uid disconnected? console-address]}]
  (format "%-8s - %s" uid (if disconnected? "DSC" (format "%04X" console-address))))


(defn- ^{:static true :edit "2026-12-27"} query-session
  "Look only at logged-on guests so a status grant cannot reveal offline definitions."
  [cp uid]
  (if-let [guest (some #(when (= uid (:uid %)) %) (vals @(:live cp)))]
    (session-line guest)
    (str uid " NOT LOGGED ON")))


(defn- ^{:static true :edit "2026-12-27"} query-directory
  "Show selected configuration fields only. Never print the backing account map."
  [cp db uid]
  (let [banner ["ESA390 VM EXTENSION - QUERY DIRECTORY (not an IBM CP command)"
                "Needed on this VM to inspect configured users, including offline guests."]
        ids (if uid [uid] (sort (keys (:users db))))]
    (into banner
          (mapcat
           (fn [id]
             (let [{:keys [storage max disks role grants]} (user db id)]
               (cons (query-session cp id)
                     (when uid
                       (concat
                        [(str "STORAGE " storage " MAX " max " BYTES")
                         (str "ROLE " (or role "USER"))]
                        (for [[addr disk] (sort-by key disks)]
                          (str "DISK " addr " " (:volume disk) " " (:mode disk)))
                        (for [[op scope route] (sort-by str grants)]
                          (s/join " " (concat ["GRANT" op] scope ["VIA" route]))))))))
           ids))))


(defn- ^{:static true :edit "2026-12-24"} query-names
  "List a consistent snapshot of logged-on guests with their current console status."
  [cp]
  (let [entries (mapv session-line (sort-by :uid (vals @(:live cp))))]
    ;; Preserve one entry per guest for callers while fitting four entries per console row.
    (with-meta entries {:console-text (s/join "\n" (map #(s/join ", " %) (partition-all 4 entries)))})))


(defn- query-response
  "Keep structured API results while sharing the same records with REXX and the console."
  [value rows]
  (let [lines (vec rows)]
    (vary-meta value assoc :query-lines lines :console-text (s/join "\n" lines))))

(defn- grant-report
  "Show only effective permissions already authorized for this caller."
  [db uid]
  (let [{:keys [full direct via-operator grants] :as result} (rights/describe-user db uid)]
    (query-response result
      (concat [(str "USERID " uid "  FULL AUTHORITY " (if full "YES" "NO"))
               (str "HOST SCHEME48 " (if (hp/scheme-trusted? db uid) "TRUSTED" "DENIED"))]
              (map #(str "DIRECT " %) direct)
              (map #(str "VIA OPERATOR " %) via-operator)
              (if (seq grants) (map #(str "GRANT " %) grants) ["NO EXPLICIT GRANTS"])))))

(defn ^{:static true :edit "2026-12-20"} admin!
  "Checks the management operands and changes the CP configuration."
  [cp line]
  (locking cp
    (active cp)
    (let [db @(:state cp) [op sub & args] (s/split (s/upper-case (s/trim (cmd/user-query line))) #"\s+")
          [u a b] args]
      (ensure! (or (#{"QUERY" "GRANT" "REVOKE"} op) (not= u "SYSLOG")) "SYSLOG is a reserved service")
      (ensure! (not (and (= "DROP" op) (= sub "USER") (#{"OPERATOR" "MAIN" "EPROP"} u)))
               "Reserved account")
      (ensure! (not (and (= u "EPROP") (= op "INSTALL") (= sub "VSE"))) "EPROP requires CMS")
      (ensure! (not (and (= op "LINK") (= "SYSLOG" b))) "SYSLOG cannot mount disks")
      (cond
        (hp/command? line)
        (let [[next result] (hp/execute (.getParent (:path cp)) db line)]
          (when-not (= next db) (commit! cp next))
          (if (and (map? result) (:grants result)) (grant-report next (:user result)) result))
        (#{"GRANT" "REVOKE"} op)
        (let [next (cond-> (rights/change db op sub args)
                     (and (= op "REVOKE") (= ["ALL"] (vec args))) (hp/clean-user sub)
                     (and (= op "REVOKE") (= ["ALL"] (vec args))) (assoc-in [:users sub :scheme48-trusted] false))]
          (commit! cp next)
          (grant-report next sub))
        :else (case [op sub]
        ["QUERY" "RIGHTS"] (do (arity! args 1) (grant-report db u))
        ["INSTALL" "CICS"]
        (do (arity! args 1)
            (ensure! (#{:mvs :vse} (:system (user db u))) "CICS requires installed MVS or VSE")
            (ensure! (not (get-in db [:users u :cics])) "CICS already installed")
            (commit! cp (assoc-in db [:users u :cics] {:transactions {} :owner u})))
        ["INSTALL" "CMS"]
        (do (ensure! (<= 1 (count args) 2) "INSTALL CMS user [AB|ABC]")
            (commit! cp (disks/install db (.toFile (.getParent (:path cp))) u (or a "AB"))))
        ["INSTALL" "MVS"]
        (do (ensure! (not (online cp u)) "Log off target user before installation")
            (commit! cp (mvs/install db (.toFile (.getParent (:path cp))) args)))
        ["INSTALL" "VSAM"]
        (do (ensure! (not (online cp u)) "Log off target user before installation")
            (commit! cp (station/install-vsam db (.toFile (.getParent (:path cp))) args)))
        ["INSTALL" "VSE"]
        (do (ensure! (not (online cp u)) "Log off target user before installation")
            (ensure! (not (:mvs (user db u))) "MVS installed")
            (commit! cp (if (= 3 (count args))
                          (station/attach db u (dev a) b)
                          (station/install db (.toFile (.getParent (:path cp))) args))))
        ["INSTALL" "DEFAULTS"]
        (do (ensure! (not-any? (:users db) (keys defaults)) "Existing MAIN or OPERATOR, no account changed")
            (commit! cp (update db :users merge defaults)))
        ["SET" "PRIVILEGE"]
        (do (arity! args 2) (user db u) (ensure! (not (#{"MAIN" "OPERATOR" "EPROP"} u)) "Reserved role")
            (ensure! (#{"USER" "OPERATOR"} a) "Expected USER or OPERATOR")
            (commit! cp (assoc-in db [:users u :role] a)))
        ["CREATE" "USER"]
        (do (ensure! (<= 2 (count args) 3) "CREATE USER id size [max]")
            (name! u) (ensure! (not (get-in db [:users u])) "User exists")
            (let [n (size a) mx (size (or b a))]
              (ensure! (<= n mx) "Above maximum")
              (commit! cp (assoc-in db [:users u] {:storage n :max mx :disks {} :protected true :initial-login (str (UUID/randomUUID))}))))
        ["CHANGE" "USER"]
        (do (ensure! (and (= a "STORAGE") (#{3 4} (count args))) "CHANGE USER id STORAGE size [max]")
            (let [mx (if (nth args 3 nil) (size (nth args 3)) (:max (user db u))) n (size b)]
              (user db u) (ensure! (<= n mx) "Above maximum")
              (ensure! (not (online cp u)) "Log off before changing directory storage")
              (commit! cp (update-in db [:users u] assoc :storage n :max mx))))
        ["DROP" "USER"]
        (do (ensure! (not-any? #(or (= u %) (s/starts-with? % (str u "/"))) (keys (get-in db [:racf :users]))) "Remove RACF profile first")
             (arity! args 1) (user db u) (ensure! (not (online cp u)) "User still online")
            (let [clean (reduce #(unlink %1 u %2) db (keys (:disks (user db u))))]
              (commit! cp (-> clean (hp/clean-user u) (update :mvs-accounts dissoc u) (update :vse-accounts dissoc u) (update :users dissoc u) (update :notes dissoc u)
                                (update :spool #(into {} (remove (fn [[_ f]] (= u (:owner f))) %)))
                                (update :users (fn [users] (into {} (for [[k spec] users :let [spec (if (:vse spec) (update-in spec [:vse :senders] disj u) spec)]]
                                   [k (if (= u (get-in spec [:spool-options :punch :to]))
                                        (update-in spec [:spool-options :punch] dissoc :to) spec)]))))))))
        ["QUERY" "USER"] (do (arity! args 1) (query-session cp u))
        ["QUERY" "DIRECTORY"] (do (ensure! (<= (count args) 1) "QUERY DIRECTORY [userid]")
                                  (query-directory cp db u))
        ["QUERY" "USERS"] (do (arity! args 0) (vec (sort (keys (:users db)))))
        ["QUERY" "NAMES"] (do (arity! args 0) (query-names cp))
        ["ASSIGN" "DISK"] (assign! cp db args)
        ["DROP" "DISK"]
        (do (arity! args 2)
            (ensure! (not= (dev a) (get-in db [:users u :mvs :address])) "Installed MVS disk")
              (ensure! (not= (dev a) (get-in db [:users u :vse :address])) "Installed VSE disk")
              (ensure! (not (get-in db [:users u :cms-vsam (dev a)])) "Installed CMS VSAM disk")
              (ensure! (not (get-in db [:users u :vse :vsam-volumes (dev a)])) "Installed VSAM disk")
            (ensure! (= [u (dev a)] (get-in db [:users u :disks (dev a) :source])) "No owned disk")
            (commit! cp (unlink db u (dev a))))
        ["LINK" "DISK"]
        (let [[owner src dest target mode] args src (dev src) target (dev target)
              m (get-in (user db owner) [:disks src])]
          (arity! args 5)
          (ensure! (and (= [owner src] (:source m)) (= "R" mode)
                        (not (get-in (user db dest) [:disks target]))) "Only direct read links are allowed")
          (commit! cp (assoc-in db [:users dest :disks target] (assoc m :mode "R"))))
        ["DETACH" "DISK"]
        (do (arity! args 2)
            (let [m (get-in (user db u) [:disks (dev a)])]
              (ensure! (and m (not= [u (dev a)] (:source m))) "Expected linked disk")
              (commit! cp (update-in db [:users u :disks] dissoc (dev a)))))
        (throw (ex-info "Unknown administrator command" {})))))))


(defn- ^{:static true :edit "2026-12-20"} fresh
  "Initializes the fleeting state of a new session."
  [n] (assoc (vm/initial-state) :memory (byte-array n)))


(defn ^{:static true :edit "2026-12-20"} password!
  "Sets up the check value of the specified account."
  [cp userid chars]
  (locking cp
    (let [db @(:state cp) u (s/upper-case userid)]
      (user db u)
      (ensure! (not= u "SYSLOG") "Service account")
      (ensure! (not (online cp u)) "Log off before changing password")
      (commit! cp (update-in db [:users u] #(-> % (assoc :credential (auth/credential chars)) (dissoc :initial-login)))))))


(defn ^{:static true :edit "2026-12-28"} initial-login
  "Return the pending enrollment ID for an ordinary new CP or CMS account."
  [cp uid]
  (let [db @(:state cp) u (s/upper-case uid) spec (get-in db [:users u])]
    (when (and (not (#{"MAIN" "OPERATOR" "SYSLOG" "EPROP"} u))
               (not (rights/privileged? db u)) (not (:delegate spec))
               (or (nil? (:system spec)) (= :cms (:system spec)))
               (nil? (:credential spec)))
      (:initial-login spec))))


(defn ^{:static true :edit "2026-12-28"} enroll!
  "Reject stale dialogs after a reset, simultaneous enrollment or account replacement."
  [cp uid ticket chars]
  (locking cp
    (active cp)
    (ensure! (and ticket (= ticket (initial-login cp uid))) "First login no longer available")
    (password! cp uid chars)))


(defn ^{:static true :edit "2026-12-20"} set-password!
  "Checks permission before changing the user password."
  ([cp tok uid chars] (set-password! cp tok uid chars "DIRECT"))
  ([cp tok uid chars route]
   (locking cp
     (let [db @(:state cp) actor (ensure! (get-in @(:live cp) [tok :uid]) "Invalid session")
           uid (name! (s/upper-case uid))
           route (if (and (= route "DIRECT") (rights/main-delegated? db actor)) "MSG" route)]
       (ensure! (#{"DIRECT" "MSG"} route) "Use MSG OPERATOR")
       (when-not (= route "DIRECT")
         (ensure! (rights/allowed? db actor (str route " OPERATOR") [] "DIRECT") "Message route denied"))
       (rights/authorize! db actor (str "PASSWORD " uid) route)
       (password! cp uid chars)
       (log/record! cp actor "INFO" (str route " PASSWORD " uid))
       :ok))))


(defn- ^{:static true :edit "2026-12-24"} console-address
  "Reuse the terminal's logical device number across logons when free. Called under the CP lock."
  [cp terminal]
  (let [used (into #{} (keep :console-address) (vals @(:live cp)))
        previous (when terminal @terminal)
        address (if (and previous (not (used previous))) previous
                  (first (remove used (range 0x2000 0x10000))))]
    (ensure! address "No free terminal address")
    (when terminal (reset! terminal address))
    address))


(defn- ^{:static true :edit "2026-12-26"} attach!
  "Build a VM after credential validation or after the private IPL supervisor selects a service."
  [cp tok u spec lease terminal]
  (swap! (:live cp) assoc tok {:uid u :environments (atom {}) :lease lease :console-address (console-address cp terminal) :mvs-state (atom {:seq 0 :jobs (sorted-map)}) :system (:system spec :cms) :cpu (fresh (:storage spec)) :terminal (term/panel u)
                                    :cms-options {} :diag-reader (atom [nil 0]) :diag-descriptors (atom #{}) :diag-segments {} :emsg (atom "ON") :language (atom "AMENG") :input-queue (atom []) :execio-cards (atom []) :display-port (atom nil) :msg [] :smsg [] :accept? false}))


(defn- ^{:static true :edit "2026-12-20"} login
  "Prepares the user session after signing up."
  [cp userid password terminal]
  (locking cp
    (active cp)
    (let [u (s/upper-case userid) tok (UUID/randomUUID)
          spec (user @(:state cp) u) c (:credential spec)
          existing (online cp u) lease (UUID/randomUUID)]
      (racf/authorize! @(:state cp) u "FACILITY" "ESA.LOGON" "READ")
      (ensure! (and c password (auth/valid? c password)) "Authentication failed")
      (if existing
        (do
          (ensure! (get-in @(:live cp) [existing :disconnected?]) "Already logged on")
          (swap! (:live cp) update existing assoc :disconnected? false :lease lease :console-address (console-address cp terminal))
          [existing lease true])
        (do
          (attach! cp tok u spec lease terminal)
          [tok lease false])))))
(declare startup!)


(defn ^{:static true :edit "2026-12-24"} logon-console!
  "Authenticate and claim a fresh console lease. Reconnection preserves the VM and skips PROFILE and IPL."
  [cp u chars & [terminal]]
  (let [[tok lease resumed? :as result]
        (try (login cp u chars terminal)
             (catch Exception e (log/record! cp nil "ERROR" "LOGON-FAILED") (throw e)))]
    (try
      (when-not resumed? (startup! cp tok))
      (log/record! cp (s/upper-case u) "INFO" (if resumed? "RECONNECT" "LOGON"))
      result
      (catch Exception e
        (locking cp
          (when (= lease (get-in @(:live cp) [tok :lease]))
            (if resumed?
              (swap! (:live cp) update tok assoc :disconnected? true :lease nil :console-address nil)
              (swap! (:live cp) dissoc tok))))
        (throw e)))))


(defn ^{:static true :edit "2026-12-24"} logon!
  "Return the guest identity for a newly authenticated or resumed virtual machine."
  ([cp u] (logon! cp u nil))
  ([cp u chars] (first (logon-console! cp u chars))))


(defn ^{:static true :edit "2026-12-24"} attached?
  "Check whether a terminal still owns its VM, even after rapid reconnection elsewhere."
  [cp tok lease]
  (let [vm (get @(:live cp) tok)]
    (and vm (not (:disconnected? vm)) (= lease (:lease vm)))))


(defn- ^{:static true :edit "2026-12-24"} detach-console!
  "Release only the console under the CP lock. Background workers retain the stable VM token."
  [cp tok]
  (let [vm (ensure! (get @(:live cp) tok) "User offline")]
    (ensure! (not (:disconnected? vm)) "Already disconnected")
    (log/record! cp (:uid vm) "INFO" "DISCONNECT")
    (reset! (:display-port vm) nil)
    (swap! (:live cp) update tok assoc :disconnected? true :lease nil :console-address nil :display-port (atom nil))
    (.notifyAll cp)
    (str "DISCONNECT " (:uid vm))))


(defn- ^{:static true :edit "2026-12-20"} session
  "Assigns the session token to the logged-in user."
  [cp tok]
  (active cp) (ensure! (get @(:live cp) tok) "Invalid session"))


(defn ^{:static true :edit "2026-12-21"} attach-display!
  "Registers a nonblocking terminal receiver. The returned function detaches only this receiver."
  [cp tok receiver]
  (locking cp
    (let [vm (session cp tok) port (:display-port vm)]
      (ensure! (not (:disconnected? vm)) "Console disconnected")
      (reset! port receiver)
      (fn [] (compare-and-set! port receiver nil)))))


(defn- ^{:static true :edit "2026-12-21"} direct!
  "Audits direct delivery without message bodies. Only an attached terminal may accept a message."
  [cp target {:keys [from to] :as message}]
  (let [port (get-in @(:live cp) [target :display-port])
        result (if-let [receive (and port @port)] (receive message) :offline)
        status (case result :ok "DELIVERED" :full "FULL" "OFFLINE")]
    (log/record! cp from (if (= result :ok) "INFO" "ERROR") (str "DIRECT TO=" to " " status))
    (ensure! (= result :ok) (if (= result :full) "Message queue full" (str to " not logged on at a terminal")))
    :ok))


(defn- ^{:static true :edit "2026-12-20"} send!
  "Saves NOTE to the CP directory, directs MSG to the screen and SMSG to the shared session."
  [cp u kind dest body]
  (let [db @(:state cp) dest (s/upper-case dest) target (online cp dest)
        m {:from u :to dest :type kind :text body :time (System/currentTimeMillis)}]
    (user db dest)
    (ensure! (and (not (s/blank? body)) (<= (count body) 4096)) "Invalid message length")
    (cond
      (and (= kind :msg) (not= dest "OPERATOR")) (direct! cp target m)
      (= kind :note) (commit! cp (update-in db [:notes dest] (fnil conj []) m))
      :else (do (ensure! target "Recipient offline")
          (ensure! (or (= kind :msg) (:accept? (session cp target))) "SMSG disabled")
          (swap! (:live cp) update-in [target kind] conj m) :ok))))
(declare mapping submit-reader!)


(defn ^{:static true :edit "2026-12-20"} screen
  "Read the current terminal status."
  [cp tok] (locking cp (:terminal (session cp tok))))


(defn ^{:static true :edit "2026-12-20"} terminal!
  "Applies an input event to the terminal."
  [cp tok action & args]
  (locking cp
    (let [t (screen cp tok)
          result (case action
                   :write (term/write-stream t (first args))
                   :stroke (if (:filelist t) (apply fl/stroke t args) (apply xp/stroke t args))
                   :text (if (:filelist t) (fl/stroke t :text (first args) false) (if (:buffer t) (xp/stroke t :text (first args) false)
                           (let [p (:cursor t) f (dec p)]
                           (term/type-text
                             (if (and (:editor (session cp tok)) (not (get-in (session cp tok) [:editor :directory])) (= 1 (mod p 80))
                                      (<= 2 (quot p 80) 20) (= 0 (get (:fields t) f)))
                               (assoc t :cells (reduce #(assoc %1 %2 0) (:cells t) (range p (+ p 5)))) t)
                             (first args)))))
                   :insert (do (ensure! (:editor (session cp tok)) "XEDIT only")
                               (if (:buffer t) (xp/stroke t :INSERT nil false) (xp/edit-key t :insert)))
                   (:home :delete :erase) (do (ensure! (:editor (session cp tok)) "XEDIT only") (xp/edit-key t action))
                   :press (term/press t (first args))
                   :tab (term/tab t)
                   :move (if (and (:filelist t) (#{80 -80} (first args)))
                           (fl/navigate t (quot (first args) 80)) (term/move t (first args)))
                   :backspace (if (:filelist t) (fl/stroke t 8 nil false) (term/backspace t))
                   :reset (term/panel (:uid (session cp tok)))
                   :read (dissoc t :reply))]
      (swap! (:live cp) assoc-in [tok :terminal] result)
      (when (and (:filelist result) (:directory (:editor (session cp tok))))
        (swap! (:live cp) assoc-in [tok :editor] (:filelist result)))
      (.notifyAll cp)
      (if (= action :read) (:reply t) result))))


(defn- ^{:static true :edit "2026-12-20"} list-mode
  "Reduces the simulated file mode A1 to A. Star denotes all active assignments."
  [arg]
  (let [m (s/upper-case (or arg "*"))]
    (ensure! (re-matches #"(?:[A-Z]1?|\*)" m) "Expected disk A, A1, B, B1, C, C1, P, P1 or *")
    (subs m 0 1)))


(defn- ^{:static true :edit "2026-12-20"} file-pattern
  "Checks CMS patterns with star and percent as placeholders for any or individual characters."
  [pattern]
  (ensure! (re-matches #"[A-Z0-9@$#*%]+" pattern) "Invalid CMS file pattern")
  (re-pattern (apply str (map #(case % \* ".*" \% "." (java.util.regex.Pattern/quote (str %))) pattern))))


(defn- ^{:static true :edit "2026-12-20"} cms-command
  "Dispatches the CMS command of the active session."
  [cp tok line & [payload]]
  (let [[line display] (if-let [[_ spec opt] (re-matches #"(?i)(FILELIST.*?)\s*\(\s*(ALLDATES|LABEL|DATE)\s*\)?\s*" line)]
                         [(s/trim spec) (s/upper-case opt)] [line nil])
        [op a b c text] (s/split line #"\s+" 5)
        text (if (= payload :view) text (or payload text))
        [op a b c] (map #(s/upper-case (or % "")) [op a b c])
        me (session cp tok) modes (:modes me)
        setm #(swap! (:live cp) assoc-in [tok :modes] %)
        resolve-mode (fn [m]
                       (let [[addr original] (ensure! (get modes m) "Mode not accessed")
                             current (mapping cp tok addr)]
                         (ensure! (= original current) "Mapping changed, ACCESS again")
                         (if (contains? (:read-modes me) m) (assoc current :mode "R") current)))]
    (case op
      "TAPE" (let [[_ dest subset verify] (re-matches #"TAPE UNPACK ([A-Z])(?: +[(]?(TEXT|BINARY))?(?: +[(]?(CHECK))?[)]?" (s/upper-case (s/trim line)))
                   _ (ensure! dest "TAPE UNPACK mode [(TEXT|BINARY] [CHECK]")
                   disk (resolve-mode dest)
                   [pos members] (het/archive (:tape me) subset)
                   result (fs/operate disk (if verify :tape-check :tape-install) nil members)]
               (when-not verify (swap! (:live cp) assoc-in [tok :tape] pos))
               result)
      "CMSFORMAT" (fs/operate (mapping cp tok a) :init nil nil)
      "ACCESS" (let [m (mapping cp tok a)
                     read-only (and (seq c) (re-matches #"\(?(?:RR|RO|READONLY)\)?" c))]
                 (ensure! (and (nil? text) (or (empty? c) read-only)) "ACCESS addr mode [(RR)]")
                 (ensure! (re-matches #"[A-Z]" b) "File mode A-Z required")
                 (fs/operate m :list nil nil)
                 (swap! (:live cp) update-in [tok :read-modes] (fnil (if read-only conj disj) #{}) b)
                 (setm (assoc modes b [a m])) :ok)
      "RELEASE" (do (ensure! (modes a) "Unknown file mode") (setm (dissoc modes a)) (swap! (:live cp) update-in [tok :read-modes] disj a) (when (= a (:current-mode me)) (swap! (:live cp) update tok dissoc :current-mode)) :ok)
      "FILELIST"
      ;; Only the interactive directory needs timestamps. Preserve plain file IDs for callers.
      (let [display (or display (when (= payload :view) "DATE"))
            fm (list-mode (cond (empty? a) "*" (empty? b) a (empty? c) "*" :else c))
            modes-to-read (if (= fm "*") (sort (keys modes)) [fm])
            nf (file-pattern (if (empty? b) "*" a))
            tf (file-pattern (if (empty? b) "*" b))]
        (ensure! (nil? text) "FILELIST [name type] [mode]")
        (let [stamps (when display (into {} (for [m modes-to-read]
                                              [m (fs/operate (resolve-mode m) (if (= payload :view) :directory-info :dates) nil nil)])))
              ids (vec (for [m modes-to-read
                   id (if (= payload :view) (sort (keys (stamps m))) (fs/operate (resolve-mode m) :list nil nil))
                   :let [[n ft] (s/split id #" ")]
                   :when (and (re-matches nf n) (re-matches tf ft))]
               (str id " " m)))
              fmt (fn [ms] (if ms (.format (java.time.format.DateTimeFormatter/ofPattern "yyyy-MM-dd HH:mm:ss")
                                           (.atZone (java.time.Instant/ofEpochMilli ms) java.time.ZoneOffset/UTC))
                             "---- -- -- --:--:--"))
              dates (when display (into {} (for [id ids :let [[n t m] (s/split id #" ")
                                                              [created changed flags recfm lrecl] (get-in stamps [m (str n " " t)])]]
                                             [id [(str (when (bit-test (or flags 0) 1) "~") (fmt changed))
                                                  (str (when (bit-test (or flags 0) 0) "~") (fmt created)) recfm lrecl]])))]
          (cond
            (nil? display) ids
            (= payload :view) (with-meta ids {:dates dates :all? (= display "ALLDATES")})
            :else (mapv (fn [id] (let [[u c] (dates id)]
                                   (str id "  LAST-CHANGED " u (when (= display "ALLDATES") (str "  CREATED " c))))) ids))))
      ("WRITE" "TYPE" "ERASE")
      (do (when (= op "WRITE") (ensure! text "Missing text"))
          (fs/operate (resolve-mode c) ({"WRITE" :write "TYPE" (if (= payload :stored) :stored :read) "ERASE" :erase} op)
                      (str a " " b)
                      ;; Keep binary envelopes and compiled modules in their original format.
                      (if (and (= op "WRITE") (string? text)
                               (not (re-find #"^ESA(?:BIN|TEXT|MOD|IR)1 " text)))
                        {:guest-text text} text))))))


(defn ^{:static true :edit "2026-12-20"} stored-member
  "Read a CMS file entry from disk assignment."
  [cp tok id]
  (ensure! (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" id) "Invalid CMS file ID")
  (locking cp (cms-command cp tok (str "TYPE " id) :stored)))


(defn ^{:static true :edit "2026-12-20"} write-member!
  "Writes a member under examination of the disk mode."
  [cp tok id text]
  (ensure! (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" id) "Invalid CMS file ID")
  (locking cp (cms-command cp tok (str "WRITE " id) {:transfer text})))


(defn ^{:static true :edit "2026-12-20"} mount-het!
  "Inserts a local HET image exclusively in the selected CMS session."
  [cp tok path]
  (locking cp
    (ensure! (= :cms (:system (session cp tok))) "CMS login required")
    (let [state (het/mount path)]
      (swap! (:live cp) assoc-in [tok :tape] state)
      (second (het/command state "TAPE STATUS" nil)))))


(defn- ^{:static true :edit "2026-12-20"} spool!
  "Processes the spool order of the session."
  [cp uid line]
  (let [db @(:state cp) [next-db result] (spool/execute db uid line)]
    (when-not (identical? db next-db) (commit! cp next-db)) result))


(defn- ^{:static true :edit "2026-12-24"} publish-records!
  "Publish one C or REXX spool file with the active device routing."
  [cp tok name rows]
  (locking cp
    (let [db @(:state cp) uid (:uid (session cp tok))
          q (if (= name "PUNCH") :punch :printer)
          {:keys [to class hold copies]} (get-in db [:users uid :spool-options q])
          [updated _] (spool/add db uid (or to uid) (if to :reader q)
                                 rows (or class "A") (boolean hold) (or copies 1))]
      (commit! cp updated))))


(defn- ^{:static true :edit "2026-12-20"} broadcast!
  "Deliver the message once per active session as MSG. The GUI preview does not consume a message."
  [cp actor text]
  (ensure! (and (not (s/blank? text)) (<= (count text) 4096)) "Invalid announcement")
  (let [notice {:type :msg :from actor :all true :text text :time (System/currentTimeMillis)}
        recipients (vals (swap! (:live cp)
                                (fn [sessions]
                                  (into {} (for [[token state] sessions]
                                             [token (-> state
                                                        (update :msg conj (assoc notice :to (:uid state)))
                                                        (assoc :notice notice))])))))]
    (doseq [recipient recipients :let [port (:display-port recipient) receive (when port @port)] :when receive]
      (receive notice))
    (log/record! cp actor "INFO" (str "MSG ALL " (count recipients)))
    {:delivered (count recipients)}))


(defn- ^{:static true :edit "2026-12-20"} operator!
  "Processes a privileged request in the operator context."
  [cp actor line & [route]]
  (let [db @(:state cp) route (or route "DIRECT")
        cmd (s/upper-case (s/trim (cmd/user-query line)))
        [_ victim detach] (re-matches #"FORCE\s+(?:USER\s+)?([A-Z0-9@$#]{1,8})(?:\s+(DISC|DISCO|DISCON|DISCONN|DISCONNE|DISCONNEC|DISCONNECT))?" cmd)
        admin? (or (and (= actor "OPERATOR") (rights/privileged? db actor))
                   (rights/main-delegated? db actor))
        action (cond
                 (re-find #"^CLI(?: +|$)" cmd)
                 (do (ensure! (and admin? (= "MSG" route)) "Operator delegation required") "LIVE CLI")
                 (and (not admin?) (= route "DIRECT") (re-find #"^QUERY +HOST(?: +|$)" cmd))
                 "PRIVATE HOST"
                 (hp/command? line)
                 (do (ensure! (and (#{"DIRECT" "MSG"} route)
                                   (or (and (= actor "OPERATOR") (rights/privileged? db actor))
                                       (rights/main-delegated? db actor))) "CP authorization required for HOST")
                     "HOST")
                 :else (rights/authorize! db actor (if detach (str "FORCE USER " victim) cmd) route))]
    (log/record! cp actor "INFO"
                 (str route " " (if (re-matches #"(GRANT|REVOKE|SET) [A-Z0-9@$#]{1,9}" action)
                                  action (if (rights/operations action) action "ADMIN"))))
    (cond
      (= action "PRIVATE HOST") (hp/private-listing db actor line)
      (= action "LIVE CLI") (live-admin/execute! (.toFile (.getParent (:path cp))) db
                                                #(commit! cp %) (rest (s/split cmd #" +")))
      (= action "HOST") (admin! cp line)
      (= action "MSG ALL") (broadcast! cp actor (nth (s/split (s/trim line) #"\s+" 3) 2 nil))
      detach (detach-console! cp (ensure! (online cp victim) "User offline"))
      victim (let [token (ensure! (online cp victim) "User offline")]
               (log/record! cp victim "INFO" "FORCE")
               (mvs/stop! (:mvs-state (session cp token)))
               (swap! (:live cp) dissoc token)
               (.notifyAll cp)
               {:forced victim})
      (= cmd "QUERY NAMES") (query-names cp)
      (= cmd "QUERY TIME") (esa390.GuestClock/time)
      (= cmd "QUERY USERID") (if (= route "DIRECT") actor "OPERATOR")
      :else (admin! cp cmd))))


(defn- ^{:static true :edit "2026-12-20"} operator-message!
  "Runs authorized operator jobs without a screen, checks the sender via the MSG route and puts the response with RC in its MSG queue."
  [cp tok actor body]
  (let [reply (try
                (let [v (operator! cp actor (s/replace-first (s/trim body) #"(?i)^(CP|ADMIN)\s+" "") "MSG")
                      reply {:rc 0 :result v}]
                  (if-let [rows (:query-lines (meta v))]
                    (query-response reply rows) reply))
                (catch Exception e
                  (log/record! cp actor "ERROR" "MSG OPERATOR REJECTED")
                  {:rc 8 :error (.getMessage e)}))]
    (when (get @(:live cp) tok)
      (swap! (:live cp) update-in [tok :msg] conj
             {:from "OPERATOR" :to actor :type :msg :text (or (:console-text (meta reply)) (pr-str reply)) :time (System/currentTimeMillis)}))
    reply))


(defn- ^{:static true :edit "2026-12-20"} eprop-request!
  "Ties the service to its own 191 and additionally checks each relayed command on behalf of the transmitter."
  [cp tok actor body]
  (let [db @(:state cp) et (ensure! (online cp "EPROP") "EPROP offline")
        ep (session cp et)
        _ (ensure! (:accept? ep) "EPROP SMSG disabled")
        [id args] (eprop/request db actor body)
        _ (ensure! (and (= "191" (get-in ep [:modes "A" 0]))
                        (= ["EPROP" "191"] (get-in db [:users "EPROP" :disks "191" :source])))
                   "EPROP requires its private 191/A")
        source (cms-command cp et (str "TYPE " id " EXEC A"))
        forward (fn [cmd]
                  (session cp tok)
                  (session cp et)
                  (let [line (s/replace-first (s/trim cmd) #"(?i)^(CP|ADMIN)\s+" "")]
                    (rights/authorize! @(:state cp) actor (s/upper-case line) "EPROP")
                    (operator-message! cp et "EPROP" line)))
        result (eprop/execute id args source forward)]
    (log/record! cp actor (if (zero? (:rc result)) "INFO" "ERROR") (str "EPROP " id " RC=" (:rc result)))
    (when (get-in @(:live cp) [tok :accept?])
      (swap! (:live cp) update-in [tok :smsg] conj
             {:from "EPROP" :to actor :type :smsg :text (pr-str result) :time (System/currentTimeMillis)}))
    (select-keys result [:rc :exec])))


(defn- ^{:static true :edit "2026-12-20"} dispatch-message
  "Separates the call, operator request and EPROP request. Normal SMSG only checks the reception of the destination."
  [cp tok me dest body kind]
  (let [actor (:uid me) db @(:state cp)]
    (cond
      (and (= :msg kind) (= "OPERATOR" dest) (re-find #"(?i)^SET +LOGIN +SCREEN " body))
      (let [[_ n ft mode] (re-matches #"(?i)SET +LOGIN +SCREEN +TO +(\S+)(?: +(\S+) +(\S+))?" body)]
        (ensure! (and (= actor "MAIN") (rights/main-delegated? db actor) n) "MAIN delegation required")
        (let [source (when-not (and (= "DEFAULT" (s/upper-case n)) (nil? ft))
                       (ensure! (and ft mode) "SET LOGIN SCREEN TO fn ft fm")
                       (cms-command cp tok (str "TYPE " (name! (s/upper-case n)) " " (name! (s/upper-case ft)) " " (list-mode mode))))]
          (signin/panel source)
          (log/record! cp actor "INFO" "MSG SET LOGIN SCREEN")
          {:rc 0 :result (commit! cp (assoc db :login-screen source))}))
      (and (= :msg kind) (= "ALL" dest)) (operator! cp actor (str "MSG ALL " body))
      (and (= :smsg kind) (= "OPERATOR" dest)) (throw (ex-info "Use MSG OPERATOR" {}))
      (and (= :smsg kind) (= "EPROP" dest)) (eprop-request! cp tok actor body)
      (and (= "OPERATOR" dest) (rights/allowed? db actor "MSG OPERATOR" [] "DIRECT"))
      (operator-message! cp tok actor body)
      :else (send! cp actor kind dest body))))
(declare route! cms-line! command! file-mode xedit! locked-command! editing?)


(def ^{:dynamic true :static false :edit "2026-12-20"} *script-level*
  "Current call depth of nested scripts."
  0)


(defn ^{:static true :edit "2026-12-20"} screen-line!
  "Outputs a line at the virtual terminal."
  [cp tok line]
  (locking cp
    (let [lines (vec (take-last 17 (concat (:say-lines (session cp tok))
                                          (map #(apply str %) (partition-all 78 (if (empty? line) " " line))))))
          data (mapcat (fn [i] (concat [17] (term/address (+ 321 (* i 80))) [29 240]
                                       (map #(if (< % 64) 64 %) (term/ebcdic (format "%-78s" (get lines i ""))))))
                       (range 17))]
      (swap! (:live cp) assoc-in [tok :say-lines] lines)
      (terminal! cp tok :write (concat [241 194] data)))))


(defn- ^{:static true :edit "2026-12-20"} script-source
  "Find the source text of the script you are calling."
  [cp tok name]
  (let [fm (some (fn [m] (when (some #{(str name " EXEC " m)}
                                    (cms-command cp tok (str "FILELIST " m))) m))
                 (sort (keys (:modes (session cp tok)))))]
    (cond fm [fm (cms-command cp tok (str "TYPE " name " EXEC " fm))]
          (#{"MARIA" "DBNEW" "DBTABLE" "DBINDEX" "DBALL" "DBTEST" "CICSREG" "ADMIN" "DIAGDEMO" "DIAGALL" "ISPFDEMO" "NOTE" "HETUNZIP" "HELLO" "TOTAL" "COUNT" "RXPANEL" "RECORDS" "PROFILE" "FILELIST"} name)
          ["S" (assets/text (str "CMS/" name (if (= name "COUNT") ".REXX" ".EXEC")))]
          :else (throw (ex-info "CMS EXEC file not found" {:file name})))))


(defn- ^{:static true :edit "2026-12-20"} resident!
  "Loads a private copy of the source text, removes it or lists the EXECs loaded in the CMS guest."
  [cp tok line]
  (locking cp
    (let [[_ op name type mode] (re-matches #"(EXECLOAD|EXECDROP|EXECLIST)(?:\s+([A-Z0-9@$#]{1,8})(?:\s+(EXEC|XEDIT)(?:\s+([A-Z]))?)?)?(?:\s+\(TRANSIENT\)?)?"
                                             (s/upper-case (s/trim line)))
          type (or type "EXEC") k [name type] loaded (:resident (session cp tok))]
      (ensure! (and op (if (= op "EXECLIST") (nil? name) name)) "EXECLOAD/EXECDROP name [EXEC|XEDIT [mode]] or EXECLIST")
      (case op
        "EXECLIST" (vec (sort (for [[[n t] [m _]] loaded] (str n " " t " " m))))
        "EXECDROP" (do (ensure! (and (get loaded k) (or (nil? mode) (= mode (first (get loaded k))))) "Not loaded")
                       (swap! (:live cp) update-in [tok :resident] dissoc k) {:rc 0 :name name})
        "EXECLOAD" (let [m (or mode (file-mode cp tok name type))
                         [fm src] (if m [m (cms-command cp tok (str "TYPE " name " " type " " m))]
                                    (do (ensure! (= type "EXEC") "Macro not found")
                                        (script-source cp tok name)))]
                     (swap! (:live cp) assoc-in [tok :resident k] [fm src])
                     {:rc 0 :name name :type type :mode fm})))))


(defn- ^{:static true :edit "2026-12-20"} load-macros!
  "Downloads available XEDIT macros from the embedded disks."
  [cp tok]
  (let [mapping (get-in (session cp tok) [:modes "A"])
        sources (when (= "191" (first mapping))
                  (into (sorted-map)
                    (for [id (cms-command cp tok "FILELIST A")
                          :let [[name type] (s/split id #" ")] :when (= "XEDIT" type)]
                      [name (cms-command cp tok (str "TYPE " id))])))]
    (swap! (:live cp) update tok assoc :xmacros sources :xmap mapping)
    (keys sources)))


(defn- ^{:static true :edit "2026-12-20"} cached-macro
  "Determines an already loaded editor macro."
  [cp tok name]
  (let [me (session cp tok)]
    (when (and (= (:xmap me) (get-in me [:modes "A"])) (get-in me [:xmacros name]))
      (ensure! (= (second (:xmap me)) (mapping cp tok "191")) "Mapping changed")
      (get-in me [:xmacros name]))))


(defn ^{:static true :edit "2026-12-20"} panel-dialog!
  "Shows protected and editable fields and waits for an AID button."
  [cp tok panel fields]
  (let [old (screen cp tok) screen-fn #(screen cp tok)
        terminal (fn [& args] (apply terminal! cp tok args))]
    (try
      (terminal :write (:stream panel))
      (cond
        (:panel-driver rx/*io*) ((:panel-driver rx/*io*) screen-fn terminal fields)
        (javax.swing.SwingUtilities/isEventDispatchThread)
        ((requiring-resolve 'esa390.display/panel-dialog!) screen-fn terminal)
        :else (rp/text-dialog screen-fn terminal fields))
      (ensure! (terminal :read) "No AID received")
      (finally (locking cp
                 (when (get @(:live cp) tok)
                   (swap! (:live cp) assoc-in [tok :terminal] old)))))))


(defn- ^{:static true :edit "2026-12-22"} cms-ispf-panel!
  "Display a CMS PANEL source member via ADDRESS ISPEXEC and assign fields by their names."
  [cp tok line vars]
  (let [[_ id] (re-matches #"(?i)DISPLAY\s+PANEL\(([A-Z0-9@$#]{1,8})\)" (s/trim line))
        id (some-> id s/upper-case)
        _ (ensure! id "DISPLAY PANEL(name)")
        fields (locking cp
                 (let [mode (ensure! (file-mode cp tok id "PANEL") "Panel member not found")]
                   (:fields (ps/parse-source (cms-command cp tok (str "TYPE " id " PANEL " mode))))))
        panel (term/build-panel fields)
        {:keys [key values]} (term/panel-result panel (panel-dialog! cp tok panel fields))]
    (rparse/assign vars "AID" (s/upper-case (name key)))
    (doseq [f (filter :input fields)] (rparse/assign vars (:id f) (get values (:id f) "")))
    {:rc (if (= key :enter) 0 8)}))


(declare load!)


(defn- ^{:static true :edit "2026-12-22"} diag-segment!
  "Allocate a private page for a CMS SEGMENT member without overriding existing guest data."
  [cp tok op name sub]
  (let [{:keys [cpu busy loaded diag-segments] :as me} (session cp tok)
        mem (:memory cpu) stored (get diag-segments name)
        valid (and stored (<= (+ (:start stored) 4096) (count mem))
                   (= (:data stored) (cms/storage cpu (:start stored) 4096)))
        file (when-not (or valid (= op "P"))
               (some (fn [mode]
                       (let [id (str name " SEGMENT " mode)]
                         (when (some #{id} (cms-command cp tok (str "FILELIST " mode))) id)))
                     (sort (keys (:modes me)))))
        bytes (when file (term/ebcdic (cms-command cp tok (str "TYPE " file))))
        data (when (and bytes (<= 1 (count bytes) 4096)) (into bytes (repeat (- 4096 (count bytes)) 0)))
        start (if valid (:start stored)
                (when (and data (not loaded) (not busy))
                  (some (fn [a] (when (and (not-any? #(= a (:start %)) (vals diag-segments))
                                          (every? zero? (cms/storage cpu a 4096))) a))
                        (range (* 4096 (dec (quot (count mem) 4096))) 4095 -4096))))
        result (fn [cc a] [cc (or a 0) (if a (+ a 4095) 0)])]
    (cond
      busy (result 3 nil)
      (= op "P") (if valid
                   (do (load! cp tok (:start stored) (repeat 4096 0))
                       (swap! (:live cp) update-in [tok :diag-segments] dissoc name)
                       (result 0 (:start stored)))
                   (do (swap! (:live cp) update-in [tok :diag-segments] dissoc name) (result 2 nil)))
      (#{"F" "X"} op) (result (cond valid 0 start 1 :else 2) start)
      valid (result 0 start)
      (nil? start) (result 2 nil)
      :else (do (load! cp tok start data)
                (swap! (:live cp) assoc-in [tok :diag-segments name] {:start start :data data :mode op})
                (result 0 start)))))


(defn- ^{:static true :edit "2026-12-22"} diag-language!
  "Save an operator's own aligned repository page; never interpret arbitrary bytes as executable CP code."
  [cp tok id addr]
  (let [{:keys [uid cpu busy]} (session cp tok) db @(:state cp)]
    (when-not (and (rights/privileged? db uid) (not busy) (zero? (mod addr 4096))
                   (<= 0 addr (- (count (:memory cpu)) 4096))
                   (or (get-in db [:language-repositories id]) (< (count (:language-repositories db)) 32)))
      (throw (ex-info "DMSREX475E Incorrect call to routine: repository authorization, alignment or quota" {:rc 20040})))
    (commit! cp (assoc-in db [:language-repositories id] {:owner uid :data (cms/storage cpu addr 4096)}))))


(defn- ^{:static true :edit "2026-12-24"} pool-data
  "Read only this emulator's GLOBALV format and refuse unrelated files."
  [cp tok pool]
  (let [id (str pool " GLOBALV A")]
    (if (seq (cms-command cp tok (str "FILELIST " id)))
      (let [text (cms-command cp tok (str "TYPE " id))
            _ (ensure! (s/starts-with? text "ESA390-GLOBALV-1 ") "Unrecognized GLOBALV file")
            data (edn/read-string (subs text (count "ESA390-GLOBALV-1 ")))]
        (ensure! (and (map? data) (every? string? (vals data))
                      (every? #(or (string? %) (and (vector? %) (= 2 (count %)) (every? string? %))) (keys data)))
                 "Invalid GLOBALV table")
        data)
      {})))


(defn- ^{:static true :edit "2026-12-24"} global-value!
  "Access CMS VALUE selectors through the session's GLOBALV table and disk permissions."
  [cp tok name value selector]
  (locking cp
    (let [[pool group extra] (s/split (s/upper-case (s/trim selector)) #"\s+")
          _ (ensure! (and (not extra) (#{"GLOBAL" "LASTING" "SESSION"} pool)) "Invalid VALUE selector")
          key (if (or (nil? group) (= group "UNNAMED")) name [group name])
          old (get-in (session cp tok) [:cms-options :values key] "")]
      (when (some? value)
        (when (not= pool "GLOBAL")
          (let [data (assoc (pool-data cp tok pool) key value)]
            (cms-command cp tok (str "WRITE " pool " GLOBALV A") (str "ESA390-GLOBALV-1 " (pr-str data)))))
        (swap! (:live cp) assoc-in [tok :cms-options :values key] value))
      old)))


(defn- ^{:static true :edit "2026-12-20"} run-script
  "Link the script interpreter to the guest commands."
  [cp tok op filename args & [exact-id callback]]
  (ensure! (< *script-level* 8) "CMS script nesting limit")
  (let [name (name! (s/replace filename #"\.EXEC$" ""))
        macro? (= op "XEDIT")
        [fm source] (if callback ["*" (:image callback)] (locking cp (if exact-id [(last (s/split exact-id #" ")) (cms-command cp tok (str "TYPE " exact-id))]
                                 (or (get-in (session cp tok) [:resident [name (if macro? "XEDIT" "EXEC")]])
                                   (if macro?
                                  (if-let [src (or (cached-macro cp tok name) (when (and (or (xe/standard-macros name) (#{"FLACT" "FLINIT"} name)) (not (file-mode cp tok name "XEDIT"))) (assets/text (str "CMS/" name ".XEDIT"))))] ["A" src]
                                   (let [m (file-mode cp tok name "XEDIT")]
                                    [m (cms-command cp tok (str "TYPE " name " XEDIT " m))]))
                                  (script-source cp tok name))))))
        ;; The unchanged laboratory profile from 0.28 activated SMSG automatically.
        source (if (and (= name "PROFILE") (= source "/* REXX */\nsay 'CMS LAB READY'\naddress CMS 'SET SMSG ON'\nexit rc"))
                 (s/replace source "SET SMSG ON" "SET SMSG OFF") source)
        lang (case op ("XEDIT" "REXX") :rexx "EXEC2" :exec2
                   (if (re-find #"^\s*/\*" source) :rexx :exec2))
        external rx/*io*
        maria (esa390.sql.MariaAdmin.)
        scheme (atom nil)
        host-selection (atom {})
        vsam-bindings (atom {})
        io {:panel-driver (:panel-driver external) :queue (:input-queue (session cp tok))
            :maria-admin
            (fn [text vars]
              (let [me (session cp tok) db @(:state cp)]
                (try
                  (try
                    (ensure! (and (= :cms (:system me)) (not callback) (not macro?))
                             "CMS session required")
                    (if (= "MAIN" (:uid me))
                      (do (ensure! (rights/main-delegated? db "MAIN") "MAIN delegation required")
                          (racf/authorize! db "MAIN" "FACILITY" "ESA.MARIADB.ADMIN" "ALTER"))
                      (racf/require-delegation! db (:uid me) "ESA.MARIADB.ADMIN" "ALTER"))
                    (catch clojure.lang.ExceptionInfo _
                      (.close maria)
                      (throw (java.sql.SQLException. "Access denied" "42501"))))
                  (let [rows (vec (.issue maria text))]
                    (rparse/assign vars "SQLSTATE" "00000")
                    (rparse/assign vars "SQLCODE" 0)
                    {:rc 0 :output rows})
                  (catch java.sql.SQLException ex
                    (let [state (or (.getSQLState ex) "HY000") code (- (max 1 (.getErrorCode ex)))]
                      (rparse/assign vars "SQLSTATE" state)
                      (rparse/assign vars "SQLCODE" code)
                      {:rc 8 :error (str "MariaDB SQLSTATE=" state " SQLCODE=" code)})))))
            :cards (:execio-cards (session cp tok))
            :environment-control #(environment-control cp tok % (atom []))
            :list-sink (:list-sink callback) :list-input (:list-input callback)
            :rx-request (:request callback)
            :address-dispatch (fn [name line]
                                (if (= "S48LOCAL" name)
                                  (let [uid (:uid (session cp tok))]
                                    (try
                                      ;; Revocation also stops the next request in an existing EXEC.
                                      (when (and (not= line "CLOSE")
                                                 (not (hp/scheme-trusted? @(:state cp) uid)))
                                        (when-let [worker @scheme]
                                          (.close ^esa390.c.SchemeSession worker)
                                          (reset! scheme nil))
                                        (throw (java.io.IOException. "Scheme 48 access denied")))
                                      (cond
                                        (and (= line "OPEN") (nil? @scheme))
                                        (do (reset! scheme (esa390.c.SchemeSession. uid (boolean (hp/scheme-trusted? @(:state cp) uid)))) {:rc 0})
                                        (and @scheme (s/starts-with? line "FILE "))
                                        (let [[fnm ft mode extra] (s/split (s/upper-case (s/trim (subs line 5))) #"\s+" 4)
                                              _ (ensure! (nil? extra) "SCHEME48 [fn [ft [fm]]]")
                                              n (name! fnm) t (name! (or ft "S48"))
                                              fm (list-mode mode)
                                              source (locking cp
                                                       (let [disk (if (= fm "*") (file-mode cp tok n t) fm)]
                                                         (ensure! disk "Scheme CMS file not found")
                                                         (cms-command cp tok (str "TYPE " n " " t " " disk))))]
                                          (ensure! (string? source) "Expected CMS text")
                                          {:rc 0 :output (.loadSource ^esa390.c.SchemeSession @scheme source)})
                                        (= line "CLOSE")
                                        (do (when-let [worker @scheme] (.close ^esa390.c.SchemeSession worker))
                                            (reset! scheme nil) {:rc 0})
                                        (and @scheme (s/starts-with? line "EVAL "))
                                        {:rc 0 :output [(.evaluate ^esa390.c.SchemeSession @scheme (subs line 5))]}
                                        :else {:rc 8 :output ["Invalid Scheme request"]})
                                      (catch Exception e {:rc 8 :output [(or (.getMessage e) "Scheme 48 unavailable")]})))
                                (env/dispatch tok (:environments (session cp tok)) name line
                                              #(c-driver cp tok %1 %2) (:system-environments cp)
                                              (fn [member image request]
                                                (run-script cp tok "REXX" member (:command request)
                                                            nil {:image image :request request})))))
            :vsam-command (fn [line vars]
                            (locking cp (vio/issue (td/view cp tok) (:uid (session cp tok)) vsam-bindings vars line)))
            :host-command (fn [line]
                            ((requiring-resolve 'esa390.host-transfer/issue) cp tok line host-selection))
            :reader #(locking cp (:lines (spool! cp (:uid (session cp tok)) "READ RDR")))
            :publish #(publish-records! cp tok %1 %2)
            :attributes (fn [id] (let [m (stored-member cp tok id)]
                                   (when (map? m) (select-keys m [:recfm :lrecl]))))
            :write-records (fn [id text attrs]
                             (locking cp (cms-command cp tok (str "WRITE " id) {:editor-data text :attrs attrs})))
            :filedd #(cli/filedd (session cp tok) %)
            :diag (fn [f args]
                    (locking cp
                      (let [me (session cp tok)]
                        (diag/invoke {:me me :cp #(locked-command! cp tok %)
                                      :disks (get-in @(:state cp) [:users (:uid me) :disks])
                                      :emsg (:emsg me) :language (:language me) :spool (:spool @(:state cp))
                                      :segment! #(diag-segment! cp tok %1 %2 %3)
                                      :save-language! #(diag-language! cp tok %1 %2)
                                      :copies! (fn [id n] (commit! cp (assoc-in @(:state cp) [:spool id :copies] n)))}
                                     f args))))
            :pipe-engine true :tcpip-enabled true
            :initial-env (if macro? "XEDIT" "CMS") :default-env (if macro? "XEDIT" "COMMAND")
            :route-command (fn [env line vars]
                             (let [[head tail] (s/split (s/trim line) #"\s+" 2)
                                   op (s/upper-case head)]
                               (cond
                                 (and (= env "CP") (= op "AUTOLOG") (:autolog callback)) ((:autolog callback) tail)
                                 (= env "CP") (locked-command! cp tok line)
                                 (#{"ISPF" "ISPEXEC"} env) (cms-ispf-panel! cp tok line vars)
                                 (and (= env "COMMAND") (= op "XEDIT") (editing? cp tok)) (xedit! cp tok tail vars)
                                 (= env "COMMAND") (route! cp tok line vars)
                                 :else (cms-line! cp tok line vars))))
            :panel-io #(panel-dialog! cp tok %1 %2)
            :xedit #(xedit! cp tok %1 %2)
            :global-value #(global-value! cp tok %1 %2 %3)
            :userid (:uid (session cp tok)) :source-id (str "CMS COMMAND " name (if macro? " XEDIT " " EXEC ") fm)
            :arguments (if args [args] [])
            :input (or (:input external)
                       (fn [] (if (javax.swing.SwingUtilities/isEventDispatchThread)
                                (javax.swing.JOptionPane/showInputDialog (str (last (:say-lines (session cp tok))) "  /  REXX input"))
                                (read-line))))
            :say (if callback (constantly nil)
                   (fn [line] (when-not (:editor (session cp tok)) (screen-line! cp tok line))
                     (when-let [f (:echo external)] (f line))))
            :read-file (fn [id] (locking cp
                         (let [[_ _ mode] (s/split id #" ")]
                           (when (some #{id} (cms-command cp tok (str "FILELIST " mode)))
                             (cms-command cp tok (str "TYPE " id))))))
            :write-file (fn [id data] (locking cp (cms-command cp tok (str "WRITE " id) data)))}]
    (binding [*script-level* (inc *script-level*) env/*scope* (env/enter tok) rx/*io* (merge external io)]
      (try
       (let [r (script/execute lang source (if args (s/split args #"\s+") []) #(command! cp tok %))]
        (when (= lang :exec2) (doseq [x (:output r)] ((:say io) x)))
        r)
       (finally (.close maria) (when-let [worker @scheme] (.close ^esa390.c.SchemeSession worker)))))))


(defn- ^{:static true :edit "2026-12-20"} startup!
  "Performs start processing including PROFILE EXEC."
  [cp tok]
  (let [uid (:uid (session cp tok))]
    (doseq [[addr mode] [["191" "A"] ["192" "B"] ["193" "C"] ["195" "P"]]
            :when (and (= :cms (:system (session cp tok)))
                       (get-in @(:state cp) [:users uid :disks addr]))]
      (try (locking cp (cms-command cp tok (str "ACCESS " addr " " mode))) (catch Exception _ nil)))
    (when (and (= uid "OPERATOR") (= :cms (:system (session cp tok))))
      (when-let [addr (:sysprof-owner @(:state cp))]
        (when (not= addr "191")
          (locking cp (cms-command cp tok (str "ACCESS " addr " D"))))))
    (when (and (= uid "MAIN") (= :cms (:system (session cp tok))))
      (when-let [addr (:sysprof-link @(:state cp))]
        (when (= ["OPERATOR" (:sysprof-owner @(:state cp))] (get-in @(:state cp) [:users uid :disks addr :source]))
          (locking cp (cms-command cp tok (str "ACCESS " addr " D"))))))
    (when (= :cms (:system (session cp tok)))
     (when (get-in (session cp tok) [:modes "A"])
       ;; FILELIST and TYPE open a shared volume. Serialize them with ACCESS on other consoles.
       (try (let [lasting (locking cp (pool-data cp tok "LASTING"))]
              (swap! (:live cp) assoc-in [tok :cms-options :values] lasting))
            (catch Exception _ (log/record! cp uid "ERROR" "GLOBALV READ"))))
     (let [status (try (select-keys (run-script cp tok "EXEC" "PROFILE" nil) [:rc :language :output])
                      (catch Exception e {:rc 16 :error (.getMessage e)}))]
      (locking cp (session cp tok) (swap! (:live cp) assoc-in [tok :profile] status))))
    tok))


(defn- ^{:static true :edit "2026-12-20"} receive-vse!
  "Takes a VSE return from the virtual reader."
  [cp tok arg]
  (let [uid (:uid (session cp tok))
        save (fn [id data]
               (ensure! (not (some #{id} (cms-command cp tok (str "FILELIST " (last id)))))
                        "CMS target exists")
               (cms-command cp tok (str "WRITE " id) data))
        [db result] (station/receive @(:state cp) uid arg save)]
    (commit! cp db) result))


(defn- ^{:static true :edit "2026-12-20"} submit-vse!
  "Passes the selected CMS file to the VSE batch station."
  [cp tok operands]
  (let [[_ file type mode target] (re-matches #"(?i)([A-Z0-9@$#]{1,8})(?:\s+(JCL)(?:\s+([A-Z]))?)?\s+TO\s+([A-Z0-9@$#]{1,8})" operands)
        _ (ensure! file "SUBMIT name JCL A TO userid")
        fm (or mode "A")
        read! (fn [name ft] (cms-command cp tok (str "TYPE " (name! name) " " ft " " fm)))
        [db status] (station/submit @(:state cp) (:uid (session cp tok)) target (read! file "JCL")
                                    (fn ([name] (read! name "ASSEMBLE")) ([name type] (read! name type))))]
    (commit! cp db)
    (if-let [dest (:target status)]
      (try (assoc status :saved (receive-vse! cp tok (str (:reader-id status) " " dest)))
           (catch Exception e (assoc status :pending (.getMessage e))))
      status)))


(defn- ^{:static true :edit "2026-12-20"} local-batch!
  "Start a local batch order."
  [cp tok op arg]
  (let [db @(:state cp) uid (:uid (session cp tok)) u (user db uid)
        _ (ensure! (= :vse (:system u)) "Log on to the VSE service user")
        name (name! arg)
        phase? (#{"RUN" "CRUN"} op)
        _ (when phase? (ensure! (get-in u [:phases name]) "No installed phase"))
        source (cond
                 (= op "CC") (str "// JOB CBUILD\n// EXEC CC,SOURCE=" name "\n// EXEC LNKEDT,PHASE=" name "\n/&")
                 phase? (str "// JOB RUN" "\n// EXEC " name "\n/&")
                 :else (ensure! (get-in u [:decks name]) "Job not installed. Submit it from CMS first"))
        [next-db r] (station/submit db uid uid source (fn
                                           ([_] (throw (ex-info "Submit assembler source from CMS" {})))
                                           ([n ft] (ensure! (get-in u [:c-library [n ft]]) (str "Missing VSE member " n " " ft)))))]
    (commit! cp next-db)
    (receive-vse! cp tok (str (:reader-id r)))))


(defn- ^{:static true :edit "2026-12-20"} mvs-target
  "Checks sender permission before accessing the remote guest."
  [cp uid target]
  (let [spec (user @(:state cp) target)]
    (ensure! (= uid (get-in spec [:mvs :sender])) "Unauthorized MVS sender")
    [(:mvs-state (session cp (ensure! (online cp target) "MVS offline"))) spec]))


(defn- ^{:static true :edit "2026-12-20"} service!
  "Distributes user input within the locked CP context."
  [cp tok line]
  (locking cp
    (let [{:keys [uid cpu] :as me} (session cp tok)
          line (s/replace-first (s/trim line) #"(?i)^CP\s+" "")
          [cmd arg rest] (s/split (s/trim line) #"\s+" 3)
          op (s/upper-case cmd) db @(:state cp) spec (user db uid)
          upper (s/upper-case (or arg ""))]
      (when (#{"LOGOFF" "DEFINE"} op) (ensure! (not (:busy me)) "CPU busy"))
      (case op
        ("GCL" "JCL" "TCL" "RUN") (local-batch! cp tok op upper)
        "SUBMIT" (if (re-find #"(?i)\sTO\s" line)
                   (let [operands (s/upper-case (second (s/split line #"\s+" 2)))
                         [_ n ft fm dest] (re-matches #"(\S+)\s+(JCL|ASSEMBLE)\s+([A-Z])\s+TO\s+(\S+)" operands)]
                     (if (get-in db [:users dest :mvs])
                       (let [[state guest] (mvs-target cp uid dest)]
                         (mvs/submit! state (:pool cp)
                                      (assoc guest :publish!
                                        (fn [item cancelled?]
                                          (locking cp
                                            (let [[live spec] (mvs-target cp uid dest)]
                                              (ensure! (and (identical? live state) (not (cancelled?))
                                                            (= (:mvs spec) (:mvs guest))) "Stale MVS job")
                                              (commit! cp (update-in @(:state cp) [:users dest :cics] lib/publish item))))))
                                      (name! n) ft
                                      (cms-command cp tok (str "TYPE " n " " ft " " fm))))
                       (submit-vse! cp tok operands)))
                   (submit-reader! cp tok arg (case (s/upper-case rest) "MVS" :mvs "VSE" :vse)))
        "ADMIN" (operator! cp uid (second (s/split line #"\s+" 2)))
        ("CMSFORMAT" "ACCESS" "RELEASE" "FILELIST" "TYPE" "WRITE" "ERASE") (cms-command cp tok line)
        ("PUNCH" "PRINT" "SPOOL" "READ" "HOLD" "FREE" "PURGE" "TRANSFER" "DRAIN" "START") (spool! cp uid line)
        "MSG" (do (ensure! (and arg rest) "Expected recipient and text")
                   (dispatch-message cp tok me upper rest :msg))
        ("SMSG" "NOTE") (do (ensure! (and arg rest) "Expected recipient and text")
                                  (if (and (= op "SMSG") (= upper "SYSLOG"))
                                    (let [rows (log/report cp uid rest)
                                          [next-db receipt] (spool/add db "SYSLOG" uid :reader rows "L" false 1)]
                                      (commit! cp next-db) receipt)
                                    (if (= op "SMSG") (dispatch-message cp tok me upper rest :smsg) (send! cp uid :note arg rest))))
        "Z" (let [flag (if (= upper "SMSG") (s/upper-case (or rest "")) (when-not rest upper))]
              (ensure! (#{"ON" "OFF"} flag) "Z SMSG ON|OFF")
              (swap! (:live cp) assoc-in [tok :accept?] (= flag "ON")) :ok)
        "SET" (cond
                (#{"CLOCK" "TIMEZONE" "ZONE"} upper)
                (do (ensure! (or (rights/main-delegated? db uid) (rights/privileged? db uid))
                             "CP authorization required for SET CLOCK")
                    (let [zone (esa390.GuestClock/validate rest)]
                      (esa390.GuestClock/change zone #(commit! cp (assoc db :clock-zone zone)))))
                (= upper "CODEPAGE")
                (do
                  (ensure! (or (rights/main-delegated? db uid) (rights/privileged? db uid))
                           "CP authorization required for SET CODEPAGE")
                  (let [page (esa390.CodePage/validate rest)]
                    (commit! cp (assoc db :codepage page))
                    (str "CODEPAGE CP" page (if (= page (esa390.CodePage/id)) " ACTIVE" " SAVED - RESTART REQUIRED"))))
                :else (if (= upper "EMSG")
                (let [v (s/upper-case (or rest ""))]
                  (ensure! (#{"ON" "OFF" "CODE" "TEXT"} v) "SET EMSG ON|OFF|CODE|TEXT")
                  (reset! (:emsg me) v) :ok)
                (if (= upper "PRIVILEGE") (operator! cp uid line) (let [flag (s/upper-case (or rest ""))]
                (ensure! (and (= upper "SMSG") (#{"ON" "OFF"} flag)) "SET SMSG ON|OFF")
                (swap! (:live cp) assoc-in [tok :accept?] (= flag "ON")) :ok))))
        "QUERY" (case upper
                  "TDISK" (td/listing me)
                  ("CLOCK" "TIMEZONE" "ZONE")
                  (if rest
                    (let [[_ prefix] (re-matches #"(?i)LIST(?:\s+(\S+))?" rest)]
                      (ensure! _ "QUERY CLOCK [LIST [prefix]]")
                      (esa390.GuestClock/list (or prefix "")))
                    (esa390.GuestClock/query))
                  "CODEPAGE" (if (= "LIST" (some-> rest s/upper-case))
                               (esa390.CodePage/supported)
                               (do (ensure! (nil? rest) "QUERY CODEPAGE [LIST]")
                                 (let [active (esa390.CodePage/id) next-page (get db :codepage "037")]
                                   (str "CODEPAGE CP" active " ACTIVE"
                                        (when (not= active next-page) (str " - NEXT START CP" next-page))))))
                  "EMSG" @(:emsg me)
                  "LANGUAGE" @(:language me)
                  "IO" (hio/status)
                  "RIGHTS" (if (or (nil? rest) (= uid (s/upper-case rest)))
                             (grant-report db uid) (operator! cp uid line))
                  ("PHASES" "JOBS")
                  (let [id (s/upper-case (or rest uid)) target (user db id)]
                    (ensure! (or (= id uid) (get-in target [:vse :senders uid])) "Not authorized")
                    (vec (sort (keys (get target (if (= upper "JOBS") :decks :phases))))))
                  ("VTOC" "LISTCAT") (station/directory db uid (s/upper-case (or rest uid)) upper)
                  "VSE" (into {} (for [[id u] (:users db)
                                       :when (or (get-in u [:vse :senders uid]) (and (:vse u) (= uid id)))]
                                   [id (select-keys (:vse u) [:address :serial])]))
                  "SYSTEM" (:system me)
                  "PROFILE" (:profile me)
                  ("USER" "USERS" "DIRECTORY" "NAMES" "TIME") (operator! cp uid line)
                  "STORAGE" {:bytes (count (:memory cpu)) :max (:max spec)}
                  "DISK" (query-response (:disks spec {})
                           (cons "VDEV LABEL    STAT BLOCKS"
                             (for [[addr disk] (sort (:disks spec))]
                               (format "%-4s %-8s %-4s %s" addr (:volume disk) (:mode disk) (:length disk)))))
                  ("RDR" "READER" "PUN" "PUNCH" "PRT" "PRINTER") (spool! cp uid line)
                  "USERID" uid
                  "SMSG" (:accept? me)
                  (throw (ex-info "Unknown QUERY operand" {})))
        "DETACH" (if (= "DISK" upper) (operator! cp uid line) (do (ensure! (and (nil? rest) (not (:busy me))) "DETACH addr") (td/detach! cp tok upper)))
        "DEFINE" (if (= upper "T3390") (td/define! cp tok rest) (let [n (size (s/upper-case (or rest "")))]
                   (ensure! (and (= upper "STORAGE") (<= n (:max spec))) "Storage denied")
                   (swap! (:live cp) update tok #(-> % (assoc :cpu (fresh n) :diag-segments {}) (dissoc :loaded))) :ok))
        "RECEIVE" (case upper
                    "MVS" (let [[target id] (s/split (s/upper-case (or rest "")) #"\s+")]
                            (mvs/report (first (mvs-target cp uid target)) id))
                    "VSE" (receive-vse! cp tok rest)
                    "NOTE" (let [notes (get-in db [:notes uid] [])]
                             (commit! cp (update db :notes dissoc uid)) notes)
                    ("MSG" "SMSG") (let [k (keyword (s/lower-case upper))]
                                     (swap! (:live cp) assoc-in [tok k] []) (k me))
                    (throw (ex-info "Use RECEIVE MSG, SMSG or NOTE" {})))
        ("DISC" "DISCO" "DISCON" "DISCONN" "DISCONNE" "DISCONNEC" "DISCONNECT")
        (do (ensure! (and (nil? rest) (or (nil? arg) (= upper "HOLD"))) "Usage: DISCONNECT [HOLD]")
            (detach-console! cp tok))
        "LOGOFF" (do (mvs/stop! (:mvs-state me)) (log/record! cp uid "INFO" "LOGOFF") (swap! (:live cp) dissoc tok) :ok)
        (operator! cp uid line)))))
(declare run! load! assemble-program)


(defn- ^{:static true :edit "2026-12-20"} file-mode
  "Determines the CMS disk letter."
  [cp tok name type]
  (some #(when (some #{(str name " " type " " %)} (cms-command cp tok (str "FILELIST " %))) %)
        (sort (keys (:modes (session cp tok))))))


(defn- ^{:static true :edit "2026-12-20"} cms-read
  "Read the specified CMS file in the session context."
  [cp tok name type]
  (let [mode (ensure! (file-mode cp tok name type) (str "Missing " name " " type))]
    (cms-command cp tok (str "TYPE " name " " type " " mode))))


(defn ^{:static true :edit "2026-12-20"} import-text!
  "Transfers text to the guest file system."
  [cp tok name data]
  (locking cp
    (let [file (module/text-file data) cards (module/cards file)]
      (cms-command cp tok (str "WRITE " (name! (s/upper-case name)) " TEXT A") file)
      {:rc 0 :cards (count cards)})))


(defn- ^{:static true :edit "2026-12-20"} new-load
  "Prepare the loading of a new module."
  [cp tok name image]
  (let [me (session cp tok) n (count (get-in me [:cpu :memory]))
        obj (assoc (module/validate image n) :name name)]
    (load! cp tok 0 (:bytes obj))
    (swap! (:live cp) update tok assoc :loaded obj :diag-segments {})
    {:rc 0 :name name :size (count (:bytes obj)) :entry (:entry obj) :symbols (:symbols obj)}))


(declare assert-writable!)


(defn- ^{:static true :edit "2026-12-22"} fortran-compile!
  "Compile a CMS FORTRAN member into the local guest TEXT representation."
  [cp tok arg args]
  (let [name (name! (s/upper-case (or arg "")))
        [_ mode] (re-matches #"([A-Z])1?" (s/upper-case (or args "A")))
        _ (ensure! mode "FORTVS name [mode]")
        id (str name " TEXT " mode)
        source (cms-command cp tok (str "TYPE " name " FORTRAN " mode))
        deck (Fortran77/compile source)]
    (assert-writable! cp tok id)
    (cms-command cp tok (str "WRITE " id) deck)
    {:rc 0 :output [id]}))


(defn- ^{:static true :edit "2026-12-27"} list-service
  "Stage cells for one open. Isolate input and the last result in this guest invocation."
  [cp tok]
  (let [result (atom nil) pending (atom {})]
    (fn [action operand]
      (case action
        "lstput"
        (let [[address value] (s/split operand #"\x00" 2)
              [_ row col] (re-matches #"([1-9][0-9]{0,5}|1000000)\.([A-Z][A-Z0-9_]*)" (s/upper-case (s/trim address)))
              cell [row col]]
          (cond
            (or (not row) (nil? value) (re-find #"[\p{Cntrl}]" value)) "16"
            (or (> (count value) 1024) (> (count col) 80)
                (and (>= (count @pending) 4096) (not (contains? @pending cell)))) "28"
            :else (do (swap! pending assoc cell value) "0")))
        "lstopen"
        (let [key (s/upper-case (s/trim operand))
              cells (first (reset-vals! pending {}))]
          (reset! result nil)
          (try
            (ensure! (re-matches #"[A-Z0-9@$#]{1,8}" key) "Invalid panel name")
            (let [snapshot (atom nil)
                  reply (run-script cp tok "REXX" "LSTOPEN" nil nil
                                    {:image (str "/* REXX */\ncall ListControl '" key " A'\nexit 0")
                                     :list-input cells :list-sink snapshot})]
              (if (and (= 0 (:rc reply)) @snapshot)
                (do (reset! result @snapshot) "0")
                (str (if (zero? (:rc reply)) 8 (:rc reply)))))
            (catch Exception _ "8")))
        "lstget" (if-let [lookup @result] (lookup (s/upper-case (s/trim operand))) "")
        "16"))))


(defn- ^{:static true :edit "2026-12-22"} fortran-run!
  "Bind the interpreter to CMS disk mappings, keyboard and console for this run."
  [cp tok deck]
  (let [output (atom []) size (atom 0)
        lists (list-service cp tok)
        devices (reify Fortran77$Devices
                  (fortranListCall [_ op key] (lists op key))
                  (input [_] (when-let [f (:input rx/*io*)] (f)))
                  (print [_ line]
                    (ensure! (and (< (count @output) 4000) (<= (swap! size + (count line)) 1048576)) "Output limit")
                    (swap! output conj line)
                    (when-let [echo (:echo rx/*io*)] (echo line)))
                  (read [_ id]
                    (locking cp
                      (when (seq (cms-command cp tok (str "FILELIST " id)))
                        (cms-command cp tok (str "TYPE " id)))))
                  (write [_ id data]
                    (locking cp
                      (assert-writable! cp tok id)
                      (when-let [len (and (seq (cms-command cp tok (str "FILELIST " id)))
                                          (:lrecl (stored-member cp tok id)))]
                        (ensure! (every? #(<= (count %) len) (s/split-lines data)) "Record too long"))
                      (cms-command cp tok (str "WRITE " id) data))))]
    (locking cp
      (ensure! (not (:busy (session cp tok))) "CPU busy")
      (swap! (:live cp) assoc-in [tok :busy] true))
    (try
      (let [rc (Fortran77/run deck devices)] {:rc rc :response @output})
      (finally (locking cp
                 (when (get @(:live cp) tok)
                   (swap! (:live cp) assoc-in [tok :busy] false)))))))


(defn- ^{:static true :edit "2026-12-22"} cobol-compile!
  "Compile a CMS COBOL member into a validated interpreter TEXT deck."
  [cp tok arg args]
  (let [name (name! (s/upper-case (or arg "")))
        [_ mode] (re-matches #"([A-Z])1?" (s/upper-case (or args "A")))
        _ (ensure! mode "COBOL name [mode]")
        id (str name " TEXT " mode)
        source (cms-command cp tok (str "TYPE " name " COBOL " mode))
        deck (Cobol72/compile source
                              (reify java.util.function.Function
                                (apply [_ member]
                                  (let [n (name! member)
                                        m (or (when (some #{(str n " COPY " mode)}
                                                          (cms-command cp tok (str "FILELIST " mode))) mode)
                                              (file-mode cp tok n "COPY"))]
                                    (when m (cms-command cp tok (str "TYPE " n " COPY " m)))))))]
    (assert-writable! cp tok id)
    (cms-command cp tok (str "WRITE " id) deck)
    {:rc 0 :output [id]}))


(defn- vsam-input
  "Return a read-only CMS DD snapshot. Never treat a VSAM assignment as a CMS file."
  [cp tok id]
  (let [[addr ds] (s/split (subs id 5) #" ")]
    (vio/private-pack (td/view cp tok) (:uid (session cp tok)) addr
      (fn [v] (with-open [h (vsam/open v ds)]
                (s/join "\n" (map vsam/text (vsam/scan h))))))))

(defn- ^{:static true :edit "2026-12-22"} cobol-run!
  "Run one COBOL deck with fresh working storage and the current CMS console."
  [cp tok deck]
  (let [output (atom []) size (atom 0)
        lists (list-service cp tok)
        devices (reify Cobol72$Devices
                  (listCall [_ op key] (lists op key))
                  (input [_] (when-let [f (:input rx/*io*)] (f)))
                  (print [_ line]
                    (ensure! (and (< (count @output) 4000) (<= (swap! size + (count line)) 1048576)) "Output limit")
                    (swap! output conj line)
                    (when-let [echo (:echo rx/*io*)] (echo line)))
                  (resolve [_ assignment output]
                    (locking cp
                      (let [id (if (s/starts-with? assignment "DD:")
                                 (get-in (session cp tok) [:cms-options :dd (subs assignment 3)])
                                 assignment)]
                        (ensure! id "Undefined COBOL FILEDEF")
                        (when output (ensure! (not (s/starts-with? id "VSAM:")) "VSAM input only") (assert-writable! cp tok id))
                        id)))
                  (read [_ id]
                    (locking cp
                      (if (s/starts-with? id "VSAM:") (vsam-input cp tok id)
                        (when (seq (cms-command cp tok (str "FILELIST " id)))
                        (cms-command cp tok (str "TYPE " id))))))
                  (program [_ member]
                    (locking cp
                      (let [n (name! member)]
                        (when-let [m (file-mode cp tok n "TEXT")]
                          (cms-command cp tok (str "TYPE " n " TEXT " m))))))
                  (write [_ id records]
                    (locking cp
                      (assert-writable! cp tok id)
                      (when-let [len (and (seq (cms-command cp tok (str "FILELIST " id)))
                                          (:lrecl (stored-member cp tok id)))]
                        (ensure! (every? #(<= (count %) len) (s/split-lines records)) "Record too long"))
                      (cms-command cp tok (str "WRITE " id) records))))]
    (locking cp
      (ensure! (not (:busy (session cp tok))) "CPU busy")
      (swap! (:live cp) assoc-in [tok :busy] true))
    (try
      {:rc (Cobol72/run deck devices) :response @output}
      (finally (locking cp
                 (when (get @(:live cp) tok)
                   (swap! (:live cp) assoc-in [tok :busy] false)))))))


(defn- ^{:static true :edit "2026-12-20"} start-loaded
  "Start the previously loaded program entry."
  [cp tok label args]
  (let [loaded (ensure! (:loaded (session cp tok)) "LOAD or LOADMOD first")]
    (cond
      (:cobol loaded)
      (do (ensure! (or (nil? label) (= label "*")) "Use START for COBOL")
          (cobol-run! cp tok (:cobol loaded)))
      (:fortran loaded)
      (let [deck (:fortran loaded)] (ensure! (or (nil? label) (= label "*")) "Use START for FORTRAN")
          (fortran-run! cp tok deck))
      :else
      (let [addr (if (or (nil? label) (= label "*")) (:entry loaded)
                   (ensure! (get (:symbols loaded) label) "Unknown entry point"))
            image (assoc loaded :entry addr :args args)
            result (run! cp tok nil image)]
        (assoc result :rc (get-in result [:gpr 15]))))))


(defn- ^{:static true :edit "2026-12-20"} assemble-file!
  "Read the CMS source file and write the selected outputs."
  [cp tok line]
  (let [[_ source mode option layout out dest] (re-matches
        #"ASSEMBLE\s+([A-Z0-9@$#]+)(?:\s+ASSEMBLE)?(?:\s+([A-Z]))?(?:\s*\(\s*(TEXT|TXT|IR|INTERPRETER|BOTH)(?:\s+(FIXED|FREE|AUTO))?(?:\s+OUTPUT\s+([A-Z0-9@$#]+)(?:\s+([A-Z]))?)?\s*\)?)?"
        (s/upper-case (s/trim line)))
        _ (ensure! source "ASSEMBLE name [ASSEMBLE mode] (TEXT|TXT|IR|INTERPRETER|BOTH [FIXED|FREE|AUTO] [OUTPUT name [mode]]")
        name (name! source) target (name! (or out name)) drive (or dest "A")
        src (if mode (cms-command cp tok (str "TYPE " name " ASSEMBLE " mode))
                (cms-read cp tok name "ASSEMBLE"))
        ;; Index CMS members once. Delayed reads avoid opening unused macro bodies.
        members (fn [ft]
                  (reduce (fn [index id]
                            (let [[member] (s/split id #" ")]
                              (if (contains? index member) index
                                (assoc index member (delay (cms-command cp tok (str "TYPE " id)))))))
                          {} (cms-command cp tok (str "FILELIST * " ft " *"))))
        macros (members "MACRO")
        image (asm/assemble src {:source-format (case layout "FIXED" :fixed "FREE" :free :auto)
                                 :macro-library macros
                                 :copies (merge macros (members "COPY")
                                                {"PANEL" (hio/read-text (io/resource "esa390/PANEL.mac"))})})
        deck (module/object-file name image)
        types (case option ("IR" "INTERPRETER") ["IR"] "BOTH" ["TEXT" "IR"] "TXT" ["TXT"] ["TEXT"])
        files (mapv #(str target " " % " " drive) types)
        data (mapv #(if (= % "IR") (module/ir-file image deck) deck) types)]
    (doseq [[file value] (map vector files data)]
      (cms-command cp tok (str "WRITE " file) value))
    {:rc 0 :output files :cards (count (module/cards deck))}))


(defn- ^{:static true :edit "2026-12-30"} disk-snapshot
  "Read one validated CMS mapping for a multi-member assembler or binder operation."
  [cp tok mode]
  (let [[addr original] (ensure! (get-in (session cp tok) [:modes mode]) "Mode not accessed")]
    (ensure! (= original (mapping cp tok addr)) "Mapping changed, ACCESS again")
    (fs/operate original :snapshot nil nil)))


(defn- ^{:static true :edit "2026-12-30"} build-output!
  "Protect pre-existing build targets unless the caller explicitly requests replacement."
  [cp tok n ft mode policy data]
  (let [id (str (name! n) " " ft " " mode)]
    (ensure! (#{"NEW" "REPLACE"} policy) "Expected NEW or REPLACE")
    (when (= policy "NEW")
      (ensure! (empty? (cms-command cp tok (str "FILELIST " id))) (str "Target exists " id)))
    (cms-command cp tok (str "WRITE " id) data)
    {:rc 0 :output [id]}))


(defn- ^{:static true :edit "2026-12-30"} fixed-member!
  "Assemble historical fixed cards with explicit macro preludes and COPY resolution on one disk."
  [cp tok [source mode _ target dest policy & prelude]]
  (let [files (disk-snapshot cp tok mode)
        get-text (fn [id] (fs/member-text (ensure! (get files id) (str "Missing member " id))))
        library (fn [type]
                  (into {} (for [id (keys files) :let [[member ft] (s/split id #" ")] :when (= ft type)]
                             [member (delay (cards/preprocess (get-text id) :fixed))])))
        input (s/join "\n" (map #(s/trimr (get-text %))
                                (concat (map #(str (name! %) " MACRO") prelude)
                                        [(str (name! source) " ASSEMBLE")])))
        image (asm/assemble input {:source-format :fixed :legacy-ex true
                                   :copies (merge (library "ASSEMBLE") (library "MACRO") (library "COPY"))})
        deck (module/object-file (name (:section image)) image)]
    (build-output! cp tok target "TEXT" dest policy deck)))


(defn- ^{:static true :edit "2026-12-30"} bind-groups!
  "Bind private TEXT groups from a CMS BIND file. Each group exports its entry and selected aliases."
  [cp tok id source work capacity]
  (let [spec (cms-command cp tok (str "TYPE " (name! id) " BIND " source))
        files (disk-snapshot cp tok work)
        read-text (fn [n] (fs/member-text (ensure! (get files (str (name! n) " TEXT"))
                                                  (str "Missing TEXT " n " " work))))
        groups (for [line (s/split-lines spec) :let [line (s/trim (s/upper-case line))]
                     :when (not (or (empty? line) (s/starts-with? line "*")))
                     :let [[members aliases] (s/split line #"/" 2)
                           [entry & names] (s/split (s/trim members) #"\s+")]]
                 (do (ensure! (seq names) "BIND requires an entry and at least one member")
                     {:name (name! entry) :decks (mapv read-text names)
                      :exports (when aliases (mapv name! (s/split (s/trim aliases) #"\s+")))}))]
    (ensure! (seq groups) "Empty BIND file")
    (new-load cp tok id (phases/link groups capacity))))


(defn- ^{:static true :edit "2026-12-20"} loader!
  "Processes the CMS loading commands."
  [cp tok line]
  (let [[op a & opts] (s/split (s/upper-case (s/trim line)) #"\s+")
        action (last opts) auto? (and (s/includes? line "(") (boolean (#{"(START" "(START)" "START" "START)"} action)))
        args (if auto? (butlast opts) opts)
        me (session cp tok)
        capacity (count (get-in me [:cpu :memory]))]
    (ensure! (not (:busy me)) "CPU busy")
    (cond
      (and (= op "ASSEMBLE") (= "(LEGACY" (second opts)))
      (fixed-member! cp tok (cons a opts))
      (and (= op "LOAD") (= "(PHASES" (first opts)))
      (do (ensure! (= 3 (count opts)) "LOAD name (PHASES source-mode work-mode")
          (bind-groups! cp tok a (second opts) (last opts) capacity))
      (and (= op "GENMOD") (= "(LIBRARY" (second opts)))
      (let [[dest _ source work policy] opts
            names (s/split (s/trim (cms-command cp tok (str "TYPE " (name! a) " BIND " source))) #"\s+")
            files (disk-snapshot cp tok work)
            decks (mapv #(fs/member-text (ensure! (get files (str (name! %) " TEXT")) (str "Missing TEXT " %))) names)]
        (ensure! (and (= 5 (count opts)) (= (count names) (count (distinct names)))) "Invalid library")
        (doseq [deck decks] (module/cards deck))
        (build-output! cp tok a "TEXT" dest policy (str "ESALIB1\n" (s/join "\n" decks))))
      (and (= op "GENMOD") (= 2 (count opts)) (#{"(NEW" "(REPLACE"} (last opts)))
      (let [image (ensure! (:loaded me) "LOAD first")]
        (ensure! (and (:binary? image) (= a (:name image))) "Expected matching binary LOAD")
        (build-output! cp tok a "MODULE" (first opts) (subs (last opts) 1) (module/encode image)))
      :else
      (case op
      "ASSEMBLE" (assemble-file! cp tok line)
      "LOAD" (let [fmt (some-> (last args) (s/replace #"[()]" ""))
                   explicit? (and (some-> (last args) (s/starts-with? "("))
                                  (#{"IR" "TEXT" "TXT"} fmt))
                   names (mapv name! (cons a (if explicit? (butlast args) args)))
                   read-deck (fn [n] (cms-read cp tok n (if explicit? fmt
                                         (if (or (file-mode cp tok n "TEXT") (not (file-mode cp tok n "TXT"))) "TEXT" "TXT"))))]
               (let [ir? (and explicit? (= fmt "IR"))
                     decks (when-not ir? (mapv read-deck names))]
                 (cond
                   (and (seq decks) (s/starts-with? (first decks) Cobol72/MAGIC))
                   (do (ensure! (and (= :cms (:system me)) (= 1 (count decks))) "COBOL LOAD requires one CMS deck")
                       (swap! (:live cp) assoc-in [tok :loaded] {:name a :cobol (Cobol72/load (first decks))})
                       {:rc 0 :name a :type :cobol})
                   (and (seq decks) (s/starts-with? (first decks) Fortran77/MAGIC))
                   (do (ensure! (= :cms (:system me)) "CMS required")
                       (let [program (Fortran77/link decks)]
                         (swap! (:live cp) assoc-in [tok :loaded] {:name a :fortran program}))
                       {:rc 0 :name a :type :fortran})
                   :else
                   (new-load cp tok a
                     (if ir?
                       (do (ensure! (= 1 (count names)) "LOAD name (IR")
                           (module/read-ir (read-deck a) capacity))
                       (module/link-runtime (module/autolink decks read-deck) capacity))))))
      "LOADMOD" (do (ensure! (empty? args) "LOADMOD name")
                    (new-load cp tok (name! a) (module/read-module (cms-read cp tok a "MODULE") capacity)))
      ("MODUL" "MODULE" "GENMOD")
      (let [direct? (and (#{"MODUL" "MODULE"} op) a (file-mode cp tok a "TEXT"))
            _ (when direct? (loader! cp tok (str "LOAD " a)))
            image (ensure! (:loaded (session cp tok)) "LOAD first")
            _ (ensure! (not (or (:fortran image) (:cobol image))) "Interpreted language decks use LOAD or RUN")
            target (name! (or a (:name image))) mode (or (first opts) "A")]
        (ensure! (and (<= (count opts) 1) (re-matches #"[A-Z]" mode)) "GENMOD [name [mode]]")
        (cms-command cp tok (str "WRITE " target " MODULE " mode) (module/encode image))
        {:name target :type :module :mode mode :size (count (:bytes image)) :rc 0})))))


(defn- ^{:static true :edit "2026-12-20"} cms-run
  "Starts a CMS program in the current session."
  [cp tok filename args]
  (let [name (name! (s/upper-case (or filename "")))
        type (locking cp (if (get-in (session cp tok) [:resident [name "EXEC"]]) "EXEC" (some #(when (file-mode cp tok name %) %) ["EXEC" "MODULE" "TEXT"])))]
    (if (or (= type "EXEC") (nil? type)) (run-script cp tok "EXEC" name args)
      (do (locking cp (loader! cp tok (str (if (= type "TEXT") "LOAD " "LOADMOD ") name)))
          (start-loaded cp tok "*" args)))))


(defn ^{:static true :edit "2026-12-20"} editing?
  "Checks for an active XEDIT buffer."
  [cp tok] (boolean (:editor (session cp tok))))


(defn- ^{:static true :edit "2026-12-20"} editor-host
  "Provides the file functions for XEDIT."
  [cp tok]
  (let [getbuf #(locking cp (:editor (session cp tok)))
        putbuf (fn [e]
                 (locking cp
                   (let [me (session cp tok)]
                     (swap! (:live cp) update tok assoc :editor e
                            :terminal (if e (if (:directory e) (fl/render e) (xp/render e)) (term/panel (:uid me))))
                     (xh/reply e 0))))]
    {:default-mode (:current-mode (session cp tok) "A") :reload #(load-macros! cp tok) :macros #(keys (:xmacros (session cp tok)))
     :list-files #(locking cp (cms-command cp tok (str "FILELIST " %) :view))
     :execute-file (fn [id args]
                     (let [[name type _] (s/split id #" ")]
                       (ensure! (= type "EXEC") "Select an EXEC file")
                       (run-script cp tok "EXEC" name (not-empty args) id)))
     :copy-file (fn [src dst]
                  (ensure! (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" dst) "Bad target")
                  (ensure! (not (some #{dst} (cms-command cp tok (str "FILELIST " (last dst))))) "Target exists")
                  (write-member! cp tok dst (stored-member cp tok src)))
     :erase-file #(cms-command cp tok (str "ERASE " %))
     :pf-profile (fn [kind] (locking cp (get-in @(:state cp) [:users (:uid (session cp tok)) :pf-profiles kind])))
     :save-pf! (fn [kind bindings]
                 (locking cp
                   (let [uid (:uid (session cp tok))]
                     (ensure! (#{:filelist :xedit} kind) "Invalid PF profile")
                     (commit! cp (assoc-in @(:state cp) [:users uid :pf-profiles kind] bindings)))))
     :getbuf getbuf :putbuf putbuf :cms #(cms-line! cp tok % nil) :command #(route! cp tok %)
     :readfile (fn [id] (let [m (last (s/split id #" "))]
                          (when (some #{id} (cms-command cp tok (str "FILELIST " m)))
                            (cms-command cp tok (str "TYPE " id)))))
     :attributes (fn [id] (let [v (stored-member cp tok id)]
                            (when (map? v) (cond-> (select-keys v [:lrecl :recfm])
                                            (= "UTF-8" (:cpfs-codepage v)) (assoc :storage-encoding "UTF-8")))))
     :write-records (fn [id text attrs]
                      (cms-command cp tok (str "WRITE " id) {:editor-data text :attrs attrs}))
     :writefile #(cms-command cp tok (str "WRITE " %1) %2)
     :macro (fn [name args optional]
              (let [name (s/replace name #"\.XEDIT$" "")]
               (if (and (re-matches #"[A-Z0-9$#@]{1,8}" name)
                        (or (get-in (session cp tok) [:resident [name "XEDIT"]]) (or (xe/standard-macros name) (#{"FLACT" "FLINIT"} name)) (cached-macro cp tok name) (file-mode cp tok name "XEDIT")))
                (let [result (run-script cp tok "XEDIT" name args)]
                  (when (and (getbuf) (seq (:output result)))
                    (putbuf (assoc (getbuf) :message (last (:output result)))))
                  (merge (xh/reply (getbuf) (:rc result)) (select-keys result [:output :variables])))
                (when-not optional (xe/fail 1 (str "Unknown command or macro " name))))))}))


(defn ^{:static true :edit "2026-12-20"} xedit!
  "Opens or controls the current XEDIT session."
  [cp tok line vars]
  (if (locking cp (:directory (:editor (session cp tok))))
    (xh/issue! (editor-host cp tok) line vars)
    (locking cp (xh/issue! (editor-host cp tok) line vars))))


(defn ^{:static true :edit "2026-12-22"} editor-key!
  "Processes a button; FILELIST launches arbitrary CMS programs outside the CP monitor."
  [cp tok key]
  (let [key (or (kb/pf-index key) (when (= key :ENTER) :enter) key)
        {:keys [getbuf putbuf] :as host} (editor-host cp tok)]
    (if (locking cp (:directory (getbuf)))
      (let [line (locking cp
                   (let [screen (screen cp tok) e (fl/capture (getbuf) screen)
                         selected (get (:lines e) (dec (:pos e)))
                         pending (:prefixes e)
                         id (or (when (contains? pending selected) selected)
                                (when (= 1 (count pending)) (ffirst pending)))
                         line (if (= key :enter)
                                (cond (seq (:command-draft e)) (:command-draft e)
                                      id (str "PFX " (inc (.indexOf (:lines e) id)) " " (pending id))
                                      (seq pending) "MSG Select a row with a prefix and press Enter"
                                      :else "")
                                (fl/pf-command e key))]
                     (putbuf e)
                     line))]
        (xh/issue! host line nil))
      (locking cp
        (let [e (getbuf) screen (screen cp tok)]
          (try
            (let [[next line] (xp/receive e screen)
                  action (if (= :enter key) line (get-in next [:settings :pf key] ""))]
              (putbuf next)
              (let [reply (xh/issue! host action nil)]
                (when (and (getbuf) (= action "CMDLINE")) (terminal! cp tok :home))
                (when (and (getbuf) (= :enter key) (s/blank? action)
                           (<= 2 (quot (:cursor screen) 80) 20))
                  (swap! (:live cp) assoc-in [tok :terminal :cursor] (:cursor screen)))
                reply))
            (catch Exception err
              (let [msg (.getMessage err)]
                (swap! (:live cp) assoc-in [tok :terminal]
                       (term/write-stream screen (concat [241 194] (xp/field 1 0 32 79 (format "%-79s" msg))
                                                        [17] (term/address (:cursor screen)) [19])))
                {:rc 5 :message msg}))))))))


(defn ^{:static true :edit "2026-12-22"} interactive!
  "Open FILELIST at the interactive CMS terminal; programmatic FILELIST still returns rows."
  [cp tok line]
  (let [[_ spec] (re-matches #"(?i)\s*(?:CMS\s+)?(?:FILELIST|FL|FLST|FILE\s+LIST)(?:\s+(.*?))?\s*" line)]
    (cond
      (and (not (editing? cp tok)) (= :cms (:system (session cp tok)))
           (re-matches #"(?i)\s*(?:CMS\s+)?(?:FILELIST|FL|FLST|FILE\s+LIST)(?:\s+.*?)?\s*" line))
      (do (command! cp tok (str "CMS FLVIEW " (or (not-empty spec) (:current-mode (session cp tok)) "*")))
          (s/join "\n" (term/display (screen cp tok))))
      (and (editing? cp tok) (not (re-find #"(?i)^\s*(?:CP|MVS)(?:\s|$)" line)))
      (let [r (xedit! cp tok line nil)]
        (if (editing? cp tok) (s/join "\n" (term/display (screen cp tok))) (:message r)))
      :else
      (let [r (command! cp tok line)]
        (if (editing? cp tok) (s/join "\n" (term/display (screen cp tok))) r)))))


(defn- ^{:static true :edit "2026-12-24"} iconv-page
  "Resolve IBM codeset names without changing the booted terminal page."
  [code]
  (if (#{"UTF8" "UTF-8"} code)
    "UTF-8"
    (do (ensure! (re-matches #"(?:IBM-|CP)?(?:037|37|273|1047|1141)" code)
                 (str "Unsupported ICONV codeset " code))
        (str "Cp" (esa390.CodePage/validate (s/replace code #"^IBM-" ""))))))


(defn- ^{:static true :edit "2026-12-24"} iconv!
  "Convert a complete CMS text member before publishing a new variable-record file.
   The caller holds the CP lock across the destination check and write."
  [cp tok operands issue]
  (let [[a b c d e f & opts] operands
        usage "ICONV fn ft fm fn2 ft2 fm2 (FROMCODE source TOCODE target"
        options (s/join " " opts)]
    (ensure! (and f (re-matches #"[A-Z]" c) (re-matches #"[A-Z]" f)
                  (not-any? #{"=" "*"} operands)
                  (re-matches #"\(\s*(?:(?:FROMCODE|TOCODE)\s+[A-Z0-9-]+\s*)+\)?" options)) usage)
    (let [pairs (partition 2 (s/split (s/trim (s/replace options #"[()]" "")) #"\s+"))
          codes (into {} (map vec pairs))
          src (str a " " b " " c) dst (str d " " e " " f)]
      (ensure! (and (codes "FROMCODE") (codes "TOCODE")) usage)
      (let [from (iconv-page (codes "FROMCODE")) to (iconv-page (codes "TOCODE"))
            raw (stored-member cp tok src)]
        (ensure! (not (some #{dst} (issue (str "FILELIST " f)))) "Target exists")
        (ensure! (or (string? raw) (= from (:cpfs-codepage raw))) "FROMCODE differs from stored encoding")
        (let [text (fs/member-text raw)]
          (ensure! (not (s/starts-with? text "ESABIN1 ")) "ICONV requires text")
          ;; Legacy untagged members contain logical text, without original bytes.
          (when (string? raw) (fs/transcode text from))
          (write-member! cp tok dst (assoc (fs/encoded-member text to) :recfm "V"
                                          :lrecl (reduce max 1 (map count (s/split text #"\n" -1)))))
          (str "Converted to " dst))))))


(defn- ^{:static true :edit "2026-12-21"} files!
  "Resolves CMS disk aliases, retains transfer encoding and prevents replacement on COPY and RENAME."
  [cp tok line]
  (locking cp
    (let [me (session cp tok) modes (:modes me) default (:current-mode me "A")
          [verb & operands] (s/split (s/upper-case (s/trim line)) #"\s+")
          [n ft fm tn tt tm] operands
          mode (fn [m] (let [v (list-mode (or m default))]
                         (ensure! (get modes v) (str "Mode " v " not accessed")) v))
          id (fn [name type m] (str (name! name) " " (name! type) " " (mode m)))
          issue #(cms-command cp tok %)]
      (case verb
        ("CD" "DISK") (let [m (mode n)]
                        (issue (str "FILELIST " m))
                        (swap! (:live cp) assoc-in [tok :current-mode] m)
                        (str "Current disk " m "1"))
        "PWD" (str default "1")
        ("QUERY" "Q") (s/join "\n" (cons "MODE  ADDRESS  ACCESS  VOLUME"
                          (for [[m [addr disk]] (sort modes)]
                            (format "%s%s1    %-7s  %-6s  %s" (if (= default m) "*" " ") m addr (if (contains? (:read-modes me) m) "R" (:mode disk)) (:volume disk)))))
        "ICONV" (iconv! cp tok operands issue)
        ("COPY" "COPYFILE" "RENAME" "REN")
        (do (ensure! (<= 5 (count operands) 6) "COPYFILE name type A newname newtype B")
            (let [sm (mode fm) dm (mode (or tm sm)) src (id n ft sm)
                  dst (id (if (= tn "=") n tn) (if (= tt "=") ft tt) dm)
                  rename? (#{"REN" "RENAME"} verb)]
              (ensure! (not (some #{dst} (issue (str "FILELIST " dm)))) "Target exists")
              (if rename?
                (do (ensure! (= sm dm) "RENAME on same disk only")
                    (stored-member cp tok src)
                    (fs/operate (cond-> (second (modes sm)) (contains? (:read-modes me) sm) (assoc :mode "R")) :rename (str n " " ft) (subs dst 0 (- (count dst) 2))))
                (write-member! cp tok dst (stored-member cp tok src)))
              (str (if rename? "Renamed to " "Copied to ") dst)))
        ("TYPE" "ERASE" "STATE" "DELETE")
        (do (ensure! (<= 2 (count operands) 3) "Expected name type [mode]")
            (let [file (id n ft fm)]
              (case verb
                "STATE" (do (stored-member cp tok file) (str file " exists"))
                "TYPE" (issue (str "TYPE " file))
                (do (stored-member cp tok file) (issue (str "ERASE " file))))))
        "WRITE" (let [[_ _ _ tail] (s/split (s/triml line) #"\s+" 4)
                      [m body] (s/split (or tail "") #"\s+" 2)
                      explicit (and body (re-matches #"(?i)[A-Z]1?" m))]
                  (ensure! (seq tail) "WRITE name type [mode] text")
                  (cms-command cp tok (str "WRITE " (id n ft (when explicit m))) (if explicit body tail)))))))


(declare execute!)


(defn- ^{:static true :edit "2026-12-21"} cms-cics!
  "Submit C or start a registered transaction. Never hold the CP lock during interactive input."
  [cp tok line]
  (let [[matched action member dest] (re-matches #"CICS(?:\s+(RUN|START)\s+([A-Z0-9@$#]{1,8}))?(?:\s+TO\s+([A-Z0-9@$#]{1,8}))?" (s/upper-case (s/trim line)))
        uid (:uid (session cp tok)) db @(:state cp) target (or dest "VSE")
        guest (get-in db [:users target])
        catalog (:cics guest)
        program (get-in catalog [:transactions member])
        compiled? (and (= action "START") (contains? (:active-loads catalog) program))]
    (ensure! matched "CICS RUN member or CICS START txid [TO guest]")
    (ensure! (and catalog (or (and (= :vse (:system guest)) (get-in guest [:vse :senders uid]))
                              (and compiled? (= :mvs (:system guest)) (= uid (get-in guest [:mvs :sender])))))
             "CICS unavailable or submitter not authorized")
    (when (= action "START") (racf/authorize! db uid "TCICSTRN" member "READ"))
    (if compiled?
      (do (ensure! (not (contains? (:disabled catalog) member)) "Transaction disabled")
          (with-open [scope (esa390.sql.Sql/enter uid)]
            (lib/execute (get-in catalog [:loads program]) member {:cp cp :guest target})))
      (case action
      "START" (station/start-cics! db uid target member
                (fn [stream]
                  (let [fields (:fields (cstream/decode stream))
                        panel (term/build-panel fields)
                        result (term/panel-result panel (panel-dialog! cp tok panel fields))]
                    (rp/filled fields (:values result) false))))
      "RUN" (locking cp
              (let [deck (str "// JOB CICSRUN\n// EXEC CICS,SOURCE=" member "\n/&")
                    [next-db status] (station/submit @(:state cp) uid target deck #(cms-read cp tok %1 %2))
                    [final-db report] (station/receive next-db uid (str (:reader-id status)) nil)]
                (commit! cp final-db)
                (assoc (select-keys status [:rc :vse :job-id]) :output (s/split-lines report))))
      (str "CICS " target " READY / CICS RUN member | CICS START txid")))))


(defn- ^{:static true :edit "2026-12-22"} cms-ispf!
  "Run the CMS ISPF menu on the current terminal with private CMS file callbacks."
  [cp tok]
  (ispf/menu!
   (fn [line]
     (let [[op arg] (cmd/split-line line)]
       (case op
         "EDIT" (let [host (editor-host cp tok)
                      id (xh/file-id (or arg "") (:default-mode host))
                      original (locking cp ((:readfile host) id))
                      attrs (merge {:lrecl 80 :recfm "F"} (when original (locking cp ((:attributes host) id))))
                      write! (fn [base lines]
                               (locking cp
                                 (ensure! (= base (some-> ((:readfile host) id) xe/records)) "CMS file changed")
                                 ((:write-records host) id (s/join "\n" lines) attrs)))]
                  (ispf/edit-dialog! id (some-> original xe/records) attrs write!))
         "LISTFILE" (command! cp tok (str "LISTFILE" (when arg (str " " arg))))
         "BROWSE" (command! cp tok (str "TYPE " (xh/file-id (or arg "") (:default-mode (editor-host cp tok)))))
         (do (ensure! (not (#{"XEDIT" "X" "FLVIEW" "FILELIST" "ISPF" "LOGOFF"} op))
                      "Use ISPF option 2 or 3.4, or exit ISPF first")
             (command! cp tok line)))))
   :cms))


(defn- register-cics!
  "Publish a new registration atomically under the authenticated caller's identity."
  [cp uid args]
  (locking cp
    (let [db @(:state cp)
          [_ target tx pg group] (re-matches #"([A-Z0-9@$#]{1,8}) ([A-Z0-9]{4}) ([A-Z0-9@$#]{1,8}) ([A-Z0-9@$#]{1,8})"
                                               (s/upper-case (or args "")))
          guest (get-in db [:users target]) cat (:cics guest) phases (:phases guest)]
      (racf/authorize! db uid "FACILITY" "ESA.CICS.REGISTER" "UPDATE")
      (ensure! (and target (= target (:owner cat)) (#{:mvs :vse} (:system guest)))
               "CICS REGISTER guest txid module group requires installed CICS")
      (racf/authorize! db uid "TCICSTRN" "CEDA" "READ")
      (let [resource (str "ESA.CICS.REGISTER." target)]
        (if (= uid "MAIN")
          (do (ensure! (and (rights/main-delegated? db uid)
                            (case (:system guest)
                              :mvs (= uid (get-in guest [:mvs :sender]))
                              :vse (get-in guest [:vse :senders uid]))) "MAIN sender required")
              (racf/authorize! db uid "FACILITY" resource "UPDATE"))
          (racf/require-delegation! db uid resource "UPDATE")))
      (ensure! (not (or (get-in cat [:groups group]) (get-in cat [:transactions tx])
                        (#{"CEDF" "CECI" "CECS" "CEDA" "CEMT" "CESF" "FULL" "EXIT" "QUIT" "LIST"} tx)))
               "Group or transaction already in use")
      (let [next (-> cat (lib/register phases "PROGRAM" group pg nil)
                     (lib/register phases "TRANSACTION" group tx pg)
                     (lib/register phases "INSTALL" group nil nil))]
        (commit! cp (assoc-in db [:users target :cics] next))
        (str "Installed " tx " in " target)))))

(defn- local-registration!
  "Local accounts can only target their own region."
  [cp guest uid line]
  (let [[_ tx pg group extra] (s/split (s/upper-case (s/trim line)) #"\s+")]
    (ensure! (and pg (nil? extra)) "CICSREG txid module [group]")
    (register-cics! cp (str guest "/" uid) (str guest " " tx " " pg " " (or group tx)))))

(defn- ^{:static true :edit "2026-12-20"} process-command!
  "Checks the active session and forwards the command to the responsible CP or guest service."
  [cp tok line]
  (let [[cmd arg args] (s/split (s/trim line) #"\s+" 3)
        op (s/upper-case cmd)]
    (cond
      (and (= op "XMACROS") (= :cms (:system (session cp tok))))
      (locking cp
        (let [me (session cp tok)]
          (ensure! (and (= "MAIN" (:uid me)) (= "XMACROS INSTALL C" (s/upper-case (s/trim line)))
                        (= "193" (get-in me [:modes "C" 0]))) "MAIN: XMACROS INSTALL C requires 193 on C")
          (mapv (fn [n]
                  (let [id (str n " XEDIT C")]
                    (if (seq (cms-command cp tok (str "FILELIST " id))) (str "Kept " id)
                      (do (cms-command cp tok (str "WRITE " id) (assets/text (str "CMS/" n ".XEDIT")))
                          (str "Added " id)))))
                (sort xe/standard-macros))))
      (and (= op "RACF") (= :cms (:system (session cp tok))))
      (locking cp
        (let [db @(:state cp) actor (:uid (session cp tok))
              [next result] (racf/command db actor (rights/main-delegated? db actor)
                                          (second (s/split (s/trim line) #"\s+" 2)))]
          (when (not= next db)
            ;; Keep the administrator able to recover from a restrictive profile.
            (racf/authorize! next "MAIN" "FACILITY" "ESA.LOGON" "READ")
            (commit! cp next)
            (log/record! cp actor "INFO" (str "RACF " arg)))
          result))
      ;; CMS extension. A VSAM volume never receives a CMS file mode.
      (and (= op "VSAM") (= :cms (:system (session cp tok))))
      (locking cp
        (let [uid (:uid (session cp tok)) db (td/view cp tok)
              [_ addr action name] (s/split (s/upper-case (s/trim line)) #"\s+" 4)
              u (user db uid) serial (get-in u [:cms-vsam addr])
              m (get-in u [:disks addr]) vol (get-in db [:volumes serial])]
          (ensure! (and serial (:vsam vol) (= serial (:volume m)) (= [uid addr] (:source m))
                        (= "RW" (:mode m))) "Private CMS VSAM device required")
          (with-open [v (dasd/mount (:path vol))]
            (ensure! (= serial (:serial (dasd/label v))) "VSAM volume mismatch")
            (let [entries (vsam/listcat v)
                  cat (:name (first (filter #(= :CATALOG (:org %)) entries)))]
              (ensure! cat "Missing catalog")
              (cond
                (and (= action "LISTCAT") (nil? name))
                (mapv #(str serial " " (clojure.core/name (:org %)) " " (:name %) " " (:catalog %)) entries)
                (and (= action "DEFINE") (re-find #"^(CLUSTER|AIX|ALTERNATEINDEX|PATH) " (or name "")))
                (vsam/catalog-command {:system :vse :volumes {serial v} :default-volume serial} {}
                  (str "DEFINE " name (when (and (s/starts-with? name "CLUSTER ") (not (s/includes? name "CATALOG("))) (str " CATALOG(" cat ")"))))
                (and (= action "DEFINE") (re-matches #"[A-Z][A-Z0-9.]{0,43}" (or name "")))
                (vsam/define! v {:name name :catalog cat :org :KSDS :keys [4 0] :average 40 :max 80})
                :else (ensure! false "VSAM vdev LISTCAT | DEFINE cluster"))))))
      (and (= op "ISPF") (= :cms (:system (session cp tok)))) (do (ensure! (nil? arg) "ISPF") (cms-ispf! cp tok))
      (and (= op "CICS") (= "REGISTER" (s/upper-case (or arg ""))) (= :cms (:system (session cp tok))))
      (locking cp (register-cics! cp (:uid (session cp tok)) args))
      (and (= op "CICS") (= :cms (:system (session cp tok)))) (cms-cics! cp tok line)
      (= :mvs (:system (session cp tok)))
      (locking cp
        (let [{:keys [uid mvs-state]} (session cp tok)]
          (mvs-console/console! mvs-state (:pool cp) (user @(:state cp) uid) uid line)))
      (and (= :cms (:system (session cp tok))) (#{"CMSFORMAT" "ACCESS" "RELEASE" "FILELIST"} op))
      (locking cp
        (let [me (session cp tok)
              request (cond
                        (and (= op "FILELIST") (nil? arg) (:current-mode me)) (str "FILELIST " (:current-mode me))
                        (= op "ACCESS") (s/replace-first line #"(?i)^(ACCESS\s+\S+\s+[A-Z])1(?=\s|$)" "$1")
                        (and (#{"ACCESS" "RELEASE"} op) (re-matches #"(?i)[A-Z]1" (or (if (= op "ACCESS") args arg) "")))
                        (subs (s/trim line) 0 (dec (count (s/trim line))))
                        :else line)]
          (cms-command cp tok request)))
      (and (= :vse (:system (session cp tok))) (#{"PANELSRC" "PANELGET" "PANELLIST" "PANELC" "PANELD"} op))
      (locking cp
        (let [uid (:uid (session cp tok)) db @(:state cp) path [:users uid :c-library]
              library (get-in db path {})
              save (fn [id type value]
                     (ensure! (<= (count value) 65536) "Panel member limit")
                     (ensure! (or (contains? library [id type])
                                  (< (count (filter #(#{"PANEL" "STREAM"} (second %)) (keys library))) 128)) "Panel library limit")
                     (commit! cp (assoc-in db (conj path [id type]) value)))]
          (if (= op "PANELLIST")
            (do (ensure! (nil? arg) "PANELLIST")
                (vec (sort (filter #(#{"PANEL" "STREAM"} (second %)) (keys library)))))
            (let [id (name! (s/upper-case (or arg "")))]
              (case op
                "PANELSRC" (do (ensure! (and args (not (s/blank? args))) "PANELSRC name source")
                               (save id "PANEL" args))
                "PANELGET" (let [type (s/upper-case (or args "PANEL"))]
                             (ensure! (#{"PANEL" "STREAM"} type) "PANELGET name PANEL|STREAM")
                             (ensure! (library [id type]) "Missing panel member"))
                ("PANELC" "PANELD")
                (let [compile? (= op "PANELC")
                      [_ target] (when args (re-matches #"(?i)AS\s+([A-Z0-9@$#]{1,8})" args))
                      _ (ensure! (or (nil? args) target) "PANELC name [AS target]")
                      dest (if target (name! (s/upper-case target)) id)
                      in (if compile? "PANEL" "STREAM") out (if compile? "STREAM" "PANEL")
                      source (ensure! (library [id in]) "Missing panel member")
                      data (if compile? (ps/encode (ps/parse-source source)) (ps/source (ps/decode source)))]
                  (when-not compile? (ensure! (nil? (library [dest out])) "PANEL exists"))
                  (save dest out data)
                  (str dest " " out)))))))
      (and (= :vse (:system (session cp tok))) (#{"REXXC" "RXRUN"} op))
      (locking cp
        (let [uid (:uid (session cp tok)) id (name! (s/upper-case (or arg "")))
              db @(:state cp) u (user db uid) lib (:c-library u) storage (:storage u)
              key [id "RXIMAGE"]]
          (if (= op "REXXC")
            (let [src (ensure! (get lib [id "EXEC"]) "Missing EXEC")
                  image (vrx/compile-member src (fn [_ n] (get lib [n "EXEC"])) storage)]
              (commit! cp (assoc-in db [:users uid :c-library key] image)) :ok)
            (let [r (vrx/run-image (ensure! (get lib key) "Compile first") args uid {} storage)]
              {:rc (:rc r) :output (:spool r)}))))
      (and (= :vse (:system (session cp tok))) (#{"EXEC" "REXX"} op))
      (locking cp
        (let [uid (:uid (session cp tok))
              text (get-in @(:state cp) [:users uid :c-library [(s/upper-case (or arg "")) "EXEC"]])]
          (ensure! text "Missing VSE EXEC member. Use CEXEC or submit a REXX job from CMS.")
          (let [result (vrx/run text args uid {})]
            {:rc (:rc result) :output (:spool result)})))
      (and (= :vse (:system (session cp tok))) (#{"CC" "CRUN" "CSOURCE" "CEXEC" "CLIST"} op))
      (locking cp
        (let [uid (:uid (session cp tok)) id (name! (s/upper-case (or arg "")))
              db @(:state cp) path [:users uid :c-library]]
          (case op
            "CRUN" (local-batch! cp tok op id)
            "CC" (if-not args (local-batch! cp tok op id)
                   (do (ensure! (re-matches #"(?i)\(GNU\)?" args) "CC name or CC name (GNU")
                       (let [src (ensure! (get-in db (conj path [id "C"])) "Missing C source")
                             asm (c90/compile-source src true :vse)]
                         (commit! cp (assoc-in db (conj path [id "GNUASM"]) asm)))))
            "CLIST" (ensure! (get-in db (conj path [id (s/upper-case (or args "ASSEMBLE"))])) "Unknown C member")
            (do (ensure! (and args (<= (count args) 65536)) "Member text required")
                (commit! cp (assoc-in db (conj path [id (if (= op "CEXEC") "EXEC" "C")]) args))))))

      (and (#{"COBOL" "COBOL72" "FCOBOL"} op) (= :cms (:system (session cp tok))))
      (locking cp (cobol-compile! cp tok arg args))
      (and (#{"FORTVS" "FORT77" "FORTRAN"} op) (= :cms (:system (session cp tok))))
      (locking cp (fortran-compile! cp tok arg args))
      (= op "CRUN")
      (let [n (name! (s/upper-case (or arg ""))) [mode tail] (s/split (or args "A") #"\s+" 2)
            disk (list-mode mode)
            result (binding [cd/*command-words* (cd/command-words n tail)]
                     (execute! cp tok (command! cp tok (str "TYPE " n " ASSEMBLE " disk))))]
        {:rc (get-in result [:gpr 15]) :response (:response result)})
      (= op "PLILINK")
      (let [out (name! (s/upper-case (or arg "")))
            names (mapv name! (s/split (s/upper-case (or args "")) #"\s+"))
            objects (mapv #(command! cp tok (str "TYPE " % " PLIOBJ A")) names)
            listing (pli/link-units objects)
            deck (module/object-file out (asm/assemble listing))]
        (write-member! cp tok (str out " ASSEMBLE A") listing)
        (write-member! cp tok (str out " TEXT A") deck)
        (with-meta {:rc 0} {:console-text "RC 0"}))
      (#{"PLI" "PL1"} op)
      (let [n (name! (s/upper-case (or arg "")))
            [_ mode option] (re-matches #"([A-Z])?(?:\s*\(?(ASM|ASSEMBLE|TEXT|BOTH|OBJECT|CALLABLE)\)?)?" (s/upper-case (or args "")))
            _ (ensure! (or (empty? args) mode option) "PLI name [mode] (ASM|TEXT|BOTH|OBJECT|CALLABLE")
            disk (or mode "A")
            src (command! cp tok (str "TYPE " n " PLI " disk))
            expanded (s/replace src #"(?im)^[ \t]*%INCLUDE[ \t]+([A-Z0-9@$#]{1,8})[ \t]*;[ \t]*$"
                                (fn [[_ member]] (command! cp tok (str "TYPE " (s/upper-case member) " PLI " disk))))
            listing (case option
                      "OBJECT" (pli/object-unit expanded)
                      "CALLABLE" (pli/callable expanded)
                      (pli/compile-source expanded :cms))
            deck (when (#{"TEXT" "BOTH"} option) (module/object-file n (asm/assemble listing)))]
        (when-not (= option "TEXT")
          (write-member! cp tok (str n (case option "OBJECT" " PLIOBJ " "CALLABLE" " PLICALL " " ASSEMBLE ") disk) listing))
        (when deck (write-member! cp tok (str n " TEXT " disk) deck))
        (with-meta {:rc 0} {:console-text "RC 0"}))
      (and (= op "CLINK") (= :cms (:system (session cp tok))))
      (let [out (name! (s/upper-case (or arg "")))
            [disk & members] (s/split (s/upper-case (or args "")) #"\s+")
            disk (list-mode disk)
            _ (ensure! (<= 1 (count members) 64) "CLINK output mode unit [unit ...]")
            report? (= "(MAP" (last members))
            inputs (if report? (butlast members) members)
            units (mapv (fn [item]
                          (if-let [[_ member arity] (re-matches #"ASM=([A-Z][A-Z0-9]{0,7}):([0-9]{1,2})" item)]
                            (c90/assembler-unit member (Integer/parseInt arity)
                              (command! cp tok (str "TYPE " member " ASSEMBLE " disk)))
                            (command! cp tok (str "TYPE " (name! item) " COBJ " disk)))) inputs)
            listing (c90/link-objects units)]
        (if report?
          (.linkageMap (esa390.c.GuestC. (s/join "\n" units)))
          (write-member! cp tok (str out " ASSEMBLE " disk) listing)))
      (= op "CC")
      (let [n (name! (s/upper-case (or arg ""))) mode (s/upper-case (or args "A"))
            [_ disk option mapped] (re-matches #"([A-Z])1?(?: +\((GNU|OBJECT|CPP)( +MAP)?\)?)?" mode)
            _ (ensure! disk "CC name A [(GNU|OBJECT|CPP]")
            src (command! cp tok (str "TYPE " n " C " disk))
            _ (ensure! (not (and mapped (= option "GNU"))) "MAP requires CPP or OBJECT")
            expanded (when (or (#{"OBJECT" "CPP"} option) (and (nil? option) (c90/needs-cpp? src)))
                       (let [reader #(command! cp tok (str "TYPE " (name! %) " H " disk))]
                         (if mapped
                           (esa390.c.CPreprocessor/mapped src
                             (reify java.util.function.Function (apply [_ member] (reader member)))
                             n (command! cp tok (str "TYPE CHEADERS MAP " disk)))
                           (c90/preprocess src reader))))
            [ft out] (case option
                       "GNU" ["GNUASM" (c90/compile-source src true)]
                       "OBJECT" ["COBJ" (esa390.c.GuestC/object n expanded)]
                       "CPP" ["I" expanded]
                       ["ASSEMBLE" (if expanded (c90/runtime-source expanded :cms) (c90/compile-source src false))])]
        (write-member! cp tok (str n " " ft " " disk) out))
      (= op "LOGINPANEL")
      (let [[n disk] (s/split (s/upper-case (or args "VMLOGIN A")) #"\s+")
            m (list-mode (or disk "A")) id (str (name! n) " PANEL " m)]
        (ensure! (= "MAIN" (:uid (session cp tok))) "MAIN required")
        (case (s/upper-case (or arg "EDIT"))
          "NEW" (locking cp
                  (ensure! (not (some #{id} (cms-command cp tok (str "FILELIST " m)))) "Target exists")
                  (cms-command cp tok (str "WRITE " id) (signin/template))
                  (xh/open! (editor-host cp tok) id))
          "EDIT" (locking cp (xh/open! (editor-host cp tok) id))
          "PREVIEW" (let [p (signin/panel (locking cp (cms-command cp tok (str "TYPE " id))))]
                      (if-let [driver (:panel-driver rx/*io*)]
                        (do (signin/ask! driver p nil) "Preview closed") "Panel validated"))))
      (and (= :cms (:system (session cp tok)))
           (or (#{"CD" "DISK" "PWD" "ICONV" "COPY" "COPYFILE" "REN" "RENAME" "STATE" "DELETE" "TYPE" "ERASE" "WRITE"} op)
               (and (#{"QUERY" "Q"} op) (#{"DISKS" "ACCESSED"} (some-> arg s/upper-case)))))
      (files! cp tok line)
      (#{"EXECLOAD" "EXECDROP" "EXECLIST"} op) (resident! cp tok line)
      (and (= "NOTE" op) (nil? args)) (run-script cp tok "EXEC" "NOTE" arg)
      (and (= "TAPE" op) (= "UNPACK" (some-> arg s/upper-case)))
      (locking cp (cms-command cp tok line))
      (= "TAPE" op)
      (locking cp
        (let [[pos reply] (het/command (:tape (session cp tok)) line
                            (fn [id payload]
                              (ensure! (not (some #{id} (cms-command cp tok (str "FILELIST " (last id)))))
                                       "Tape target already exists")
                              (write-member! cp tok id payload)))]
          (swap! (:live cp) assoc-in [tok :tape] pos)
          reply))
      (and (= :vse (:system (session cp tok))) (#{"GCL" "JCL" "TCL" "RUN"} op))
      (service! cp tok line)
      (or (#{"LISTFILE" "LISTFILES"} op)
          (and (= op "LIST") (#{"FILE" "FILES"} (some-> arg s/upper-case))))
      (let [tail (if (= op "LIST") args (second (s/split (s/trim line) #"\s+" 2)))]
        (locking cp (cms-command cp tok (str "FILELIST " (or tail (:current-mode (session cp tok)) "*")))))
      (or (= op "FLVIEW") (and (= op "FILE") (= "LIST" (some-> arg s/upper-case))))
      (locking cp
        (let [host (editor-host cp tok)
              spec (s/upper-case (or (if (= op "FILE") args (when arg (str arg (when args (str " " args)))))
                                     (:current-mode (session cp tok)) "*"))
              spec (if (re-matches #"[A-Z]1" spec) (subs spec 0 1) spec)]
          ((:putbuf host) (xh/load-pf host (fl/view ((:getbuf host)) spec ((:list-files host) spec))))))
      (#{"PANELC" "PANELD"} op)
      (locking cp
        (ps/convert! (fn [id] (when (some #{id} (cms-command cp tok (str "FILELIST " (last id))))
                                (cms-command cp tok (str "TYPE " id))))
                     #(cms-command cp tok (str "WRITE " %1) %2)
                     (if (= op "PANELC") "COMPILE" "DECODE") (second (s/split (s/trim line) #"\s+" 2))))
      (s/ends-with? op ".XEDIT") (xedit! cp tok (str "MACRO " line) nil)
      (#{"X" "XEDIT"} op)
      (locking cp (xh/open! (editor-host cp tok) (or (second (s/split (s/trim line) #"\s+" 2)) "")))
      (= op "REXXC")
      (locking cp
        (let [[_ n m dest] (re-matches #"REXXC\s+([A-Z0-9@$#]{1,8})\s+([A-Z])\s+([A-Z0-9@$#]{1,8})"
                                       (s/upper-case (s/trim line)))
              _ (ensure! n "REXXC source mode target")
              id (str dest " ASSEMBLE " m)
              _ (ensure! (not (some #{id} (cms-command cp tok (str "FILELIST " m)))) "Target exists")
              include (fn [dd member]
                        (if dd
                          (when-let [id (get-in (session cp tok) [:cms-options :dd dd])]
                            (let [[fnm ft] (s/split id #" ")]
                              (when (and (= member fnm) (#{"COPY" "REXXINCL" "EXEC"} ft))
                                (cms-command cp tok (str "TYPE " id)))))
                          (some (fn [ft]
                                  (when-let [mode (file-mode cp tok member ft)]
                                    (cms-command cp tok (str "TYPE " member " " ft " " mode))))
                                ["COPY" "REXXINCL" "EXEC"])))
              code (rxc/assembly (rxc/expand (cms-command cp tok (str "TYPE " n " EXEC " m)) include))]
          (asm/assemble code)
          (cms-command cp tok (str "WRITE " id) code)
          {:rc 0 :output [id]}))
      (#{"EXEC" "EXEC2" "REXX"} op)
      (run-script cp tok op (s/upper-case (or arg "")) args)
      (#{"LOAD" "LOADMOD" "MODUL" "MODULE" "GENMOD" "ASSEMBLE"} op)
      (let [result (locking cp (loader! cp tok line))]
        (if (and (#{"LOAD" "LOADMOD"} op) (re-find #"(?i)\(.*?\bSTART\)?$" line))
          (start-loaded cp tok "*" nil)
          (vary-meta result assoc :console-text (str "RC " (:rc result)))))
      (and (= op "START") (not (#{"PRT" "PRINTER" "PUN" "PUNCH" "RDR" "READER"} (s/upper-case (or arg "")))))
      (start-loaded cp tok (some-> arg s/upper-case) args)
      (= op "RUN") (cms-run cp tok arg args)
      (s/ends-with? op ".EXEC") (run-script cp tok "EXEC" op (second (s/split (s/trim line) #"\s+" 2)))
      (and (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" op)
           (not (#{"QUERY" "Z" "SET" "FORCE" "ADMIN" "CP" "SUBMIT" "ACCESS" "RELEASE" "FILELIST"
                   "TYPE" "WRITE" "ERASE" "PUNCH" "PRINT" "SPOOL" "READ" "HOLD" "FREE" "PURGE" "TRANSFER"
                   "GRANT" "REVOKE" "DRAIN" "START" "MSG" "SMSG" "NOTE" "DEFINE" "RECEIVE" "LOGOFF" "CREATE" "CHANGE" "DROP"
                   "ASSIGN" "LINK" "DETACH" "INSTALL"} op))
           (locking cp (or (get-in (session cp tok) [:resident [op "EXEC"]]) (#{"HETUNZIP" "MARIA"} op) (file-mode cp tok op "EXEC") (file-mode cp tok op "MODULE"))))
      (cms-run cp tok op (second (s/split (s/trim line) #"\s+" 2)))
      (or (#{"SUBMIT" "RECEIVE" "NOTE"} op) (= :vse (:system (session cp tok)))) (service! cp tok line)
      :else (cmd/unknown "CMS" op cmd/cms-reference))))


(defn- ^{:static true :edit "2026-12-21"} locked-command!
  "Only explicit or positively identified CP commands reach the CP processor."
  [cp tok line]
  (locking cp
    (let [me (session cp tok)
          command (cmd/cp-line (s/trim (or line "")))
          body (s/replace-first command #"(?i)^ADMIN\s+" "")
          action (rights/operation (s/split (s/upper-case body) #"\s+"))]
      (cond
        (hp/command? body) (operator! cp (:uid me) body)
        (and (rights/main-delegated? @(:state cp) (:uid me))
             (rights/via-operator action))
        (let [{:keys [rc result error]} (dispatch-message cp tok me "OPERATOR" body :msg)]
          (if (zero? rc) result (throw (ex-info error {:rc rc :operation action :route "MSG"}))))
        :else (service! cp tok command)))))


(defn- ^{:static true :edit "2026-12-21"} assert-writable!
  "Revalidate the current mapping before a composite file operation."
  [cp tok id]
  (let [mode (last (s/split id #" "))
        [addr old] (get-in (session cp tok) [:modes mode])]
    (ensure! (and addr (not (contains? (:read-modes (session cp tok)) mode)) (= old (mapping cp tok addr)) (= "RW" (:mode old))) "Read-only or mapping changed")))


(defn- ^{:static true :edit "2026-12-21"} cms-line!
  "Bind the CMS parser to the current session and device layer."
  [cp tok line vars & [fallback]]
  (let [me (session cp tok)
        _ (when-not (= :cms (:system me)) (cmd/unknown "CMS" (first (cmd/split-line line)) #{}))
        dispatch {:me me :vars vars :queue (:input-queue me)
                  :change! (fn [f & args]
                             (locking cp (session cp tok)
                               (apply swap! (:live cp) update-in [tok :cms-options] f args)))
                  :native! #(process-command! cp tok %)
                  :input (:input rx/*io*)
                  :tcp-stage tcp/stage
                  :pipe-command (fn [env command] (if (= env "CP") (locked-command! cp tok command) (cms-line! cp tok command vars)))
                  :device #(service! cp tok %)
                  :fallback fallback
                  :run-program! #(cms-run cp tok %1 %2)
                  :clear! (fn [] (locking cp (session cp tok)
                                  (swap! (:live cp) assoc-in [tok :say-lines] [])
                                  (screen-line! cp tok "") :clear-screen))
                  :module (fn [n] (locking cp
                                    (module/read-module (cms-read cp tok (name! n) "MODULE")
                                                        (count (get-in me [:cpu :memory])))))
                  :invoke (fn [n obj args]
                            (locking cp
                              (ensure! (not (:busy (session cp tok))) "CPU busy")
                              (new-load cp tok n obj))
                            (start-loaded cp tok "*" args))
                  :stored #(stored-member cp tok %)
                  :store #(locking cp (cms-command cp tok (str "WRITE " %1) %2))
                  :assert-write #(locking cp (assert-writable! cp tok %))
                  :send-file (fn [id to]
                               (locking cp
                                 (let [text (cms-command cp tok (str "TYPE " id))
                                       [db receipt] (spool/add @(:state cp) (:uid me) to :reader
                                                               (s/split text #"\n" -1) "A" false 1)]
                                   (commit! cp db) receipt)))
                  :read-card (fn [id]
                               (locking cp
                                 (assert-writable! cp tok id)
                                 (ensure! (empty? (cms-command cp tok (str "FILELIST " id))) "Target exists")
                                 (let [[db card] (spool/execute @(:state cp) (:uid me) "READ RDR")]
                                   (ensure! card "Reader empty")
                                   (cms-command cp tok (str "WRITE " id) (s/join "\n" (:lines card)))
                                   (commit! cp db))))
                  :program! (fn [op]
                              (and (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" op)
                                   (locking cp (or (get-in me [:resident [op "EXEC"]]) (#{"HETUNZIP" "MARIA"} op)
                                                   (file-mode cp tok op "EXEC") (file-mode cp tok op "MODULE")))))}]
    (if (#{"MOVEFILE" "SORT" "COPYAPP" "APPEND" "CREATE"} (first (cmd/split-line line)))
      (locking cp (cli/execute! dispatch line))
      (cli/execute! dispatch line))))


(declare io!)


(defn- ^{:static true :edit "2026-12-30"} boot-fba!
  "Load a bounded, absolute guest image from a mapped disk. A failed validation leaves memory untouched."
  [cp tok address]
  (let [a (dev address)]
    (locking cp
      (let [me (session cp tok)
            {:keys [kind length]} (mapping cp tok a)
            _ (ensure! (and (= kind :fba) (not (:busy me))) "Idle VM and an FBA disk required")
            block #(io! cp tok a :read-block %)
            head (block 0)
            _ (ensure! (= [69 83 65 66 79 79 84 49] (subvec head 0 8)) "No ESABOOT1 header")
            size (guest-cc/number-of (subvec head 8 12))
            entry (guest-cc/number-of (subvec head 12 16))
            blocks (quot (+ size 511) 512)
            capacity (count (get-in me [:cpu :memory]))]
        (ensure! (and (<= 2 size (- capacity 256)) (< blocks length)) "Invalid boot image length")
        (let [image (module/validate {:binary? true :boot? true :entry entry :symbols {}
                                      :bytes (vec (take size (mapcat block (range 1 (inc blocks)))))} capacity)]
          (swap! (:live cp) assoc-in [tok :cpu] (fresh capacity))
          (new-load cp tok "BOOT" image))))
    (start-loaded cp tok "*" a)))


(defn- ^{:static true :edit "2026-12-21"} route!
  "Select a guest first. CP fallback accepts only known host verbs."
  [cp tok line & [vars]]
  (let [me (session cp tok) system (:system me)
        [raw tail] (cmd/split-line line) [a _] (cmd/split-line tail)
        host #(locked-command! cp tok line)
        guest #(process-command! cp tok %)]
    (cond
      (cmd/password-request line) (throw (ex-info "Use PASSWORD userid at the terminal with a protected password prompt" {:rc 5}))
      (and (= raw "CP") (re-matches #"(?i)IPL\s+[0-9A-F]{3}" (or tail "")))
      (boot-fba! cp tok (s/upper-case (last (s/split tail #"\s+"))))
      (= raw "CP") (locked-command! cp tok tail)
      (= raw "CMS") (cms-line! cp tok (or tail "") vars)
      (= raw "MVS") (if (= system :mvs) (guest (or tail ""))
                       (cmd/unknown "MVS" a #{}))
      (or (= raw "LOGOFF") (and (cmd/cp-verbs raw) (s/starts-with? raw "DISC"))) (host)
      (= system :mvs)
      (if (and (cmd/cp-line? line)
               (or (not (mvs-console/supported raw))
                   (#{"SET" "START" "Z"} raw)
                   (and (= raw "FORCE") a (not (re-matches #"[0-9]+" a)))))
        (host) (guest line))
      (= system :vse) (if (cmd/cp-line? line) (host) (guest line))
      :else
      (let [options (:cms-options me)
            fallback (when (and (not= "OFF" (get options "IMPCP" "ON"))
                                (not (get-in options [:synonyms raw]))
                                (cmd/cp-line? line)) host)]
        ;; Shared verbs have separate operand tables. Never retry a failed guest handler.
        (if (and fallback (or (hp/command? line) (not= line (cmd/user-query line)) (= raw "CREATE")
                              (and (#{"Q" "QUERY"} raw) (not (cli/queries a)))
                              (and (= raw "SET") (#{"PRIVILEGE" "LOGIN"} a))))
          (host)
          (cms-line! cp tok line vars fallback))))))


(defn ^{:static true :edit "2026-12-20"} command!
  "Logs the command status without parameters. Guest errors remain visible to the caller."
  [cp tok line]
  (let [uid (:uid (get @(:live cp) tok))
        verb (first (s/split (s/upper-case (s/trim line)) #"\s+" 2))
        op (if (#{"WRITE" "TYPE" "ERASE" "SUBMIT" "MSG" "SMSG" "ADMIN" "INSTALL" "READ"
                  "TAPE" "RUN" "GCL" "JCL" "CP" "ACCESS" "QUERY" "LOAD" "EXEC" "SPOOL" "XEDIT"} verb)
             verb "COMMAND")]
    (try
      (ensure! (not (get-in @(:live cp) [tok :disconnected?])) "Console disconnected")
      (let [resolve-dd (fn [dd _ f]
                         (locking cp
                           (let [id (get-in (session cp tok) [:cms-options :dd dd])
                                 [_ addr ds] (re-matches #"VSAM:([A-F0-9]{3}) (.+)" (or id ""))]
                             (vio/private-pack (td/view cp tok) uid addr #(f % ds)))))
            result (binding [vio/*server* (fn [app state vars o]
                                            (if-let [server (get @(:vsam-servers cp) (s/upper-case app))]
                                              (server uid state vars o) {:rc 8}))]
                     (with-open [access (vio/keyed-scope resolve-dd)]
                      (if (and (esa390.sql.Sql/active) (= uid (.user (esa390.sql.Sql/current))))
                     (route! cp tok line)
                     (with-open [scope (esa390.sql.Sql/enter uid)] (route! cp tok line)))))
            rc (when (map? result) (:rc result))]
        (when (or (number? rc) (#{"WRITE" "ERASE" "SUBMIT" "MSG" "SMSG" "ADMIN" "INSTALL"} op))
          (log/record! cp uid (if (and (number? rc) (>= rc 8)) "ERROR" "INFO")
                       (str op (when (number? rc) (str " RC=" rc)))))
        result)
      (catch Exception e
        (log/record! cp uid "ERROR" (str op " " (.getSimpleName (class e))))
        (throw e)))))


(defn- ^{:static true :edit "2026-12-20"} mapping
  "Resolves the virtual assignment to the disk image."
  [cp tok a]
  (let [u (:uid (session cp tok)) db @(:state cp)
        m (ensure! (get-in db [:users u :disks (dev a)]) "No minidisk at address")]
    (merge (get-in db [:volumes (:volume m)]) m)))


(defn ^{:static true :edit "2026-12-26"} migrate-dates!
  "Validate a single accessed CMS disk under the CP monitor before scanning or committing."
  [cp tok mode apply?]
  (locking cp
    (let [me (session cp tok) [addr disk] (get-in me [:modes mode])]
      (when-not (and (#{"MAIN" "OPERATOR"} (:uid me)) disk
                     (= disk (mapping cp tok addr)) (= :fba (:kind disk))
                     (= "RW" (:mode disk)) (not (contains? (:read-modes me) mode)))
        (throw (ex-info "Writable CMS disk required" {:rc 12})))
      (fs/operate disk (if apply? :apply-dates :check-dates) nil nil))))


(defn ^{:static true :edit "2026-12-20"} io!
  "Performs the requested device access."
  [cp tok a op & args]
  (locking cp
    (let [{:keys [kind path start length mode]} (mapping cp tok a)
          write? (#{:write :write-block} op)
          [n h r k data] args]
      (ensure! (or (not write?) (= mode "RW")) "Read-only link")
      (ensure! (and (integer? n) (<= 0 n) (< n length)) "Minidisk boundary")
      (with-open [d (disk/mount path kind (boolean write?))]
        (ensure! (<= (+ start length) (disk/units d)) "Image shortened")
        (case op
          :read-block (disk/block d (+ start n))
          :write-block (disk/block! d (+ start n) h)
          (:read :write)
          (let [extent (disk/define-extent (* length 15) 0 (dec (* length 15))
                                            (if (= mode "RW") :rw :r))]
            (disk/locate-record extent n h r op)
            (if write? (disk/record! d (+ start n) h r k data)
                (ensure! (some #(when (= r (:id %)) %) (disk/records d (+ start n) h))
                         "Record not found")))
          (throw (ex-info "Invalid disk operation" {})))))))


(defn ^{:static true :edit "2026-12-20"} job!
  "Starts a job with the assigned devices."
  [cp tok a system source & [programs]]
  (locking cp
    (let [{:keys [kind path mode]} (mapping cp tok a)]
      (ensure! (and (= kind :jcl) (= mode "RW")) "JCL requires assigned RW ESADASD volume")
      (with-open [v (dasd/mount path)]
        (let [report (jcl/run! {:system system :programs programs :volumes {(:serial (dasd/label v)) v}} source)
              uid (:uid (session cp tok))
              db @(:state cp)
              {:keys [class hold copies]} (get-in db [:users uid :spool-options :printer])
              jobs (filter seq (keep :spool (:results report)))
              [next-db ids] (reduce (fn [[db ids] lines]
                                      (let [[db desc] (spool/add db uid uid :printer lines (or class "A")
                                                                 (boolean hold) (or copies 1))]
                                        [db (conj ids (:id desc))])) [db []] jobs)]
          (when (seq ids) (commit! cp next-db))
          (assoc report :printer-ids ids))))))


(defn ^{:static true :edit "2026-12-20"} submit-reader!
  "Passes the order to the virtual reader."
  [cp tok a system]
  (locking cp
    (let [uid (:uid (session cp tok))
          [_ file] (spool/execute @(:state cp) uid "READ RDR")]
      (ensure! file "Reader empty or held")
      (let [report (job! cp tok a system (s/join "\n" (:lines file)))]
        (spool! cp uid "READ RDR")
        (select-keys report [:job :system :printer-ids])))))


(defn ^{:static true :edit "2026-12-20"} load!
  "Loads the program into the guest memory."
  [cp tok offset data]
  (locking cp
    (let [mem (get-in (session cp tok) [:cpu :memory])
          bytes (byte-array (map unchecked-byte data))]
      (ensure! (not (:busy (session cp tok))) "CPU busy")
      (ensure! (and (integer? offset) (<= 0 offset (- (count mem) (count bytes)))) "Guest memory boundary")
      (let [result (if (bytes? mem) mem (byte-array (map unchecked-byte mem)))]
        (System/arraycopy bytes 0 result (int offset) (alength bytes))
        (swap! (:live cp) assoc-in [tok :cpu :memory] result)
        :ok))))


(defn ^{:static true :edit "2026-12-20"} peek-memory
  "Read the requested memory area for inspection."
  [cp tok offset n]
  (locking cp (cms/storage (:cpu (session cp tok)) offset n)))


(defn- ^{:static true :edit "2026-12-20"} virtual-io
  "Assigns a virtual device to the guest access."
  [cp tok state ir]
  ;; Private guest ABI. No host paths or CP session tokens in guest registers.
  (let [writing (= 251 (nth ir 3))
        r #(cms/reg state %)
        a (format "%03X" (r 2))
        kind (:kind (mapping cp tok a))
        p (bit-and (r 1) (if (= 1 (:amode31 @(:psw state))) 0x7fffffff 0xffffff))
        n (r 0)
        fba (= kind :fba)]
    (ensure! (#{:fba :ckd :eckd} kind) "Raw device required")
    (ensure! (<= n 65536) "Buffer too large")
    (if writing
      (let [b (cms/storage state p n)]
        (if fba (io! cp tok a :write-block (r 3) b)
            (io! cp tok a :write (r 3) (r 4) (r 5) [] b))
        (assoc-in state [:gpr 15] 0))
      (let [b (if fba (io! cp tok a :read-block (r 3))
                  (:data (io! cp tok a :read (r 3) (r 4) (r 5))))
            mem (:memory state)]
        (ensure! (and (<= (count b) n) (<= (+ p (count b)) (count mem))) "Insufficient guest buffer")
        (let [dest (if (bytes? mem) (aclone ^bytes mem) (byte-array (map unchecked-byte mem)))]
          (System/arraycopy (byte-array (map unchecked-byte b)) 0 dest (int p) (count b))
          (-> state (assoc :memory dest) (assoc-in [:gpr 0] (count b)) (assoc-in [:gpr 15] 0)))))))


(defn- ^{:static true :edit "2026-12-20"} panel-service
  "Ties panel operations to the registered session."
  [host tok state ir]
  (let [load? (= 247 (nth ir 3))
        state (if load? (dissoc state :panel-bindings) state)]
    (try
      (let [p (cms/reg state 1) dest (cms/reg state 2) capacity (cms/reg state 0)
            panel (when load?
                    (let [file (s/trim (ps/decode-text (cms/storage state p 9)))
                          spec (str (s/trim (subs file 0 (min 8 (count file)))) " " (subs file (min 8 (count file))))
                          id (ps/file-spec spec "STREAM")]
                      (locking host (ps/decode (cms-command host tok (str "TYPE " id))))))
            data (if load? (:stream (ps/build (:fields panel)))
                   (let [aid (first (cms/storage state p 1))
                         k (some (fn [[k v]] (when (= aid v) (s/upper-case (name k)))) term/aids)]
                     (term/ebcdic (get (:panel-bindings state) k ""))))
            n (count data) mem (:memory state)
            rc (cond (zero? n) 4 (or (> n capacity) (> (+ dest n) (count mem))) 8 :else 0)]
        (cond-> (-> state (assoc-in [:gpr 0] n) (assoc-in [:gpr 15] rc))
          (zero? rc) (assoc :memory (if (bytes? mem)
                                      (let [copy (aclone ^bytes mem)]
                                        (System/arraycopy (byte-array (map unchecked-byte data)) 0 copy (int dest) n) copy)
                                      (reduce-kv #(assoc %1 (+ dest %2) %3) mem (vec data))))
          (and load? (zero? rc)) (assoc :panel-bindings (:bindings panel))))
      (catch Exception _ (-> state (assoc-in [:gpr 15] 12) (assoc-in [:gpr 0] 0))))))


(defn ^{:static true :edit "2026-12-21"} print-stream!
  "Apply a 3270 write to the session printer buffer. Commit one non-display-safe text page to PRT."
  [host tok record]
  (locking host
    (let [{:keys [uid printer]} (session host tok)
          page (term/write-stream (or printer (term/blank)) record)
          db @(:state host)
          {:keys [class hold copies]} (get-in db [:users uid :spool-options :printer])
          [updated job] (spool/add db uid uid :printer (mapv s/trimr (term/display page))
                                   (or class "A") (boolean hold) (or copies 1))]
      (commit! host updated)
      (swap! (:live host) assoc-in [tok :printer] page)
      job)))


(defn ^{:static true :edit "2026-12-20"} install-terminal
  "Connects the virtual terminal to the guest’s SVC table."
  [cpu host tok]
  (-> (term/install cpu host #(screen host tok) (fn [& args] (apply terminal! host tok args)))
      (svc/install 247 #(panel-service host tok %1 %2))
      (svc/install 252 #(panel-service host tok %1 %2))
      (svc/install 253 (fn [state _]
                         (let [n (cms/reg state 0) p (cms/reg state 1)]
                           (ensure! (<= 2 n 65535) "Invalid printer record length")
                           (print-stream! host tok (cms/storage state p n))
                           (assoc-in state [:gpr 15] 0))))))


(defn- ^{:static true :edit "2026-12-26"} environment-control
  "Bind the guest API to this session and its accessed CMS disks."
  [cp tok request output]
  (env/control tok (:environments (session cp tok)) request
               (fn [name type] (locking cp (cms-read cp tok name type)))
               (fn [name tail]
                 (let [r (run-script cp tok "REXX" name tail)]
                   (swap! output into (:output r))
                   (:rc r)))
               (:system-environments cp) (#{"MAIN" "OPERATOR"} (:uid (session cp tok)))))


(defn- ^{:static true :edit "2026-12-21"} c-driver
  "Restrict C streams to the session's current disk mappings, tape, console and spool queues."
  [cp tok output & [request]]
  (let [emit (fn [line]
               (ensure! (< (count @output) 4000) "C console output limit")
               (swap! output conj line)
               (when-not request
                 (screen-line! cp tok line)
                 (when-let [echo (:echo rx/*io*)] (echo line))))]
    (cd/device
     {:emit emit
      :list-call (list-service cp tok)
      :rx-control #(environment-control cp tok % output)
      :rx-request request
      :guest-command (fn [env line]
                       (case env
                         "COMMAND" (command! cp tok line)
                         ("CMS" "CP") (command! cp tok (str env " " line))
                         (cmd/unknown "CMS environment" env #{})))
      :exec (fn [line]
              ;; REXX receives one argument string. PARSE ARG splits it inside the EXEC.
              (let [[name tail] (s/split (s/trim line) #"\s+" 2)]
                (run-script cp tok "REXX" (s/upper-case name) tail)))
      :panel (fn [id]
               (let [[source compiled?] (locking cp
                                         (if-let [mode (file-mode cp tok id "PANEL")]
                                           [(cms-command cp tok (str "TYPE " id " PANEL " mode)) false]
                                           [(cms-read cp tok id "STREAM") true]))]
                 (cd/show-panel source #(panel-dialog! cp tok %1 %2) compiled?)))
      :input (fn []
               (let [q (:input-queue (session cp tok))
                     line (locking q (when (seq @q) (let [x (first @q)] (swap! q #(vec (rest %))) x)))
                     value (or line (when-let [read-input (:input rx/*io*)] (read-input)))]
                 (cd/raw (if value (str value "\n") ""))))
      :reader #(locking cp (:lines (spool! cp (:uid (session cp tok)) "READ RDR")))
      :publish #(publish-records! cp tok %1 %2)
      :resolve
      (fn [name mode data]
        (locking cp
          (let [me (session cp tok) binary? (s/includes? mode "b")]
            (if-let [binding (when (s/starts-with? name "DD:")
                               (let [id (get-in me [:cms-options :dd (subs name 3)])]
                                 (when (and id (s/starts-with? id "VSAM:")) id)))]
              (do (ensure! (and (not binary?) (not (cd/writable? mode))) "VSAM text input only")
                  (cd/raw (vsam-input cp tok binding)))
              (if (= name "TAPE181")
              (do (ensure! (not (cd/writable? mode)) "Tape is read-only")
                  (let [[next _ bytes] (het/read-file (:tape me))]
                    (swap! (:live cp) assoc-in [tok :tape] next)
                    (if (or binary? (nil? bytes)) (or bytes (byte-array 0))
                      (cd/raw (String. ^bytes bytes "Cp037")))))
              (let [id (if (s/starts-with? name "DD:") (get-in me [:cms-options :dd (subs name 3)]) name)
                    _ (ensure! (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" (or id "")) "Invalid CMS file ID")
                    _ (when (cd/writable? mode) (assert-writable! cp tok id))
                    exists (seq (cms-command cp tok (str "FILELIST " id)))
                    member (when exists (stored-member cp tok id))]
                (cond
                  data
                  (do (if binary?
                        (do (ensure! (not (map? member)) "Use text mode for formatted members")
                            (write-member! cp tok id (str "ESABIN1 " (.encodeToString (java.util.Base64/getEncoder) data))))
                        (do (when-let [len (and (map? member) (:lrecl member))]
                              (ensure! (every? #(<= (count %) len) (cd/lines data)) "Record too long"))
                            (cms-command cp tok (str "WRITE " id) (cd/text data))))
                      (byte-array 0))
                  (s/starts-with? mode "w") (byte-array 0)
                  (not exists) (do (ensure! (s/starts-with? mode "a") "File not found") (byte-array 0))
                  :else (let [value (cms-command cp tok (str "TYPE " id))]
                          (if (and binary? (s/starts-with? value "ESABIN1 "))
                            (.decode (java.util.Base64/getDecoder) (subs value 8))
                            (cd/raw value))))))))))})))


(defn- ^{:static true :edit "2026-12-27"} svc-command
  "Use the current user's command path and a private list context for this RUN."
  [cp tok lists output state {:keys [ia tokens command eplist call-type]}]
  (let [op (s/upper-case (or command ""))
        args (or (:arguments eplist) (s/join " " (rest tokens)))
        done (fn [cpu rc] (cms/return-202 cpu ia rc))]
    (try
      (case (when (seq tokens) op)
        "LSTPUT" (done state (parse-long (lists "lstput" (s/replace-first args #" " (str (char 0))))))
        "LSTOPEN" (done state (parse-long (lists "lstopen" args)))
        ("LSTGET" "WEBREQ") (let [a (cms/reg state 2) n (cms/reg state 3)
                       bs (.getBytes ^String (if (= op "WEBREQ") (esa390.c.WebRequest/call args) (lists "lstget" args)) (esa390.CodePage/name))]
                   (if (or (zero? n) (> n 65536) (> (count bs) n) (> (+ a n) (count (:memory state))))
                     (done state 28)
                     (done (guest-cc/write-b state a (concat (map #(bit-and 255 %) bs)
                                                              (repeat (- n (count bs)) 64))) 0)))
        (cond
          (#{5 16 254 255} call-type) (done state -6)
          (= 2 call-type)
          (let [r (env/dispatch tok (:environments (session cp tok)) op args
                                #(c-driver cp tok %1 %2) (:system-environments cp)
                                (fn [member image request]
                                  (run-script cp tok "REXX" member (:command request)
                                              nil {:image image :request request})))]
            (swap! output into (:output r))
            (done state (or (:rc r) -3)))
          (#{"RUN" "LOADMOD" "START" "CRUN" "LOAD"} op) (done state -2)
          (or (cli/supported op) (#{"CP" "MSG" "SMSG" "Z"} op))
          (let [reply (command! cp tok (str op " " args))]
            ;; CRUN clients inspect the nested script response, including its language and RC.
            (when (and (nil? cd/*command-words*) (seq (:output reply)))
              (swap! output into (:output reply)))
            (done (assoc state :response reply) (or (:rc reply) 0)))
          (and (seq tokens) (re-matches #"[A-Z0-9@$#]{1,8}" op) (file-mode cp tok op "EXEC"))
          (let [reply (run-script cp tok "EXEC" op (not-empty args))]
            (swap! output into (:output reply))
            (done state (:rc reply)))
          :else (done state -3)))
      (catch Exception e
        (let [rc (cond
                   (and (= op "CP") (re-find #"(?i)unknown" (str e))) -1
                   (= "CMS EXEC file not found" (.getMessage e)) -3
                   :else (or (:rc (ex-data e)) 16))]
          (done (assoc state :response {:error (.getMessage e)}) rc))))))


(defn- ^{:static true :edit "2026-12-30"} disk-dd
  "SVC 237 transfers one named CMS file between the caller's disks and its job-local DD map."
  [cp tok output c _]
  (try
    (locking cp
      (let [p (guest-cc/reg c 1)
            decode #(String. (byte-array (map unchecked-byte %)) (esa390.CodePage/name))
            field #(s/trim (decode (guest-cc/read-b c (+ p %) 8)))
            [op dd fnm ft fm] (mapv field [0 8 16 24 32])
            id (str (name! fnm) " " (name! ft) " " fm)
            _ (ensure! (re-matches #"[A-Z]" fm) "Expected a disk mode")
            records (get @(:os-dd c) (name! dd))]
        (if (= op "READ80")
          (let [lines (s/split-lines (cms-command cp tok (str "TYPE " id)))
                card (fn [line]
                       (let [v (term/ebcdic (format "%-80s" line))]
                         (ensure! (and (= 80 (count v)) (= line (s/trimr (decode v)))) "Invalid FB80 input")
                         v))]
            (swap! (:os-dd c) assoc dd (mapv (comp card s/trimr) lines)))
          (do
            (assert-writable! cp tok id)
            (ensure! (seq records) "Empty DD")
            (ensure! (empty? (cms-command cp tok (str "FILELIST " id))) (str id " already exists"))
            (cms-command cp tok (str "WRITE " id)
              (case op
                "PRINT" (s/join "\n" (map (comp s/trimr decode) records))
                "DECK" (let [deck (module/text-file (mapcat identity records))]
                         (module/cards deck) deck)
                (throw (ex-info "Invalid DD request" {})))))))
      (guest-cc/put-r c 15 0))
    (catch Exception e
      (swap! output conj (str "DD transfer failed - " (.getMessage e)))
      (guest-cc/put-r c 15 12))))


(defn- ^{:static true :edit "2026-12-30"} unit-record
  "SVC 233 handles bounded EBCDIC records. Reader selection never consumes a spool file."
  [cp tok c _]
  (try
    (locking cp
      (let [r #(guest-cc/reg c %) n (r 0) p (r 1) device (r 2) index (r 3)
            uid (:uid (session cp tok)) db @(:state cp)
            q (case device 12 :reader 13 :punch 14 :printer)
            lim (if (= q :printer) 132 80)
            result (fn [s rc len] (-> s (guest-cc/put-r 15 rc) (guest-cc/put-r 0 len)))
            rows (get-in c [:unit-records device] [])]
        (ensure! (not (get-in db [:users uid :drained q])) "Device drained")
        (cond
          (= q :reader)
          (let [id (r 4)
                file (first (sort-by :id (filter #(and (= uid (:owner %)) (= q (:queue %))
                                                    (not (:held? %)) (or (zero? id) (= id (:id %))))
                                                  (vals (:spool db)))))
                line (get (:lines file) index)]
            (ensure! (and (<= 0 index) (<= 0 n)) "Invalid record request")
            (if (nil? line) (result c 4 0)
              (let [data (term/ebcdic line) size (count data)]
                (if (> size n) (result c 8 size)
                  (result (-> c (guest-cc/write-b p data) (guest-cc/put-r 4 (:id file))) 0 size)))))

          (= index 1)
          (do (ensure! (seq rows) "Empty file")
              (publish-records! cp tok (if (= q :punch) "PUNCH" "PRINT") rows)
              (result (update c :unit-records dissoc device) 0 (count rows)))

          (= index 2) (result (update c :unit-records dissoc device) 0 0)

          :else
          (let [_ (ensure! (and (zero? index) (<= 1 n lim) (< (count rows) 10000)) "Bad spool record")
                v (guest-cc/read-b c p n)
                line (String. (byte-array (map unchecked-byte v)) (esa390.CodePage/name))]
            (ensure! (= v (term/ebcdic line)) "Non-roundtrippable record")
            (result (assoc-in c [:unit-records device] (conj rows line)) 0 n)))))
    (catch Exception _ (guest-cc/put-r c 15 12))))


(defn- ^{:static true :edit "2026-12-30"} vector-service
  "Enter a boot guest's own service code. Preserve the continuation and condition code per invocation."
  [c [_ _ _ n :as ir]]
  (let [base (:guest-vectors c)
        target (if base (guest-cc/number-of (guest-cc/read-b c (+ base (* 4 n)) 4)) 0)]
    (cond
      (= n 235)
      (let [p (guest-cc/reg c 1)]
        (ensure! (and (<= 0 p) (zero? (mod p 4))) "Invalid SVC table alignment")
        (when (pos? p) (guest-cc/read-b c p 1024))
        (assoc c :guest-vectors (when (pos? p) p)))

      (= n 236)
      (let [[resume cc] (ensure! (peek (:guest-frames c)) "No SVC continuation")]
        (swap! (:psw c) assoc :cc cc)
        (-> c (assoc :next-pc resume) (update :guest-frames pop)))

      (zero? target)
      ((get (:machine-services c) n (get svc/jump-table n)) c ir)

      :else
      (do
        (ensure! (and (even? target) (< target (:guest-limit c))
                      (< (count (:guest-frames c)) 64)) "Bad SVC vector or nesting limit")
        (-> c (update :guest-frames conj [(:next-pc c) (:cc @(:psw c))])
            (assoc :next-pc target))))))


(defn- ^{:static true :edit "2026-12-30"} boot-services
  "Keep guest vectors local to this execution. Ordinary programs keep their normal SVC table."
  [c image]
  (if (:boot? image)
    (assoc c :machine-services (:svc-table c) :guest-frames [] :guest-limit (count (:bytes image))
             :svc-table (zipmap (range 256) (repeat vector-service)))
    c))


(defn- ^{:static true :edit "2026-12-30"} filedef-cards
  "Read mapped SYSIN as fixed EBCDIC cards for a binary guest."
  [cp tok defs]
  (if-let [id (defs "SYSIN")]
    (let [rows (s/split-lines (cms-command cp tok (str "TYPE " id)))]
      {"SYSIN" (mapv (fn [line]
                       (let [raw (.getBytes ^String (format "%-80s" line) (esa390.CodePage/name))]
                         (ensure! (= 80 (count raw)) "SYSIN requires FB80")
                         (mapv #(bit-and 255 %) raw))) rows)})
    {}))


(defn- ^{:static true :edit "2026-12-30"} publish-dd!
  "Publish explicitly mapped text DDs on success. Never replace a CMS member."
  [cp tok defs records]
  (locking cp
    (doseq [[dd id] (dissoc defs "SYSIN") :let [rows (get records dd)] :when (seq rows)]
      (assert-writable! cp tok id)
      (ensure! (empty? (cms-command cp tok (str "FILELIST " id))) (str "Target exists " id))
      (cms-command cp tok (str "WRITE " id)
                   (s/join "\n" (map #(s/trimr (String. (byte-array (map unchecked-byte %)) (esa390.CodePage/name))) rows))))))


(defn ^{:static true :edit "2026-12-20"} run!
  "Runs the IR with the devices of the registered VM."
  [cp tok ir & [image]]
  (let [cpu (locking cp
              (let [me (session cp tok)]
                (ensure! (not (:busy me)) "CPU busy")
                (let [cpu (:cpu me) program (cond
                               (:binary? image)
                               (let [a (* 8 (quot (+ 7 (count (:bytes image))) 8))
                                     words (cons (:name image) (when (:args image) (s/split (:args image) #"\s+")))
                                     _ (ensure! (every? #(<= (count %) 8) words) "Maximum 8 bytes per START token")
                                     plist (concat (mapcat #(term/ebcdic (format "%-8s" %)) words) (repeat 8 255))
                                     _ (ensure! (identical? (:bytes image) (:bytes (:loaded me))) "Image changed")
                                     mem (vec (:memory cpu))]
                                 (ensure! (<= (+ a (count plist)) (count mem)) "No room for PLIST")
                                 (-> (vm/initial-state)
                                     (assoc :memory (reduce-kv #(assoc %1 (+ a %2) %3) mem (vec plist)))
                                     (assoc :program-locations [(max 4096 (+ a (count plist)))])
                                     (assoc-in [:gpr 1] a)))
                               image
                               (let [{:keys [locations entry bytes]} image
                                     start (.indexOf locations entry)
                                     n (count (:memory cpu))]
                                 (ensure! (and (>= start 0) (<= (count bytes) n)) "Invalid entry or image too large")
                                 (assoc (vm/initial-state) :pc start
                                        :program-locations (conj locations (count bytes))
                                        :memory (if (> n 16777216) (space/load-image n bytes) (into (vec bytes) (repeat (- n (count bytes)) 0)))))
                               :else (-> cpu (assoc :pc 0) (dissoc :program-locations :esa390.interpreter/program)))]
                  (when (and image (not (:binary? image))) (swap! (:live cp) update tok dissoc :loaded))
                  (swap! (:live cp) assoc-in [tok :busy] true)
                  program)))]
    (try
      (let [
          output (atom [])
          lists (list-service cp tok)
          defs (if (and (:binary? image) (not (:boot? image)))
                 (or (get-in (session cp tok) [:cms-options :dd]) {}) {})
          dd-map (atom (filedef-cards cp tok defs))
          bridge (fn [state args] (svc-command cp tok lists output state args))
          allowed? (fn [] (when-let [uid (get-in @(:live cp) [tok :uid])]
                            (let [db @(:state cp)]
                              ;; Preserve the existing CPU policy independently of direct CP commands.
                              (or (rights/privileged? db uid) (rights/main-delegated? db uid)))))
          _ (when-not (allowed?) (swap! (:psw cpu) assoc :problem 1))
          guest (-> cpu (assoc :steps 0 :halted? false :operator-check allowed?)
                    (dissoc :response) cms/install (assoc :cms-execute bridge)
                    (svc/install 233 (partial unit-record cp tok))
                    (svc/install 237 (partial disk-dd cp tok output))
                    (svc/install 239 (rxc/service
                                      #(run-script cp tok "REXX" "RXENTRY" (:args image) nil {:image %})
                                      output))
                    (svc/install 242 (env/service #(environment-control cp tok % output)))
                    (svc/install 254 (cd/service (c-driver cp tok output)))
                    (svc/install 4 cd/storage-service) (svc/install 5 cd/storage-service)
                    (svc/install 120 cd/storage-service)
                    (svc/install 246 (fn [s _] (assoc s :halted? true)))
                    (install-terminal cp tok)
                    (os/install #(swap! output conj %) dd-map (update-keys (:symbols image) name))
                    (svc/install 250 (fn [s i] (virtual-io cp tok s i)))
                    (svc/install 251 (fn [s i] (virtual-io cp tok s i)))
                    (boot-services image))
          end (binding [env/*scope* (env/enter tok)]
                (if (:binary? image) (decode/execute guest image) (vm/run ir {:cpu guest})))]
      (when (and (seq defs) (zero? (guest-cc/reg end 15)))
        (publish-dd! cp tok defs @dd-map))
      (locking cp (session cp tok) (swap! (:live cp) assoc-in [tok :cpu] (update (dissoc (if (:boot? image) (assoc end :svc-table {}) end) :unit-records :machine-services :guest-frames :guest-limit :guest-vectors :operator-check :cms-execute :wto :os-dd :os-entries :os-pool :os-pending :os-open :os-pos :os-trap :os-pica :os-interrupt :os-loaded) :svc-table dissoc 4 5 120 233 237 238 239 242 254 202 244 245 246 247 248 249 250 251 252 253)))
      (cond-> (select-keys end [:response :gpr :fpr :steps :pc :halted?]) (seq @output) (assoc :response @output)))
      (catch Exception e
        (log/record! cp (get-in @(:live cp) [tok :uid]) "ERROR" (str "GUEST " (.getSimpleName (class e))))
        (throw e))
      (finally (locking cp (when (get @(:live cp) tok) (swap! (:live cp) assoc-in [tok :busy] false)))))))


(defn ^{:static true :edit "2026-12-20"} submit!
  "Submits an execution to the VM."
  [cp tok ir]
  (locking cp (session cp tok)
    (.submit ^java.util.concurrent.ExecutorService (:pool cp)
             ^java.util.concurrent.Callable (fn [] (run! cp tok ir)))))


(defn ^{:static true :edit "2026-12-20"} assemble-program
  "Translates the selected source text into an executable guest program."
  [source]
  (let [image (asm/assemble source {:copies {"PANEL" (hio/read-text (io/resource "esa390/PANEL.mac"))}})]
    (ensure! (and (nil? (:sections image)) (seq (:instructions image))) "Single executable section required")
    image))


(defn ^{:static true :edit "2026-12-20"} execute!
  "Carry out the prepared guest program."
  [cp tok source]
  (let [a (assemble-program source)] (run! cp tok (:instructions a) a)))


(defn ^{:static true :edit "2026-12-20"} launch!
  "Starts the guest order with the desired configuration."
  [cp tok source]
  (let [a (assemble-program source)]
    (.submit ^java.util.concurrent.ExecutorService (:pool cp)
             ^java.util.concurrent.Callable (fn [] (run! cp tok (:instructions a) a)))))


(defn ^{:static true :edit "2026-12-21"} cics-directory!
  "Maintain the installed DOS/VSE directory under its authenticated owner. Validate references before publication."
  [cp tok op tx phase & [value]]
  (locking cp
    (let [uid (:uid (session cp tok)) db @(:state cp) u (user db uid)
          catalog (:cics u)
          _ (ensure! (and (#{:vse :mvs} (:system u)) (= uid (:owner catalog))) "CICS region login required")
          _ (when (#{"PROGRAM" "TRANSACTION" "INSTALL" "DEFINE" "ALTER" "REMOVE"
                     "CREATE" "CHANGE" "DROP" "DELETE"} op)
              (racf/authorize! db uid "TCICSTRN" "CEDA" "READ")
              (racf/authorize! db uid "FACILITY" "ESA.CICS.REGISTER" "UPDATE")
              (racf/authorize! db uid "FACILITY" (str "ESA.CICS.REGISTER." uid) "UPDATE"))
          directory (:transactions catalog) entry (directory tx)
          programs (:programs catalog {}) maps (:maps catalog {}) links (:links catalog {})
          disabled (:disabled catalog #{})
          save #(commit! cp (assoc-in db [:users uid :cics] %))
          valid #(ensure! (re-matches #"[A-Z0-9@$#]{1,8}" (or % "")) "Invalid resource name")
          program? #(or (contains? (:active-loads catalog) %) (programs %) (= :cics (get-in u [:phases % :kind])))]
      (case op
        "ADMIN-CHECK" (racf/authorize! db uid "TCICSTRN" tx "READ")
        "LIST" directory
        ("PROGRAM" "TRANSACTION" "INSTALL") (save (lib/register catalog (:phases u) op tx phase value))
        "LOADS" (into {} (for [[k v] (:loads catalog)]
                            [k [(:language v) (get-in v [:package :collection]) (count (get-in v [:package :requests]))]]))
        "INQUIRE" (let [rows (case phase
                               "PROGRAM" (merge (into {} (for [[k v] (:phases u) :when (= :cics (:kind v))] [k "ASM"]))
                                                (zipmap (keys programs) (repeat "C")) (zipmap (:active-loads catalog) (repeat "LOAD")))
                               "MAPSET" (zipmap (keys maps) (repeat "INSTALLED"))
                               "TRANSACTION" (into {} (for [[k v] directory]
                                                       [k {:program v :mapset (links k) :enabled (not (disabled k))}])))]
                    (if tx (ensure! (get rows tx) "Unknown CICS resource") rows))
        "START" (do (racf/authorize! db uid "TCICSTRN" tx "READ")
                    (ensure! entry "Unknown transaction")
                    (ensure! (not (disabled tx)) "Transaction disabled")
                    (let [image (if (contains? (:active-loads catalog) entry)
                                  {:module (ensure! (get-in catalog [:loads entry]) "Missing load module")}
                                  (if-let [source (programs entry)] {:c-source source :storage (:storage u)}
                                  (ensure! (get-in u [:phases entry :image]) "Missing CICS phase")))]
                      (assoc image :entry-map (links tx) :entry-stream (maps (links tx)))))
        ("ENABLE" "DISABLE") (do (ensure! entry "Unknown transaction")
                                  (save (assoc catalog :disabled ((if (= op "ENABLE") disj conj) disabled tx))))
        ("DEFINE" "ALTER" "REMOVE")
        (let [_ (valid tx) program (= phase "PROGRAM") resources (if program programs maps)
              kind (if program :programs :maps)]
          (ensure! (#{"PROGRAM" "MAPSET"} phase) "Invalid resource class")
          (ensure! (if (= op "DEFINE") (not (contains? resources tx)) (contains? resources tx))
                   "Resource exists or is missing")
          (when-not program (ensure! (not= tx "NONE") "NONE is reserved for unbinding a mapset"))
          (when program (ensure! (and (not (contains? (:active-loads catalog) tx)) (nil? (get-in u [:phases tx]))) "Name belongs to a VSE phase"))
          (if (= op "REMOVE")
            (do (ensure! (not (some #{tx} (vals (if program directory links)))) "Resource still in use")
                (save (assoc catalog kind (dissoc resources tx))))
            (let [data (if program (cg/validate! value) (cstream/encode (cstream/decode value)))]
              (save (assoc-in catalog [kind tx] data)))))
        ("CREATE" "CHANGE" "DROP" "DELETE")
        (do (ensure! (re-matches #"[A-Z0-9]{4}" (or tx "")) "Use four characters for transaction ID")
            (ensure! (if (= op "CREATE") (nil? entry) entry) "Transaction already exists or missing")
            (if (#{"DROP" "DELETE"} op)
              (save (assoc catalog :transactions (dissoc directory tx) :links (dissoc links tx) :disabled (disj disabled tx)))
              (let [name (or phase entry)]
                (ensure! (program? name) "Use a defined C program or compiled CICS phase")
                (when (and value (not= value "NONE")) (ensure! (maps value) "Missing mapset"))
                (save (assoc catalog :transactions (assoc directory tx name)
                             :links (cond (nil? value) links (= value "NONE") (dissoc links tx) :else (assoc links tx value)))))))
        (throw (ex-info "Unknown transaction command" {}))))))


(defn- ^{:static true :edit "2026-12-21"} tso-mail!
  "Access only the mailbox of the validated TSO profile inside this guest."
  [cp guest token request]
  (locking cp
    (let [owner (ensure! (online cp guest) "MVS offline")
          state (:mvs-state (session cp owner)) db @(:state cp)
          profiles (get-in db [:mvs-accounts guest])
          uid (get-in @state [:sessions token]) me (profiles uid)
          _ (ensure! (and (:ready @state) me (not (:revoked me))) "TSO session ended")
          key [:mvs-mail (:identity me)] inbox (get-in db key [])]
      (case request
        "LISTBC" (mapv #(dissoc % :lines) inbox)
        "RECEIVE" (when-let [first-item (first inbox)]
                    (commit! cp (assoc-in db key (vec (rest inbox)))) first-item)
        (let [item (if (map? request) request
                     (let [[_ dest body] (re-matches #"(?is)SEND\s+(\S+)\s+(.+)" request)]
                       (ensure! (and body (<= (count body) 4096)) "SEND userid message")
                       {:dest (s/upper-case dest) :message body}))
              dest (profiles (:dest item))
              target [:mvs-mail (:identity dest)]]
          (ensure! (and dest (not (:revoked dest))) "Unknown TSO recipient")
          (ensure! (and (< (count (get-in db target)) 100)
                        (<= (reduce + 0 (map count (:lines item))) 65536)) "TSO mailbox or message full")
          (commit! cp (update-in db target (fnil conj []) (assoc item :from uid))))))))


(defn reset-local-password!
  "Recover an existing local account without changing ownership, grants or revocation.
   The caller must be the region owner, delegated MAIN or the privileged operator."
  [cp tok kind guest id chars]
  (locking cp
    (let [db @(:state cp) actor (:uid (session cp tok))
          system (case kind "RESETTSO" :mvs "RESETVSE" :vse)
          k [(if (= system :mvs) :mvs-accounts :vse-accounts) guest id]
          old (get-in db k)]
      (ensure! (or (= guest actor) (rights/main-delegated? db actor)
                   (and (= actor "OPERATOR") (rights/privileged? db actor))) "Guest owner or administrator required")
      (racf/authorize! db actor "FACILITY" (str "ESA." kind "." guest) "ALTER")
      (ensure! (and old (= system (get-in db [:users guest :system]))) "Unknown local account")
      (let [fresh (tso/profile id chars false)]
        ;; A TSO identity is also the volume and spool key. Never regenerate it.
        (commit! cp (assoc-in db k (cond-> (assoc old :credential (:credential fresh))
                                     (= system :vse) (assoc :identity (:identity fresh))))))
      (when (= system :mvs)
        (when-let [state (get-in @(:live cp) [(online cp guest) :mvs-state])]
          (swap! state (fn [s]
                         (let [tokens (for [[t u] (:sessions s) :when (= id u)] t)]
                           (-> s (update :sessions #(apply dissoc % tokens))
                               (update :command-state #(apply dissoc % tokens))))))))
      (log/record! cp actor "INFO" (str kind " " guest "/" id))
      (str guest "/" id " password reset OK"))))


(defn vse-user!
  "Only the signed-on VSE owner may manage local profiles. Rotate leases on every edit."
  [cp tok action id chars]
  (locking cp
    (let [db @(:state cp) me (session cp tok) guest (:uid me)
          k [:vse-accounts guest] accounts (get-in db k {}) old (accounts id)]
      (ensure! (= :vse (:system me)) "VSE owner console required")
      (racf/authorize! db guest "FACILITY" (str "ESA.VSE.USERS." guest) "ALTER")
      (if (= action "LIST")
        (mapv #(select-keys % [:id :revoked]) (vals accounts))
        (do
          (ensure! (if (= action "ADD") (nil? old) old) "Check local userid")
          (let [new (case action
                      ("ADD" "RESET") (assoc (tso/profile id chars false) :revoked (boolean (:revoked old)))
                      ("REVOKE" "RESUME") (assoc old :revoked (= action "REVOKE") :identity (java.util.UUID/randomUUID))
                      "DROP" (do (ensure! (not (get-in db [:racf :users (str guest "/" id)]))
                                          "Remove RACF profile first") nil)
                      (ensure! false "Unknown VSEUSER operation"))]
            (commit! cp (assoc-in db k (if new (assoc accounts id new) (dissoc accounts id))))
            (str guest "/" id " " action " OK")))))))

(defn vse-access!
  "Bind a restricted VSE console to a live CMS token and local account generation."
  [cp tok {:keys [guest id generation owner]} line chars]
  (locking cp
    (let [db @(:state cp) profile (get-in db [:vse-accounts guest id])
          actor (str guest "/" id) me (session cp tok)]
      (ensure! (and (= :cms (:system me)) (= :vse (get-in db [:users guest :system]))
                    profile (not (:revoked profile))
                    (if line (and (= owner tok) (= generation (:identity profile)))
                        (auth/valid? (:credential profile) chars))) "VSE sign-on required")
      (racf/authorize! db (:uid me) "FACILITY" "ESA.VSE" "READ")
      (racf/authorize! db actor "FACILITY" "ESA.VSE" "READ")
      (cond
        (nil? line) {:guest guest :id id :generation (:identity profile) :owner tok}
        (= line "USERID") actor
        (= line "PASSWORD")
        (let [next (tso/profile id chars false)]
          (commit! cp (assoc-in db [:vse-accounts guest id] next))
          "Password changed. Sign on again.")
        (re-matches #"CICSREG(?:\s.*)?" line) (local-registration! cp guest id line)
        :else "USERID | CICSREG txid module [group] | PASSWORD | LOGOFF"))))


(defn ^{:static true :edit "2026-12-20"} tso!
  "Binds a TSO request to the current guest, only their CP console can create the first account."
  [cp guest action token line chars]
  (locking cp
    (let [host (ensure! (online cp guest) "MVS offline")
          {:keys [mvs-state system]} (session cp host)
          db @(:state cp) spec (user db guest)]
      (ensure! (= system :mvs) "MVS required")
      (when (= action :init) (ensure! (= token host) "Guest console required"))
      (let [profiles (get-in db [:mvs-accounts guest] {})
            uid (get-in @mvs-state [:sessions token])
            profile (get profiles uid)
            valid? (and (:ready @mvs-state) profile (not (:revoked profile)))]
        (when (or uid (= action :login))
          (racf/authorize! db (str guest "/" (or uid (s/upper-case (s/trim line)))) "FACILITY" "ESA.TSO" "READ"))
        (case action
          :context (do (ensure! valid? "TSO session ended")
                       {:uid uid :guest guest
                        :racf-check (fn [ds level] (racf/authorize! @(:state cp) (str guest "/" uid) "DATASET" ds level))
                        :mail #(tso-mail! cp guest token %)
                        :writable? (= "RW" (get-in spec [:disks (get-in spec [:mvs :address]) :mode]))
                        :local (get-in @mvs-state [:command-state token]) :runtime (:runtime cp) :storage (:storage spec)
                        :config (:config @mvs-state {})
                        :named-ipc (:named-ipc @mvs-state)
                        :cancelled? (let [generation (:named-ipc @mvs-state)]
                                      #(let [snap @mvs-state]
                                         (or @(:closing (:runtime cp))
                                             (not (:ready snap))
                                             (not (identical? generation (:named-ipc snap)))
                                             (not= uid (get-in snap [:sessions token])))))
                        :path (str (get-in spec [:mvs :path]) "." (:identity profile) ".dasd")})
          :spool (do (ensure! valid? "TSO session ended")
                     (let [key (:identity profile)
                           store (get-in db [:mvs-spool key] {:users {uid {}}})
                           [next result] (spool/execute store uid line)]
                       (when-not (= next store) (commit! cp (assoc-in db [:mvs-spool key] next)))
                       result))
          (if (and (= action :command) (re-matches #"(?i)CICSREG(?:\s.*)?" line))
            (do (ensure! valid? "TSO session ended") (local-registration! cp guest uid line))
            (tso/access! mvs-state profiles
                       (fn [updated]
                         (doseq [id (keys profiles) :when (not (updated id))]
                           (ensure! (not (get-in db [:racf :users (str guest "/" id)])) "Remove RACF profile first"))
                         (commit! cp (assoc-in db [:mvs-accounts guest] updated)))
                       #(mvs/command! mvs-state (:pool cp) spec (str "S " %))
                       action token (s/upper-case (s/trim line)) chars)))))))


(defn- ^{:static true :edit "2026-12-26"} boot-guest!
  "Start an installed VSE or MVS service disconnected. TSO uses the running MVS guest."
  [cp arg]
  (locking cp
    (let [[uid option extra] (s/split (s/upper-case (s/trim (or arg ""))) #"\s+")
          spec (user @(:state cp) uid) kind (:system spec) tok (UUID/randomUUID)]
      (racf/authorize! @(:state cp) uid "FACILITY" "ESA.LOGON" "READ")
      (ensure! (and (#{:vse :mvs} kind) (nil? extra)
                    (or (nil? option) (and (= :mvs kind) (= "TSO" option)))) "AUTOLOG guest [TSO]")
      (ensure! (not (online cp uid)) "Already online")
      (attach! cp tok uid spec nil nil)
      (try
        (when (= kind :mvs)
          (process-command! cp tok (str "IPL " (get-in spec [:mvs :address])))
          (ensure! (:ready @(:mvs-state (session cp tok))) "MVS IPL failed"))
        (swap! (:live cp) update tok assoc :disconnected? true :console-address nil)
        (str uid (if (= kind :mvs) " MVS READY / TSO AVAILABLE" " VSE READY"))
        (catch Exception e (swap! (:live cp) dissoc tok) (throw e))))))


(defn- ^{:static true :edit "2026-12-26"} system-profile!
  "Run only the exact operator A-disk member at IPL. Offline directory opens never run profiles."
  [cp]
  (let [tok (UUID/randomUUID) uid "OPERATOR"]
    (try
      (let [db @(:state cp)
            root (.toFile (.getParent (:path cp)))
            owned (get-in db [:users uid :disks])
            ;; Never expose a pre-existing, unrelated OPERATOR A disk to MAIN.
            owner-addr (or (:sysprof-owner db)
                           (first (remove owned (concat ["191" "194"] (map #(format "%03X" %) (range 0x196 0x200))))))
            _ (ensure! owner-addr "No free OPERATOR address for SYSPROF")
            next-db (disks/allocate db root uid owner-addr)
            disk (get-in next-db [:users uid :disks owner-addr])
            disks (get-in next-db [:users "MAIN" :disks])
            addr (or (some (fn [[a m]] (when (= disk m) a)) disks)
                     (first (remove disks (cons "194" (map #(format "%03X" %) (range 0x196 0x200))))))
            _ (ensure! addr "No free MAIN address for SYSPROF")
            _ (doseq [[id spec] (:users next-db) m (vals (:disks spec))
                      :when (and (= (:volume disk) (:volume m)) (= "RW" (:mode m)))]
                (ensure! (#{"MAIN" "OPERATOR"} id) "Untrusted SYSProfile volume writer"))
            updated (-> next-db (assoc-in [:users "MAIN" :disks addr] disk) (assoc :sysprof-link addr :sysprof-owner owner-addr))]
        (when (not= db updated) (commit! cp updated))
        (attach! cp tok uid (user updated uid) nil nil)
        (cms-command cp tok (str "ACCESS " owner-addr " A"))
        (if (seq (cms-command cp tok "FILELIST SYSPROF EXEC A"))
          (let [src (cms-command cp tok "TYPE SYSPROF EXEC A")
                result (binding [rx/*io* {}]
                         (run-script cp tok "REXX" "SYSPROF" nil nil
                                     {:image src :autolog #(boot-guest! cp %)}))]
            (log/record! cp uid (if (zero? (:rc result)) "INFO" "ERROR") (str "SYSPROF RC " (:rc result)))
            (assoc (select-keys result [:rc :output]) :address addr))
          {:address addr :absent true}))
      (catch Exception e
        (log/record! cp uid "ERROR" "SYSPROF FAILED")
        {:rc 16 :error (.getMessage e)})
      (finally (swap! (:live cp) dissoc tok)))))

(defn dial-cics
  "Resolve an online CICS guest without borrowing its console lease or SQL identity.
  Validate the original VM on every dispatch and expose only activated load members."
  [cp caller target previous tx]
  (locking cp
    (let [sender (session cp caller)
          uid (:uid sender)
          id (online cp target)
          vm (get @(:live cp) id)
          spec (get-in @(:state cp) [:users target])
          catalog (:cics spec)
          name (get-in catalog [:transactions tx])]
      (ensure! (and (= :cms (:system sender)) id (= target (:owner catalog))
                    (case (:system spec)
                      :mvs (and (= uid (get-in spec [:mvs :sender])) (:ready @(:mvs-state vm)))
                      :vse (contains? (get-in spec [:vse :senders]) uid)
                      false)) "DIAL requires a running CICS guest and authorized CMS sender")
      (let [connection [id (when (= :mvs (:system spec)) (:named-ipc @(:mvs-state vm)))]]
        (if (nil? tx) connection
          (do
            (racf/authorize! @(:state cp) uid "TCICSTRN" tx "READ")
            (ensure! (= connection previous) "Guest restarted. Use PF3 and dial again")
            (ensure! (and (contains? (:active-loads catalog) name)
                          (not (contains? (:disabled catalog) tx))) "Unknown or disabled transaction")
            (ensure! (get-in catalog [:loads name]) "Missing load module")))))))
