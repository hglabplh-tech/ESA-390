;; station.clj — MVS guest installation and life cycle of address spaces.
;; MVS/README.md
(ns esa390.mvs.station
  (:require [cics.preparation :as prep] [esa390.os-phases :as phases] [esa390.cms.module :as modu] [esa390.pli :as pli] [esa390.vm-version :as ver] [cics.languages :as lang] [esa390.batch-languages :as bl] [cics.cguest :as cg] [esa390.cdevices :as cd] [esa390.c90 :as c90] [esa390.mvs.supervisor :as sup :refer [check]] [esa390.dasd :as d]
            [esa390.assets :as assets] [esa390.jcl :as jcl] [esa390.cms.decode :as decode]
            [esa390.PSW :as psw] [esa390.interpreter :as vm] [esa390.assembly :as asm]
            [esa390.cc :as cc] [clojure.java.io :as io] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} record-bytes
  "Creates a local charge set with PSW and executable start code."
  []
  (into [0 8 0 0 0 0 0 0] (:bytes (asm/assemble (assets/text "MVS/MVSBOOT.asm")))))


(defn ^{:static true :edit "2026-12-20"} install
  "Reserve a free CP device as SYSRES and write the boot code."
  [db root [uid addr serial cyl sender :as args]]
  (let [u (get-in db [:users uid]) n (parse-long (or cyl ""))
        path (str (io/file root (str serial ".mvs")))]
    (check (and (= 5 (count args)) u (nil? (:system u)) (not= "OPERATOR" (:role u))
                (not (#{"MAIN" "OPERATOR" "EPROP" "SYSLOG"} uid))
                (not= sender uid) (get-in db [:users sender]) (= :cms (get-in db [:users sender :system] :cms))
                (re-matches #"[0-9A-F]{3}" addr) (not (get-in u [:disks addr]))
                (re-matches #"[A-Z0-9]{1,6}" serial) (not (get-in db [:volumes serial]))
                n (<= 1 n 1024)) "INSTALL MVS user addr serial cylinders sender requires a free disk and separate CMS user")
    (let [record (byte-array (map unchecked-byte (record-bytes)))]
      (d/format! path :mvs serial n)
      (with-open [v (d/mount path)]
        (d/create! v "SYS1.IPL" {:lrecl (count record)})
        (d/store! v "SYS1.IPL" [record] false)))
    (-> db (assoc-in [:volumes serial] {:kind :jcl :path path :vm-version ver/current :units 1})
        (assoc-in [:users uid :disks addr] {:volume serial :start 0 :length 1 :mode "RW" :source [uid addr]})
        (update-in [:users uid] assoc :system :mvs :mvs {:address addr :serial serial :sender sender :path path}))))


(defn ^{:static true :edit "2026-12-22"} stop!
  "Close the volatile IPC generation and invalidate all job/session activity."
  [state]
  (let [[old _] (swap-vals! state #(-> % (assoc :ready false :sessions {} :command-state {})
                                         (dissoc :named-ipc)))]
    (when-let [namespace (:named-ipc old)]
      (.close ^esa390.c.NamedIpc namespace)))
  :stopped)


(defn- ^{:static true :edit "2026-12-20"} boot!
  "Checks SYSRES and starts the stored machine code via the decoder."
  [state {:keys [address path serial]} addr]
  (check (and (= address addr) (not (:ready @state))) "Check IPL address or issue Z EOD")
  (with-open [v (d/mount path)]
    (check (= {:system :mvs :serial serial} (select-keys (d/label v) [:system :serial])) "SYSRES mismatch")
    (let [r (mapv #(bit-and 255 %) (first (d/records v "SYS1.IPL")))
          _ (check (= r (record-bytes)) "Invalid SYS1.IPL")
          p (psw/load-ipl (take 8 r)) code (subvec r 8)
          cpu (decode/execute (assoc (vm/initial-state) :memory code :psw (psw/new-psw p)
                                     :strict-svc? true :svc-table {3 (fn [c _] (assoc c :boot true :halted? true))})
                              {:entry 0 :bytes code})]
      (check (and (:boot cpu) (= 370 (cc/reg cpu 1))) "IPL failed")
      (swap! state assoc :ready true :named-ipc (esa390.c.NamedIpc.) :quiesced false :monitor false :job-log [] :sessions {} :command-state {} :ipl (str (java.time.Instant/now)))
      (str "MVS READY " serial))))


(defn- ^{:static true :edit "2026-12-30"} binary-step
  "Run a named machine module supplied as card-safe STEPLIB data, or bind the preceding object deck."
  [storage emit pending {:keys [files pgm]}]
  (let [payload (fn [id]
                  (let [rows (jcl/input (check (files id) "Missing binary DD"))
                        enc (apply str (map #(s/trimr (String. ^bytes % "Cp037")) rows))]
                    (String. (.decode (java.util.Base64/getDecoder) ^String enc) "UTF-8")))
        go (= "LOADER" pgm)
        image (if go
                (modu/link (modu/autolink [(check @pending "Missing SYSLIN")] payload) storage)
                (modu/read-module (payload "STEPLIB") storage))
        _ (check (or go (= (:entry image) (get (:symbols image) pgm))) "Wrong STEPLIB entry")
        dd (atom {"SYSIN" (if-let [f (files "SYSIN")]
                            (mapv (fn [row] (mapv #(bit-and % 255) row)) (jcl/input f)) [])})
        _ (reset! pending nil)
        end (phases/run image storage dd emit)
        rc (cc/reg end 15)]
    (when (and (zero? rc) (seq (@dd "SYSLIN")))
      (reset! pending (modu/text-file (mapcat identity (@dd "SYSLIN")))))
    (doseq [id (sort (keys @dd)) :let [f (files id)] :when (and (not= id "SYSIN") f (seq (@dd id)))]
      (let [rows (mapv #(byte-array (map unchecked-byte %)) (@dd id))]
        (doseq [line (:spool (jcl/output! f rows))] (emit line))))
    {:rc rc :instructions (:steps end)}))


(defn- ^{:static true :edit "2026-12-22"} run-job
  "Run disk-free steps independently; preserve exclusive SYSRES access for steps with disk DDs."
  [{:keys [storage mvs config named-ipc publish!]} type source emit cancelled?]
  (let [{:keys [path serial]} mvs
        run #(sup/execute % storage emit cancelled? config)
        on-volume (fn [f]
                    (locking (.intern ^String path)
                      (check (not (cancelled?)) "Job cancelled")
                      (with-open [v (d/mount path)]
                        (check (= serial (:serial (d/label v))) "SYSRES mismatch")
                        (f {serial v}))))]
    (if (= type "ASSEMBLE") (run source)
      (let [steps (:steps (jcl/parse :mvs source))
            _ (check (seq steps) "Missing EXEC")
            ;; Verify SYSRES under its ordinary gate, not across waiting C code.
            _ (on-volume (constantly true))
            pipeline (prep/driver steps storage nil true (when publish! (fn [item] (publish! item cancelled?))))
            pending (atom nil)
            compiled (atom nil)
            cobol (bl/cobol-jobs cancelled?)
            fortran (bl/fortran-jobs cancelled?)
            cc-job (fn [lang {:keys [files]}]
                     (let [lines (map #(s/trimr (String. ^bytes % "Cp037")) (jcl/input (files "SYSIN")))
                           listing (if (= lang :pli) (pli/compile-source (s/join "\n" lines) :mvs) (c90/compile-source (s/join "\n" lines) false :mvs))
                           result (when-let [dd (files "SYSLIN")]
                                    (jcl/output! dd (mapv #(d/encode % (or (:lrecl dd) 80))
                                                           (s/split-lines listing))))]
                       (reset! compiled listing)
                       (merge {:rc 0} result)))
            env (fn [volumes namespace]
                  (let [run-compiled (fn [{:keys [files]}]
                                        (let [lookup (fn [name] (s/join "\n" (map #(s/trimr (String. ^bytes % "Cp037"))
                                                                       (jcl/input (check (files name) "Missing REXX DD")))))]
                                          (sup/execute (check @compiled "CC or PLI step required") storage
                                                       emit cancelled? (assoc config :services-extra
                                                                              {203 (c90/rexx-service lookup emit)
                                                                               254 (cd/service (cd/batch files emit true lookup namespace) cancelled?)}))))]
                  {:system :mvs :volumes volumes :default-volume serial
                   :programs (merge cobol fortran {"CC" (partial cc-job :c) "PLI" (partial cc-job :pli)
                              "CICSPLI" (fn [{:keys [files]}] (lang/execute-pli (bl/source files "SYSIN")))
                              "CICSF77" (fn [{:keys [files]}] (lang/execute-fortran (bl/source files "SYSIN")))
                              "CICSCBL" (fn [{:keys [files]}] (lang/execute (bl/source files "SYSIN")))
                              "CICS" (fn [{:keys [files]}]
                                       (let [cards (jcl/input (check (files "SYSIN") "CICS requires SYSIN"))
                                             text (s/join "\n" (map #(s/trimr (String. ^bytes % "Cp037")) cards))]
                                         (cg/execute text storage)))
                              "CRUN" run-compiled "PLIRUN" run-compiled
                              "MULTI" (fn [_] (run (assets/text "MVS/MULTI.ASSEMBLE")))})}))
            results (mapv (fn [step]
                            (check (not (cancelled?)) "Job cancelled")
                            (check (and (not= "IDCAMS" (:pgm step))
                                        (not-any? #(s/starts-with? (str (:name %)) "SYS1.") (vals (:files step))))
                                   "SYSRES protected")
                            (let [disk? (some :name (vals (:files step)))
                                  bind (fn [v ns]
                                         (let [job (env v ns)]
                                           (if (or (get-in step [:files "STEPLIB"])
                                                   (= "LOADER" (:pgm step)))
                                             (assoc-in job [:programs (:pgm step)] (partial binary-step storage emit pending))
                                             job)))
                                  r (with-open [scope (esa390.sql.Sql/enter (when (esa390.sql.Sql/active) (.user (esa390.sql.Sql/current))))]
                                      (if pipeline (pipeline step) (if disk?
                                      (on-volume #(jcl/step! (bind % nil) step))
                                      (jcl/step! (bind {} named-ipc) step))))]
                              (doseq [line (:spool r)] (emit line))
                              (dissoc r :spool))) steps)]
        {:rc (apply max (map :rc results)) :steps results}))))


(defn ^{:static true :edit "2026-12-20"} submit!
  "Creates your own address space and executes the job in the CP pool."
  [state pool spec name type source]
  (check (:ready @state) "IPL required")
  (check (not (:quiesced @state)) "MVS quiesced")
  (check (< (count (filter :active (vals (:jobs @state)))) 16) "Job queue full")
  (let [generation (:named-ipc @state)
        id (:seq (swap! state update :seq inc))
        job {:id id :name name :active true :output []}
        cancelled? #(or (.isInterrupted (Thread/currentThread)) (not (:ready @state))
                        (not (identical? generation (:named-ipc @state)))
                        (get-in @state [:jobs id :cancel]))
        emit #(swap! state update-in [:jobs id :output] (fn [lines] (if (< (count lines) 500) (conj lines %) lines)))]
    (swap! state assoc-in [:jobs id] job)
    (when (:monitor @state)
      (swap! state update :job-log #(vec (take-last 200 (conj (or % []) [id name])))))
    (.submit ^java.util.concurrent.ExecutorService pool
      ^Runnable (fn []
                  (let [result (try (check (not (cancelled?)) "Job cancelled")
                                    (with-open [scope (esa390.sql.Sql/enter (get-in spec [:mvs :sender]))]
                                      (run-job (assoc spec :config (:config @state {}) :named-ipc generation) type source emit cancelled?))
                                    (catch Exception e {:rc 16 :error (.getMessage e)}))]
                    (swap! state update-in [:jobs id]
                           #(merge % {:active false} (if (:cancel %) {:rc 16 :error "Cancelled"} result))))))
    (select-keys job [:id :name])))


(defn ^{:static true :edit "2026-12-20"} report
  "Delivers job status and console output within the current login."
  [state id]
  (check (get-in @state [:jobs (parse-long (or id ""))]) "Unknown job"))


(defn ^{:static true :edit "2026-12-20"} command!
  "Distributes IPL as well as display, start, abort and shutdown commands."
  [state pool spec line]
  (let [[op a b] (s/split (s/upper-case (s/trim line)) #"[ ,]+")
        disk (:mvs spec) jobs (vals (:jobs @state))]
    (when-not (= op "IPL") (check (:ready @state) "IPL required"))
    (case op
      "IPL" (boot! state disk a)
      "SPAWN" (let [n (parse-long (or b ""))
                    src ({"PTHREAD" "MVS/PTHREAD.ASSEMBLE" "MULTI" "MVS/MULTI.ASSEMBLE" "SHARED" "MVS/SHARED.ASSEMBLE"} a)]
                (check (and src n (<= 1 n 4) (<= (+ (count (filter :active jobs)) n) 16)) "SPAWN PTHREAD|MULTI|SHARED 1..4")
                (mapv (fn [_] (submit! state pool spec a "ASSEMBLE" (assets/text src))) (range n)))
      ("SETCPU" "SETSLICE") (let [v (parse-long (or a ""))]
                              (check (and v (<= 1 v (if (= op "SETCPU") 4 4096))) "Invalid dispatch configuration")
                              (:config (swap! state assoc-in [:config (if (= op "SETCPU") :cpus :quantum)] v)))
      ("DISPLAY" "D") (case a
                        "MONITOR" (:job-log @state [])
                        ("T" "TIME") (str (java.time.Instant/now))
                        ("TS" "TSO") (vec (sort (vals (:sessions @state))))
                        ("M" "MACHINES") (merge {:system "MVS" :serial (:serial disk) :storage (:storage spec)} (:config @state))
                        ("AS" "ASIDS") (mapv #(select-keys % [:id :name :owner :active]) jobs)
                        "CPU" (merge {:cpus 2 :quantum 64} (:config @state))
                        "IPLINFO" (assoc (select-keys disk [:address :serial]) :time (:ipl @state))
                        "U" {:dasd (select-keys disk [:address :serial]) :devices ["009 3270" "00C RDR" "00D PUN" "00E PRT"]}
                        "A" (filterv :active jobs)
                        "JOBS" (mapv #(dissoc % :output) jobs)
                        "JOB" (report state b)
                        (throw (ex-info "D IPLINFO, D A,L, D U, D JOBS, D JOB id" {})))
      ("START" "S") (case a
                      "PTHREAD" (submit! state pool spec a "ASSEMBLE" (assets/text "MVS/PTHREAD.ASSEMBLE"))
                      "SHARED" (submit! state pool spec a "ASSEMBLE" (assets/text "MVS/SHARED.ASSEMBLE"))
                      "MULTI" (submit! state pool spec a "ASSEMBLE" (assets/text "MVS/MULTI.ASSEMBLE"))
                      "DEMO" (submit! state pool spec a "JCL" (assets/text "MVS/MVSDEMO.JCL"))
                      "IEFBR14" (submit! state pool spec a "JCL" "//TEST JOB\n//ONE EXEC PGM=IEFBR14")
                      (throw (ex-info "S MULTI, S DEMO or S IEFBR14" {})))
      ("CANCEL" "C" "P" "STOP")
      (let [id (:id (report state a))]
        (swap! state update-in [:jobs id] #(do (check (:active %) "Job ended") (assoc % :cancel true)))
        :requested)
      "Z" (do (check (and (= a "EOD") (not-any? :active jobs)) "Z EOD requires idle system")
              (stop! state)))))
