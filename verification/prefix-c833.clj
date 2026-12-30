;; See LIST-GUEST.md for the CMS list API and supported languages.
(ns prefix-c833
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.lab :as lab] [esa390.classic :as d] [esa390.accounts :as a]
            [esa390.cp-test :refer [sandbox]] [esa390.rexx.runtime :as rx]
            [esa390.subsystem3270 :as t]))


  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 1024)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 1020 RW")
         (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
               play (fn [steps execute]
                      (let [pending (atom steps)]
                        (binding [rx/*io* {:panel-driver
                                           (fn [screen term _]
                                             (let [key (first @pending)]
                                               (assert key)
                                               (when (= key :enter) (term :text "show Demo"))
                                               (swap! pending next)
                                               (term :press key)))}]
                          (let [result (execute)]
                            (assert (empty? @pending))
                            result))))]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (doseq [[name ft] [["PFXFILES" "PANEL"] ["PFXC" "C"]]]
             (cmd (str "WRITE " name " " ft " A " (slurp (str "CMS/" name "." ft)))))
           (cmd "WRITE DEMO1 DATA A Hello")
           (cmd "CC PFXC A")
           (doseq [[key expected] [[:enter ["ENTER" "SHOW DEMO1 DATA A Demo"]] [:pf3 ["PF3"]]]]
             (let [r (play [key] #(cmd "CRUN PFXC A"))]
               (println key (:rc r) (:response r))
               (assert (= 0 (:rc r)))
               (assert (= expected (mapv s/trim (:response r)))))))))))
(shutdown-agents)
