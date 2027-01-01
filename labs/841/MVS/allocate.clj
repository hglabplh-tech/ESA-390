;; One-time offline batch lab allocation. Takes the CP directory lock.
(require '[esa390.cp :as cp] '[esa390.dasd :as d] '[esa390.vsam :as vs]
         '[esa390.state :as state] '[clojure.java.io :as io])
(import '[java.nio.file Files StandardCopyOption CopyOption])
(defn require-safe [ok msg] (when-not ok (throw (ex-info msg {}))))
(defn allocate-lab [h root guest]
  (let [db @(:state h) {:keys [path serial]} (get-in db [:users guest :mvs])
        dir (.getCanonicalFile (io/file root))]
    (require-safe (and path serial (= path (get-in db [:volumes serial :path]))) "No registered MVS volume")
    (let [f (io/file path) target (.toPath (.getCanonicalFile f))]
      (require-safe (and (.isFile f) (= dir (.getParentFile (.getCanonicalFile f)))
                         (not (Files/isSymbolicLink (.toPath f)))) "Expected a local SYSRES inside this state")
      (with-open [v (d/mount path false)]
        (require-safe (= [:mvs serial] ((juxt :system :serial) (d/label v))) "SYSRES label mismatch")
        (require-safe (some #(= "SYS1.IPL" (:name %)) (d/directory v)) "No IPL file")
        (require-safe (not-any? #(= "LAB.BATCH" (:name %)) (d/directory v)) "LAB.BATCH already exists"))
      (let [tmp (Files/createTempFile (.getParent target) ".lab-" ".tmp" (make-array java.nio.file.attribute.FileAttribute 0))
            backup (.resolveSibling target (str (.getFileName target) ".before-lab-" (java.util.UUID/randomUUID)))]
        (try
          (Files/copy target tmp (into-array CopyOption [StandardCopyOption/REPLACE_EXISTING]))
          (with-open [v (d/mount (str tmp))]
            (vs/define! v {:org :KSDS :name "LAB.BATCH" :keys [4 0] :max 80 :tracks 2}))
          (with-open [v (d/mount (str tmp) false)]
            (require-safe (some #(and (= "LAB.BATCH" (:name %)) (= [4 0] (:keys %)) (= 80 (:max %))) (vs/listcat v))
                          "Staged definition failed"))
          (Files/copy target backup (make-array CopyOption 0))
          (require-safe (= -1 (Files/mismatch target backup)) "Backup verification failed")
          (println "Backup" (str backup))
          (state/replace! tmp target)
          (state/mark! (:runtime h))
          (println "Created LAB.BATCH on" serial)
          (finally (Files/deleteIfExists tmp)))))))
(when (seq *command-line-args*)
  (let [[root guest action & more] *command-line-args*]
    (require-safe (and (= action "ADD-LAB") (empty? more) (.isFile (io/file root "cp.edn")))
                  "Usage: STATE MVS-USER ADD-LAB")
    (with-open [h (cp/open! root)] (allocate-lab h root guest))))
