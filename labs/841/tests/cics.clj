(require '[esa390.batch-languages-test :as jobs] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.jdbc :as jdbc] '[cics.cguest :as cg] '[cics.languages :as lang])
(import 'esa390.sql.Sql)
(defn amount [] (with-open [c (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
                  (:amount (first (jdbc/statement! c "select amount from demo where id=?" [1])))))
(doseq [name ["SQLTX" "TXCOB" "TXF77" "TXPLI"]
        [os driver] [["MVS" jobs/mvs] ["VSE" jobs/vse]]]
  (with-open [scope (Sql/enter "MAIN")]
    (let [before (amount) tx? (#{"SQLTX" "TXCOB" "TXF77" "TXPLI"} name)
          r (driver (slurp (str os "/" name (first os) ".JCL")))]
      (println os name (:rc r) (:lines r) :balance (amount))
      (assert (zero? (:rc r)))
      (if tx? (assert (= (inc before) (amount)))
          (assert (some #{"AMOUNT 42"} (:lines r)))))))
(shutdown-agents)
