;; See IO-SYSLOG.md in the project root.
;; host_io.clj — Common host channel for physical file operations.
(ns esa390.host-io
  (:import [esa390.dasd HostIO] [java.util.concurrent Callable]))


(defn ^{:static true :edit "2026-12-20"} submit!
  "Places a physical operation in the FIFO. The order may not request a CP lock."
  [f] (HostIO/submit ^Callable (bound-fn [] (f))))


(defn ^{:static true :edit "2026-12-20"} call!
  "Wait for the end in the I/O thread and return error to the logical caller."
  [f] (HostIO/call ^Callable (bound-fn [] (f))))


(defn ^{:static true :edit "2026-12-20"} status
  "Read the JVM-wide channel counters without generating a new order."
  [] {:completed (HostIO/completed) :errors (HostIO/failures) :queued (HostIO/pending) :virtual (HostIO/virtualThreads)})


(defn ^{:static true :edit "2026-12-20"} read-text
  "Read a text file with the options supported by slurp."
  [& args] (call! #(apply slurp args)))


(defn ^{:static true :edit "2026-12-20"} write-text!
  "Writes a text file and closes the stream before the finished message."
  [& args] (call! #(apply spit args)))
