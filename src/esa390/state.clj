;; state.clj — Durable VM directory, portable shutdown archive and per-root change counter.
;; STATE.md
(ns esa390.state
  (:require [clojure.java.io :as io] [clojure.edn :as edn] [clojure.string :as s]
            [esa390.host-io :as hio])
  (:import [java.nio.file Files Path StandardCopyOption StandardOpenOption]
           [java.nio.channels FileChannel] [java.util.zip ZipEntry ZipOutputStream]
           [java.util.concurrent Executors TimeUnit ThreadFactory] [java.util.concurrent.atomic AtomicLong]
           [esa390.dasd HostIO]))


(defn ^{:static true :edit "2026-12-21"} location
  "Parses a CLI override, JVM property, environment variable or per-user location file."
  [args default]
  (let [a (vec (remove #{"--text"} args))
        cli (cond (empty? a) nil
                  (and (= 2 (count a)) (= "--state-dir" (first a))) (second a)
                  (and (= 1 (count a)) (not (s/starts-with? (first a) "--"))) (first a)
                  :else (throw (ex-info "Usage: [--text] [--state-dir DIRECTORY]" {})))
        config (io/file (System/getProperty "user.home") ".esa390" "state-dir.txt")
        path (or cli (System/getProperty "esa390.state.dir") (System/getenv "ESA390_STATE_DIR")
                 (when (.isFile config) (s/trim (hio/read-text config :encoding "UTF-8"))) default)]
    (when (s/blank? path) (throw (ex-info "Empty state directory" {})))
    (.getCanonicalPath (io/file path))))


(defn ^{:static true :edit "2026-12-21"} replace!
  "Forces a staged file before atomic publication. Flushes the parent directory where supported."
  [^Path temp ^Path target]
  (with-open [f (FileChannel/open temp (into-array StandardOpenOption [StandardOpenOption/WRITE]))]
    (.force f true))
  (Files/move temp target (into-array StandardCopyOption [StandardCopyOption/ATOMIC_MOVE StandardCopyOption/REPLACE_EXISTING]))
  (try (with-open [d (FileChannel/open (.getParent target) (into-array StandardOpenOption [StandardOpenOption/READ]))]
         (.force d true))
       (catch java.io.IOException _ nil)))


(defn ^{:static true :edit "2026-12-21"} write!
  "Publishes a complete EDN document on the metadata lane."
  [^Path target data]
  (hio/call!
   (fn []
     (let [tmp (Files/createTempFile (.getParent target) ".esa-" ".tmp" (make-array java.nio.file.attribute.FileAttribute 0))]
       (try (spit (.toFile tmp) (binding [*print-length* nil *print-level* nil] (pr-str data)) :encoding "UTF-8")
            (replace! tmp target)
            (finally (Files/deleteIfExists tmp)))))))


(defn ^{:static true :edit "2026-12-21"} relocate
  "External images stay external unless a portable archive is restored."
  [db ^Path root]
  (let [base (:state-root db)
        rebase (fn [value]
                 (let [p (.normalize (.toAbsolutePath (.toPath (io/file value))))
                       old (when base (.normalize (.toAbsolutePath (.toPath (io/file base)))))
                       local (.resolve root (.getFileName p))]
                   (cond
                     (and old (.startsWith p old)) (str (.resolve root (.relativize old p)))
                     (and (nil? base) (.isFile (.toFile local))) (str local)
                     :else value)))
        vols (into {} (for [[k v] (:volumes db)] [k (update v :path rebase)]))]
    (-> db (assoc :volumes vols :state-root (str root))
        (update :users (fn [users]
                         (into {} (for [[uid u] users]
                                    [uid (if-let [m (:mvs u)]
                                           (assoc-in u [:mvs :path] (get-in vols [(:serial m) :path])) u)])))))))


(defn ^{:static true :edit "2026-12-21"} mark!
  "Updates the change generation. No CP lock is acquired from a physical I/O thread."
  [runtime] (.incrementAndGet ^AtomicLong (:counter runtime)))


(defn ^{:static true :edit "2026-12-21"} tick!
  "Coalesces device closes and metadata commits into a monotonic state marker."
  [{:keys [counter saved root] :as runtime} phase]
  (locking runtime
    (let [n (.get ^AtomicLong counter)]
      (when (or (not= n @saved) (not= :running phase))
        (write! (.resolve ^Path root "state.edn") {:generation n :phase phase :utc (str (java.time.Instant/now))})
        (reset! saved n)))))


(defn ^{:static true :edit "2026-12-21"} start!
  "Starts a daemon metadata tick after the directory lock has been acquired."
  [^Path root]
  (let [file (.toFile (.resolve root "state.edn"))
        last-n (if (.isFile file) (:generation (edn/read-string (hio/read-text file :encoding "UTF-8"))) 0)
        period (Long/parseLong (or (System/getProperty "esa390.tick.ms") "1000"))
        _ (when-not (<= 50 period 60000) (throw (ex-info "Tick must be 50..60000 ms" {})))
        timer (Executors/newSingleThreadScheduledExecutor
               (reify ThreadFactory (newThread [_ task] (doto (Thread. task "ESA390-checkpoint") (.setDaemon true)))))
        runtime {:root root :timer timer :counter (AtomicLong. (inc last-n)) :saved (atom nil)
                 :closing (atom false) :archive (atom false) :gate (Object.)}]
    (tick! runtime :running)
    (HostIO/watch root (:counter runtime))
    (.scheduleWithFixedDelay timer ^Runnable
      (fn [] (try (tick! runtime :running)
                  (catch Exception e (binding [*out* *err*] (println "State tick failed" (.getMessage e))))))
      period period TimeUnit/MILLISECONDS)
    runtime))


(defn ^{:static true :edit "2026-12-21"} archive!
  "Streams the cold-boot state to a fresh ZIP. Include registered external disks by value, never arbitrary host directories."
  [^Path root db]
  (let [registered (into {} (for [[id v] (:volumes db)]
                              [id (.normalize (.toAbsolutePath (.toPath (io/file (:path v)))))]))
        entries (into {} (for [[id ^Path p] registered]
                           [(if (= root (.getParent p)) (str (.getFileName p)) (str "external-" id ".dasd")) p]))
        files (into entries
                    (for [f (.listFiles (.toFile root))
                          :when (and (.isFile f) (not (Files/isSymbolicLink (.toPath f)))
                                     (re-matches #"(?:[A-Za-z0-9_@$#.-]+\.(?:het|aws|vsam|os|vse|mvs)|cp249\.ckd|SYSLOG(?:\.1)?\.LOG|state\.edn|cics\.img|[A-Z0-9@$#]+-CICS\.img|.+\.mvs\.[0-9a-f-]{36}\.dasd)" (.getName f)))]
                      [(.getName f) (.toPath f)]))
        rebased (reduce-kv (fn [d k ^Path p] (assoc-in d [:volumes k :path]
                                             (str (.resolve root (if (= root (.getParent p)) (str (.getFileName p)) (str "external-" k ".dasd"))))))
                           db registered)
        target (.resolve root "shutdown.zip")]
    (when (or (not= (count entries) (count registered))
              (some #{"shutdown.zip" "cp.edn" "state.edn" "directory.lock"} (keys entries)))
      (throw (ex-info "Volume name collision in portable archive" {})))
    (hio/call!
     (fn []
       (let [tmp (Files/createTempFile root ".checkpoint-" ".tmp" (make-array java.nio.file.attribute.FileAttribute 0))]
         (try
           (with-open [zip (ZipOutputStream. (io/output-stream (.toFile tmp)))]
             (.putNextEntry zip (ZipEntry. "cp.edn"))
             (.write zip (.getBytes (binding [*print-length* nil *print-level* nil] (pr-str rebased)) "UTF-8"))
             (.closeEntry zip)
             (doseq [q [:reader :punch :printer]]
               (.putNextEntry zip (ZipEntry. (str "queue." (name q))))
               (.write zip (.getBytes (pr-str (filterv #(= q (:queue %)) (vals (:spool db)))) "UTF-8"))
               (.closeEntry zip))
             (doseq [[name ^Path p] files]
               (.putNextEntry zip (ZipEntry. name))
               (Files/copy p zip)
               (.closeEntry zip)))
           (replace! tmp target)
           (esa390.dasd.StorageImage/checkpoint (.resolve root "system.3390") target)
           (finally (Files/deleteIfExists tmp))))))))


(defn ^{:static true :edit "2026-12-21"} finish!
  "Stops future ticks, flushes the directory and optionally publishes a portable archive while CP still owns its lock."
  [{:keys [timer root archive] :as runtime} db]
  (.shutdown timer)
  (.awaitTermination timer 30 TimeUnit/SECONDS)
  (HostIO/watch root nil)
  (locking (:gate runtime)
    (write! (.resolve ^Path root "cp.edn") db)
    (mark! runtime)
    (tick! runtime :stopped)
    (when @archive (archive! root db))))
