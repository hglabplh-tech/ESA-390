;; vm_version.clj — Compatibility gate shared by CP and the IPL reader.
;; VM-VERSION.md
(ns esa390.vm-version
  (:require [esa390.state :as state] [clojure.string :as str] [esa390.classic :as disk] [esa390.host-io :as hio]
            [clojure.edn :as edn] [clojure.java.io :as io])
  (:import [java.time Instant]))


(def ^{:static true :edit "2026-12-25"} current
  "Persistent format identity. Generate a new UUID only for an incompatible change."
  "VM-VER-0208b3fb-ec51-4a31-94ce-3d8e288217f0")


(def ^{:static true :edit "2026-12-25"} expected
  "Read the single configuration identifier shipped in the runtime JAR."
  (let [id (str/trim (slurp (or (io/resource "vm-config.version") "native/vm-config.version") :encoding "UTF-8"))]
    (when-not (re-matches #"VM-CFG-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}" id)
      (throw (ex-info "Invalid vm-config.version" {})))
    id))


(defn ^{:static true :edit "2026-12-25"} stamp
  "Record when this state adopted its format. Normal boots preserve this instant."
  [db]
  (assoc db :configuration-version expected :vm-version current :vm-version-utc (str (Instant/now))))


(defn- ^{:static true :edit "2026-12-25"} bytes037
  "Use fixed EBCDIC before the guest code page has been selected."
  [^String text] (mapv #(bit-and 255 %) (.getBytes text "Cp037")))


(defn ^{:static true :edit "2026-12-25"} stamp-image!
  "Write compatibility metadata into record three of a newly built boot track."
  [device]
  (disk/record! device 0 0 3 (bytes037 "VMVER") (bytes037 current)))


(defn ^{:static true :edit "2026-12-25"} track-version
  "Read the dedicated version record without interpreting any IPL instructions."
  [track]
  (when-let [r (some #(when (= 3 (:id %)) %) track)]
    (when (= (bytes037 "VMVER") (:key r))
      (String. (byte-array (map unchecked-byte (:data r))) "Cp037"))))


(defn ^{:static true :edit "2026-12-25"} image-version
  "Inspect the boot image read-only while CP owns the state lock."
  [path]
  (with-open [d (disk/mount (str path) :ckd false)]
    (track-version (disk/records d 0 0))))


(defn- ^{:static true :edit "2026-12-25"} read-document
  "Read exactly one EDN form. Do not ignore a trailing corrupt document."
  [file]
  (when (.exists ^java.io.File file)
    (let [reader (java.io.PushbackReader. (java.io.StringReader. (hio/read-text file :encoding "UTF-8")))
          end (Object.) data (edn/read reader)]
      (when-not (and (map? data) (identical? end (edn/read {:eof end} reader)))
        (throw (ex-info (str "Invalid VM metadata " (.getName ^java.io.File file)) {})))
      data)))


(defn- ^{:static true :edit "2026-12-25"} inspect
  "Report each incompatible component, keeping credentials out of diagnostics."
  [root image]
  (let [db (read-document (io/file root "cp.edn"))
        marker (read-document (io/file root "state.edn"))
        local (io/file root "cp249.ckd")
        _ (when (and (not db) marker) (throw (ex-info "Missing cp.edn" {})))
        versions (cond-> {}
                   db (assoc :cp (:vm-version db) :state (:vm-version marker))
                   image (assoc :image (image-version image))
                   (and (not image) (.exists local)) (assoc :image (image-version local)))
        issues (into {} (remove #(= current (val %)) versions))
        issues (cond-> issues
                 (and db (not= 1 (:version db))) (assoc :directory-format (:version db))
                 (and db (:ipl-installed db) (not (.isFile local))) (assoc :boot-file :missing)
                 (and db (or (not (string? (:vm-version-utc db)))
                             (not= (:vm-version-utc db) (:vm-version-utc marker))))
                 (assoc :stamp :missing-or-inconsistent))]
    (when (and db (empty? issues))
      (Instant/parse (:vm-version-utc db))
      (when-not (and (map? (:users db)) (map? (:volumes db))
                     (integer? (:generation marker)) (<= 0 (:generation marker) (- Long/MAX_VALUE 2)))
        (throw (ex-info "Invalid CP directory or state generation" {}))))
    {:directory db :marker marker :root root :image image :target current
     :issues (reduce-kv (fn [m id v]
                          (if (= current (:vm-version v)) m
                            (assoc m [:volume id] (:vm-version v)))) issues (:volumes db))}))


(defn- ^{:static true :edit "2026-12-25"} initialize!
  "Adopt an unstamped configuration exactly once while holding directory.lock."
  [root db]
  (if (or (nil? db) (contains? db :configuration-version)) db
    (do
      (when-not (and (= 1 (:version db)) (map? (:users db)) (map? (:volumes db))
                     (not (.exists (io/file root ".migration-pending"))))
        (throw (ex-info "Cannot initialize incomplete CP configuration" {})))
      (let [stamped (assoc db :configuration-version expected)]
        (state/write! (.toPath (io/file root "cp.edn")) stamped)
        stamped))))


(defn ^{:static true :edit "2026-12-25"} config-conflict
  "Adopt a missing key under lock. Show the CLI hint only for a real mismatch."
  [root]
  (let [file (io/file root "cp.edn") first-read (read-document file)
        db (if (and first-read (not (contains? first-read :configuration-version)))
             (with-open [raf (java.io.RandomAccessFile. (io/file root "directory.lock") "rw")
                         lock (or (.tryLock (.getChannel raf)) (throw (ex-info "CP already active" {})))]
               (initialize! root (read-document file)))
             first-read)]
    (when (and db (not= expected (:configuration-version db)))
      (str "Configuration migration required. VM startup stopped.\nExpected " expected
           "\nFound " (pr-str (:configuration-version db)) "\nDirectory: " root
           "\nRun the offline administration CLI: vm-admin MIGRATE CHECK \"" root "\""))))


(defn ^{:static true :edit "2026-12-25"} preflight!
  "Recheck the format under the CP lock. Only the offline CLI can migrate."
  [root image]
  (let [{:keys [directory issues] :as snapshot} (inspect root image)]
    (when (or (seq issues) (.exists (io/file root ".migration-pending"))
              (and (contains? directory :configuration-version) (not= expected (:configuration-version directory))))
      (throw (ex-info (str "VM migration required before IPL. Use the offline administration CLI. "
                           (pr-str issues)) {:type :migration-required})))
    (assoc snapshot :directory (initialize! root directory))))
