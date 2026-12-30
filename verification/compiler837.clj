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
         (doseq [[n ft] [["CVAR837" "C"] ["CABI837" "C"] ["CDAT837" "C"] ["ADD837" "ASSEMBLE"]]]
           (cp/write-member! h token (str n " " ft " A") (slurp (str "CMS/" n "." ft))))
         (doseq [line ["CC CVAR837 A" "CC CABI837 A (OBJECT" "CC CDAT837 A (OBJECT"
                       "CLINK CHECK837 A CABI837 CDAT837 ASM=ADD837:2"]]
           (println line (cmd line)))
         (let [report (cmd "CLINK CHECK837 A CABI837 CDAT837 ASM=ADD837:2 (MAP")]
           (println report)
           (assert (and (s/includes? report "ADD837") (s/includes? report "value"))))
         (run "CRUN CVAR837 A" ["42"])
         (run "CRUN CHECK837 A" ["42"]))))))
(shutdown-agents)
