(require '[esa390.batch-languages-test :as jobs] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.jdbc :as jdbc] '[cics.cguest :as cg] '[cics.languages :as lang])
(import 'esa390.sql.Sql)
(defn amount [] (with-open [c (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
                  (:amount (first (jdbc/statement! c "select amount from txlab where id=?" [2])))))
(println :before (amount))
(sandbox (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN AB")
    (let [t (a/login h "MAIN") c #(cp/command! h t %)]
      (doseq [[file cmds] [["RTXLAB.EXEC" ["RTXLAB"]] ["CTXLAB.C" ["CC CTXLAB A" "CRUN CTXLAB A"]]
                            ["PTXLAB.PLI" ["PLI PTXLAB A (BOTH" "RUN PTXLAB"]]
                            ["BTXLAB.COBOL" ["COBOL BTXLAB A" "RUN BTXLAB"]]
                            ["FTXLAB.FORTRAN" ["FORTVS FTXLAB A" "RUN FTXLAB"]]]]
        (cp/write-member! h t (str (clojure.string/replace file "." " ") " A") (slurp (str "CMS/" file)))
        (let [r (last (mapv c cmds)) rows (or (:response r) (:output r))]
          (println :CMS file (:rc r) rows)
          (assert (and (= 0 (:rc r)) (= ["BEFORE 42" "AFTER 42"] rows)))))))))
(defn independent [id reset?]
  (with-open [c (jdbc/connect "jdbc:mariadb://127.0.0.1:33919/esalab" "testapp" (System/getenv "ESA390_DB_LAB"))]
    (when reset? (jdbc/statement! c "update txlab set amount=0 where id=?" [id]) (.commit c))
    (:amount (first (jdbc/statement! c "select amount from txlab where id=?" [id])))))
(doseq [i (range 2 7)] (assert (= 42 (independent i false))))
(doseq [[name i] [["RTXLAB" 2] ["CTXLAB" 3] ["BTXLAB" 4] ["PTXLAB" 5] ["FTXLAB" 6]]
        [os driver] [["VSE" jobs/vse] ["MVS" jobs/mvs]] :when (not= [i os] [2 "MVS"])]
  (with-open [scope (Sql/enter "MAIN")]
    (assert (zero? (independent i true)))
    (let [r (driver (slurp (str os "/" name (first os) ".JCL")))]
      (println os name (:rc r) (:lines r))
      (assert (and (zero? (:rc r)) (some #{"AFTER 42"} (:lines r)) (= 42 (independent i false)))))))
(require '[esa390.es9000 :as es])
(assert (zero? (independent 2 true)))
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (a/login h "MAIN")
             _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
             _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
             g (a/login h "MVSG")
             call #(cp/tso! h "MVSG" %1 %2 %3 %4)
             pw (char-array "Temporary12345")]
         (cp/command! h g "IPL 250")
         (call :init g "ADMIN" pw)
         (let [m (atom {:cp h :phase :running})
               c #(es/issue! m % (fn [f] (f pw)))]
           (c "TSO MVSG ADMIN")
           (c "ALLOC FI(SRC) DA(DEMO.EXEC) NEW RECFM(V) LRECL(80)")
           (doseq [line (clojure.string/split-lines (slurp "MVS/TSO/RTXLAB.EXEC"))] (c (str "APPEND DEMO.EXEC " line)))
           (c "FREE FI(SRC)")
           (let [r (c "EXEC DEMO")] (println :TSO r)
             (assert (and (clojure.string/includes? r "AFTER 42") (= 42 (independent 2 false))))))))))
(println :PASS-15)
(shutdown-agents)
