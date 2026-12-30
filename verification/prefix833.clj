;; PREFIX-833.md
;; MAINTENANCE.md
(ns prefix833
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.rexx.runtime :as rx] [esa390.cms.script :as script]))
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 128)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "CREATE USER USER 64K")
         (cp/admin! h "ASSIGN DISK USER 191 SCR 2 122 RW")
         (let [token (accounts/login h "USER") cmd #(cp/command! h token %)
               play (fn [name steps]
                      (let [pending (atom steps) screens (atom [])]
                        (binding [rx/*io* {:panel-driver
                                           (fn [screen term _]
                                             (swap! screens conj (t/display (screen)))
                                             (let [k (first @pending)]
                                               (assert k)
                                               (swap! pending next)
                                               (cond (vector? k) (do (term :text (first k)) (term :tab)
                                                                     (term :text (second k)) (term :press :enter))
                                                     (string? k) (do (term :text k) (term :press :enter))
                                                     :else (term :press k))))}]
                          (let [result (cmd (str "EXEC " name))]
                            (assert (= 0 (:rc result)) (str result))
                            (assert (empty? @pending))
                            [@screens (:output result)]))))]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (doseq [[name ft] [["PFXFILES" "PANEL"] ["PFXFILES" "EXEC"] ["PFXDYN" "EXEC"]]]
             (cmd (str "WRITE " name " " ft " A " (slurp (str "CMS/" name "." ft)))))
           (cmd "WRITE DEMO1 DATA A Hello")
           (cmd "WRITE DEMO2 DATA A World")
           ;; The rendered ID is clipped. Operand expansion must use the full stem.
           (cmd (str "WRITE CLIPPED EXEC A /* REXX */\n"
                     "item.0=1\nitem.1.id='LONGVALUE'\nitem.1.k='ABC'\n"
                     "call ListInit 'Thin',5,9\ncall ListPrefix 7,'K ID'\n"
                     "call ListColumn 'ID',11,2\ncall ListColumn 'K',15,3\n"
                     "call ListDisplay 'ITEM.'\nsay listcmd.1\nexit 0"))
           (doseq [[name steps expected]
                   [["PFXFILES" ["type"] ["Hello" "TYPE DEMO1 DATA A RC 0"]]
                    ["PFXFILES" [["SHOW ONE" "TYPE"]] ["SHOW DEMO1 DATA A ONE" "World" "TYPE DEMO2 DATA A RC 0"]]
                    ["PFXFILES" ["TYPE EXTRA"] ["TYPE takes no options"]]
                    ["PFXFILES" ["DELETE"] ["Rejected DELETE"]]
                    ["PFXFILES" [:pf3] []]
                    ["PFXFILES" [:enter] ["Selected DEMO1 DATA A"]]
                    ["PFXDYN" [:pf8 "SHOW EXTRA"] ["SHOW DEMO16 DATA A EXTRA"]]
                    ["PFXDYN" [:pf8 :pf7 "SHOW"] ["SHOW DEMO1 DATA A"]]
                    ["CLIPPED" ["go AbCd"] ["GO ABC LONGVALUE AbCd"]]
                    ["PFXDYN" [:pf3] []]]]
             (let [out (second (play name steps))]
               (println name steps out)
               (assert (= expected out)))))))))
;; Test rejected input before a terminal is required.
(doseq [[width columns operands message]
        [[0 [] [] "outside"] [76 [] [] "outside"]
         [8 [["FN" 11 8]] ["FN"] "overlaps"]
         [8 [["FN" 12 8]] ["NOPE"] "Unknown prefix"]]]
  (let [ctx {:rexx-list (atom {:columns columns :start 4 :top 1 :focus 1 :size 4 :total 0})}
        error (try
                (esa390.rexx.lists/invoke ctx "LISTPREFIX" [(str width) (clojure.string/join " " operands)])
                (#'esa390.rexx.lists/draw @(:rexx-list ctx) {} "ITEM.")
                nil
                (catch Exception e (.getMessage e)))]
    (println width error)
    (assert (and error (.contains error message)))))
(shutdown-agents)
