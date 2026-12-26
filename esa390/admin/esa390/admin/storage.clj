;; storage.clj — Offline locking, metadata backup and atomic CP publication.
;; MIGRATION.md
(ns esa390.admin.storage
  (:require [clojure.java.io :as io] [clojure.edn :as edn] [clojure.pprint :as pp]
            [esa390.admin.schema :as schema :refer [check]] [esa390.admin.engine :as engine])
  (:import [java.nio.file Files StandardCopyOption StandardOpenOption]
           [java.nio.channels FileChannel] [java.util.zip ZipFile ZipEntry ZipOutputStream]
           [java.time Instant] [java.util UUID HexFormat]))


(defn ^{:static true :edit "2026-12-25"} parse
  "Read exactly one EDN form with no evaluation or application-specific reader tags."
  [text]
  (let [r (java.io.PushbackReader. (java.io.StringReader. text)) end (Object.) data (edn/read r)]
    (check (identical? end (edn/read {:eof end} r)) "Unexpected trailing EDN")
    data))


(defn ^{:static true :edit "2026-12-25"} document
  "Read a complete UTF-8 EDN document."
  [file] (parse (slurp file :encoding "UTF-8")))


(defn- ^{:static true :edit "2026-12-25"} bytes-of
  "Serialize EDN without print truncation."
  [x] (.getBytes (binding [*print-level* nil *print-length* nil] (pr-str x)) "UTF-8"))


(defn- ^{:static true :edit "2026-12-25"} digest
  "Compute the backup integrity check over the exact stored bytes."
  [data] (.formatHex (HexFormat/of) (.digest (java.security.MessageDigest/getInstance "SHA-256") data)))


(defn ^{:static true :edit "2026-12-25"} export!
  "Create a new document without overwriting an operator's previous work."
  [file data]
  (let [text (binding [*print-level* nil *print-length* nil] (with-out-str (pp/pprint data)))]
    (check (= data (parse text)) "EDN export failed round trip")
    (Files/write (.toPath (io/file file)) (.getBytes text "UTF-8")
                 (into-array StandardOpenOption [StandardOpenOption/CREATE_NEW StandardOpenOption/WRITE]))
    {:created (str file)}))


(defn ^{:static true :edit "2026-12-25"} locked!
  "Share the same exclusive directory lock as CP without starting any VM service."
  [dir action]
  (let [root (.getCanonicalFile (io/file dir))]
    (doseq [n ["cp.edn" "state.edn" "directory.lock" "migration"]]
      (check (not (Files/isSymbolicLink (.toPath (io/file root n)))) "Symlink in VM metadata"))
    (check (.isFile (io/file root "cp.edn")) "Missing cp.edn")
    (with-open [raf (java.io.RandomAccessFile. (io/file root "directory.lock") "rw")
                lock (or (.tryLock (.getChannel raf)) (throw (ex-info "VM is running" {})))]
      (check (not (.exists (io/file root ".migration-pending"))) "Unfinished external conversion. Restore its backup first.")
      (action root (document (io/file root "cp.edn")) (document (io/file root "state.edn"))))))


(defn ^{:static true :edit "2026-12-25"} compatible!
  "Require a stopped, internally consistent physical format. Never relabel a disk."
  [db marker]
  (check (and (= :stopped (:phase marker)) (integer? (:generation marker))
              (schema/valid-id? (:configuration-version db))
              (= (:vm-version db) (:vm-version marker) "VM-VER-0208b3fb-ec51-4a31-94ce-3d8e288217f0")
              (string? (:vm-version-utc db)) (= (:vm-version-utc db) (:vm-version-utc marker)))
         "Expected a stopped, stamped VM. Start once for a missing configuration ID or use the image converter."))


(defn- ^{:static true :edit "2026-12-25"} sync!
  "Flush a completed temporary file before publishing it."
  [path]
  (with-open [f (FileChannel/open path (into-array StandardOpenOption [StandardOpenOption/WRITE]))]
    (.force f true)))


(defn- ^{:static true :edit "2026-12-25"} atomic!
  "Replace one file atomically on its original filesystem."
  [file data]
  (let [path (.toPath file) parent (.getParent path)
        tmp (Files/createTempFile parent ".config-" ".tmp" (make-array java.nio.file.attribute.FileAttribute 0))]
    (try
      (Files/write tmp ^bytes data (make-array StandardOpenOption 0))
      (sync! tmp)
      (Files/move tmp path (into-array StandardCopyOption [StandardCopyOption/ATOMIC_MOVE StandardCopyOption/REPLACE_EXISTING]))
      (try (with-open [channel (FileChannel/open parent (into-array StandardOpenOption [StandardOpenOption/READ]))]
             (.force channel true))
           (catch java.io.IOException _ nil))
      (finally (Files/deleteIfExists tmp)))))


(defn- ^{:static true :edit "2026-12-25"} archive
  "Read fixed ZIP members in memory. Never extract paths from a supplied ZIP."
  [file]
  (with-open [z (ZipFile. (io/file file))]
    (let [fetch (fn [n] (let [entry (.getEntry z n)]
                          (check (and entry (<= 0 (.getSize entry) 268435456)) "Invalid backup member")
                          (with-open [in (.getInputStream z entry)]
                            (let [data (.readNBytes in (int (inc (.getSize entry))))]
                              (check (= (alength data) (.getSize entry)) "Invalid ZIP length") data))))
          meta (parse (String. ^bytes (fetch "manifest.edn") "UTF-8"))
          cp (fetch "cp.edn") state (fetch "state.edn")]
      (check (and (= (:cp meta) (digest cp)) (= (:state meta) (digest state))
                  (= (:plans meta) (digest (fetch "plans.edn")))) "Backup checksum mismatch")
      [meta cp])))


(defn- ^{:static true :edit "2026-12-25"} backup!
  "Save only configuration documents, plans and a report. Verify before altering CP."
  [root id meta cp state plans]
  (let [directory (io/file root "migration" "backup") file (io/file directory (str id ".zip"))
        buffer (java.io.ByteArrayOutputStream.)]
    (check (not (Files/isSymbolicLink (.toPath directory))) "Symlink in backup directory")
    (Files/createDirectories (.toPath directory) (make-array java.nio.file.attribute.FileAttribute 0))
    (with-open [out (ZipOutputStream. buffer)]
      (doseq [[name data] [["cp.edn" cp] ["state.edn" state] ["plans.edn" plans] ["manifest.edn" (bytes-of meta)]]]
        (.putNextEntry out (ZipEntry. name)) (.write out ^bytes data) (.closeEntry out)))
    (atomic! file (.toByteArray buffer))
    (check (= meta (first (archive file))) "Backup verification failed")
    file))


(defn ^{:static true :edit "2026-12-25"} publish!
  "Commit one validated CP document after preparing recovery metadata."
  [root before after plans report action & [restore-bytes]]
  (let [file (io/file root "cp.edn") current (Files/readAllBytes (.toPath file))
        state (Files/readAllBytes (.toPath (io/file root "state.edn")))
        data (or restore-bytes (bytes-of after)) plan-data (bytes-of plans) id (str (UUID/randomUUID))
        meta {:id id :action action :utc (str (Instant/now)) :root (str root)
              :from (:configuration-version before) :to (:configuration-version after)
              :cp (digest current) :state (digest state) :plans (digest plan-data)
              :result (digest data) :report report}
        history (io/file root "migration" "history.edn")]
    (check (and (= before (parse (String. current "UTF-8"))) (= after (parse (String. data "UTF-8"))))
           "CP changed or failed serialization")
    (let [backup (backup! root id meta current state plan-data)
          past (if (.exists history) (document history) [])]
      (check (vector? past) "Invalid history")
      (println "Verified metadata backup" (str backup))
      (try
        (atomic! file data)
        (check (= after (document file)) "Post-write validation failed")
        (atomic! history (bytes-of (conj past (assoc meta :backup (str backup)))))
        {:status :committed :version (:configuration-version after) :backup (str backup) :report report}
        (catch Exception e
          (atomic! file current)
          (throw (ex-info "Commit failed. Original cp.edn restored." {} e)))))))


(defn ^{:static true :edit "2026-12-25"} rollback!
  "Restore only the matching snapshot. A later CP edit must never be silently discarded."
  [root db file]
  (let [[meta cp] (archive file) old (parse (String. ^bytes cp "UTF-8"))]
    (check (and (= (str root) (:root meta)) (= (:to meta) (:configuration-version db))
                (= (:from meta) (:configuration-version old))
                (= (:vm-version db) (:vm-version old))
                (= (:result meta) (digest (Files/readAllBytes (.toPath (io/file root "cp.edn"))))))
           "Backup belongs to another VM or CP changed after migration")
    (publish! root db old [] [{:restore (:id meta)}] :rollback cp)))
