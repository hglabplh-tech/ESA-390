;; Exercise three guest file backends on temporary volumes only.
(require '[esa390.batch-languages-test :as jobs] '[clojure.string :as s]
         '[esa390.cp :as cp] '[esa390.classic :as d] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]])
(defn source [f] (slurp (str "guest/io/" f)))
(defn check-station [name run deck]
  (try (let [r (run (source deck))]
         (println name (select-keys r [:lines :rc]))
         (and (zero? (:rc r)) (some #(= "PORT OK" (s/trim %)) (:lines r))))
       (catch Exception e (println name (.getMessage e)) false)))
(def mvs (check-station "MVS" jobs/mvs "PORTMVS.JCL"))
(defn run-vse [deck]
  (sandbox (fn [root]
             (let [p (str root "/vse")]
               (esa390.dasd/format! p :vse "D001" 2)
               (esa390.vse.batch/execute
                {:vse {:address "160" :serial "D001"} :storage 1048576 :cics {:owner "VSE"}}
                p deck (fn [id ft] (source (str id "." ft))))))))
(def vse (check-station "VSE" run-vse "PORTVSE.JCL"))
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
    (let [disk (str root "/data")]
      (d/format! disk :fba "SCR001" 2048)
      (cp/register! h "SCR" :fba disk)
      (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 2044 RW")
      (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
        (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
        (doseq [f ["IO.H" "IOPORT.C" "PORTTEST.C" "PORTCMS.C"]]
          (cp/write-member! h token (str (s/replace f "." " ") " A") (source f)))
        (doseq [line ["FILEDEF PORTDATA DISK PORTDATA BIN A" "CC IOPORT A (OBJECT"
                      "CC PORTCMS A (OBJECT" "CC PORTTEST A (OBJECT"
                      "CLINK PREAD A PORTCMS IOPORT" "CLINK PTEST A PORTTEST IOPORT"]]
          (println line (cmd line)))
        (doseq [[name expected] [["PREAD" "CMS READ OK"] ["PTEST" "PORT OK"]]]
          (let [r (cmd (str "CRUN " name " A"))]
            (println name r)
            (assert (and (zero? (:rc r)) (some #{expected} (:response r)))))))))))
(assert (and mvs vse))
(shutdown-agents)
