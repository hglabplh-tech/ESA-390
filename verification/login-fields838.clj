;; LOGIN-838.md
(require '[esa390.login :as l] '[esa390.subsystem3270 :as t] '[clojure.java.io :as io])
(doseq [n ["VMLOGIN" "VMRETRO" "NEWYEAR" "XMASTREE"]]
 (let [source (slurp (io/resource (str "panels/" n ".PANEL")))
       p (l/session-panel source)
       screen (-> (t/write-stream (t/blank) (:stream p)) (t/type-text "DEV") t/tab (t/type-text "Secret123456"))
       result (t/panel-result p (:reply (t/press screen :enter)))]
   (assert (= source (slurp (str "CMS/panels/" n ".PANEL"))))
   (assert (= (:stream p) (:stream (l/panel source))))
   (assert (= (contains? #{"VMLOGIN" "VMRETRO"} n) (= (:stream p) (:stream (l/session-panel nil)))))
   (assert (= "DEV" (get-in result [:values :user])))
   (assert (= "Secret123456" (get-in result [:values :pass])))
   (assert (not (.contains (str (t/display screen)) "Secret")))
   (println n "OK")))
(shutdown-agents)
