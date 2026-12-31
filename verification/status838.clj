;; Render the real socket replies in an isolated guest. No existing disks are used.
(require '[esa390.terminal-focus-test :as tt] '[esa390.cp-test :as ct]
         '[esa390.controller3270 :as ctl] '[esa390.es9000 :as es]
         '[esa390.display :as d] '[clojure.java.io :as io])
(import '(java.awt.image BufferedImage) '(javax.imageio ImageIO))
(defn capture [c label]
  (let [screen ((:screen c)) img (BufferedImage. 926 582 BufferedImage/TYPE_INT_RGB)
        g (.createGraphics img)]
    (assert (string? (:status-clock screen)))
    (try (d/paint g screen) (finally (.dispose g)))
    (assert (ImageIO/write img "png" (io/file (str label "-Clock.png"))))
    (println label (:status-clock screen))))
(ct/sandbox
 (fn [root]
   (let [m (tt/boot! root)]
     (try
       (with-open [socket (ctl/local-connection! #(es/remote-session m "LOGIN" true))]
         (.setSoTimeout socket 60000)
         (let [c (tt/socket-terminal socket)
               wait-for (fn [s] (tt/poll-until! c #(tt/contains-screen? c s) s))
               key! (:key c) type! (:type c)
               cmd (fn [s] (type! s) (key! 10))
               ready (fn [] (wait-for "Enter Submit"))]
           (wait-for "UserID")
           (type! "MAIN") (key! 9) (cmd "temporarypass123")
           (wait-for "MAIN  CMS READY")
           (let [stamp (:status-clock ((:screen c)))]
             (tt/poll-until! c #(not= stamp (:status-clock ((:screen c)))) "Idle clock stopped"))
           (capture c "CMS")
           (cmd "ISPF") (wait-for "ISPF Primary") (capture c "ISPF") (key! 114) (ready)
           (cmd "XEDIT DEMO DATA A") (wait-for "Insert/Alt+O") (capture c "XEDIT") (key! 114) (ready)
           (cmd "FILELIST * * A") (wait-for "7=BACKWARD") (capture c "FILELIST")))
       (finally (es/stop! m))))))
(shutdown-agents)
(System/exit 0)
