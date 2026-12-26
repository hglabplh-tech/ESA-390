;; mvs_test.clj — Installation, IPL and task switching through CP.
;; MVS/README.md
(ns esa390.mvs-test
  (:require [clojure.test :refer :all] [esa390.accounts :as accounts] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]]))


(defn- ^{:static true :edit "2026-12-20"} finish
  "Wait with time limit for the end of the test job."
  [read-job]
  (loop [n 500]
    (let [r (read-job)]
      (if (and (:active r) (pos? n)) (do (Thread/sleep 10) (recur (dec n))) r))))


(deftest ^{:doc "Run an installed MVS guest in a temporary CP directory."} guest
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (accounts/login h "MAIN") c #(cp/command! h main %)]
         (c "MSG OPERATOR INSTALL CMS MAIN AB")
         (c "ACCESS 191 A")
         (c "MSG OPERATOR CREATE USER MVSG 1M")
         (c "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
         (let [t (accounts/login h "MVSG") m #(cp/command! h t %)]
           (is (= :mvs (m "QUERY SYSTEM")))
           (is (thrown? Exception (m "S MULTI")))
           (is (thrown? Exception (m "IPL 251")))
           (is (= "MVS READY MVS001" (m "IPL 250")))
           (is (= 1 (:id (m "S MULTI"))))
           (let [r (finish #(m "D JOB 1"))]
             (is (= 2 (:tasks r)))
             (is (= ["CHILD POST" "PARENT READY"] (:output r))))
           (m "S DEMO")
           (is (= 0 (:rc (finish #(c "RECEIVE MVS MVSG 2")))))
           (c "WRITE J1 JCL A //SUB JOB\n//GO EXEC PGM=MULTI")
           (is (= 3 (:id (c "SUBMIT J1 JCL A TO MVSG"))))
           (is (= 0 (:rc (finish #(c "RECEIVE MVS MVSG 3")))))
           (c "WRITE BAD ASSEMBLE A BAD CSECT\n USING BAD,12\n LA 1,ECB\n SVC 1\n SVC 3\nECB DC F'0'\n END BAD")
           (is (= 4 (:id (c "SUBMIT BAD ASSEMBLE A TO MVSG"))))
           (is (= "WAIT deadlock" (:error (finish #(m "D JOB 4")))))
           (is (= :stopped (m "Z EOD"))))))
     (with-open [h (cp/open! root)]
       (is (= "MVS READY MVS001" (cp/command! h (accounts/login h "MVSG") "IPL 250")))))))
