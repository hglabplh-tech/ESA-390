;; PREFIX-833.md
;; MAINTENANCE.md
(ns prefix833
  (:require [esa390.accounts :as accounts] [clojure.test :refer :all] [esa390.cp :as cp] [esa390.classic :as d]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.rexx.runtime :as rx] [esa390.cms.script :as script]))
(require '[esa390.display :as display])
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (.mkdir (java.io.File. root "host-upload")) (spit (java.io.File. root "host-upload/test.txt") "test")
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 1024)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 122 RW")
         (doseq [line ["ASSIGN DISK MAIN 194 SCR 533 150 RW" "CREATE USER DEV 1M" "CREATE USER TEST 1M" "ASSIGN DISK MAIN 193 SCR 130 200 RW" "ASSIGN DISK DEV 191 SCR 332 200 RW" "LINK DISK MAIN 193 DEV 195 R" "GRANT DEV QUERY NAMES"]] (cp/admin! h line))
         (let [token (accounts/login h "MAIN") cmd #(cp/command! h token %)
               play (fn [name steps]
                      (let [pending (atom steps) screens (atom [])]
                        (binding [rx/*io* {:panel-driver
                                           (fn [screen term _]
                                             (let [snap (fn [name] (let [img (java.awt.image.BufferedImage. 926 582 1) g (.createGraphics img)]
                                              (display/paint g (screen)) (.dispose g)
                                              (javax.imageio.ImageIO/write img "png" (java.io.File. (str "checks838/" name ".png")))))]
                                               (case (first @pending)
                                                 :mark (do (term :tab) (term :tab) (term :text "K") (snap "CMSGUI-194-K"))
                                                 :select (do (term :text "S") (snap "CMSGUI-MSG-Pick"))
                                                 :compose (do (snap "CMSGUI-MSG-Ready") (term :text "Hello from CMSGUI"))
                                                 :done (snap "CMSGUI-194-FM-K")
                                                 nil))
                                             (swap! screens conj (t/display (screen)))
                                             (println :cursor (:cursor (screen)) (nth (t/display (screen)) 20))
                                             (let [k (first @pending)]
                                               (assert k)
                                               (swap! pending next)
                                               (cond (#{:mark :select :compose} k) (term :press :enter) (= k :done) (term :press :pf3)
 (= k :send) (do (term :tab) (term :tab) (term :tab) (term :text "Hello from CMSGUI") (term :press :pf2))
 (= k :recipient) (do (term :tab) (term :tab) (term :text "DEV") (term :press :enter))
 (= k :busy) (do (term :tab) (term :text "A") (term :press :enter))
 (= k :mark) (do (term :tab) (term :text "K") (term :press :enter)) (= k :confirm) (do (term :tab) (term :text "YES") (term :press :pf10)) (vector? k) (do (term :tab) (term :text (first k)) (term :tab)
                                                                     (term :text (second k)) (term :press :enter))
                                                     (string? k) (do (term :tab) (term :text k) (term :press :enter))
                                                     :else (term :press k))))}]
                          (let [result (cmd (str "EXEC " name))]
                            (prn (select-keys (:variables result) ["PERSONS.0" "PERSONS.1" "PERSONS.2" "PERSONS.3" "SAVEDRC" "LINE" "OUT.1"]))
                            (assert (= 0 (:rc result)) (str result))
                            (assert (empty? @pending))
                            [@screens (:output result)]))))]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (cmd "CMSFORMAT 194")
           (cmd "CMSFORMAT 193") (cmd "ACCESS 193 C")
           (doseq [[name ft mode] [["CMSGUI" "PANEL" "A"] ["CMSGUI" "EXEC" "A"] ["PERSONS" "DATA" "C"]]]
             (cp/write-member! h token (str name " " ft " " mode) (slurp (str (if (= name "PERSONS") "checks838/" "CMS/") name "." ft))))
           (let [dev (accounts/login h "DEV") other (accounts/login h "TEST")
                 run #(println (select-keys (cp/command! h % "EXEC PERSONS") [:rc :output]))]
             (cp/command! h dev "CMSFORMAT 191") (cp/command! h dev "ACCESS 191 A")
             (cp/command! h other "CP DISCONNECT")
             (cp/attach-display! h dev (fn [m] (prn :received (:text m)) (assert (= "Hello from CMSGUI" (:text m))) :ok))
             (let [[screens _] (play "CMSGUI" ["Q GRANTS DEV" :pf3])] (assert (some #(clojure.string/includes? % "GRANT QUERY NAMES") (last screens)) (str (last screens))))
             (play "CMSGUI" [:pf2 :enter :select :compose :pf3]) (prn (:msg (get @(:live h) dev)))
             (play "CMSGUI" [:pf12 :pf11 :enter :busy :pf3])
             (prn (cmd "QUERY ACCESSED"))
             (let [[s o] (play "CMSGUI" [:pf11 :mark :done])]
               (prn (cmd "QUERY ACCESSED"))
               (assert (re-find #"K1 +194" (cmd "QUERY ACCESSED")))
               (doseq [r (last s)] (println r)))))))))
(shutdown-agents)
