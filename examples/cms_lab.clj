;; cms_lab.clj — Example of CMS Lab.
;; MAINTENANCE.md
(require '[esa390.lab :as lab])
(println "New lab created. Launch with sh start.sh" (lab/create! (or (first *command-line-args*) "cms-lab")))
