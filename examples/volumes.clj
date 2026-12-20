;; volumes.clj — Beispiel für volumes.
;; MAINTENANCE.md
(require '[esa390.vse :as vse] '[esa390.dasd :as d] '[esa390.jcl :as j] '[esa390.parser :as p])


(def ^{:static true :edit "2026-12-20"} dir
  "Datenbindung dir für Beispiel für volumes."
   (java.nio.file.Files/createTempDirectory "esa390-" (make-array java.nio.file.attribute.FileAttribute 0)))


(def ^{:static true :edit "2026-12-20"} m
  "Datenbindung m für Beispiel für volumes."
   (str (.resolve dir "mvs.img")))


(def ^{:static true :edit "2026-12-20"} v
  "Datenbindung v für Beispiel für volumes."
   (str (.resolve dir "vse.img")))
(d/format! m :mvs "MVS001" 4)
(d/format! v :vse "VSE001" 4)
(with-open [a (d/mount m) b (d/mount v)]
  (def env {:system :vse :volumes {"VSE001" b}})
  (j/run! {:system :mvs :volumes {"MVS001" a}} (slurp "examples/mvs.jcl"))
  (d/create! b "DEMO.INPUT" {:track 2})
  (d/copy! a "DEMO.INPUT" b "DEMO.INPUT")
  (doseq [line (-> (j/run! env (slurp "examples/vse.jcl")) :results last :spool)]
    (println line))
  (let [ir (p/parse-source (slurp "examples/record.asm"))
        opts {:cpu {:memory (vec (repeat 512 0))}
              :services {240 (vse/record-service :read "INFILE")
                         241 (vse/record-service :append "OUTFILE")}}]
    (j/run! (assoc env :programs {"ASMCOPY" (j/vse-program ir opts)})
            (slurp "examples/record.jcl"))
    (assert (= ["Hello from MVS"] (d/lines b "DEMO.ASM"))))
  (let [ir (p/parse-source "LHI 15,0\nSVC 14")
        job (j/run! (assoc env :programs {"ENDJOB" (j/vse-program ir {})})
                    "// JOB DEMO\n// EXEC ENDJOB\n/&")]
    (println "VSE termination" (get-in job [:results 0 :cpu :termination]))))
(with-open [b (d/mount v)] (prn (d/directory b)))
(println "Images:" (str dir))
