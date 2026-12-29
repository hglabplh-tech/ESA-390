;; Offline command editor and batch reader.
;; See CLI.md for the command file syntax.
(ns esa390.admin.frontend
  (:require [clojure.string :as s] [clojure.java.io :as io] [clojure.pprint :as pp])
  (:import [javax.swing JFrame JTextField JFileChooser JComboBox JOptionPane JLabel JPanel JButton JTextArea JScrollPane JSplitPane SwingUtilities]
           [java.awt.event WindowAdapter]
           [java.util.concurrent CountDownLatch]))


(defn- ^{:static true :edit "2026-12-29"} parse-line
  "Keep quoted paths intact and reject nested interactive sessions."
  [index line]
  (let [n (inc index) text (s/trim line)]
    (when-not (or (empty? text) (s/starts-with? text "#"))
      (when-not (re-matches #"(?:\"[^\"]*\"|'[^']*'|[^\s\"']+)(?:\s+(?:\"[^\"]*\"|'[^']*'|[^\s\"']+))*" text)
        (throw (ex-info (str "Invalid quoting on line " n) {})))
      (let [args (mapv (fn [[_ a b c]] (or a b c))
                       (re-seq #"\"([^\"]*)\"|'([^']*)'|([^\s\"']+)" text))]
        (when (#{"GUI" "BATCH" "CONSOLE"} (s/upper-case (first args)))
          (throw (ex-info (str "Nested session on line " n) {})))
        [n args]))))


(defn ^{:static true :edit "2026-12-29"} execute!
  "Validate quoting first. Stop on the first command failure."
  [dispatch lines emit]
  (let [jobs (vec (keep-indexed parse-line lines))]
    (doseq [[n args] jobs]
      (try (let [result (dispatch args)]
             (emit (str "Line " n "  " (first args) "\n"
                        (if (string? result) (str result "\n") (with-out-str (pp/pprint result))))))
           (catch Exception e
             (throw (ex-info (str "Line " n " stopped. " (.getMessage e)) {:line n} e)))))
    (str (count jobs) " commands completed")))


(defn ^{:static true :edit "2026-12-29"} batch!
  "Read UTF-8 commands from a file or standard input."
  [dispatch path]
  (with-open [r (io/reader (if (= "-" path) *in* path) :encoding "UTF-8")]
    (execute! dispatch (line-seq r) println)))


(defn- ^{:static true :edit "2026-12-29"} action!
  "Connect a Swing button and display validation errors without closing the editor."
  [button f]
  (.addActionListener button
    (reify java.awt.event.ActionListener
      (actionPerformed [_ _]
        (try (f) (catch Exception e (JOptionPane/showMessageDialog button (.getMessage e))))))))


(defn- ^{:static true :edit "2026-12-29"} editor-tools
  "Prepare offline commands for review. Loading and composing never execute them."
  [frame input]
  (let [panel (JPanel. (java.awt.GridLayout. 0 1))
        row (JPanel.) commands (JPanel.)
        path (JTextField. 36) uid (JTextField. "HGLABPLH" 9)
        browse (JButton. "State folder") load-file (JButton. "Open batch")
        clear (JButton. "Clear") add (JButton. "Append")
        choices ["Query HOST" "Grant QUERY HOST" "Revoke QUERY HOST" "Volumes" "User disks"
                 "New CMS disk" "Backup" "Verify archive" "Migration check" "Help"]
        menu (JComboBox. (into-array String choices))
        options (JTextField. 23)
        host-row (JPanel.)
        direction (JComboBox. (into-array String ["UPLOAD" "DOWNLOAD"]))
        access (JComboBox. (into-array String ["PRIVATE" "SHARED"]))
        alias (JTextField. 10) folder (JTextField. 18)
        define (JButton. "Append DEFINE") change (JButton. "Append SET")
        quote-path (fn [value]
                     (when (or (s/blank? value) (re-find #"[\r\n\"]" value))
                       (throw (Exception. "Select a valid path.")))
                     (str "\"" value "\""))
        host-line (fn [define?]
                    (let [id (s/upper-case (s/trim (.getText alias)))]
                      (when-not (and (re-matches #"[A-Z][A-Z0-9_-]{0,31}" id) (not= id "DEFAULT"))
                        (throw (Exception. "Enter a named HOST alias.")))
                      (.append input (str (when-not (s/blank? (.getText input)) "\n")
                                          "HOST " (quote-path (.getText path))
                                          (if define? " DEFINE HOST " " SET HOST ")
                                          (.getSelectedItem direction) " " id " "
                                          (when define? (str (quote-path (.getText folder)) " "))
                                          (.getSelectedItem access)))))]
    (doseq [component [browse path (JLabel. "User") uid load-file clear]] (.add row component))
    (doseq [component [menu (JLabel. "Disk operands or ZIP path") options add]] (.add commands component))
    (.add panel row)
    (.add panel commands)
    (doseq [component [direction (JLabel. "Alias") alias (JLabel. "Directory") folder access define change]]
      (.add host-row component))
    (.add panel host-row)
    (action! define #(host-line true))
    (action! change #(host-line false))
    (.add panel (JLabel. "  Offline only   |   New disk example  194 HG0194 16   |   Review the entire batch before Run"))
    (action! browse
      #(let [picker (doto (JFileChooser.) (.setFileSelectionMode JFileChooser/DIRECTORIES_ONLY))]
         (when (= JFileChooser/APPROVE_OPTION (.showOpenDialog picker frame))
           (.setText path (.getAbsolutePath (.getSelectedFile picker))))))
    (action! clear #(.setText input ""))
    (action! load-file
      #(let [picker (JFileChooser.)]
         (when (and (= JFileChooser/APPROVE_OPTION (.showOpenDialog picker frame))
                    (or (s/blank? (.getText input))
                        (= JOptionPane/YES_OPTION (JOptionPane/showConfirmDialog frame "Replace the editor contents?" "Open batch" JOptionPane/YES_NO_OPTION))))
           (.setText input (slurp (.getSelectedFile picker) :encoding "UTF-8")))))
    (action! add
      #(let [mode (.getSelectedItem menu) user (s/upper-case (s/trim (.getText uid)))
             root (when-not (#{"Help" "Verify archive"} mode) (quote-path (.getText path)))
             extra (s/trim (.getText options))
             _ (when (and (#{"Grant QUERY HOST" "Revoke QUERY HOST" "New CMS disk" "User disks"} mode)
                          (not (re-matches #"[A-Z0-9@$#]{1,8}" user)))
                 (throw (Exception. "Enter a user ID.")))
             line (case mode
                    "Query HOST" (str "HOST " root " QUERY HOST")
                    "Grant QUERY HOST" (str "HOST " root " GRANT " user " QUERY HOST")
                    "Revoke QUERY HOST" (str "HOST " root " REVOKE " user " QUERY HOST")
                    "Volumes" (str "VOLUMES " root)
                    "User disks" (str "DISKS " root " " user)
                    "New CMS disk" (do (when-not (re-matches #"(?i)[0-9a-f]{1,4} +[a-z0-9]{1,6}(?: +[0-9]+)?" extra)
                                         (throw (Exception. "Enter vdev serial [MiB]")))
                                       (str "NEWDISK " root " " user " " extra))
                    "Backup" (str "BACKUP " root " " (quote-path extra))
                    "Verify archive" (str "VERIFY " (quote-path extra))
                    "Migration check" (str "MIGRATE CHECK " root)
                    "HELP")]
         (.append input (str (when-not (s/blank? (.getText input)) "\n") line))))
    panel))


(defn ^{:static true :edit "2026-12-29"} gui!
  "Run commands on a worker and keep the JVM alive until the editor closes."
  [dispatch]
  (let [done (CountDownLatch. 1)]
    (SwingUtilities/invokeAndWait
     (fn []
       (let [frame (JFrame. "ESA390 offline administration")
             input (JTextArea. "RELEASE\nHELP" 8 75)
             output (doto (JTextArea. 18 75) (.setEditable false))
             tools (editor-tools frame input)
             run (JButton. "Run")
             active (fn [busy]
                      (.setEnabled run (not busy))
                      (doseq [part (tree-seq #(instance? java.awt.Container %) #(.getComponents %) tools)]
                        (.setEnabled part (not busy)))
                      (.setEditable input (not busy))
                      (.setDefaultCloseOperation frame (if busy JFrame/DO_NOTHING_ON_CLOSE JFrame/DISPOSE_ON_CLOSE)))]
         (.addActionListener run
           (reify java.awt.event.ActionListener
             (actionPerformed [_ _]
               (let [lines (s/split-lines (.getText input))]
                 (active true)
                 (.setText output "")
                 (future
                   (let [emit (fn [msg] (SwingUtilities/invokeLater #(.append output msg)))]
                     (try (emit (execute! dispatch lines emit))
                          (catch Throwable e (emit (str "Stopped. " (.getMessage e))))
                          (finally (SwingUtilities/invokeLater #(active false))))))))))
         (.addWindowListener frame (proxy [WindowAdapter] [] (windowClosed [_] (.countDown done))))
         (active false)
         (.add frame tools "North")
         (.add frame (JSplitPane. JSplitPane/VERTICAL_SPLIT (JScrollPane. input) (JScrollPane. output)) "Center")
         (.add frame run "South")
         (.pack frame)
         (.setVisible frame true))))
    (.await done)
    "Editor closed"))
