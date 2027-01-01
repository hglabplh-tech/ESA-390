;; Run only against an isolated, disposable MariaDB test server. Creates esawork objects.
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
        (when (= id "HGLABPLH")
          (let [grant "RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(HGLABPLH) "
                ddl #(cp/command! h a "MARIA SELECT 123456")]
            (c "RACF ADDUSER HGLABPLH")
            (c "RACF RDEFINE FACILITY ESA.MARIADB.ADMIN UACC(NONE)")
            (c "RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(MAIN) ACCESS(ALTER)")
            (c (str grant "ACCESS(ALTER)"))
            (assert (= 8 (:rc (ddl))))
            (c "RACF SETROPTS CLASSACT(FACILITY)")
            (assert (= 0 (:rc (cp/command! h a "EXEC DBALL"))))
            (let [n (atom 0)
                  next-line #(case (swap! n inc)
                               1 "CREATE TEMPORARY TABLE esawork.granttest(id INT)"
                               2 "SELECT 789123"
                               3 (do (c (str grant "DELETE")) "SELECT 123456")
                               ";QUIT")
                  result (binding [rx/*io* {:input next-line}] (cp/command! h a "MARIA"))]
              (println result)
              (assert (some #{"789123"} (:output result)))
              (assert (not-any? #{"123456"} (:output result)))
              (assert (= 8 (:rc (ddl))))
              (assert (= 0 (:rc (c "MARIA SELECT 123456")))))))
        (println id (:rc r) (:rc d))
        (assert (not= 0 (:rc r)))
        (assert (= (if (= id "OTHER") 8 0) (:rc d)))))))))
(shutdown-agents)
