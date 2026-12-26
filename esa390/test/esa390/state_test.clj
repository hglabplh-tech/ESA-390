;; state_test.clj — Cold Boot and Portable State Regression.
;; STATE.md
(ns esa390.state-test
  (:require [clojure.test :refer :all] [esa390.cp-test :refer [sandbox]]
            [esa390.accounts :as accounts] [esa390.cp :as cp] [esa390.state :as store]
            [cics.region :as r] [esa390.lab :as lab] [clojure.java.io :as io]))


(deftest ^{:doc "Restart the system from persisted state."} cold-boot
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/data")) dest (str root "/moved")
           saved (with-open [h (cp/open! dir)]
                   (reset! (:archive (:runtime h)) true)
                   (let [tok (accounts/login h "MAIN") reg (r/disk-region h (str dir "/cics.img"))
                         rt (:runtime h) n (.get (:counter rt))]
                     (cp/command! h tok "WRITE MINE DATA A hello")
                     (store/tick! rt :running)
                     (is (> @(:saved rt) n))
                     (is (= 0 (:rc (r/run! reg tok "T001" "SAVE"))))
                     (r/snapshot reg)))]
       (is (.isFile (io/file dir "shutdown.zip")))
       (is (.renameTo (io/file dir) (io/file dest)))
       (with-open [h (cp/open! dest)]
         (let [tok (cp/logon! h "MAIN" (char-array "Temporary test fixture"))
               actual (r/snapshot (r/disk-region h (str dest "/cics.img")))
               resource-keys [:file :cwa :ts :td :journal]]
           (is (= "hello" (cp/command! h tok "TYPE MINE DATA A")))
           (is (= (select-keys saved resource-keys) (select-keys actual resource-keys)))
           (is (empty? (:locks actual)))
           (is (empty? (:tasks actual)))))))))
