;; preview.clj — Beispiel für preview.
;; MAINTENANCE.md
(require '[esa390.terminal :as t] '[esa390.display :as display] '[clojure.string :as s])
(import '[java.awt.image BufferedImage] '[javax.imageio ImageIO])
(let [image (BufferedImage. 926 582 BufferedImage/TYPE_INT_RGB)
      g (.createGraphics image)
      log (s/split-lines (slurp "native/IPL.txt"))
      lines (concat ["VM/370     IPL 0249                                  OPERATOR     0010" ""]
                    (take 4 log) [""] (take 11 (drop-while #(not (s/includes? % " COLD")) log))
                    [""] (take 2 (drop-while #(not (s/includes? % "QUERY USERS")) log))
                    ["" "                                                          RUNNING"])
      stream (concat [245 194] (mapcat (fn [[row text]]
                         (concat [17] (t/address (* row 80)) [29 (if (zero? row) 248 240)]
                                 (t/ebcdic (apply str (take 79 text)))))
                             (map-indexed vector lines)) [17] (t/address 1841) [19])]
  (display/paint g (t/write-stream (t/blank) stream))
  (.dispose g)
  (ImageIO/write image "png" (java.io.File. "3270-IPL.png")))
