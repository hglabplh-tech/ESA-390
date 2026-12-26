;; dasd_test.clj — Regression tests for dasd.
;; MAINTENANCE.md
(ns esa390.dasd-test
  (:require [clojure.test :refer :all] [esa390.dasd :as d] [esa390.jcl :as j]
            [esa390.parser :as p] [esa390.vse :as vse])
  (:import [java.nio.file Files]))


(defn ^{:static true :edit "2026-12-20"} images
  "Prepares temporary disk images."
  [f]
  (let [dir (Files/createTempDirectory "esatest" (make-array java.nio.file.attribute.FileAttribute 0))
        m (str (.resolve dir "m.img")) v (str (.resolve dir "v.img"))]
    (try (d/format! m :mvs "MVS001" 2) (d/format! v :vse "VSE001" 2)
         (f m v)
         (finally (doseq [x [m v (str dir)]] (Files/deleteIfExists (.toPath (java.io.File. x))))))))


(deftest ^{:doc "Verify disk geometry and physical addressing."} geometry
  (images
   (fn [m v]
     (is (thrown? java.nio.file.FileAlreadyExistsException (d/format! m :vse "OTHER" 1)))
     (with-open [a (d/mount m)]
       (is (thrown? Exception (d/mount m)))
       (is (= :mvs (:system (d/label a))))
       (is (= 1 (:track (d/create! a "A.DATA" {:tracks 2 :lrecl 80}))))
       (is (thrown? Exception (d/create! a "A.DATA" {})))
       (is (thrown? Exception (d/create! a "B" {:track 2})))
       (is (thrown? Exception (d/create! a "B" {:track 29 :tracks 2})))
       (is (thrown? Exception (d/create! a "B" {:track 0})))
       (d/write-lines! a "A.DATA" (map str (range 820)))
       (is (= "819" (last (d/lines a "A.DATA"))))
       (is (thrown? Exception (d/store! a "A.DATA" [(byte-array 79)] false)))
       (is (thrown? Exception (d/store! a "A.DATA" (repeat 820 (byte-array 80)) true)))
       (is (= 820 (:count (d/info a "A.DATA")))))
     (with-open [a (d/mount m)]
       (is (= "819" (last (d/lines a "A.DATA"))))
       (d/delete! a "A.DATA")
       (is (empty? (d/directory a)))
       (is (= 1 (:track (d/create! a "B" {}))))))))


(deftest ^{:doc "Run jobs against temporary volume images."} jobs
  (images
   (fn [m v]
     (with-open [a (d/mount m) b (d/mount v)]
       (let [me {:system :mvs :volumes {"MVS001" a}}
             ve {:system :vse :volumes {"VSE001" b}}
             ir (p/parse-source (slurp "examples/record.asm"))
             opts {:cpu {:memory (vec (repeat 512 0))}
                   :services {240 (vse/record-service :read "INFILE")
                              241 (vse/record-service :append "OUTFILE")}}
             asm (j/vse-program ir opts)]
         (is (= [0 0] (mapv :rc (:results (j/run! me (slurp "examples/mvs.jcl"))))))
         (is (= ["Hello from MVS" "Grüße aus Horb"] (d/lines a "DEMO.INPUT")))
         (is (thrown? Exception (j/run! me (slurp "examples/mvs.jcl"))))
         (is (thrown? Exception (j/run! me "//BAD JOB\n//S EXEC PGM=IEBGENER\n//SYSUT2 DD DSN=BAD,DISP=(NEW,CATLG,DELETE)")))
         (is (= ["DEMO.INPUT"] (mapv :name (d/directory a))))
         (d/create! b "DEMO.INPUT" {:track 2})
         (d/copy! a "DEMO.INPUT" b "DEMO.INPUT")
         (is (= 2 (count (get-in (j/run! ve (slurp "examples/vse.jcl")) [:results 1 :spool]))))
         (is (= (d/lines a "DEMO.INPUT") (d/lines b "DEMO.OUTPUT")))
         (is (thrown? Exception (j/run! ve "// JOB FAIL\n// DLBL AA,'AA'\n// EXTENT SYS001,VSE001,1,0,3,1\n// EXEC VMALLOC\n/&")))
         (is (= :eoj (get-in (j/run! (assoc ve :programs {"ASMCOPY" asm}) (slurp "examples/record.jcl"))
                              [:results 0 :cpu :termination])))
         (is (= ["Hello from MVS"] (d/lines b "DEMO.ASM")))
         (is (thrown? Exception (vse/run (p/parse-source "SVC 99") {} {})))
         (is (thrown? Exception (j/run! (assoc me :system :vse)
                             "// JOB WRONG\n// DLBL A,'ABC'\n// EXTENT SYS001,MVS001,1,0,4,1\n// EXEC VMALLOC\n/&")))))
     (with-open [b (d/mount v)]
       (is (= ["Hello from MVS"] (d/lines b "DEMO.ASM")))))))

(require '[esa390.vsam :as vs])


(deftest ^{:doc "Process a VSAM dataset through a guest job."} vsam-job
  (images
   (fn [m v]
     (with-open [a (d/mount m) b (d/mount v)]
       (let [env {:system :mvs :volumes {"MVS001" a}
                  :programs {"CLIENTS" (vs/program (slurp "examples/vsam.asm") {1 "CLIENTS"})}}
             job (clojure.string/replace (slurp "examples/vsam.jcl") "VSAM01" "MVS001")]
         (is (= [0 0] (mapv :rc (:results (j/run! env job)))))
         (is (= 5 (count (vs/listcat a))))
         (is (thrown? esa390.dasd.Vsam$Feedback (vs/delete! a "DEMO.CAT")))
         (j/run! env "//LOAD JOB A\n//LOAD EXEC PGM=IDCAMS\n//INPUT DD *\n0003THREE\n0002TWO\n/*\n//OUTPUT DD DSN=DEMO.CLIENTS,DISP=OLD\n//SYSIN DD *\n REPRO INFILE(INPUT) OUTFILE(OUTPUT)\n/*")
         (is (= [0 0] (mapv :rc (:results (j/run! {:system :vse :volumes {"VSE001" b}
                     :programs {"ORDER" (vs/program (slurp "examples/order.asm") {1 "ORDERS"})}}
                     (slurp "examples/vsam.vse"))))))
         (with-open [h (vs/open b "DOS.ORDERS")]
           (is (= "ORDER007" (vs/text (vs/fetch h 7))))
           (vs/put! h 9 "TEST") (vs/update! h 9 "UPDATED")
           (is (= "UPDATED" (vs/text (vs/fetch h 9)))))
         (with-open [h (vs/open a "DEMO.LOG")]
           (is (= 0 (:address (vs/put! h 0 "FIRST"))))
           (is (= 5 (:address (vs/put! h 0 "SECOND"))))
           (is (thrown? esa390.dasd.Vsam$Feedback (vs/update! h 5 "BAD"))))
         (with-open [h (vs/open a "DEMO.PAGES")]
           (vs/put! h 4096 (repeat 4096 255))
           (is (= 255 (last (:data (vs/fetch h 4096)))))
           (is (thrown? esa390.dasd.Vsam$Feedback (vs/fetch h 1))))
         (with-open [h (vs/open a "DEMO.SLOTS")]
           (is (thrown? esa390.dasd.Vsam$Feedback (vs/put! h 0 (repeat 80 0))))
           (vs/put! h 41 (repeat 80 1))
           (is (= 41 (:address (vs/next! h))))
           (vs/erase! h 41) (is (empty? (vs/scan h))))))
     (with-open [a (d/mount m) h (vs/open a "DEMO.CLIENTS")]
       (is (= "0001HARRY GLAB" (.trim (vs/text (vs/fetch h "0001")))))
       (is (thrown? esa390.dasd.Vsam$Feedback (vs/put! h 0 (:data (vs/fetch h "0001")))))
       (vs/point! h "0002")
       (is (= ["0002TWO" "0003THREE"] (repeatedly 2 #(.trim (vs/text (vs/next! h))))))
       (is (thrown? esa390.dasd.Vsam$Feedback (vs/next! h)))
       (vs/erase! h "0002")
       (is (thrown? esa390.dasd.Vsam$Feedback (vs/fetch h "0002")))))))
