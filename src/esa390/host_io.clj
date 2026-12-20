;; host_io.clj — Gemeinsamer Hostkanal für physische Dateioperationen.
(ns esa390.host-io
  (:import [esa390.dasd HostIO] [java.util.concurrent Callable]))


(defn ^{:static true :edit "2026-12-20"} submit!
  "Stellt eine physische Operation in die FIFO. Der Auftrag darf keine CP-Sperre anfordern."
  [f] (HostIO/submit ^Callable (bound-fn [] (f))))


(defn ^{:static true :edit "2026-12-20"} call!
  "Wartet auf den Abschluss im I/O-Thread und reicht Fehler an den logischen Aufrufer zurück."
  [f] (HostIO/call ^Callable (bound-fn [] (f))))


(defn ^{:static true :edit "2026-12-20"} status
  "Liest die JVM-weiten Kanalzähler ohne einen neuen Auftrag zu erzeugen."
  [] {:completed (HostIO/completed) :errors (HostIO/failures) :queued (HostIO/pending) :virtual (HostIO/virtualThreads)})


(defn ^{:static true :edit "2026-12-20"} read-text
  "Liest eine Textdatei mit den von slurp unterstützten Optionen."
  [& args] (call! #(apply slurp args)))


(defn ^{:static true :edit "2026-12-20"} write-text!
  "Schreibt eine Textdatei und schließt den Stream vor der Fertigmeldung."
  [& args] (call! #(apply spit args)))
