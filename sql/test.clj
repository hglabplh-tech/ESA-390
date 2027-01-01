(require '[esa390.batch-languages-test :as jobs] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.jdbc :as jdbc] '[cics.cguest :as cg] '[cics.languages :as lang])
(import 'esa390.sql.Sql)
(defn amount [] (with-open [c (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
                  (:amount (first (jdbc/statement! c "select amount from demo where id=?" [1])))))
(println :before (amount))
(sandbox (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN AB")
    (let [t (a/login h "MAIN") c #(cp/command! h t %)]
      (doseq [[file cmds] [["SQLDEMO.EXEC" ["SQLDEMO"]] ["SQLC.C" ["CC SQLC A" "CRUN SQLC A"]]
                            ["SQLPLI.PLI" ["PLI SQLPLI A (BOTH" "RUN SQLPLI"]]
                            ["SQLCOB.COBOL" ["COBOL SQLCOB A" "RUN SQLCOB"]]
                            ["SQLF77.FORTRAN" ["FORTVS SQLF77 A" "RUN SQLF77"]]]]
        (cp/write-member! h t (str (clojure.string/replace file "." " ") " A") (slurp (str "CMS/" file)))
        (let [r (last (mapv c cmds)) rows (or (:response r) (:output r))]
          (println :CMS file (:rc r) rows)
          (assert (and (= 0 (:rc r)) (= ["AMOUNT 42"] rows)))))))))
(with-open [s (Sql/enter "DENIED")]
  (assert (neg? (.run s "CONNECT LAB")))
  (assert (= "42501" (.state s))))
(with-open [s (Sql/enter "MAIN")]
  (.bind s "ALIAS" "LAB")
  (assert (zero? (.run s "CONNECT TO :ALIAS")))
  (.bind s "STMT" "UPDATE demo SET amount=? WHERE id=?")
  (assert (zero? (.run s "PREPARE S1 FROM :STMT")))
  (.bind s "VALUE" "93")
  (.bind s "KEY" "1")
  (assert (zero? (.run s "EXECUTE S1 USING :VALUE,:KEY")))
  (assert (= 1 (.count s)))
  (assert (= 42 (amount)))
  (assert (zero? (.run s "ROLLBACK")))
  (assert (neg? (.run s "CREATE TABLE forbidden(id INT)")))
  (assert (zero? (.run s "UPDATE demo SET amount=91 WHERE id=1"))))
(assert (= 42 (amount)))
(println :PASS :denied :prepare :isolation :rollback :ddl-blocked :rollback-on-close)
(with-open [scope (Sql/enter "MAIN")]
  (let [aborted (cg/execute "int main(void){EXEC SQL INCLUDE SQLCA; EXEC SQL CONNECT TO LAB; EXEC SQL UPDATE demo SET amount=0 WHERE id=1; EXEC CICS ABEND;}" 1048576)]
    (assert (not= 0 (:rc aborted)))
    (assert (= 42 (amount))))
  (with-open [task (Sql/task)]
    (assert (zero? (.run task "CONNECT LAB")))
    (assert (neg? (.run task "COMMIT")))
    (assert (= "25000" (.state task))))
  (println :PASS :abend :cics-sql-commit-prohibited))
(doseq [name ["SQLC" "SQLPLI" "SQLCOB" "SQLF77" "SQLTX" "TXCOB" "TXF77" "TXPLI"]
        [os driver] [["MVS" jobs/mvs] ["VSE" jobs/vse]]]
  (with-open [scope (Sql/enter "MAIN")]
    (let [before (amount) tx? (#{"SQLTX" "TXCOB" "TXF77" "TXPLI"} name)
          r (driver (slurp (str os "/" name (first os) ".JCL")))]
      (println os name (:rc r) (:lines r) :balance (amount))
      (assert (zero? (:rc r)))
      (if tx? (assert (= (inc before) (amount)))
          (assert (some #{"AMOUNT 42"} (:lines r)))))))
(assert (= 50 (amount)))
(println :PASS :CMS :MVS :VSE :CICS)
(shutdown-agents)
