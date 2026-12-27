;; See PRIVILEGES.md in the project root.
;; rights.clj — Explicit CP permissions for transport, operation and destination account.
(ns esa390.rights
  (:require [clojure.string :as s]))


(def ^{:static true :edit "2026-12-20"} operations
  "The value sets the number of user identifiers to be checked. LINK checks the source and the receiver."
  {"HOST UPLOAD" 0 "QUERY NAMES" 0 "QUERY USERS" 0 "QUERY TIME" 0 "QUERY USERID" 0 "QUERY USER" 1 "QUERY DIRECTORY" 1
   "CREATE USER" 1 "CHANGE USER" 1 "DROP USER" 1 "FORCE USER" 1 "PASSWORD" 1
   "INSTALL CMS" 1 "INSTALL VSE" 1 "INSTALL VSAM" 1 "INSTALL MVS" 1 "INSTALL CICS" 1
   "ASSIGN DISK" 1 "DROP DISK" 1 "LINK DISK" 2 "DETACH DISK" 1
   "SMSG EPROP" 0 "EXEC EPROP" 1 "MSG ALL" 0 "MSG OPERATOR" 0 "SYSLOG ALL" 0 "CICS STATUS" 0})


(defn ^{:static true :edit "2026-12-21"} privileged?
  "Only the operator role confers unrestricted direct privileges."
  [db uid]
  (= "OPERATOR" (get-in db [:users uid :role])))


(defn ^{:static true :edit "2026-12-21"} main-delegated?
  "Require the configured MAIN delegation and the protected operator account."
  [db uid]
  (and (= uid "MAIN") (= "OPERATOR" (get-in db [:users uid :delegate]))
       (privileged? db "OPERATOR") (true? (get-in db [:users "OPERATOR" :protected]))))


(def main-direct
  #{"QUERY NAMES" "QUERY USERS" "QUERY USER" "QUERY DIRECTORY" "QUERY TIME" "QUERY USERID" "QUERY RIGHTS"
    "MSG ALL" "MSG OPERATOR" "SMSG EPROP" "EXEC EPROP" "SYSLOG ALL" "CICS STATUS"})


(def via-operator
  #{"CREATE USER" "CHANGE USER" "DROP USER" "FORCE USER" "PASSWORD"
    "INSTALL CMS" "INSTALL MVS" "INSTALL VSE" "INSTALL VSAM" "INSTALL CICS" "INSTALL DEFAULTS"
    "ASSIGN DISK" "LINK DISK" "DETACH DISK" "DROP DISK" "SET PRIVILEGE"
    "GRANT" "REVOKE" "SET LOGIN SCREEN"})


(defn ^{:static true :edit "2026-12-21"} operation
  "Canonical action shared by dispatch and authorization."
  [[a b c]]
  (cond (#{"PASSWORD" "GRANT" "REVOKE"} a) a
        (= a "FORCE") "FORCE USER"
        (= [a b c] ["SET" "LOGIN" "SCREEN"]) "SET LOGIN SCREEN"
        :else (str a " " b)))


(defn- ^{:static true :edit "2026-12-20"} parse-rule
  "Normalizes a rule. Missing targets are stored as explicit wild cards."
  [tokens]
  (let [password? (= "PASSWORD" (first tokens))
        op (if password? "PASSWORD" (s/join " " (take 2 tokens)))
        args (drop (if password? 1 2) tokens)
        [targets via] (split-with #(not= "VIA" %) args)
        n (operations op)
        route (or (second via) "ANY")]
    (when-not (and n (<= (count targets) n)
                   (every? #(re-matches #"(?:[A-Z0-9@$#]{1,8}|\*)" %) targets)
                   (or (empty? via) (and (not (and (= op "PASSWORD") (= route "EPROP"))) (= 2 (count via)) (#{"DIRECT" "MSG" "EPROP"} route)
                                         (not (#{"HOST UPLOAD" "SMSG EPROP" "EXEC EPROP" "MSG OPERATOR" "CICS STATUS" "SYSLOG ALL"} op)))))
      (throw (ex-info "Invalid privilege, target or VIA route" {})))
    [op (vec (take n (concat targets (repeat "*")))) route]))


(defn ^{:static true :edit "2026-12-20"} change
  "Apply GRANT or REVOKE to the directory status."
  [db verb uid tokens]
  (when-not (and (get-in db [:users uid]) (not (#{"SYSLOG" "MAIN" "OPERATOR" "EPROP"} uid)))
    (throw (ex-info "Unknown or reserved account" {})))
  (let [grant? (= verb "GRANT")]
    (if (= ["ALL"] (vec tokens))
      (update-in db [:users uid] #(if grant? (assoc % :role "OPERATOR")
                                     (assoc % :role "USER" :grants #{})))
      (let [rule (parse-rule tokens)]
        (update-in db [:users uid :grants] (fnil (if grant? conj disj) #{}) rule)))))


(defn ^{:static true :edit "2026-12-20"} allowed?
  "Check the current role and exact rule under the CP monitor. No prefix or partial word hits."
  [db uid op targets route]
  (boolean
   (or (privileged? db uid)
       (and (main-delegated? db uid)
            (or (main-direct op) (and (= route "MSG") (via-operator op))))
       (some (fn [[action scope via]]
               (and (= op action) (= (count targets) (count scope))
                    (or (and (= via "ANY") (not= route "EPROP")) (= via route))
                    (every? true? (map #(or (= "*" %1) (= %1 %2)) scope targets))))
             (get-in db [:users uid :grants])))))


(defn ^{:static true :edit "2026-12-20"} authorize!
  "Checks the actual CP command to be executed, including optional USER, in accordance with FORCE."
  [db uid cmd route]
  (when (= route "SMSG") (throw (ex-info "Use MSG OPERATOR" {})))
  (let [[a b c d e :as words] (s/split cmd #"\s+")
        op (operation words)
        targets (case op
                  "QUERY DIRECTORY" [(or c "*")]
                  "FORCE USER" [(if (and (= b "USER") c) c b)]
                  "PASSWORD" [b]
                  "LINK DISK" [c e]
                  (if (= 1 (operations op)) [c] []))
        sensitive? (not (or (= a "QUERY") (= a "FORCE")))
        protected? (some #(or (#{"MAIN" "OPERATOR" "SYSLOG"} %)
                              (privileged? db %) (seq (get-in db [:users % :grants]))) targets)]
    (when-not (or (privileged? db uid)
                  (and (main-delegated? db uid) (allowed? db uid op targets route))
                  (and (operations op) (every? some? targets)
                       (or (not sensitive?) (not protected?))
                       (allowed? db uid op targets route)))
      (throw (ex-info "CP authorization error - Operator privilege required" {:rc 8 :operation op :route route})))
    op))


(defn ^{:static true :edit "2026-12-20"} describe-user
  "Lists the valid rules without login details or private guest information."
  [db uid]
  (when-not (get-in db [:users uid]) (throw (ex-info "Unknown user" {})))
  {:user uid :full (boolean (privileged? db uid))
   :direct (when (main-delegated? db uid) (vec (sort main-direct)))
   :via-operator (when (main-delegated? db uid) (vec (sort via-operator)))
   :grants (vec (sort (for [[op scope route] (get-in db [:users uid :grants])]
                        (s/join " " (concat [op] scope (when-not (= route "ANY") ["VIA" route]))))))})

 
(defn ^{:static true :edit "2026-12-20"} retire-smsg
  "Removes old Operator SMSG rules when opened without re-interpreting them into new rights."
  [db]
  (reduce-kv (fn [state uid spec]
               (if (:grants spec)
                 (update-in state [:users uid :grants]
                            #(set (remove (fn [[op _ via]] (or (= op "SMSG OPERATOR") (= via "SMSG"))) %)))
                 state))
             db (:users db)))
