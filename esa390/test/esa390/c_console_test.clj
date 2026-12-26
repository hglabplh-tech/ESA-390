;; c_console_test.clj — CMS console regression tests.
;; C90.md
(ns esa390.c-console-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.lab :as lab]
            [esa390.rexx.runtime :as rx]))


(deftest ^{:doc "Check live echo and 3270 repaint using real CMS files and binary decks."} console-output
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/state")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)
             issue #(cp/interactive! host tok %)
             check (fn [cmd rc]
                     (let [lines (atom [])
                           result (binding [rx/*io* {:echo #(swap! lines conj %)}] (issue cmd))
                           expected ["Hallo" (str "RC " rc)]]
                       (is (= rc (:rc result)) cmd)
                       (is (= expected (conj @lines (rx/summary result))) cmd)
                       (is (= expected (rx/program-lines result true)) cmd)
                       result))]
         (doseq [[end rc] [["return 0" 0] ["exit(0)" 0] ["return -1" -1]]]
           (issue (str "WRITE CHALLO C A int main(void){printf(\"%s\",\"Hallo\");" end ";}"))
           (issue "CC CHALLO A")
           (is (= "RC 0" (rx/summary (issue "ASSEMBLE CHALLO"))))
           (is (= "RC 0" (rx/summary (issue "LOAD CHALLO"))))
           (is (= rc (get-in (check "START" rc) [:gpr 15])))
           (doseq [cmd ["RUN CHALLO" "LOAD CHALLO (START" "CRUN CHALLO A"]]
             (check cmd rc)))
         (doseq [[end rc] [["return 0" 0] ["exit 0" 0] ["exit -1" -1]]]
           (issue (str "WRITE RCHALLO EXEC A /* REXX */\nsay 'Hallo'\n" end))
           (check "EXEC RCHALLO" rc)))))))
