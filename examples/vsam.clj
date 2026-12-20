;; vsam.clj — Beispiel für VSAM-Katalog und Datensatzoperationen.
;; MAINTENANCE.md
(require '[esa390.vsam :as vs] '[esa390.jcl :as jcl] '[esa390.dasd :as d])
(let [path (str (.resolve (java.nio.file.Files/createTempDirectory "vsam-" (make-array java.nio.file.attribute.FileAttribute 0)) "vsam.img"))]
  (d/format! path :mvs "VSAM01" 3)
  (with-open [v (d/mount path)]
    (let [handler (vs/program (slurp "examples/vsam.asm") {1 "CLIENTS"})
          report (jcl/run! {:system :mvs :volumes {"VSAM01" v} :programs {"CLIENTS" handler}} (slurp "examples/vsam.jcl"))]
      (doseq [result (:results report)] (prn (dissoc result :memory :gpr)))
      (assert (zero? (:rc (last (:results report)))))))
  (with-open [v (d/mount path) h (vs/open v "DEMO.CLIENTS")]
    (println (vs/text (vs/fetch h "0001")))
    (println path)))
