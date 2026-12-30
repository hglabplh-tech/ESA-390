;; GUEST-830.md
;; Use private disposable volumes and unprivileged user IDs.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.lab :as lab]
         '[esa390.cp-test :refer [sandbox]])
(sandbox
 (fn [root]
  (with-open [h (cp/open! (lab/create! (str root "/state")))]
   (doseq [[uid vol rc] [["OSONE" "MIXED" 42] ["OSTWO" "CARDS" 0] ["OSTHREE" "NATIVE" 0]]]
     (cp/admin! h (str "CREATE USER " uid " 1M"))
     (cp/register! h vol :fba (str (first *command-line-args*) "/" vol ".fba"))
     (cp/admin! h (str "ASSIGN DISK " uid " 280 " vol " 2 4094 R"))
     (let [t (a/login h uid) cmd #(cp/command! h t %)]
       (when (zero? rc)
         (cmd (str "CP SPOOL PUN TO " uid))
         (cmd "CP PUNCH ABC")
         (cmd "CP SPOOL PUN TO OFF"))
       (let [result (cmd "CP IPL 280")]
         (println uid result)
         (assert (= rc (:rc result)))
         (assert (nil? (get-in @(:live h) [t :cpu :guest-vectors])))
         (assert (try (cp/io! h t "280" :write-block 1 (repeat 512 0)) false
                      (catch Exception e (= "Read-only link" (.getMessage e)))))
         (when (zero? rc)
           (let [owned (filter #(= uid (:owner %)) (vals (:spool @(:state h))))]
             (assert (= 3 (count owned)))
             (assert (every? #(= ["ABC"] (:lines %)) owned))))
         (when (zero? rc)
           (doseq [q ["RDR" "PUN" "PRT"]]
             (assert (= 1 (count (cmd (str "CP QUERY " q)))))))))))))
(shutdown-agents)
