(ns esa390.tdisk-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.accounts :as a] [esa390.cp-test :refer [sandbox]]))

(deftest temporary-vsam
  (sandbox (fn [root]
    (with-open [h (cp/open! root)]
      (cp/admin! h "INSTALL CMS MAIN AB")
      (let [t (a/login h "MAIN") c #(cp/command! h t %)
            disk #(get-in @(:live h) [t :tdisks "291" :volume :path])]
        (is (thrown? Exception (c "CP DEFINE T3390 191 1")))
        (is (thrown? Exception (c "CP DETACH 191")))
        (c "CP DEFINE T3390 AS 291 CYL 4")
        (is (re-find #"TMP291" (str (c "CP QUERY TDISK"))))
        (is (nil? (get-in @(:state h) [:users "MAIN" :disks "291"])))
        (is (thrown? Exception (c "CP DEFINE T3390 291 1")))
        (c "VSAM 291 DEFINE CLUSTER (NAME(LAB.TEST) INDEXED KEYS(4 0) RECORDSIZE(8 40))")
        (cp/write-member! h t "VCRUD EXEC A" (slurp "CMS/VCRUD.EXEC"))
        (let [r (c "VCRUD")]
          (is (= 0 (:rc r)))
          (is (re-find #"0001SECOND" (str (:output r)))))
        (is (re-find #"LAB.TEST" (str (c "VSAM 291 LISTCAT"))))
        (let [f (java.io.File. (str (disk)))]
          (is (.exists f))
          (c "CP DETACH 291")
          (is (not (.exists f))))
        (c "CP DEFINE T3390 291 1")
        (let [f (java.io.File. (str (disk)))]
          (is (.exists f))
          (c "CP LOGOFF")
          (is (not (.exists f)))))))))
