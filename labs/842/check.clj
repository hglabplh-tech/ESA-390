(require '[esa390.batch-languages-test :as jobs] '[esa390.jdbc :as jdbc] '[clojure.string :as s])
(import 'esa390.sql.Sql)
(defn balance []
  (with-open [c (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
    (:amount (first (jdbc/statement! c "select amount from demo where id=?" [1])))))
(def errors (atom 0))
(doseq [prefix ["PRE" "DB" "TX"] l ["C" "B" "P" "F"] [os run] [["MVS" jobs/mvs] ["VSE" jobs/vse]]]
  (let [f (str os "/" prefix l (first os) ".JCL")]
    (try
      (with-open [scope (Sql/enter "MAIN")]
        (let [old (balance) result (run (slurp f))]
          (println f (:rc result) (:lines result))
          (assert (zero? (:rc result)))
          (case prefix "PRE" (assert (= (inc old) (balance))) "DB" (assert (some #{"AFTER 42"} (:lines result))) "TX" (assert (= old (balance))))))
      (catch Throwable e (swap! errors inc) (println :FAIL f (.getMessage e) (some-> e .getCause .getMessage))))))
(shutdown-agents)
(assert (zero? @errors))
