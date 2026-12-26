;; migration.clj — Explicit, local, offline conversion of a locked VM directory.
;; VM-VERSION.md
(ns esa390.migration
  (:require [clojure.java.io :as io] [esa390.state :as state]
            [esa390.classic :as disk] [esa390.dasd :as dasd])
  (:import [java.nio.file Files Path CopyOption]
           [java.util.concurrent TimeUnit]))


(defn ^{:static true :edit "2026-12-25"} arguments
  "Accept two literal paths with optional double quotes, preserving Windows separators."
  [line expected]
  (let [[_ a b c d] (re-matches #"(?i)MIGRATE\s+(?:\"([^\"]+)\"|([^\s\"]+))\s+(?:\"([^\"]+)\"|([^\s\"]+))" line)]
    (when-not (and (or a b) (= (.getCanonicalFile (io/file expected)) (.getCanonicalFile (io/file (or a b)))))
      (throw (ex-info "MIGRATE \"current state directory\" \"absolute executable path\"" {})))
    (or c d)))


(defn ^{:static true :edit "2026-12-25"} verify-volumes!
  "Read all registered devices after conversion and compare their geometry."
  [db ^Path root]
  (doseq [[id {:keys [path kind units]}] (:volumes (state/relocate db root))]
    (when-not (= units (if (= kind :jcl) (with-open [d (dasd/mount path false)] 1)
                           (with-open [d (disk/mount path kind false)] (disk/units d))))
      (throw (ex-info (str "Migration changed volume geometry " id) {})))))


(defn- ^{:static true :edit "2026-12-25"} backup!
  "Copy regular local files to a private sibling. Never follow links or copy the CP lock."
  [^Path root]
  (let [dest (Files/createTempDirectory (.getParent root) ".esa390-backup-" (make-array java.nio.file.attribute.FileAttribute 0))]
    (with-open [paths (Files/walk root (make-array java.nio.file.FileVisitOption 0))]
      (doseq [^Path p (iterator-seq (.iterator paths))
              :when (not (or (= root p) (= p (.resolve root "directory.lock"))))]
        (when (or (Files/isSymbolicLink p) (not (or (.isDirectory (.toFile p)) (.isFile (.toFile p)))))
          (throw (ex-info (str "Migration requires regular files: " p) {})))
        (Files/copy p (.resolve dest (.relativize root p)) (make-array CopyOption 0))))
    dest))


(defn ^{:static true :edit "2026-12-25"} pending
  "Keep a failed or interrupted migration blocked across process restarts."
  [root] (io/file root ".migration-pending"))


(defn ^{:static true :edit "2026-12-25"} convert!
  "Run a trusted CLI synchronously, without a shell. Only CP can clear the pending flag."
  [{:keys [directory root target]} executable]
  (let [program (io/file executable) path (.toPath root)]
    (when-not (and directory (.isAbsolute program) (.isFile program) (.canExecute program))
      (throw (ex-info "Existing cp.edn and absolute executable path required" {})))
    (doseq [[_ v] (:volumes (state/relocate directory path))]
      (when-not (.startsWith (.toPath (.getCanonicalFile (io/file (:path v)))) path)
        (throw (ex-info "Restore shutdown.zip with local volumes before migrating external disks" {}))))
    (let [dest (backup! path)
          builder (ProcessBuilder. ^java.util.List [(str (.getCanonicalFile program)) (str path)])
          env (.environment builder)]
      (state/write! (.toPath (pending root)) {:backup (str dest) :target target})
      (.put env "ESA390_VM_FROM" (or (:vm-version directory) "UNVERSIONED"))
      (.put env "ESA390_VM_TO" target)
      (.put env "ESA390_VM_BACKUP" (str dest))
      (.directory builder root)
      (.redirectOutput builder java.lang.ProcessBuilder$Redirect/INHERIT)
      (.redirectError builder java.lang.ProcessBuilder$Redirect/INHERIT)
      (println "VM backup" (str dest))
      (let [proc (.start builder)]
        (try
          (.close (.getOutputStream proc))
          (when-not (.waitFor proc 30 TimeUnit/MINUTES)
            (throw (ex-info "Migration timed out" {})))
          (when-not (zero? (.exitValue proc))
            (throw (ex-info (str "Migration exited " (.exitValue proc) ". Backup " dest) {})))
          (finally (when (.isAlive proc) (.destroyForcibly proc) (.waitFor proc)))))
      (str dest))))
