;; console_preview.clj — Beispiel für console preview.
;; MAINTENANCE.md
(require '[esa390.es9000 :as es] '[esa390.display :as display] '[esa390.cp :as cp])
(import '[javax.swing SwingUtilities] '[java.awt.image BufferedImage] '[javax.imageio ImageIO])


(defn ^{:static true :edit "2026-12-20"} save-screen
  "Speichert die gezeichnete Oberfläche als Bild."
  [w h paint file]
  (let [img (BufferedImage. w h BufferedImage/TYPE_INT_RGB) g (.createGraphics img)]
    (try (paint g) (finally (.dispose g)))
    (ImageIO/write img "png" (java.io.File. file))))


(defn ^{:static true :edit "2026-12-20"} layout!
  "Berechnet die Komponentenpositionen vor dem Zeichnen."
  [c]
  (when (instance? java.awt.Container c) (.doLayout c) (doseq [x (.getComponents c)] (layout! x))))
(let [m (es/machine (str (java.nio.file.Files/createTempDirectory "esgui" (make-array java.nio.file.attribute.FileAttribute 0))))]
  (try
    (SwingUtilities/invokeAndWait
     (fn []
       (let [{:keys [body input]} (es/console-panel m nil)]
         (.setSize body 980 640) (layout! body)
         (doseq [line ["POWER ON" "IPL 249" "STATUS"]]
           (.setText input line) (.postActionEvent input))
         (layout! body)
         (save-screen 980 640 #(.printAll body %) "native/Console.png"))))
    (assert (= :running (:phase @m)))
    (let [pw (.toCharArray (str (java.util.UUID/randomUUID))) h (:cp @m)]
      (cp/password! h "MAIN" pw)
      (let [tok (cp/logon! h "MAIN" pw) task (cp/launch! h tok (slurp "examples/panel.asm"))]
        (loop [left 100] (when (and (pos? left) (not= 89 (:cursor (cp/screen h tok)))) (Thread/sleep 20) (recur (dec left))))
        (cp/terminal! h tok :text "HARRY") (cp/terminal! h tok :press :enter)
        (loop [left 100] (when (and (pos? left) (:locked? (cp/screen h tok))) (Thread/sleep 20) (recur (dec left))))
        (save-screen 926 582 #(display/paint % (cp/screen h tok)) "native/Panel.png")
        (cp/terminal! h tok :press :pf3)
        (prn (.get task 5 java.util.concurrent.TimeUnit/SECONDS))))
    (finally (es/stop! m))))
