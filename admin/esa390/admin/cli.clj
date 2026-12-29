;; cli.clj — Offline storage administration entry point.
;; MIGRATION.md
(ns esa390.admin.cli
  (:require [esa390.live-admin :as live] [esa390.admin.frontend :as front] [esa390.host-policy :as hp] [esa390.state :as state] [esa390.admin.backup :as backup] [esa390.admin.schema :as schema :refer [check]] [esa390.admin.storage :as store]
            [esa390.admin.engine :as engine] [clojure.java.io :as io] [clojure.string :as s]
            [clojure.pprint :as pp]))


(defn ^{:static true :edit "2026-12-25"} expected
  "Use the same one-line resource as the VM selected by this launcher."
  []
  (let [id (s/trim (slurp (io/resource "vm-config.version") :encoding "UTF-8"))]
    (check (schema/valid-id? id) "Invalid JAR config ID") id))


(defn- ^{:static true :edit "2026-12-25"} load-plans
  "Read one plan or all EDN plans in a directory."
  [path]
  (let [f (io/file (or path (io/file (System/getProperty "esa.admin.home" "admin") "plans")))]
    (if (.isDirectory f)
      (mapv store/document (filter #(.endsWith (.getName %) ".edn") (.listFiles f)))
      [(store/document f)])))


(defn ^{:static true :edit "2026-12-25"} run-plan!
  "Use the same pure computation for CHECK and APPLY, then publish only on APPLY."
  [root db marker plans target apply?]
  (store/compatible! db marker)
  (let [src (:configuration-version db)
        steps (engine/chain plans src target)]
    (if (empty? steps)
      (do (engine/validate-db! db) {:status :current :version src})
      (let [[next-db report] (engine/simulate db steps)]
        (if apply?
          (store/publish! root db next-db steps report :apply)
          {:status :possible :from src :to target :steps report :disk-writes 0})))))


(defn- ^{:static true :edit "2026-12-25"} external!
  "Keep the original explicitly selected physical converter outside the VM."
  [root db marker program]
  (let [current @(requiring-resolve 'esa390.vm-version/current)
        convert (requiring-resolve 'esa390.migration/convert!)
        verify (requiring-resolve 'esa390.migration/verify-volumes!)
        image (io/file root "cp249.ckd")
        version (requiring-resolve 'esa390.vm-version/image-version)]
    (check (or (not= current (:vm-version db)) (not= current (:vm-version marker))
               (and (.isFile image) (not= current (version image))))
           "No image conflict. Use a configuration plan.")
    (let [backup (convert {:directory db :root root :target current} program)
          result (store/document (io/file root "cp.edn"))]
      (check (= current (:vm-version result) (:vm-version (store/document (io/file root "state.edn"))) (version image))
             "Image conversion incomplete")
      (verify result (.toPath root))
      (io/delete-file (io/file root ".migration-pending"))
      {:status :image-converted :backup backup})))


(def ^{:static true :edit "2026-12-25"} usage
  "Commands available before opening the CP directory."
  (str "RELEASE | BATCH FILE|- | GUI | CONSOLE DIR\nVOLUMES DIR | DISKS DIR USER | NEWDISK DIR USER VDEV SERIAL [MiB]\nHOST STATE_DIR DEFINE|SET|QUERY|GRANT|REVOKE|DELETE HOST-OPERANDS (same as CP)\nBACKUP STATE_DIR NEW.zip | VERIFY ARCHIVE.zip | RESTORE ARCHIVE.zip NEW_STATE_DIR\nVM-ADMIN VERSION | NEW-ID | CONSOLE DIR | FORMAT KIND SERIAL UNITS PATH | REGISTER DIR ID KIND PATH\n"
       "SKELETON EXPORT DIR FILE | VALIDATE FILE | DIFF OLD NEW\n"
       "MIGPLAN OLD NEW PLAN\nMIGRATE CHECK|APPLY DIR [PLAN_OR_DIRECTORY]\n"
       "MIGRATE ROLLBACK DIR BACKUP.zip | HISTORY DIR | EXTERNAL DIR PROGRAM"))


(defn ^{:static true :edit "2026-12-25"} command
  "Route admin commands without requiring CP or mounting images for data-only operations."
  [[verb sub a b :as args]]
  (let [op (s/upper-case (or verb "HELP")) action (s/upper-case (or sub ""))
        exact #(check (= % (count args)) usage)]
    (case op
      "HELP" usage
      "BATCH" (do (exact 2) (front/batch! command sub))
      "GUI" (do (exact 1) (front/gui! command))
      "RELEASE" (do (exact 1) (with-open [stream (io/input-stream (io/resource "META-INF/MANIFEST.MF"))]
                               (.getValue (.getMainAttributes (java.util.jar.Manifest. stream)) "Implementation-Version")))
      ("VOLUMES" "DISKS" "NEWDISK")
      (do (check sub usage)
          (store/locked! sub
            (fn [root db marker]
              (store/compatible! db marker)
              (check (= (expected) (:configuration-version db)) "Configuration migration required")
              (live/execute! root db #(state/write! (.toPath (io/file root "cp.edn")) %)
                             (cons op (drop 2 args))))))
      "HOST" (do (check (and sub a) usage)
                 (store/locked! sub
                   (fn [root db marker]
                     (check (= :stopped (:phase marker)) "Stop the VM first")
                     (let [tokens (vec (drop 2 args))
                           ;; Preserve a single quoted operand ending in a mode word.
                           line (if (and (= "DEFINE" (s/upper-case a)) (#{5 6} (count tokens))
                                         (re-find #"\s" (tokens 4)))
                                  (s/join " " (assoc tokens 4 (str "\"" (tokens 4) "\"")))
                                  (s/join " " tokens))
                           [next result] (hp/execute (.toPath root) db line)]
                       (when-not (= next db)
                         (state/write! (.toPath (io/file root "cp.edn")) next))
                       result))))
      "BACKUP" (do (exact 3) (backup/create! sub a))
      "VERIFY" (do (exact 2) (backup/verify! sub))
      "RESTORE" (do (exact 3) (backup/restore! sub a))
      "VERSION" (expected)
      "NEW-ID" (str "VM-CFG-" (java.util.UUID/randomUUID))
      "FORMAT" (do (exact 5)
                   ((requiring-resolve 'esa390.classic/format!) (last args) (keyword (s/lower-case sub))
                    (s/upper-case a) (Integer/parseInt b)) :formatted)
      "REGISTER" (do (exact 5)
                     (check (.isFile (io/file sub "cp.edn")) "Missing cp.edn")
                     (with-open [host ((requiring-resolve 'esa390.cp/open!) sub)]
                       ((requiring-resolve 'esa390.cp/register!) host a (keyword (s/lower-case b)) (last args))))
      "CONSOLE" (do (exact 2) ((requiring-resolve 'esa390.console/-main) sub))
      "SKELETON"
      (case action
        "EXPORT" (do (exact 4)
                     (store/locked! a (fn [_ db _]
                                        (check (schema/valid-id? (:configuration-version db)) "Start once to initialize the configuration ID")
                                        (store/export! b (schema/skeleton db)))))
        "VALIDATE" (do (exact 3)
                       (let [doc (schema/validate! (store/document a))]
                         {:status :valid :version (:configuration-version doc) :templates (count (:templates doc))}))
        "DIFF" (do (exact 4) (let [x (store/document a) y (store/document b)]
                                {:from (:configuration-version x) :to (:configuration-version y)
                                 :changes (schema/diff x y) :operations (:operations y)}))
        (throw (ex-info usage {})))
      "MIGPLAN" (do (exact 4)
                    (store/export! b (engine/validate-plan! (schema/plan (store/document sub) (store/document a)))))
      "MIGRATE"
      (do (check (#{3 4} (count args)) usage)
          (store/locked! a
            (fn [root db marker]
              (case action
                ("APPLY" "CHECK") (run-plan! root db marker (load-plans b) (expected) (= action "APPLY"))
                "EXTERNAL" (do (exact 4) (external! root db marker b))
                "HISTORY" (do (exact 3) (let [f (io/file root "migration" "history.edn")]
                                          (if (.isFile f) (store/document f) [])))
                "ROLLBACK" (do (exact 4) (store/compatible! db marker) (store/rollback! root db b))
                (throw (ex-info usage {}))))))
      (throw (ex-info usage {})))))


(defn ^{:static true :edit "2026-12-25"} -main
  "Report a machine-readable result and a nonzero process status on failure."
  [& args]
  (try (let [r (command args)] (if (string? r) (println r) (pp/pprint r)))
       (catch Exception e
         (binding [*out* *err*] (println "VM-ADMIN stopped:" (.getMessage e)))
         (System/exit 8))
       (finally (shutdown-agents))))
