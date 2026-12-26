;; tso.clj — Local MVS profiles and TSO sessions.
;; MVS/TSO.md
(ns esa390.mvs.tso
  (:require [esa390.auth :as auth] [esa390.mvs.station :as station]
            [esa390.mvs.supervisor :refer [check]] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} profile
  "Generates a check value for the password length that can be displayed in the 3270 field."
  [id chars special]
  (check (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" (or id "")) "Invalid userid")
  (check (and chars (<= 12 (alength ^chars chars) 54)
              (every? #(<= 33 (int %) 126) chars)) "Use 12 to 54 printable ASCII characters without spaces")
  {:identity (java.util.UUID/randomUUID) :id id :special special :revoked false :credential (auth/credential chars)})


(defn- ^{:static true :edit "2026-12-20"} save!
  "Gets at least one active administrator and revokes access to outdated sessions."
  [persist state profiles id value]
  (let [next (if value (assoc profiles id value) (dissoc profiles id))]
    (check (some #(and (:special %) (not (:revoked %))) (vals next)) "Last active SPECIAL user")
    (persist next)
    (swap! state update :sessions #(into {} (remove (fn [[_ uid]] (= uid id)) %)))
    (swap! state update :command-state select-keys (keys (:sessions @state)))
    :ok))


(defn ^{:static true :edit "2026-12-20"} access!
  "Processes the initial installation, login and the completed command room of a TSO session."
  [state profiles persist start action token line chars]
  (check (:ready @state) "MVS IPL required")
  (let [[op a b extra] (s/split line #"\s+" 4)
        uid (get-in @state [:sessions token])
        me (profiles uid) admin (:special me)
        member (fn [id] (check (profiles id) "Unknown TSO user"))
        save #(save! persist state profiles %1 %2)
        visible? #(or admin (= (:identity me) (:owner-key %)))]
    (case action
      :init (do (check (empty? profiles) "Already initialized") (save op (profile op chars true)))
      :login (do (check (and (not (:revoked (profiles op))) (auth/valid? (:credential (profiles op)) chars))
                        "Authentication failed")
                 (let [key (java.util.UUID/randomUUID)]
                   (swap! state #(-> % (assoc-in [:sessions key] op) (assoc-in [:command-state key] (atom {}))))
                   {:token key :id op}))
      :logout (do (swap! state #(-> % (update :sessions dissoc token) (update :command-state dissoc token))) :ok)
      :command
      (do
        (check (and me (not (:revoked me))) "TSO session ended")
        (when (#{"ADDUSER" "ALTUSER" "DELUSER"} op) (check admin "SPECIAL required"))
        (check (nil? extra) "Unexpected operands")
        (case op
          "HELP" "PROFILE TIME LISTUSER SUBMIT STATUS OUTPUT CANCEL PASSWORD LOGOFF | SPECIAL: ADDUSER ALTUSER DELUSER"
          "TIME" (str (java.time.Instant/now))
          "PROFILE" (dissoc me :credential :identity)
          "LISTUSER" (do (check (or admin (nil? a) (= a uid)) "SPECIAL required")
                         (mapv #(dissoc % :credential :identity)
                               (if (and admin (= a "*")) (vals profiles) [(member (or a uid))])))
          "ADDUSER" (do (check (and (not (profiles a)) (or (nil? b) (= b "SPECIAL"))) "ADDUSER new-id [SPECIAL]")
                        (save a (profile a chars (= b "SPECIAL"))))
          "DELUSER" (do (member a) (check (nil? b) "DELUSER userid") (save a nil))
          "ALTUSER" (let [old (member a)]
                      (save a (case b
                                "REVOKE" (assoc old :revoked true)
                                "RESUME" (assoc old :revoked false)
                                "SPECIAL" (assoc old :special true)
                                "NOSPECIAL" (assoc old :special false)
                                "PASSWORD" (merge old (select-keys (profile a chars false) [:credential]))
                                (throw (ex-info "ALTUSER userid REVOKE|RESUME|SPECIAL|NOSPECIAL|PASSWORD" {})))))
          "PASSWORD" (do (check (nil? a) "Use the password prompt")
                         (save uid (assoc me :credential (:credential (profile uid chars admin)))) "Password changed. Log on again.")
          "SUBMIT" (let [job (start (check (#{"DEMO" "MULTI" "SHARED" "IEFBR14"} a) "SUBMIT DEMO|MULTI|IEFBR14"))]
                     (swap! state update-in [:jobs (:id job)] assoc :owner uid :owner-key (:identity me)) job)
          "STATUS" (mapv #(dissoc % :output :owner-key) (filter visible? (vals (:jobs @state))))
          ("OUTPUT" "CANCEL") (let [job (station/report state a)]
                                (check (visible? job) "Not authorized")
                                (if (= op "OUTPUT") (dissoc job :owner-key)
                                  (do (swap! state update-in [:jobs (:id job)]
                                             #(do (check (:active %) "Job ended") (assoc % :cancel true)))
                                      :requested)))
          (throw (ex-info "Unknown TSO command. Use HELP" {})))))))
