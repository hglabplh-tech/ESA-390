;; One explicit transition for the original, stopped 0.81.3 Cards lab.
;; VM-VERSION.md
(require '[clojure.java.io :as io] '[clojure.edn :as edn]
         '[esa390.state :as state] '[esa390.vm-version :as ver]
         '[esa390.migration :as migration] '[esa390.classic :as disk])
(let [root (.getCanonicalFile (io/file (first *command-line-args*)))
      conf (io/file root "cp.edn") marker (io/file root "state.edn")
      image (io/file root "cp249.ckd")
      db (edn/read-string (slurp conf :encoding "UTF-8"))
      tick (edn/read-string (slurp marker :encoding "UTF-8"))
      original "9538f2b0127e4e876eef1269ec2f320e4ab6ae762d50a398053231d6a824c9e5"]
  ;; Never assume that any unknown or newer directory is a legacy lab.
  (when-not (and (= "UNVERSIONED" (System/getenv "ESA390_VM_FROM"))
                 (= ver/current (System/getenv "ESA390_VM_TO"))
                 (= "VM-VER-0208b3fb-ec51-4a31-94ce-3d8e288217f0" ver/current)
                 (.isFile (migration/pending root))
                 (= 1 (:version db)) (get-in db [:users "MAIN"])
                 (map? (:volumes db)) (integer? (:generation tick)) (= :stopped (:phase tick))
                 (every? #(not (or (contains? % :vm-version) (contains? % :vm-version-utc)))
                         (concat [db tick] (vals (:volumes db))))
                 (= 852992 (.length image))
                 (= original (.formatHex (java.util.HexFormat/of)
                            (.digest (java.security.MessageDigest/getInstance "SHA-256")
                                     (java.nio.file.Files/readAllBytes (.toPath image))))))
    (throw (ex-info "Expected a stopped, unversioned v1 lab with the stock 0.81.3 IPL image" {})))
  (migration/verify-volumes! db (.toPath root))
  (let [next-db (-> db ver/stamp (assoc :ipl-installed true)
                    (update :volumes update-vals #(assoc % :vm-version ver/current)))
        tmp (java.nio.file.Files/createTempFile (.toPath root) ".migrate-" ".ckd"
                                               (make-array java.nio.file.attribute.FileAttribute 0))]
    (try
      (io/copy image (.toFile tmp))
      (with-open [d (disk/mount (str tmp) :ckd true)] (ver/stamp-image! d))
      (state/replace! tmp (.toPath image))
      (state/write! (.toPath marker) (merge tick (select-keys next-db [:vm-version :vm-version-utc])))
      (state/write! (.toPath conf) next-db)
      (finally (java.nio.file.Files/deleteIfExists tmp)))))
(shutdown-agents)
