;; Offline only. Validate the existing state and never format a new volume.
(require '[esa390.cp :as cp] '[cics.region :as region] '[clojure.java.io :as io])
(let [[root user action & more] *command-line-args*]
  (when-not (and (empty? more) (= action "ADD-MISSING") (re-matches #"[A-Z0-9]{1,8}" (or user ""))
                 (.isFile (io/file root "cp.edn")))
    (throw (ex-info "Usage: tools/fct841.clj STATE-DIRECTORY VSE-USER ADD-MISSING" {})))
  (let [image (io/file root (str user "-CICS.img"))]
    (when-not (and (.isFile image) (.isFile (io/file (str image ".tables.asm"))))
      (throw (ex-info "Existing image and matching .tables.asm required" {})))
    (with-open [host (cp/open! root)]
      (println (region/provision-fct! host (str image))))))
