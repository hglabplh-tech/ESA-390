;; CP administration and real Scheme 48 interpreter on a disposable disk.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.classic :as d]
         '[esa390.cp-test :refer [sandbox]] '[esa390.rexx.runtime :as rx])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/shared")]
       (d/format! disk :fba "SHARED" 4096)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 193 SCR 2 4092 RW")
       (cp/admin! h "CREATE USER DEV01 1M")
       (cp/admin! h "LINK DISK MAIN 193 DEV01 195 R"))
     (let [m (a/login h "MAIN") issue #(cp/command! h m (str "CP MSG OPERATOR " %))]
       (cp/command! h m "CMSFORMAT 193")
       (cp/command! h m "ACCESS 193 C")
       (cp/write-member! h m "SCHEME48 EXEC C" (slurp "scheme48/deck/SCHEME48.EXEC"))
       (cp/write-member! h m "HELLO48 S48 C" (slurp "scheme48/deck/HELLO48.S48"))
       (let [u (a/login h "DEV01")
             run #(binding [rx/*io* {:echo println}] (cp/command! h u "SCHEME48 HELLO48 S48 P"))]
         (assert (= 8 (:rc (run))))
         (assert (try (cp/command! h u "CP GRANT DEV01 HOST SCHEME48") false (catch Exception _ true)))
         (assert (= 8 (:rc (issue "GRANT NOTHERE HOST SCHEME48"))))
         (assert (= 8 (:rc (issue "GRANT DEV01 HOST SCHEME48 EXTRA"))))
         (doseq [line ["GRANT DEV01 HOST SCHEME48" "QUERY HOST SCHEME48 DEV01"]]
           (let [r (issue line)] (println line r) (assert (= 0 (:rc r)))))
         (assert (= 0 (:rc (run)))))))
   (with-open [h (cp/open! root)]
     (let [m (a/login h "MAIN") u (a/login h "DEV01")
           cmd #(cp/command! h m (str "CP MSG OPERATOR " %))
           run #(binding [rx/*io* {:echo println}] (cp/command! h u "SCHEME48 HELLO48 S48 P"))]
       (assert (= 0 (:rc (run))))
       (assert (= 0 (:rc (cmd "REVOKE DEV01 HOST SCHEME48"))))
       (assert (= 8 (:rc (run))))
       (println (cmd "QUERY HOST SCHEME48 DEV01"))))
   (with-open [h (cp/open! root)]
     (assert (false? (esa390.host-policy/scheme-trusted? @(:state h) "DEV01")))
     (println "PASS Scheme 48 trust, authority, real file execution and persisted revoke"))))
(shutdown-agents)
