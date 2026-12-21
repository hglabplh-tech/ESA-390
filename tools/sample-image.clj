;; See DOCUMENTATION.md in the project root.
;; Generate a portable lab image in a fresh directory.
(require '[esa390.lab :as lab] '[esa390.cp :as cp] '[esa390.dasd :as d]
         '[esa390.vsam :as vs] '[clojure.java.io :as io])
(let [dir (lab/create! (first *command-line-args*))]
  (doseq [[source name] [["examples/demo.het" "demo.het"] ["native/cp249.ckd" "cp249.ckd"]]]
    (io/copy (io/file source) (io/file dir name)))
  (with-open [host (cp/open! dir)]
    (doseq [[kind label] [[:mvs "MVS001"] [:vse "VSE001"] [:os "OS001"]]]
      (let [path (str (io/file dir (str label ".dasd")))]
        (d/format! path kind label 2)
        (with-open [v (d/mount path)]
          (d/create! v "DEMO.TEXT" {:recfm "V" :lrecl 132})
          (d/write-lines! v "DEMO.TEXT" ["ESA/390" label])
          (when (= kind :mvs)
            (vs/define! v {:name "DEMO.KSDS" :org :KSDS :keys [4 0] :max 80})))
        (cp/register! host label :jcl path)))
    (reset! (:archive (:runtime host)) true)))
(shutdown-agents)
