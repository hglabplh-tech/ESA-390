;; C90-837.md
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.c90 :as c])
(import '(esa390.c GuestC CImage))
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/data")]
       (d/format! disk :fba "SCR001" 2048)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 2044 RW")
       (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
             run (fn [line expected]
                   (let [result (cmd line)]
                     (println line (select-keys result [:rc :response]))
                     (assert (= 0 (:rc result)))
                     (assert (= expected (mapv s/trim (:response result))))))]
         (cmd "CMSFORMAT 191")
         (cmd "ACCESS 191 A")
         (doseq [f (.listFiles (clojure.java.io/file "examples/c90-837"))]
           (cp/write-member! h token (str (s/replace (.getName f) "." " ") " A") (slurp f)))
         (let [res (cmd "EXEC MAKECTR")]
           (println res)
           (assert (zero? (:rc res))))
         (run "CRUN DEMOCTR A" ["40 42"]))))))
(shutdown-agents)
