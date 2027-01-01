(ns cics.preparation-test
  (:require [clojure.test :refer :all] [esa390.batch-languages-test :as jobs]
            [esa390.jcl :as jcl] [clojure.string :as s] [cics.preparation :as prep]))

(deftest invalid-preparation
  (let [job (slurp "labs/842/MVS/PRECM.JCL")]
    (doseq [[from to] [["HOST(C)" "HOST(PLI)"] ["DFHEDP1$" "DFHECP1$"]
                       ["DSN=&&OBJ,DISP=(OLD" "DSN=&&BAD,DISP=(OLD"]
                       ["&&OBJ" "&&DBRM"] ["PGM=IEWL" "PGM=GO"] ["MEMBER(PREC)" "MEMBER(BAD)"]]]
      (is (thrown? Exception
            (prep/driver (:steps (jcl/parse :mvs (s/replace job from to))) 1048576 nil true))))))

(deftest translate-without-sql
  (doseq [l ["C" "B" "P" "F"]]
    (let [r (jobs/mvs (slurp (str "labs/842/MVS/TX" l "M.JCL")))]
      (is (= 0 (:rc r)) (str r)))))
