;; Exercise the offline editor with a real display. See CLI.md.
(require '[esa390.admin.cli :as cli])
(import '(javax.swing SwingUtilities JTextArea JButton))
(let [session (future (cli/command ["GUI"]))
      frame (some (fn [_] (Thread/sleep 100)
                    (first (filter #(.isShowing %) (java.awt.Frame/getFrames)))) (range 100))]
  (assert frame)
  (try
    (let [controls (tree-seq #(instance? java.awt.Container %) #(.getComponents %) frame)
          run (first (filter #(and (instance? JButton %) (= "Run" (.getText %))) controls))
          out (first (filter #(and (instance? JTextArea %) (not (.isEditable %))) controls))]
      (SwingUtilities/invokeAndWait #(.doClick run))
      (assert (some (fn [_] (Thread/sleep 100)
                      (let [v (promise)]
                        (SwingUtilities/invokeAndWait #(deliver v (.getText out)))
                        (re-find #"(?s)0\.82\.5.*HOST STATE_DIR.*2 commands completed" @v))) (range 100))))
    (finally (SwingUtilities/invokeAndWait #(.dispose frame))))
  (assert (= "Editor closed" (deref session 5000 nil)))
  (println "GUI RELEASE and HELP passed"))
(shutdown-agents)
