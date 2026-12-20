;; vtoc.clj — Beispiel für Inhaltsverzeichnis der CKD-Platte.
;; MAINTENANCE.md
(require '[esa390.vtoc :as vtoc] '[esa390.classic :as d])
(let [dir (java.nio.file.Files/createTempDirectory "vtoc-" (make-array java.nio.file.attribute.FileAttribute 0))
      path (str (.resolve dir "test.3390"))]
  (try
    (vtoc/create! path "TEST01" 3 [{:name "DEMO.DATA" :tracks 1 :lrecl 80}])
    (with-open [disk (d/mount path :ckd false)]
      (let [catalog (vtoc/catalog disk) row (first (vtoc/datasets disk))]
        (assert (every? (set (map :format (:dscbs catalog))) [1 4 5]))
        (assert (= ["DEMO.DATA" 80] ((juxt :name :lrecl) row)))
        (prn (dissoc row :data :key)) (println path)))
    (finally (shutdown-agents))))
