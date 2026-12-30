;; ALGOL-830.md
;; Exercise actual HOST upload and the read-only P link from a separate account.
(require '[esa390.cp :as cp] '[esa390.lab :as lab] '[esa390.accounts :as a]
         '[esa390.cp-test :refer [sandbox]] '[clojure.java.io :as io]
         '[esa390.host-transfer :as x] '[clojure.string :as s])
(sandbox
 (fn [root]
  (let [home (lab/create! (str root "/state")) up (io/file home "stage")]
   (.mkdirs up)
   (with-open [h (cp/open! home)]
     (cp/admin! h "CREATE USER SCHOLAR 1M")
     (cp/admin! h "INSTALL CMS SCHOLAR AB")
     (let [t (a/login h "MAIN") u (a/login h "SCHOLAR")
           selection (atom {}) issue #(x/issue h t % selection)
           cmd #(cp/command! h u %)]
       (cp/command! h t "CP DEFINE HOST UPLOAD STAGE stage")
       (assert (zero? (:rc (issue "USE UPLOAD STAGE"))))
       (doseq [n ["ALGOL.MODULE" "IHIFSAIN.TEXT" "ALGOL.ASSEMBLE"]]
         (io/copy (io/file "guest/algol" n) (io/file up n))
         (let [res (issue (str "UPLOAD " (s/replace n "." " ") " C TEXT " n))]
           (println n res) (assert (= 0 (:rc res)))))
       (println (cmd "FILELIST ALGOL MODULE P"))
       (doseq [f ["MINIMAL" "ASSIGN" "REAL" "LOOP" "INVALID"]]
         (#'cp/cms-command h u (str "WRITE " f " ALGOL A") (slurp (str "guest/algol/" f ".ALGOL")))
         (let [bad (= f "INVALID") result (cmd (str "ALGOL " f))]
           (println f result)
           (assert (= (if bad 8 0) (:rc result)))
           (if bad
             (assert (s/includes? (cmd "TYPE INVALID LISTING A") "IEX081I"))
             (do
               (assert (zero? (:rc (cmd (str "LOAD " f)))))
               (doseq [op ["START" (str "RUN " f)]]
                 (let [r (cmd op)]
                   (println f op (:rc r) (:steps r))
                   (assert (zero? (:rc r)))
                   (when (= f "REAL") (assert (== 10 (first (:fpr r)))))))))))
       (assert (= 12 (:rc (cmd "ALGOL LOOP"))))
       (assert (zero? (:rc (cmd "RUN LOOP")))))))))
(shutdown-agents)
