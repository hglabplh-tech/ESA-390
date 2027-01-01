(ns cics.fct-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.cp-test :refer [sandbox]]
            [esa390.accounts :as a] [cics.session :as cs] [cics.region :as r]))

(deftest cross-partition-and-overflow
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (doseq [cmd ["INSTALL CMS MAIN AB" "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN" "INSTALL CICS VSE"]]
         (cp/admin! h cmd))
       (let [t (a/login h "MAIN") m (atom {:cp h :tok (a/login h "VSE") :uid "VSE" :system :vse :dir root})
             path (str root "/VSE-CICS.img")
             run #(cp/command! h t %)]
         (spit (str path ".tables.asm") (slurp "examples/fct841/VSE-CICS.img.tables.asm"))
         (cs/enter! m nil nil)
         (is (= "ICVA LAB1 OK" (cs/command! m "ICVA LAB1")))
         (doseq [[id file] [["FCT841 EXEC A" "CMS/FCT841.EXEC"] ["FCTREAD EXEC A" "CMS/FCTREAD.EXEC"]
                            ["FCTREAD JCL A" "VSE/FCTREAD.JCL"]]]
           (cp/write-member! h t id (slurp file)))
         (is (s/includes? (str (run "FCT841")) "000032ORDER"))
         (is (zero? (:rc (run "SUBMIT FCTREAD JCL A TO VSE"))))
         (let [text (str (run "RECEIVE VSE"))]
           (is (s/includes? text "32 000032ORDER"))
           (is (s/includes? text "ORDERS CREATED")))
         (let [region (get-in @m [:regions "VSE"])
               rows (atom (into {} (for [n (range 2 102)] [(str "S." (dec n)) (format "%04dDATA" n)])))
               call (fn [user file op]
                      (:rc (r/vsam-request region user (atom {}) rows
                             {:op op "FILENAME" file "STEM" "S." "RECORDS" "100" "CLOSE" true})))]
           (is (= 8 (call "MAIN" "DISABLED" "READ")))
           (is (= 8 (call "MAIN" "UNKNOWN" "READ")))
           (is (= 12 (call "TELLER" "ORDERS" "READ")))
           (is (= 12 (call "MAIN" "ORDERS" "DELETE")))
           (is (= 0 (call "MAIN" "CUSTOMER" "WRITE")))
           (is (= 100 (count (:file (r/snapshot region)))))
           (is (= 0 (:rc (r/run! region t "T001" "SAVE"))))
           (is (= 101 (count (:file (r/snapshot region)))))
           (is (= 14 (:rc (r/run! region t "T001" "SAVE"))))
           (let [restored (r/disk-region h path :vse)]
             (is (= 101 (count (:file (r/snapshot restored)))))
             (is (contains? (:file (r/snapshot restored)) "0101"))
             (is (= 0 (:rc (r/vsam-request restored "MAIN" (atom {}) rows
                             {:op "READ" "FILENAME" "ORDERS" "STEM" "X." "STARTKEY" "000032"}))))
             (is (= "000032ORDER" (s/trim (@rows "X.1"))))))
         (is (= "ICVP LAB1 OK" (cs/command! m "ICVP LAB1"))))))))
