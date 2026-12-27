;; Probe the actual AWT backend before starting any ESA3270 worker threads. See BUILD.md.
;; Run in a disposable JVM because an initialization error poisons Toolkit.
(import '[java.awt EventQueue GraphicsEnvironment Robot Toolkit])
(try
  (when (GraphicsEnvironment/isHeadless)
    (throw (IllegalStateException. "Java selected headless mode")))
  (Toolkit/getDefaultToolkit)
  (EventQueue/invokeAndWait (fn [] (GraphicsEnvironment/getLocalGraphicsEnvironment)))
  (.waitForIdle (Robot.))
  (println "Desktop probe passed for" (System/getProperty "java.home"))
  (System/exit 0)
  (catch Throwable problem
    (binding [*out* *err*]
      (println "Desktop unavailable for" (System/getProperty "java.home"))
      (doseq [cause (take-while some? (iterate ex-cause problem))]
        (println (.getName (class cause)) (ex-message cause)))
      (println "Select a desktop JDK 21 with JAVA_HOME, an active display and Robot access."))
    (System/exit 2)))
