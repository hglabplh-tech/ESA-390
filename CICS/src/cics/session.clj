;; session.clj — CICS application and subsequent transactions.
;; CICS/COMMANDS.md
(ns cics.session
  (:require [cics.region :as region] [cics.compiler :as compiler] [esa390.cp :as cp]
            [clojure.string :as s] [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-20"} enter!
  "Checks CICS installation and performs the VSE session or authenticates the target user."
  [m target secret]
  (let [{:keys [cp tok dir uid]} @m
        user (or target (when (= :vse (:system @m)) uid) "VSE")
        _ (when-not (get-in @(:state cp) [:users user :cics]) (throw (ex-info "Install CICS on this VSE user first" {})))
        own? (= user uid)
        t (if own? tok (secret #(cp/logon! cp user %)))]
    (when t
      (try
        (let [cache (or (:region-cache @m) (atom (:regions @m)))
              r (locking cache
                  (or (get @cache user)
                      (let [created (region/disk-region cp (str (io/file dir (str user "-CICS.img"))) :vse)]
                        (swap! cache assoc user created)
                        created)))]
          (swap! m #(-> % (assoc-in [:regions user] r)
                        (assoc :transaction {:tok t :own? own? :user user})))
          (str "CICS " user " READY   LIST | CREATE txid phase | CHANGE txid phase | DROP txid | START txid | QUIT"))
        (catch Exception e (when-not own? (cp/command! cp t "LOGOFF")) (throw e))))))


(defn ^{:static true :edit "2026-12-20"} command!
  "Processes the CICS directory and starts fresh or pre-registered tasks; limits immediate chains to 32 tasks; see CICS/COMMANDS.md."
  [m cmd]
  (let [{:keys [cp transaction regions]} @m
        {:keys [tok user own?]} transaction
        [op tx phase more] (s/split cmd #"\s+" 4)]
    (when more (throw (ex-info "Wrong CICS operands" {})))
    (case op
      ("QUIT" "EXIT" "CESF" "LOGOFF") (do (when-not own? (cp/command! cp tok "LOGOFF"))
                                         (swap! m dissoc :transaction) "CICS session ended")
      ("CREATE" "CHANGE" "DROP" "DELETE" "LIST") (cp/cics-directory! cp tok op tx phase)
      (let [pending (:pending transaction)
            resume? (or (= op "RESUME") (empty? op) (= op (:id pending)))
            first-id (cond resume? (:id pending) (= op "START") tx :else op)]
        (when-not (re-matches #"[A-Z0-9]{4}" (or first-id ""))
          (throw (ex-info "Use START txid or RESUME with a pending transaction" {})))
        (loop [id first-id comm (if resume? (:commarea pending) []) depth 0]
          (when (>= depth 32) (throw (ex-info "Immediate chain exceeds 32 tasks" {:next id})))
          (let [image (compiler/bind-transaction (cp/cics-directory! cp tok "START" id nil) id)
                _ (swap! m update :transaction dissoc :pending)
                result (region/run! (assoc (regions user) :image image) tok "T001" id comm)
                target (:next result)]
            (if (and target (:immediate? result))
              (recur target (:commarea result) (inc depth))
              (do
                (when target
                  (swap! m assoc-in [:transaction :pending] {:id target :commarea (:commarea result)}))
                (select-keys result [:rc :panel :eib :steps :next :immediate?])))))))))
