;; backup.clj — Offline cold backups. See DISK-BACKUP.md.
(ns esa390.admin.backup
  (:require [clojure.java.io :as io] [clojure.string :as s]
            [esa390.admin.storage :as store] [esa390.admin.schema :refer [check]])
  (:import [java.io File BufferedOutputStream]
           [java.nio.file Files LinkOption StandardOpenOption CopyOption]
           [java.nio.file.attribute FileAttribute]
           [java.security MessageDigest DigestInputStream]
           [java.util HexFormat]
           [java.util.zip ZipFile ZipEntry ZipOutputStream]))


(def manifest "ESA390-BACKUP.edn")


(def attrs (make-array FileAttribute 0))


(def moves (make-array CopyOption 0))


(def wrappers #{"cp.edn" "state.edn" "directory.lock" "shutdown.zip" "esa390-backup.edn" ".migration-pending"})


(defn- ^{:static true :edit "2026-12-29"} safe-name
  "Accept a portable leaf only, including on case-insensitive Windows volumes."
  [n]
  (check (and (string? n) (re-matches #"[^. /\\:\x00-\x1f<>|?*\"][^/\\:\x00-\x1f<>|?*\"]*" n)
              (not (re-find #"[. ]$" n))
              (not (re-matches #"(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\..*)?" n)))
         (str "Unsafe file name: " n))
  n)


(defn- ^{:static true :edit "2026-12-29"} fresh
  "Resolve the parent but never follow an existing destination link."
  [name]
  (let [f (.getAbsoluteFile (io/file name))
        parent (.getCanonicalFile (.getParentFile f))
        path (.toPath (io/file parent (safe-name (.getName f))))]
    (check (.isDirectory parent) "Destination parent must exist")
    (check (Files/notExists path (into-array LinkOption [LinkOption/NOFOLLOW_LINKS]))
           (str "Destination already exists or is inaccessible: " path))
    path))


(defn- ^{:static true :edit "2026-12-29"} stopped
  "Refuse inconsistent metadata without requiring migration to the current release."
  [db marker]
  (check (and (= :stopped (:phase marker)) (= (:vm-version db) (:vm-version marker))
              (map? (:users db)) (map? (:volumes db))) "Expected a stopped, consistent VM")
  (doseq [[_ user] (:users db)
          id (concat (keep :volume (vals (:disks user)))
                     (keep identity [(get-in user [:mvs :serial]) (get-in user [:vse :volume])]))]
    (check (contains? (:volumes db) id) (str "Undefined disk " id))))


(defn- ^{:static true :edit "2026-12-29"} inventory
  "Use the CP registry regardless of extension. Also collect system images and private TSO DASD."
  [root db]
  (let [base (:state-root db)
        _ (check (or (nil? base) (= root (.getCanonicalFile (io/file base))))
                 "State root differs from cp.edn. Open and shut down the intended VM first.")
        paths (into {} (for [[id v] (:volumes db)]
                         (let [f (io/file (:path v))]
                           (check (.isAbsolute f) (str "Expected absolute disk path for " id))
                           (check (not (Files/isSymbolicLink (.toPath f))) "Disk link refused")
                           [id (.getCanonicalFile f)])))
        names (into {} (for [[id ^File f] paths]
                         [id (if (= root (.getParentFile f)) (.getName f)
                               (str "external-" id ".dasd"))]))
        extra (for [^File f (or (.listFiles ^File root) (throw (ex-info "Cannot list VM directory" {})))
                    :let [n (.getName f)]
                    :when (re-matches #"(?i)(?:cp\.edn|state\.edn|SYSLOG(?:\.1)?\.LOG|queue\.(?:reader|punch|printer)|.+\.(?:ckd|3390|img|het|aws|os|vse|mvs|vsam))" n)
                    :when (not (some #{f} (vals paths)))]
                [n f])
        private (for [[id ^File f] paths
                      :when (or (= :mvs (:kind (get-in db [:volumes id])))
                                (some #(= id (get-in % [:mvs :serial])) (vals (:users db))))
                      ^File child (or (.listFiles (.getParentFile f)) (throw (ex-info "Cannot list MVS directory" {})))
                      :let [n (.getName child) prefix (.getName f)]
                      :when (and (s/starts-with? n prefix)
                                 (re-matches #"(?i)\.[0-9a-f-]{36}\.dasd" (subs n (count prefix))))]
                  [(str (names id) (subs n (count prefix))) child])
        pairs (concat (for [[id f] paths] [(names id) f]) extra private)]
    (doseq [n (vals names)] (check (not (wrappers (s/lower-case n))) "Disk conflicts with metadata"))
    (check (apply distinct? (map s/lower-case (cons manifest (map first pairs)))) "Backup name collision")
    (doseq [[n ^File f] pairs]
      (safe-name n)
      (check (and (.isFile f) (not (Files/isSymbolicLink (.toPath f)))) (str "Missing or linked file: " f)))
    {:files (into (sorted-map) pairs) :volumes names}))


(defn- ^{:static true :edit "2026-12-29"} stream!
  "Copy and hash without loading a disk image into the JVM heap."
  [input output]
  (let [hash (MessageDigest/getInstance "SHA-256")]
    (with-open [src (DigestInputStream. input hash)]
      {:size (.transferTo src output) :sha256 (.formatHex (HexFormat/of) (.digest hash))})))


(defn- ^{:static true :edit "2026-12-29"} write-zip!
  "Store original metadata and a checksummed inventory of all payload files."
  [tmp {:keys [files volumes]}]
  (with-open [z (ZipOutputStream. (BufferedOutputStream. (io/output-stream (.toFile tmp))))]
    (let [entries (into (sorted-map)
                        (for [[n ^File f] files]
                          (do (.putNextEntry z (ZipEntry. n))
                              (let [info (stream! (io/input-stream f) z)]
                                (.closeEntry z)
                                (check (= (:size info) (.length f)) "File changed during backup")
                                [n info]))))
          meta {:format 1 :utc (str (java.time.Instant/now)) :files entries :volumes volumes}]
      (.putNextEntry z (ZipEntry. manifest))
      (let [data (.getBytes (pr-str meta) "UTF-8")]
        (.write z data)
        (.setComment z (str "ESA390-1 " (.formatHex (HexFormat/of)
                                       (.digest (MessageDigest/getInstance "SHA-256") data)))))
      (.closeEntry z))))


(defn- ^{:static true :edit "2026-12-29"} read-doc
  "Read one UTF-8 metadata entry after checking its declared size."
  [^ZipFile z n]
  (let [e (.getEntry z n)]
    (check (and e (<= 0 (.getSize e) 67108864)) (str "Missing or oversized " n))
    (with-open [src (.getInputStream z e)]
      (store/parse (slurp src :encoding "UTF-8")))))


(defn- ^{:static true :edit "2026-12-29"} validate!
  "Verify every entry, including CP metadata, before a restore creates files."
  [^ZipFile z]
  (let [actual (mapv #(safe-name (.getName %)) (enumeration-seq (.entries z)))
        {:keys [files volumes format] :as meta} (read-doc z manifest)]
    (check (= (.getComment z)
              (str "ESA390-1 " (:sha256 (stream! (.getInputStream z (.getEntry z manifest))
                                                 (java.io.OutputStream/nullOutputStream)))))
           "Damaged backup manifest")
    (check (and (= 1 format) (map? files) (map? volumes)
                (not (contains? files manifest))
                (= (set actual) (conj (set (keys files)) manifest))
                (= (count actual) (count (set (map s/lower-case actual))))
                (not-any? #{"directory.lock" "shutdown.zip" ".migration-pending"} (map s/lower-case actual)))
           "Invalid or duplicate archive entries")
    (doseq [[n info] files]
      (check (= info (stream! (.getInputStream z (.getEntry z n)) (java.io.OutputStream/nullOutputStream)))
             (str "Integrity failure: " n)))
    (let [db (read-doc z "cp.edn") marker (read-doc z "state.edn")]
      (stopped db marker)
      (check (and (= (set (keys volumes)) (set (keys (:volumes db))))
                  (= (count volumes) (count (set (vals volumes))))
                  (every? #(and (contains? files %) (not (wrappers (s/lower-case %)))) (vals volumes)))
             "Incomplete disk inventory")
      (assoc meta :db db))))


(defn- ^{:static true :edit "2026-12-29"} report
  "Summarize a generation without printing account data."
  [status meta path]
  {:status status :path (str path) :utc (:utc meta) :volumes (count (:volumes meta))
   :files (count (:files meta)) :bytes (reduce + (map :size (vals (:files meta))))})


(defn ^{:static true :edit "2026-12-29"} verify!
  "Read and verify a backup without extracting it."
  [file]
  (with-open [z (ZipFile. (io/file file))]
    (report :verified (validate! z) file)))


(defn ^{:static true :edit "2026-12-29"} create!
  "Keep CP excluded until a fully verified archive has been published."
  [dir file]
  (store/locked! dir
    (fn [root db marker]
      (stopped db marker)
      (let [target (fresh file)
            _ (check (s/ends-with? (s/lower-case (str target)) ".zip") "Choose a new .zip file")
            _ (check (not (.startsWith target (.toPath root))) "Choose a backup outside the VM directory")
            items (inventory root db)
            tmp (Files/createTempFile (.getParent target) ".esa-backup-" ".tmp" attrs)]
        (try
          (write-zip! tmp items)
          (with-open [ch (java.nio.channels.FileChannel/open tmp (into-array StandardOpenOption [StandardOpenOption/WRITE]))]
            (.force ch true))
          (let [result (verify! (.toFile tmp))]
            (Files/move tmp target moves)
            (assoc result :status :saved :path (str target)))
          (finally (Files/deleteIfExists tmp)))))))


(defn- ^{:static true :edit "2026-12-29"} relocate
  "Rebind registered and MVS paths to private copies. Preserve all guest assignments."
  [db volumes target]
  (let [paths (into {} (for [[id n] volumes] [id (str (.resolve target n))]))]
    (-> (reduce-kv #(assoc-in %1 [:volumes %2 :path] %3) db paths)
        (assoc :state-root (str target))
        (update :users (fn [users]
                         (into {} (for [[uid u] users]
                                    [uid (if-let [m (:mvs u)]
                                           (assoc-in u [:mvs :path] (paths (:serial m))) u)])))))))


(defn ^{:static true :edit "2026-12-29"} restore!
  "Prepare a complete sibling directory, then publish without replacing an existing state."
  [file dir]
  (let [target (fresh dir)]
    (with-open [z (ZipFile. (io/file file))]
      (let [{:keys [db files volumes] :as meta} (validate! z)
            stage (Files/createTempDirectory (.getParent target) ".esa-restore-" attrs)]
        (try
          (doseq [[n info] (dissoc files "cp.edn")]
            (let [path (.resolve stage n)]
              (with-open [out (Files/newOutputStream path (into-array StandardOpenOption [StandardOpenOption/CREATE_NEW]))]
                (check (= info (stream! (.getInputStream z (.getEntry z n)) out)) "Restore checksum mismatch"))
              (check (= info (stream! (Files/newInputStream path (make-array StandardOpenOption 0))
                                      (java.io.OutputStream/nullOutputStream))) "Disk readback failed")))
          (let [next-db (relocate db volumes target)
                cp (.toFile (.resolve stage "cp.edn"))]
            (spit cp (binding [*print-level* nil *print-length* nil] (pr-str next-db)) :encoding "UTF-8")
            (check (= next-db (store/document cp)) "Restored metadata mismatch"))
          (Files/move stage target moves)
          (report :restored meta target)
          (finally
            (when (Files/exists stage (make-array LinkOption 0))
              (doseq [f (.listFiles (.toFile stage))] (Files/deleteIfExists (.toPath f)))
              (Files/deleteIfExists stage))))))))
