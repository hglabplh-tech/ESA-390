;; vse_test.clj — Regression tests for vse.
;; MAINTENANCE.md
(ns esa390.vse-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.dasd :as d] [esa390.cp-test :refer [sandbox]]
            [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} credential
  "Generates the check value to be stored for a password."
  [] (char-array "Lab Test 19!"))


(deftest ^{:doc "Submit work from CMS to VSE."} cms-vse
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/new"))]
       (with-open [host (cp/open! dir)]
         (cp/password! host "MAIN" (credential))
         (let [tok (cp/logon! host "MAIN" (credential)) cmd #(cp/command! host tok %)]
           (lab/vse-demo! host tok)
           (is (= 0 (:rc (cmd "MSG OPERATOR CREATE USER VSE 1M"))))
           (is (= 0 (:rc (cmd "MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN"))))
           (is (= 8 (:rc (cmd "MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN"))))
           (is (= :vse (cp/command! host (accounts/login host "VSE") "QUERY SYSTEM")))
           (is (= "150" (get-in (cmd "QUERY VSE") ["VSE" :address])))
           (cp/admin! host "CREATE USER OTHER 64K")
           (let [o (accounts/login host "OTHER")]
             (is (thrown? Exception (cp/command! host o "QUERY VTOC VSE")))
             (is (thrown? Exception (cp/command! host o "INSTALL VSE OTHER 160 VSE002 2 MAIN"))))
           (let [r (cmd "SUBMIT COPYJOB JCL A TO VSE")]
             (is (zero? (:rc r)))
             (is (= "VSE" (:from (first (cmd "QUERY RDR")))))
             (is (thrown? Exception (cmd "RECEIVE VSE CLIENT EXEC A")))
             (is (= 1 (count (cmd "QUERY RDR"))))
             (is (s/includes? (cmd (str "RECEIVE VSE " (:reader-id r))) "COPY DONE")))
           (is (= [2 2] (mapv :count (cmd "QUERY VTOC VSE"))))
           (is (= "VSJOB LISTING A" (:saved (cmd "SUBMIT VSJOB TO VSE"))))
           (is (s/includes? (cmd "TYPE VSJOB LISTING A") "0001HARRY GLAB"))
           (is (= :KSDS (:org (first (cmd "QUERY LISTCAT VSE")))))
           (is (= "OUTPUT DATA A" (:saved (cmd "SUBMIT FETCH TO VSE"))))
           (is (= "001 Harry Glab\n002 DOS/VSE" (cmd "TYPE OUTPUT DATA A")))
           (is (some? (:pending (cmd "SUBMIT FETCH TO VSE"))))
           (is (= "COPY DATA A" (cmd "RECEIVE VSE COPY DATA A")))
           (cmd "WRITE BAD JCL A // JOB BAD\n// ASSGN SYS001,160\n// DLBL INFILE,'DEMO.INPUT',,SD\n// EXTENT SYS001,VSE001\n// EXEC VMPRINT\n/&")
           (is (= 16 (:rc (cmd "SUBMIT BAD TO VSE"))))
           (is (s/includes? (cmd "RECEIVE VSE") "ASSGN mismatch"))
           (cmd "WRITE LOW ASSEMBLE A LOW CSECT\n USING LOW,12\n LHI 0,1\n LA 1,BUF\n LHI 2,80\n LHI 3,1\n LHI 4,1\n SVC 0\n SVC 242\n SVC 14\nBUF DS CL80\n END LOW")
           (cmd "WRITE LOW JCL A // JOB LOW\n// DLBL INFILE,'DEMO.INPUT',,SD\n// EXTENT SYS001,VSE001\n// EXEC LOW\n/&")
           (is (= 0 (:rc (cmd "SUBMIT LOW TO VSE"))))))
       (with-open [host (cp/open! dir)]
         (let [tok (cp/logon! host "MAIN" (credential)) cmd #(cp/command! host tok %)]
           (is (s/includes? (cmd "RECEIVE VSE") "002 DOS/VSE"))
           (is (= "DEMO.KSDS" (:name (first (cmd "QUERY LISTCAT VSE")))))
           (is (= 0 (:rc (cmd "SUBMIT COPYJOB TO VSE"))))
           (is (= "VSE" (:from (first (cmd "QUERY RDR")))))))))))


(deftest ^{:doc "Attach a pre-existing volume to a guest."} attach-existing
  (sandbox
   (fn [root]
     (let [path (str root "/existing")]
       (d/format! path :vse "D001" 2)
       (with-open [h (cp/open! root)]
         (cp/register! h "VOL" :jcl path)
         (cp/admin! h "CREATE USER BATCH 128K")
         (cp/admin! h "ASSIGN DISK BATCH 160 VOL 0 1 RW")
         (is (= :ok (cp/admin! h "INSTALL VSE BATCH 160 MAIN")))
         (is (= "D001" (get-in @(:state h) [:users "BATCH" :vse :serial])))
         (is (thrown? Exception (cp/admin! h "DROP DISK BATCH 160"))))))))


(deftest ^{:doc "Load and run installed VSE phases."} phases
 (sandbox
  (fn [root]
    (let [dir (lab/create! (str root "/new"))]
      (with-open [h (cp/open! dir)]
        (cp/password! h "MAIN" (credential))
        (let [t (cp/logon! h "MAIN" (credential)) c #(cp/command! h t %)]
          (c "MSG OPERATOR CREATE USER BATCH 1M")
          (c "MSG OPERATOR INSTALL VSE BATCH 150 VSE001 8 MAIN")
          (cp/set-password! h t "BATCH" (credential))
          (lab/vse-demo! h t)
          (c "WRITE EARLY JCL A // JOB EARLY\n// EXEC ASSEMBLY,SOURCE=HELLOV\n// EXEC HELLOV\n/&")
          (is (= 16 (:rc (c "SUBMIT EARLY TO BATCH"))))
          (c "WRITE EMPTY JCL A // JOB EMPTY\n// EXEC LNKEDT,PHASE=EMPTY\n/&")
          (is (= 16 (:rc (c "SUBMIT EMPTY TO BATCH"))))
          (is (empty? (c "QUERY PHASES BATCH")))
          (is (zero? (:rc (c "SUBMIT COMPILE TO BATCH"))))
          (is (= ["HELLOV" "VCOPY"] (c "QUERY PHASES BATCH")))
          (c "ERASE HELLOV ASSEMBLE A")
          (is (zero? (:rc (c "SUBMIT RUNV TO BATCH"))))
          (is (= 16 (:rc (c "SUBMIT COMPILE TO BATCH"))))))
      (with-open [h (cp/open! dir)]
        (let [t (cp/logon! h "BATCH" (credential)) c #(cp/command! h t %)]
          (doseq [line ["RUN HELLOV" "JCL RUNV" "GCL RUNV" "TCL RUNV"]]
            (is (s/includes? (c line) "HELLO FROM DOS/VSE")))))))))
