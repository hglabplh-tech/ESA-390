;; assets.clj — Resources from Project Tree or JAR.
;; MAINTENANCE.md
(ns esa390.assets
  (:require [esa390.host-io :as hio] [clojure.java.io :as io] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} resource
  "Removes the first path component because each resource directory is a class path root, and separates the same file names into subfolders, such as MVS/samples/HELLO.EXEC."
  [path] (io/resource (second (s/split path #"/" 2))))


(defn ^{:static true :edit "2026-12-20"} text
  "Read a found resource as text."
  [path] (hio/read-text (or (resource path) path) :encoding "UTF-8"))


(defonce ^{:doc "Provides the IPL disk as a local file if necessary." :static true :edit "2026-12-20"} ipl-file
  (delay
    (if-let [url (resource "native/cp249.ckd")]
      (let [f (java.io.File/createTempFile "esa390-ipl" ".ckd")]
        (.deleteOnExit f)
        (hio/call! (fn [] (with-open [in (io/input-stream url)] (io/copy in f))))
        (.getAbsolutePath f))
      "native/cp249.ckd")))
