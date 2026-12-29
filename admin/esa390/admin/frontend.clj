;; Offline command editor and batch reader.
;; See CLI.md for the command file syntax.
(ns esa390.admin.frontend
  (:require [clojure.string :as s] [clojure.java.io :as io] [clojure.pprint :as pp])
  (:import [javax.swing JFrame JPanel JButton JTextArea JScrollPane JSplitPane SwingUtilities]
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


(defn ^{:static true :edit "2026-12-29"} gui!
  "Run commands on a worker and keep the JVM alive until the editor closes."
  [dispatch]
  (let [done (CountDownLatch. 1)]
    (SwingUtilities/invokeAndWait
     (fn []
       (let [frame (JFrame. "ESA390 offline administration")
             input (JTextArea. "RELEASE\nHELP" 8 75)
             output (doto (JTextArea. 18 75) (.setEditable false))
             run (JButton. "Run")
             active (fn [busy]
                      (.setEnabled run (not busy))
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
         (.add frame (JSplitPane. JSplitPane/VERTICAL_SPLIT (JScrollPane. input) (JScrollPane. output)) "Center")
         (.add frame run "South")
         (.pack frame)
         (.setVisible frame true))))
    (.await done)
    "Editor closed"))
