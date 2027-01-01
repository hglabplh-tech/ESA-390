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
      (doseq [[file cmds] [["RCRUD.EXEC" ["RCRUD"]] ["CCRUD.C" ["CC CCRUD A" "CRUN CCRUD A"]]
                            ["PCRUD.PLI" ["PLI PCRUD A (BOTH" "RUN PCRUD"]]
                            ["BCRUD.COBOL" ["COBOL BCRUD A" "RUN BCRUD"]]
                            ["FCRUD.FORTRAN" ["FORTVS FCRUD A" "RUN FCRUD"]]]]
        (cp/write-member! h t (str (clojure.string/replace file "." " ") " A") (slurp (str "CMS/" file)))
        (let [r (last (mapv c cmds)) rows (or (:response r) (:output r))]
          (println :CMS file (:rc r) rows)
          (assert (and (= 0 (:rc r)) (= ["BEFORE 42" "AFTER 57"] rows)))))))))
(with-open [scope (Sql/enter "MAIN")]
 (let [r (jobs/vse (slurp "VSE/RCRUD.JCL"))]
  (println (:lines r))
  (assert (and (zero? (:rc r)) (every? (set (:lines r)) ["BEFORE 42" "AFTER 57"])))))
