;; accounts.clj — Regression tests for accounts.
;; MAINTENANCE.md
(ns esa390.accounts (:require [esa390.cp :as cp]))


(defn ^{:static true :edit "2026-12-20"} login
  "Signs in an isolated test account."
  [h uid]
  (let [pw (char-array "Temporary test fixture")]
    (when-not (get-in @(:state h) [:users uid :credential])
      (cp/password! h uid pw))
    (cp/logon! h uid pw)))
