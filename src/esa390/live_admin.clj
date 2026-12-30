;; Administration operations shared by a locked offline CLI and the CP monitor.
;; CLI.md
(ns esa390.live-admin
  (:require [clojure.java.io :as io] [clojure.string :as s]
            [esa390.classic :as disk] [esa390.cmsfs :as fs] [esa390.vm-version :as ver])
  (:import [java.nio.file Files CopyOption]))


(defn- ^{:static true :edit "2026-12-29"} check
  "Reject an invalid request before allocating storage."
  [ok message]
  (when-not ok (throw (ex-info message {:rc 8}))))


(defn- ^{:static true :edit "2026-12-29"} create-disk!
  "Reserve the label blocks, initialize a new FBA and publish both records together."
  [root db publish [uid address serial size :as args]]
  (check (and (#{3 4} (count args)) (re-matches #"[A-F0-9]{1,4}" address)
              (re-matches #"[A-Z0-9]{1,6}" serial) (re-matches #"[0-9]{1,4}" (or size "16")))
         "NEWDISK userid vdev serial [MiB]")
  (let [a (format "%03X" (Integer/parseInt address 16))
        mib (Long/parseLong (or size "16"))
        n (int (* mib 2048))
        file (io/file root (str (s/lower-case serial) ".fba"))
        path (.getAbsolutePath file)
        volume {:path path :kind :fba :units n :vm-version ver/current}
        extent {:volume serial :source [uid a] :start 2 :length (- n 2) :mode "RW"}
        mapping (merge volume extent)
        backup (io/file root (str "cp.edn.before-" serial "-" (java.util.UUID/randomUUID) ".bak"))]
    (check (<= 1 mib 1024) "Expected 1 to 1024 MiB")
    (check (get-in db [:users uid]) "Unknown user")
    (check (not (get-in db [:users uid :disks a])) "Address already defined")
    (check (not (get-in db [:volumes serial])) "Volume ID exists")
    (check (and (not (.exists file))
                (not-any? #(= path (.getCanonicalPath (io/file (:path %)))) (vals (:volumes db))))
           "Image path already reserved")
    (Files/copy (.toPath (io/file root "cp.edn")) (.toPath backup) (make-array CopyOption 0))
    ;; ClassicDisk uses CREATE_NEW. Never delete or reformat a file on failure.
    (disk/format! path :fba serial n)
    (fs/operate mapping :init nil nil)
    (check (empty? (fs/operate mapping :list nil nil)) "New directory not empty")
    (publish (-> db (assoc-in [:volumes serial] volume) (assoc-in [:users uid :disks a] extent)))
    (str "CREATED " uid " " a " " serial " RW " mib " MiB")))


(defn ^{:static true :edit "2026-12-29"} execute!
  "Caller owns the state lock. No arbitrary path, shell or offline command dispatch."
  [root db publish args]
  (let [[op uid :as words] (mapv s/upper-case args)]
    (cond
      (= words ["HELP"]) "RELEASE | VERSION | VOLUMES | DISKS userid | NEWDISK userid vdev serial [MiB]"
      (= words ["RELEASE"]) "0.83.1"
      (= words ["VERSION"]) ver/expected
      (= words ["VOLUMES"])
      (s/join "\n" (for [[id v] (sort (:volumes db))] (str id " " (name (:kind v)) " " (:units v))))
      (and (= op "DISKS") (= 2 (count words)))
      (do (check (get-in db [:users uid]) "Unknown user")
          (s/join "\n" (for [[a d] (sort (get-in db [:users uid :disks]))]
                         (s/join " " [a (:volume d) (:mode d) (:start d) (:length d)]))))
      (= op "NEWDISK") (create-disk! root db publish (rest words))
      :else (throw (ex-info "Unsupported live command. Use CLI HELP" {:rc 8})))))
