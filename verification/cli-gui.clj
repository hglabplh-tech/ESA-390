;; Exercise the offline editor with a real display. See CLI.md.
(require '[esa390.admin.cli :as cli])
(import '(javax.swing SwingUtilities JTextArea JButton))
(let [release (second (re-find #"(?:defproject)\s+esa390\s+\x22([^\x22]+)" (slurp "project.clj")))
      session (future (cli/command ["GUI"]))
      ;; Take the component snapshot on the EDT after the application frame
      ;; is visible. A Swing splash or shared owner frame has no CLI buttons.
      [frame controls]
      (some (fn [_]
              (Thread/sleep 100)
              (let [ready (promise)]
                (SwingUtilities/invokeAndWait
                 (fn []
                   (deliver ready
                     (some (fn [f]
                             (when (and (.isShowing f) (= "ESA390 offline administration" (.getTitle f)))
                               (let [items (vec (tree-seq #(instance? java.awt.Container %) #(.getComponents %) f))]
                                 (when (some #(and (instance? JButton %) (= "Clear" (.getText %))) items)
                                   [f items]))))
                           (java.awt.Frame/getFrames)))))
                @ready)) (range 100))]
  (assert frame)
  (try
    (let [
          run (first (filter #(and (instance? JButton %) (= "Run" (.getText %))) controls))
          out (first (filter #(and (instance? JTextArea %) (not (.isEditable %))) controls))]
      (SwingUtilities/invokeAndWait
       (fn []
         (let [button (fn [n] (first (filter #(and (instance? JButton %) (= n (.getText %))) controls)))
               menu (first (filter #(instance? javax.swing.JComboBox %) controls))
               path (first (filter #(and (instance? javax.swing.JTextField %) (= 36 (.getColumns %))) controls))
               input (first (filter #(and (instance? JTextArea %) (.isEditable %)) controls))]
           (.doClick (button "Clear"))
           (.setText path "/tmp/Example state")
           (.setSelectedItem menu "Grant QUERY HOST")
           (.doClick (button "Append"))
           (assert (= "HOST \"/tmp/Example state\" GRANT HGLABPLH QUERY HOST" (.getText input)))
           (.setSelectedItem menu "Revoke QUERY HOST")
           (.doClick (button "Append"))
           (assert (.endsWith (.getText input) "REVOKE HGLABPLH QUERY HOST"))
           (let [fields (filter #(instance? javax.swing.JTextField %) controls)
                 menus (filter #(instance? javax.swing.JComboBox %) controls)]
             (.setText (first (filter #(= 10 (.getColumns %)) fields)) "SOURCES")
             (.setText (first (filter #(= 18 (.getColumns %)) fields)) "My Upload")
             (.setSelectedItem (last menus) "SHARED")
             (.doClick (button "Append DEFINE"))
             (assert (.endsWith (.getText input) "DEFINE HOST UPLOAD SOURCES \"My Upload\" SHARED"))
             (.doClick (button "Append SET"))
             (assert (.endsWith (.getText input) "SET HOST UPLOAD SOURCES SHARED")))
           (.setText input "RELEASE\nHELP")
           (.doClick run))))
      (assert (some (fn [_] (Thread/sleep 100)
                      (let [v (promise)]
                        (SwingUtilities/invokeAndWait #(deliver v (.getText out)))
                        (and release (.contains ^String @v release) (re-find #"(?s)HOST STATE_DIR.*2 commands completed" @v)))) (range 100))))
    (finally (SwingUtilities/invokeAndWait #(.dispose frame))))
  (assert (= "Editor closed" (deref session 5000 nil)))
  (println "GUI RELEASE and HELP passed"))
(shutdown-agents)
