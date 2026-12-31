(require '[esa390.batch-languages-test :as jobs] '[clojure.string :as s]
         '[esa390.cp :as cp] '[esa390.classic :as d] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]])
(def src (slurp "CMS/CUNIX.C"))
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
    (let [disk (str root "/data")]
      (d/format! disk :fba "SCR001" 2048)
      (cp/register! h "SCR" :fba disk)
      (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 2044 RW")
      (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
        (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
        (doseq [f ["LIBC90.H" "LIBC90.C" "UXTEST.C"]]
          (cp/write-member! h token (str (s/replace f "." " ") " A") (slurp (str "guest/libc90/" f))))
        (doseq [line ["CC LIBC90 A (OBJECT" "CC UXTEST A (OBJECT" "CLINK UXAPP A UXTEST LIBC90"]]
          (println line (cmd line)))
        (let [r (cmd "CRUN UXAPP A")]
          (println r)
          (assert (and (zero? (:rc r)) (some #{"LIBC90 OK"} (:response r)))))
        (cp/write-member! h token "CUNIX C A" src)
        (cp/write-member! h token "CFDESC C A" (slurp "CMS/CFDESC.C"))
        (println (cmd "CC CFDESC A"))
        (let [r (cmd "CRUN CFDESC A")]
          (println r)
          (assert (and (zero? (:rc r)) (some #{"DESCRIPTORS OK"} (:response r)))))
        (doseq [cc ["CC CUNIX A" "CC CUNIX A (CPP"]]
          (println cc (cmd cc))
          (let [r (cmd "CRUN CUNIX A")]
            (println r)
            (assert (and (zero? (:rc r)) (some #{"UNIX OK"} (:response r)))))))))))
(doseq [[name driver deck] [["MVS" jobs/mvs (str "//CUNIX JOB\n//C EXEC PGM=CC\n//SYSIN DD *\n" src "/*\n//GO EXEC PGM=CRUN\n")]
                            ["VSE" jobs/vse (s/replace (slurp "examples/c90-batch/CVARVSE.JCL") "CVAR837" "CUNIX")]]]
  (let [r (driver deck)]
    (println name (select-keys r [:lines :rc]))
    (assert (and (zero? (:rc r)) (some #(= "UNIX OK" (s/trim %)) (:lines r))))))
(shutdown-agents)
