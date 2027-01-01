(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]] '[esa390.rexx.runtime :as rx] '[clojure.string :as s])
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN ABC")
    (let [t (a/login h "MAIN") c #(cp/command! h t %)
          run (fn [cmd] (let [r (c cmd)] (println cmd (:rc r) (:output r)) (assert (= 0 (:rc r))) r))]
     (doseq [n ["DBNEW" "DBTABLE" "DBINDEX" "DBALL" "DBTEST"]] (run (str "EXEC " n)))
     (let [steps (atom ["USE esawork" "SHOW TABLES" "SHOW INDEX FROM customer" "CREATE TEMPORARY TABLE ztemp(id INT PRIMARY KEY)" "ALTER TABLE ztemp ADD COLUMN v INT" "INSERT INTO ztemp VALUES(1,42)" "START TRANSACTION" "UPDATE ztemp SET v=99" "ROLLBACK" "SELECT v FROM ztemp" "DROP TEMPORARY TABLE ztemp" ";QUIT"])
           driver #(let [k (first @steps)] (swap! steps next) (or k ";QUIT"))
           r (binding [rx/*io* {:input driver}] (run "MARIA"))]
      (assert (some #{"42"} (:output r)))
      (assert (some #(s/includes? % "ix_customer_city") (:output r)))
      (assert (not-any? #(s/includes? % "SQLSTATE=") (:output r))))
     (doseq [id ["ABBY" "TOLL" "HGLABPLH" "S48DEV" "OTHER"]]
      (cp/admin! h (str "CREATE USER " id " 1M"))
      (cp/admin! h (str "INSTALL CMS " id " AB"))
      (let [a (a/login h id) r (cp/command! h a "EXEC DBALL") d (cp/command! h a "EXEC DBTEST")]
        (println id (:rc r) (:rc d))
        (assert (not= 0 (:rc r)))
        (assert (= (if (= id "OTHER") 8 0) (:rc d)))))))))
(shutdown-agents)
