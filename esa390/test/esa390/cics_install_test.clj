;; cics_install_test.clj — Regression tests for cics install.
;; MAINTENANCE.md
(ns esa390.cics-install-test
  (:require [clojure.test :refer :all] [esa390.lab :as lab] [esa390.es9000 :as es]
            [esa390.cp-test :refer [sandbox]] [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as term]))


(deftest ^{:doc "Deploy CICS to the configured guest."} deploy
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
        (es/stop! m) (c "POWER ON") (c "IPL 249") (c "LOGIN VSE")
         (is (= :ok (c (str "PANELSRC LOCAL " (slurp "CMS/CLIENT.PANEL")))))
         (is (= "LOCAL STREAM" (c "PANELC LOCAL")))
         (is (.startsWith (c "PANELGET LOCAL STREAM") "ESA3270 1"))
         (is (= "BACK PANEL" (c "PANELD LOCAL AS BACK")))
         (is (thrown? Exception (c "PANELD LOCAL AS BACK")))
         (c "CICS")
         (is (= :ok (c "PANELC LOCAL AS LOCALMAP")))
         (is (= :ok (c "CEDA DEFINE MAPSET(LOCAL2) STREAM(LOCAL)")))
         (is (= :ok (c "CEDA ALTER MAPSET(LOCAL2) PANEL(LOCAL)")))
         (is (= :ok (c "CEDA DELETE MAPSET(LOCALMAP)")))
         (is (= :ok (c "CEDA DELETE MAPSET(LOCAL2)")))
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


(deftest ^{:doc "Install C and STREAM resources, restart, run a bound screen and remove resources safely."} c-directory
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/new")) m (es/machine dir)
           c #(es/issue! m % (fn [f] (f (char-array "Secret password"))))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN" "LOGIN MAIN"
                       "MSG OPERATOR CREATE USER VSE 1M" "MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN"
                       "MSG OPERATOR PASSWORD VSE" "MSG OPERATOR INSTALL CICS VSE"]] (c line))
         (is (= "VSE" (:vse (c "CICS RUN CICSC"))))
         (c "CICS")
         (is (= :ok (c "CEDA DEFINE PROGRAM(HELLO) SOURCE(CICFORM)")))
         (is (= :ok (c "CEDA DEFINE MAPSET(FORM) STREAM(CLIENT)")))
         (is (= :ok (c "PANELC CLIENT A AS NEWFORM")))
         (is (= :ok (c "CEDA ALTER MAPSET(FORM) PANEL(CLIENT)")))
         (is (thrown? Exception (c "PANELC CLIENT A AS NEWFORM")))
         (is (= :ok (c "CEDA DELETE MAPSET(NEWFORM)")))
         (is (= :ok (c "CEDA DEFINE TRANSACTION(TEST) PROGRAM(HELLO) MAPSET(FORM)")))
         (is (thrown? Exception (c "CEDA DELETE PROGRAM(HELLO)")))
         (is (thrown? Exception (c "CEDA DELETE MAPSET(FORM)")))
         (c "QUIT")
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :text "456") (send :press :enter))}]
           (is (= ["Input: 456"] (:output (es/issue! m "CICS START TEST" nil)))))
         (c "CICS")
         (c "CEMT SET TRANS(TEST) DISABLED")
         (is (thrown? Exception (c "TEST")))
         (c "QUIT")
         (is (thrown? Exception (c "CMS CICS START TEST")))
         (c "ERASE CLIENT STREAM A") (c "ERASE CICFORM C A")
         (es/stop! m) (c "POWER ON") (c "IPL 249") (c "LOGIN VSE") (c "CICS")
         (is (= {:program "HELLO" :mapset "FORM" :enabled false} (c "CEMT INQUIRE TRANS(TEST)")))
         (c "CEMT SET TRANS(TEST) ENABLED")
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :text "123") (send :press :enter))}]
           (is (= ["Input: 123"] (:output (c "TEST")))))
         (c "CEDA ALTER TRANSACTION(TEST) MAPSET(NONE)")
         (c "CEDA DELETE MAPSET(FORM)")
         (c "CEDA DELETE TRANSACTION(TEST)")
         (c "CEDA DELETE PROGRAM(HELLO)")
         (is (empty? (c "LIST")))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Verify literal handling, rollback, response codes and unsupported CICS syntax."} c-preprocessing
  (let [execute #(cics.cguest/execute (str "int main(void){" % "}") 1048576)]
    (is (= ["EXEC CICS ABEND;"] (:spool (execute "/* EXEC CICS ABEND; */ puts(\"EXEC CICS ABEND;\"); EXEC CICS RETURN;"))))
    (is (= 12 (:rc (execute "EXEC CICS ABEND;"))))
    (is (thrown? Exception (execute "EXEC CICS UNKNOWN;")))
    (is (= 13 (:rc (execute (str "char msg[32]=\"test\"; int rc;"
                                 "EXEC CICS WRITEQ TS QUEUE(\"MESSAGE\") FROM(msg) LENGTH(32);"
                                 "EXEC CICS SYNCPOINT ROLLBACK;"
                                 "EXEC CICS READQ TS QUEUE(\"MESSAGE\") INTO(msg) LENGTH(32) RESP(rc);"
                                 "return rc;")))))))
