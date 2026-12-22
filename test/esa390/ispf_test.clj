;; ispf_test.clj — MVS guest integration through real services and a simulated keyboard.
;; MVS/SESSION.md
(ns esa390.ispf-test
  (:require [clojure.test :refer :all] [esa390.accounts :as accounts] [esa390.cp :as cp]
            [esa390.assets :as assets] [esa390.mvs.supervisor :as sup] [esa390.mvs.storage :as mem]
            [esa390.es9000 :as es] [esa390.rexx.runtime :as rx] [esa390.subsystem3270 :as t]
            [esa390.cp-test :refer [sandbox]]))


(deftest ^{:doc "Check dispatch under the tested MVS processor configurations."} dispatch
  (doseq [n [1 2]]
    (let [r (sup/execute (assets/text "MVS/SHARED.ASSEMBLE") 1048576 println (constantly false) {:cpus n})]
      (is (= 2 (:rc r)))
      (is (= 1 (:frames r)))
      (is (= n (:peak-cpus r)))))
  (let [v (mem/load-image 1048576 [1 2 3]) updated (assoc v 4097 123)]
    (is (= 0 (nth v 4097)))
    (is (= 123 (nth updated 4097)))
    (is (= 2 (.resident updated)))
    (is (= {16 48} (mem/release (sorted-map 16 16 48 16) 32 16)))))


(deftest ^{:doc "Exercise ISPF commands in a signed-in TSO session."} user-session
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (accounts/login h "MAIN")
             _ (cp/command! h main "MSG OPERATOR CREATE USER MVSG 1M")
             _ (cp/command! h main "MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN")
             owner (accounts/login h "MVSG")
             _ (cp/command! h owner "IPL 250")
             pw (char-array "Temporary12345")
             _ (cp/tso! h "MVSG" :init owner "ADMIN" pw)
             m (atom {:cp h :phase :running}) run #(es/issue! m % (fn [f] (f pw)))
             replies (atom ["3.4" :pf3 :pf3 "Harry"])
             seen (atom [])
             driver (fn [view send _]
                      (swap! seen conj (str (t/display (view))))
                      (let [answer (first @replies)]
                        (swap! replies next)
                        (if (string? answer) (do (send :text answer) (send :press :enter))
                          (send :press (or answer :clear)))))]
         (run "TSO MVSG ADMIN")
         (binding [rx/*io* {:panel-driver (fn [view send _]
                                            (is (= 5 (count (:graphics (view)))))
                                            (send :press :pf3))}]
           (is (.contains (run "EXEC GRAPH") "PF3")))
         (let [batch (cp/command! h owner "SPAWN PTHREAD 2")]
           (is (= 2 (count (set (map :id batch)))))
           (doseq [{:keys [id]} batch]
             (loop [left 250]
               (let [job (cp/command! h owner (str "D JOB " id))]
                 (if (and (:active job) (pos? left))
                   (do (Thread/sleep 20) (recur (dec left)))
                   (is (= [0 1 3] ((juxt :rc :pthreads :tasks) job))))))))
         (is (.contains (run "PANELC HELLO AS COMPILE") "COMPILE.STREAM RC=0"))
         (is (.startsWith (run "TYPE COMPILE.STREAM") "ESA3270 1"))
         (is (.contains (run "PANELD COMPILE AS BACK") "BACK.PANEL RC=0"))
         (is (thrown? Exception (run "PANELD COMPILE AS BACK")))
         (run "ALLOC SHOW.EXEC V 132")
         (run "WRITE SHOW.EXEC /* REXX */")
         (run "APPEND SHOW.EXEC ADDRESS ISPEXEC 'DISPLAY PANEL(COMPILE)'")
         (run "APPEND SHOW.EXEC SAY NAME")
         (run "APPEND SHOW.EXEC EXIT RC")
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :text "Compiled") (send :press :enter))}]
           (is (.contains (run "EXEC SHOW") "Compiled")))
         (run "ALLOC BAD.PANEL V 132")
         (run "WRITE BAD.PANEL BAD SYNTAX")
         (let [old (run "TYPE COMPILE.STREAM")]
           (is (thrown? Exception (run "PANELC BAD AS COMPILE")))
           (is (= old (run "TYPE COMPILE.STREAM"))))
         (run "ALLOC TEST.DATA") (run "WRITE TEST.DATA Hi there")
         (run "APPEND TEST.DATA Line 2")
         (is (.contains (run "BROWSE TEST.DATA") "Hi there\nLine 2"))
         (run "VSAM DEFINE SALES")
         (run "VSAM PUT SALES 0001Hello")
         (is (.contains (run "VSAM GET SALES 0001") "0001Hello"))
         (run "SPOOL PUN TO ADMIN")
         (run "PUNCH CARD1|CARD2")
         (is (.contains (run "READ RDR") "CARD2"))
         (binding [rx/*io* {:panel-driver driver}]
           (run "ISPF")
           (is (.contains (first @seen) "Primary Option Menu"))
           (is (.contains (second @seen) "TEST.DATA"))
           (let [r (run "EXEC HELLO")]
             (is (.contains r "Hello Harry"))
             (is (.contains r "MVSG"))))
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :text "Saved text") (send :press :pf12))}]
           (run "EDIT NEW.DATA")
           (is (.contains (run "BROWSE NEW.DATA") "Saved text")))
         (binding [rx/*io* {:panel-driver (fn [_ send _] (send :press :pf3))}]
           (is (.contains (run "ASM PANELDEMO") ":rc 0")))
         (run "ADDUSER DEV")
         (run "LOGOFF")
         (run "TSO MVSG DEV")
         (is (not (.contains (run "LISTDS") "TEST.DATA")))
         (is (thrown? Exception (run "BROWSE TEST.DATA"))))))))
