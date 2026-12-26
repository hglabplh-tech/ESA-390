;; cp_test.clj — Regression tests for cp.
;; MAINTENANCE.md
(ns esa390.cp-test
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.classic :as d] [esa390.cp :as cp]
            [esa390.parser :as p] [esa390.dasd :as old] [clojure.java.io :as io])
  (:import [java.nio.file Files]))


(defn ^{:static true :edit "2026-12-20"} sandbox
  "Isolates the test data in a temporary directory."
  [f]
  (let [root (str (Files/createTempDirectory "cp-test" (make-array java.nio.file.attribute.FileAttribute 0)))]
    (try (f root)
         (finally (doseq [x (reverse (file-seq (io/file root)))] (io/delete-file x))))))


(deftest ^{:doc "Exercise creation and mounting of temporary disk images."} images
  (sandbox
   (fn [root]
     (let [a (str root "/ckd") b (str root "/fba")]
       (d/format! a :ckd "TEST01" 2)
       (d/format! b :fba "TEST01" 128)
       (is (= 1705472 (.length (io/file a))))
       (is (= 65536 (.length (io/file b))))
       (is (thrown? Exception (d/format! a :ckd "OTHER" 1)))
       (is (thrown? Exception (d/mount a :fba false)))
       (with-open [x (d/mount a :eckd true) y (d/mount b :fba true)]
         (is (= [0 1 2 3] (mapv :id (d/records x 0 0))))
         (is (= (take 10 (:data (last (d/records x 0 0)))) (take 10 (d/block y 1))))
         (d/record! x 1 14 1 [10 20] [0 255])
         (d/record! x 1 14 2 [] [4])
         (d/record! x 1 14 1 [8] [5 6 7])
         (is (= [4] (:data (last (d/records x 1 14)))))
         (is (thrown? Exception (d/record! x 1 14 0 [] [])))
         (is (thrown? Exception (d/record! x 1 14 3 [] (repeat 56832 0))))
         (is (thrown? Exception (d/block! y 127 [0])))
         (d/block! y 127 (repeat 512 254)))
       (with-open [x (d/mount a :ckd false) y (d/mount b :fba false)]
         (is (= {:id 1 :key [8] :data [5 6 7]} (second (d/records x 1 14))))
         (is (= (repeat 512 254) (d/block y 127))))
       (let [e (d/define-extent 30 1 15 :r)]
         (is (= [1 0 1] (d/locate-record e 1 0 1 :read)))
         (is (thrown? Exception (d/locate-record e 1 1 1 :read)))
         (is (thrown? Exception (d/locate-record e 1 0 1 :write))))))))


(deftest ^{:doc "Check CP account management and user sessions."} cp-users
  (sandbox
   (fn [root]
     (let [p (str root "/fba") oldvol (str root "/old")]
       (d/format! p :fba "FB0001" 128)
       (old/format! oldvol :mvs "MVS001" 2)
       (with-open [h (cp/open! root)]
         (is (thrown? Exception (cp/open! root)))
         (cp/register! h "PACK" :fba p)
         (cp/register! h "OLD" :jcl oldvol)
         (doseq [line ["CREATE USER A 64K 2M" "CREATE USER B 1M" "CHANGE USER B STORAGE 128K"
                       "ASSIGN DISK A 191 PACK 2 10 RW" "ASSIGN DISK A 193 OLD 0 1 RW"
                       "LINK DISK A 191 B 192 R"]]
           (is (= :ok (cp/admin! h line))))
         (is (thrown? Exception (cp/admin! h "ASSIGN DISK B 194 PACK 9 10 RW")))
         (is (thrown? Exception (cp/admin! h "ASSIGN DISK B 194 PACK 127 2 RW")))
         (let [a (accounts/login h "A") b (accounts/login h "B")]
           (is (= 131072 (:bytes (cp/command! h b "QUERY STORAGE"))))
           (is (thrown? Exception (cp/admin! h "DROP USER A")))
           (is (thrown? Exception (cp/command! h b "DROP USER A")))
           (is (thrown? Exception (cp/command! h a "DEFINE STORAGE 3M")))
           (cp/command! h a "DEFINE STORAGE 1M")
           (is (= 1048576 (:bytes (cp/command! h a "QUERY STORAGE"))))
           (cp/load! h a 128 (repeat 512 243))
           (is (= [0] (cp/peek-memory h b 128 1)))
           (cp/run! h a (p/parse-source "LHI 0,512\nLHI 1,128\nLHI 2,401\nLHI 3,9\nSVC 251"))
           (cp/run! h b (p/parse-source "LHI 0,512\nLHI 1,128\nLHI 2,402\nLHI 3,9\nSVC 250"))
           (is (= [243] (cp/peek-memory h b 128 1)))
           (is (thrown? Exception (cp/io! h b "192" :write-block 0 (repeat 512 0))))
           (is (thrown? Exception (cp/io! h a "191" :read-block 10)))
           (is (thrown? Exception (cp/io! h b "191" :read-block 1)))
           (is (= 2 (count (:results (cp/job! h a "193" :mvs (slurp "examples/mvs.jcl"))))))
           (is (thrown? Exception (cp/command! h a "SMSG B Hi")))
           (cp/command! h b "SET SMSG ON")
           (cp/command! h a "SMSG B Hello")
           (is (= "Hello" (:text (first (cp/command! h b "RECEIVE SMSG")))))
           (let [received (atom nil)]
             (cp/attach-display! h b (fn [msg] (reset! received msg) :ok))
           (cp/load! h a 256 (concat (.getBytes "MSG     B       Hello   " "Cp037") (repeat 8 255)))
           (cp/run! h a (p/parse-source "LHI 1,256\nSVC 202"))
           (is (= "Hello" (:text @received))))
           (cp/command! h b "LOGOFF")
           (is (thrown? Exception (cp/command! h b "QUERY DISK")))
           (is (thrown? Exception (cp/command! h a "MSG B Hi")))
           (cp/command! h a "NOTE B Post für dich")))
       (with-open [h (cp/open! root)]
         (let [b (accounts/login h "B")]
           (is (= "Post für dich" (:text (first (cp/command! h b "RECEIVE NOTE")))))
           (is (empty? (cp/command! h b "RECEIVE NOTE")))
           (is (= 243 (first (cp/io! h b "192" :read-block 9))))
           (cp/admin! h "DROP USER A")
           (is (empty? (cp/command! h b "QUERY DISK")))
           (is (= ["B" "EPROP" "MAIN" "OPERATOR" "SYSLOG"] (cp/admin! h "QUERY USERS")))
           (is (.exists (io/file p)))))))))
