;; rxenv_test.clj — Exercise real CMS guest entry points and registry lifetimes.
;; RXENV.md
(ns esa390.rxenv-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.accounts :as accounts] [esa390.cp-test :refer [sandbox]]
            [esa390.rxenv :as env] [esa390.cc :as cc] [esa390.interpreter :as vm]))


(deftest ^{:doc "Check transient, resident and cross-language handlers, isolation and logoff."} guests
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [t (accounts/login h "MAIN") c #(cp/command! h t %)
             ctl #(get (c (str "CRUN RXCTL A \"" % "\"")) :rc)]
         (c "CC RXCTL A")
         (c "CC RXSTART A")
         (is (= {:rc 0 :response ["MYC: Hello Harry"]} (c "CRUN RXSTART A")))
         (is (= 8 (ctl "QUERY MYC")))
         (c "WRITE PROBE EXEC A /* REXX */ address MYC 'Test'; exit rc")
         (is (= -3 (:rc (c "EXEC PROBE"))))
         (is (= 0 (:rc (c "PLI RXBEGIN A (BOTH"))))
         (is (= ["MYPLI Hello PL/I 1"] (:response (c "RUN RXBEGIN"))))
         (is (= 0 (ctl "QUERY MYPLI")))
         (is (= 4 (ctl "REGISTER mypli C RXCHAND RESIDENT")))
         (is (= ["MYPLI Hello PL/I 2"] (:output (c "EXEC RXCHECK"))))
         (c "ERASE RXPHAND PLI A")
         (is (= ["MYPLI Hello PL/I 3"] (:output (c "EXEC RXCHECK"))))
         (is (= 0 (:rc (c "ASSEMBLE RXAREG"))))
         (is (= 0 (:rc (c "RUN RXAREG"))))
         (is (= {:rc 3 :output ["Check 123"]} (select-keys (c "EXEC RXASM") [:rc :output])))
         (is (= 1 @(get-in @(get-in @(:live h) [t :environments]) ["MYASM" :word])))
         (is (= 0 (ctl "REGISTER MYC C RXCHAND RESIDENT")))
         (is (= 7 (:rc (c "EXEC PROBE"))))
         (is (= 0 (ctl "DROP MYC")))
         (is (= 8 (ctl "DROP MYC")))
         (is (= -3 (:rc (c "EXEC PROBE"))))
         (is (= 12 (ctl "REGISTER HOST C RXCHAND RESIDENT")))
         (is (= 8 (ctl "REGISTER UNKNOWN C MISSING RESIDENT")))
         (is (= 16 (ctl "REGISTER BAD JAVA BAD RESIDENT")))
         (c "WRITE COUNT C A int main(void){rxset(rxword()+1);return rxword();}")
         (is (= 0 (ctl "REGISTER MYC C COUNT RESIDENT")))
         (is (= 1 (:rc (c "EXEC PROBE"))))
         (is (= 2 (:rc (c "EXEC PROBE"))))
         (c "WRITE RECUR C A int main(void){return rxenv(\"EXEC LOOP\");}")
         (c "WRITE LOOP EXEC A /* REXX */ address AGAIN 'nested'; exit rc")
         (is (= 0 (ctl "REGISTER AGAIN C RECUR RESIDENT")))
         (is (= 12 (:rc (c "EXEC LOOP"))))
         (cp/admin! h "CREATE USER OTHER 1M")
         (cp/admin! h "INSTALL CMS OTHER AB")
         (let [other (accounts/login h "OTHER")]
           (cp/command! h other "WRITE PROBE EXEC A /* REXX */ address MYC 'Test'; exit rc")
           (is (= -3 (:rc (cp/command! h other "EXEC PROBE")))))
         (c "LOGOFF")
         (let [fresh (accounts/login h "MAIN")]
           (is (= -3 (:rc (cp/command! h fresh "EXEC PROBE"))))))))))


(deftest ^{:doc "Reject malformed records, bad storage and attempts to intercept existing names."} guards
  (let [registry (atom {}) issue #(env/control :test registry % (constantly nil) (fn [_ _] 0))
        service (env/service issue)]
    (doseq [n ["HOST" "CMS" "COMMAND" "CP" "XEDIT" "PANEL" "ISPEXEC" "MVS" "TCPIP"]]
      (is (= 12 (issue (str "REGISTER " n " C TEST RESIDENT")))))
    (doseq [bad ["REGISTER" "REGISTER TEST C BAD" "DROP X Y" "QUERY" "REGISTER X C FILE TEMP"
                 "REGISTER X C FILE TRANSIENT" "EXEC BAD.NAME" "QUERY A\nDROP A"]]
      (is (= 16 (issue bad))))
    (is (= 16 (cc/reg (service (-> (vm/initial-state) (cc/put-r 0 4097)) nil) 15)))
    (is (= 16 (cc/reg (service (-> (vm/initial-state) (cc/put-r 0 16) (cc/put-r 1 -1)) nil) 15)))
    (is (= {} @registry))))


(deftest ^{:doc "A C registrar can serve as its own handler during a conventional rexx call."} self-handler
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [t (accounts/login h "MAIN") c #(cp/command! h t %)]
         (c (str "WRITE RXSELF C A " (slurp "CMS/RXSELF.C")))
         (c "CC RXSELF A")
         (is (= 0 (:rc (c "CRUN RXSELF A"))))
         (is (= 8 (:rc (c "EXEC RXTEST Harry"))))
         (c "WRITE RXTEST EXEC A /* REXX */ address MYC 'MiXeD  12' with output stem v.; if v.1 = 'MYC: MiXeD  12' then exit 6; exit 8")
         (is (= 6 (:rc (c "CRUN RXSELF A"))))
         (is (= 8 (:rc (c "EXEC RXTEST Harry")))))))))


(deftest ^{:doc "An assembler program can call an EXEC through a second counted SVC request."} assembly-exec
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [t (accounts/login h "MAIN") c #(cp/command! h t %)]
         (c (str "WRITE TMPASM ASSEMBLE A TMPASM CSECT\n"
                 "         USING TMPASM,12\n         LA 1,SETUP\n         LHI 0,48\n"
                 "         SVC 242\n         LA 1,GO\n         LHI 0,16\n"
                 "         SVC 242\n         SVC 246\n"
                 "SETUP    DC CL48'REGISTER MYASM ASM RXAHAND TRANSIENT'\n"
                 "GO       DC CL16'EXEC RXASM'\n         END TMPASM"))
         (c "ASSEMBLE TMPASM")
         (let [r (c "RUN TMPASM")]
           (is (= 3 (:rc r)))
           (is (= ["Check 123"] (:response r))))
         (is (= -3 (:rc (c "EXEC RXASM")))))))))


(deftest ^{:doc "Check the four-language registrar, caller authority, service lifecycle and shared word."} system-service
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))]
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER OTHER 1M")
         (cp/admin! h "INSTALL CMS OTHER AB")
         (let [m (accounts/login h "MAIN") d (accounts/login h "OTHER")
               c #(cp/command! h m %)
               rx (fn [t src]
                    (cp/command! h t (str "WRITE DEMO EXEC A /* REXX */\n" src "\nexit rc"))
                    (cp/command! h t "EXEC DEMO"))
               call "address LABSVC 'Next'"]
           (is (= ["MYSVC MAIN 41" "MYSVC MAIN 42"] (:output (c "EXEC RXREG"))))
           (is (= 8 (:rc (rx m "query environment MYSVC"))))
           (is (= 12 (:rc (rx d "register environment TEST REXX DEMO SYSTEM"))))
           (is (= 0 (:rc (rx m "register environment SHARED C RXMEMC SYSTEM"))))
           (is (= 1 (:rc (rx m "address SHARED 'One'"))))
           (is (= 2 (:rc (rx d "address SHARED 'Two'"))))
           (is (= 0 (:rc (c "EXEC RXSYS"))))
           (is (= ["LABSVC OTHER 101"] (:output (rx d call))))
           (is (= ["LABSVC MAIN 102"] (:output (rx m call))))
           (is (= 12 (:rc (rx d "unregister environment LABSVC"))))
           (is (= 4 (:rc (rx d "register environment LABSVC REXX DEMO RESIDENT"))))
           (is (= 0 (:rc (rx m "address RXENV 'DROP ENVIRONMENT LABSVC'"))))
           (is (= -3 (:rc (rx d call))))
           (c "ASSEMBLE RXSYS")
           (is (= 0 (:rc (c "RUN RXSYS"))))
           (is (= ["LABSVC OTHER 101"] (:output (rx d call))))
           (is (= 0 (:rc (rx m "unregister environment LABSVC"))))
           (c "CC RXCTL A")
           (is (= 0 (:rc (c "CRUN RXCTL A \"REGISTER ENVIRONMENT LABSVC REXX RXSRV SYSTEM 22\""))))
           (is (= ["LABSVC OTHER 23"] (:output (rx d call))))
           (is (= 0 (:rc (rx m "unregister environment LABSVC"))))
           (c "WRITE PLISYS PLI A PLISYS: PROC OPTIONS(MAIN);RETURN(RXREGISTER('LABSVC','REXX','RXSRV','SYSTEM',9));END PLISYS;")
           (c "PLI PLISYS A (BOTH")
           (is (= 0 (:rc (c "RUN PLISYS"))))
           (c "LOGOFF")
           (is (= ["LABSVC OTHER 10"] (:output (rx d call))))))
       (with-open [h (cp/open! home)]
         (is (= -3 (:rc (cp/command! h (accounts/login h "OTHER") "EXEC DEMO")))))))))


(deftest ^{:doc "Retain real guest storage without RXWORD, then release and reinstall."} storage
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [t (accounts/login h "MAIN") c #(cp/command! h t %)
             run (fn [source]
                   (c (str "WRITE MEMTEST EXEC A /* REXX */\n" source "\nexit rc"))
                   (:rc (c "EXEC MEMTEST")))]
         (doseq [[lang id _] [["C" "RXMEMC" "C"] ["REXX" "RXMEMR" "EXEC"]
                               ["PLI" "RXMEMP" "PLI"] ["ASM" "RXMEMA" "ASSEMBLE"]]]
           (testing lang
             (doseq [scope ["RESIDENT" "SYSTEM"]]
               (is (= 0 (run (str "register environment MEM " lang " " id " " scope))))
               (is (= [1 2 3] (mapv #(run (str "address MEM '" % "'")) ["first" "second" "third"])))
               (is (= 0 (run "unregister environment MEM")))))))))))
