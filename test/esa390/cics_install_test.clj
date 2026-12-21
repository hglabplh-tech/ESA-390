;; cics_install_test.clj — Regression tests for cics install.
;; MAINTENANCE.md
(ns esa390.cics-install-test
  (:require [clojure.test :refer :all] [esa390.lab :as lab] [esa390.es9000 :as es]
            [esa390.cp-test :refer [sandbox]] [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as term]))


(deftest deploy
 (sandbox
  (fn [root]
    (let [dir (lab/create! (str root "/new")) m (es/machine dir)
          c #(es/issue! m % (fn [f] (f (char-array "Secret password"))))]
      (try
        (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN" "LOGIN MAIN" "VSEDEMO"
                      "MSG OPERATOR CREATE USER VSE 1M" "MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN"
                      "MSG OPERATOR PASSWORD VSE" "MSG OPERATOR INSTALL CICS VSE"]] (c line))
        (is (= 0 (:rc (c "SUBMIT CICBUILD TO VSE"))))
        (is (.contains (c "RECEIVE VSE") "INSTALLED CICPAN"))
        (c "CICS")
        (is (= :ok (c "CREATE CLNT CICPAN")))
        (is (thrown? Exception (c "CREATE CLNT CICPAN")))
        (is (thrown? Exception (c "CHANGE CLNT MISSING")))
        (is (= :ok (c "CHANGE CLNT CICPAN")))
        (c "QUIT") (c "ERASE CICPAN ASSEMBLE A") (c "ERASE CLIENT STREAM A")
        (es/stop! m) (c "POWER ON") (c "IPL 249") (c "LOGIN VSE") (c "CICS")
        (is (= {"CLNT" "CICPAN"} (c "LIST")))
        (doseq [[key cmd] [[:enter "SEARCH"] [:pf3 "EXIT"] [:pa1 "CANCEL"]]]
          (binding [rx/*io* {:panel-driver (fn [screen term! _]
                              (is (.contains (nth (term/display (screen)) 1) "Customer directory"))
                              (term! :text "123") (term! :press key))}]
            (let [result (c "CLNT")]
              (is (= 0 (:rc result)))
              (is (= cmd (get-in result [:panel :command])))
              (is (= "CLNT" (get-in result [:eib :trnid]))))))
        (is (= :ok (c "DROP CLNT")))
        (is (empty? (c "LIST")))
        (is (thrown? Exception (c "START CLNT")))
        (finally (es/stop! m)))))))
