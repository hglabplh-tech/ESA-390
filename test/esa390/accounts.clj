;; accounts.clj — Regressionstests für accounts.
;; MAINTENANCE.md
(ns esa390.accounts (:require [esa390.cp :as cp]))


(defn ^{:static true :edit "2026-12-20"} login
  "Meldet ein isoliertes Testkonto an."
  [h uid]
  (let [pw (char-array "Temporary test fixture")]
    (when-not (get-in @(:state h) [:users uid :credential])
      (cp/password! h uid pw))
    (cp/logon! h uid pw)))
