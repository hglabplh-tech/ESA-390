;; LOGIN-838.md
(require '[esa390.login :as l] '[esa390.display :as d] '[esa390.subsystem3270 :as t] '[clojure.java.io :as io])
(import '(java.awt.image BufferedImage) '(javax.imageio ImageIO))
(let [snapshot (java.time.Clock/fixed (java.time.Instant/now) (java.time.ZoneId/systemDefault)) folder (io/file "CMS/panels")]
  (doseq [n ["VMLOGIN" "VMRETRO" "NEWYEAR" "XMASTREE"]]
    (let [source (slurp (io/file folder (str n ".PANEL")))
          panel (l/panel source)
          screen (t/write-stream (t/blank) (:stream panel))
          img (BufferedImage. 926 582 BufferedImage/TYPE_INT_RGB)
          g (.createGraphics img)]
      (when (contains? #{"VMLOGIN" "VMRETRO"} n) (assert (= (:stream panel) (:stream (l/session-panel nil)))))
      (assert (= (:cursor screen) (get-in panel [:inputs :user])))
      (assert (= ["VM/ESA Educational System" "Thanks to Mr. Roehr and Mr.Toll (ADV - Akademie fuer DV Boeblingen)"]
                 (mapv clojure.string/trim (update (vec (take 2 (t/display screen))) 0 subs 0 58))))
      (try (d/paint g (t/host-clock screen snapshot)) (finally (.dispose g)))
      (assert (ImageIO/write img "png" (io/file folder (str n ".png"))))
      (println n (:inputs panel)))))
(shutdown-agents)
