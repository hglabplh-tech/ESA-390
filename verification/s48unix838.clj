(require '[esa390.batch-languages-test :as jobs] '[clojure.string :as s]
         '[esa390.cp :as cp] '[esa390.classic :as d] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]])
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
    (let [disk (str root "/data")]
      (d/format! disk :fba "SCR001" 4096)
      (cp/register! h "SCR" :fba disk)
      (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 4092 RW")
      (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
        (cmd "CMSFORMAT 191") (cmd "ACCESS 191 A")
        (doseq [f (.listFiles (java.io.File. "guest/s48unix"))
                :when (re-matches #"[A-Z0-9]+\.(H|C|MAP)" (.getName f))]
          (cp/write-member! h token (str (s/replace (.getName f) "." " ") " A") (slurp f)))
        (doseq [line ["CC UXCHECK A (OBJECT MAP" "CLINK UXAPP A UXCHECK"]]
          (println line (cmd line)))
        (let [start (quot (System/currentTimeMillis) 1000)
              r (cmd "CRUN UXAPP A")]
          (println r)
          (assert (and (zero? (:rc r)) (some #{"S48 UNIX OK"} (:response r))))
          (let [epoch (parse-long (second (re-find #"EPOCH (\d+)" (str (:response r)))))]
            (assert (<= start epoch (quot (System/currentTimeMillis) 1000))))))))))
(shutdown-agents)
