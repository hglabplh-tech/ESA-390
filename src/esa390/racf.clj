(ns esa390.racf
  "Persistent access lists. Authentication and system authority stay with CP and TSO."
  (:require [clojure.string :as s]))

(def ranks {"NONE" 0 "READ" 1 "UPDATE" 2 "CONTROL" 3 "ALTER" 4})
(def classes #{"TCICSTRN" "ACICSPCT" "DATASET" "FACILITY"})
(def empty-policy {:groups {"SYS1" {:owner "MAIN"}} :users {} :profiles {} :active #{}})
(def help-text "ADDUSER ALTUSER LISTUSER DELUSER ADDGROUP ALTGROUP LISTGRP DELGROUP CONNECT REMOVE ADDSD ALTDSD LISTDSD DELDSD RDEFINE RALTER RLIST RDELETE PERMIT SEARCH SETROPTS CHECK")

(defn- check [ok message]
  (when-not ok (throw (ex-info message {:rc 8}))) ok)

(defn- matching
  "Exact names precede the longest matching qualifier prefix."
  [profiles resource]
  (or (get profiles resource)
      (some (fn [n] (when (and (s/ends-with? n ".**")
                               (s/starts-with? resource (subs n 0 (- (count n) 2))))
                      (profiles n))) (sort-by count > (keys profiles)))
      (profiles "**")))

(defn authorize!
  "Inactive classes and unprofiled resources retain existing guest authorization."
  [db uid class resource intent]
  (let [p (:racf db) user (get-in p [:users uid])
        profile (when (contains? (:active p) class)
                  (matching (get-in p [:profiles class] {}) (s/upper-case resource)))
        acl (:acl profile) groups (keep #(get acl %) (:groups user))
        access (or (get acl uid) (when (seq groups) (apply max-key ranks groups)) (:uacc profile))]
    (when (or (:revoked user) (and profile (< (ranks access) (ranks intent))))
      (throw (ex-info (str "ICH408I USER(" uid ") " resource " CL(" class ") INSUFFICIENT ACCESS AUTHORITY " intent)
                      {:rc 8})))
    true))

(defn- identity? [db id]
  (let [[guest user] (s/split id #"/" 2)]
    (if user (or (get-in db [:mvs-accounts guest user]) (get-in db [:vse-accounts guest user])) (get-in db [:users guest]))))

(defn- options
  "Reject unknown, conflicting or duplicated operands before changing policy."
  [tokens allowed]
  (reduce (fn [m word]
            (let [[_ key arg] (re-matches #"([A-Z]+)\(([^()]+)\)" word)
                  name (or key word)]
              (check (and (contains? allowed name) (not (contains? m name))
                          (or arg (#{"DELETE" "REVOKE" "RESUME" "ALL" "AUTHUSER" "LIST"} name)))
                     (str "Bad RACF operand " word))
              (assoc m name (or arg true)))) {} tokens))

(defn command
  "Compute the new directory and result together. CP serializes publication."
  [db actor admin? text]
  (let [[verb & args] (s/split (s/upper-case (s/trim (or text ""))) #"\s+")
        [a b & tail] args
        p (or (:racf db) empty-policy) users (:users p) groups (:groups p)
        known #(or (users %) (groups %) (= % "MAIN"))
        save (fn [next] [(assoc db :racf next) (str "RACF " verb " OK")])
        show (fn [v] [db v])
        require-user #(check (users %) "Unknown RACF user")
        require-group #(check (groups %) "Unknown RACF group")
        exact #(check (= % (count args)) "Wrong operand count")
        level #(do (check (ranks %) "Invalid access level") %)
        class! #(do (check (classes %) "Unsupported class") %)
        no-refs (fn [id]
                  (check (not (some #(or (= id (:owner %)) (contains? (:acl %) id))
                                    (concat (vals groups) (mapcat vals (vals (:profiles p))))))
                         "Remove ownership and permits first"))]
    (check (or admin? (#{"HELP" ""} verb)
               (and (= verb "LISTUSER") (or (nil? a) (= a actor)))) "RACF requires delegated MAIN")
    (case verb
      ("HELP" "") (show help-text)
      ("ADDGROUP" "ALTGROUP")
      (let [o (options (rest args) #{"OWNER"}) owner (or (o "OWNER") (:owner (groups a)) actor)]
        (if (= verb "ADDGROUP")
          (check (and (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" (or a ""))
                      (not (known a)) (not (identity? db a))) "Invalid or duplicate group")
          (require-group a))
        (check (and (known owner) (not= owner a)) "Invalid owner")
        (save (assoc-in p [:groups a] {:owner owner})))
      "DELGROUP" (do (exact 1) (require-group a) (no-refs a)
                     (check (and (not= a "SYS1") (not-any? #(contains? (:groups %) a) (vals users))) "Group in use")
                     (save (update p :groups dissoc a)))
      "LISTGRP" (do (exact 1) (show (if (= a "*") groups
                                      (assoc (require-group a) :members (vec (for [[id u] users :when ((:groups u) a)] id))))))
      ("ADDUSER" "ALTUSER")
      (let [o (options (rest args) #{"DFLTGRP" "REVOKE" "RESUME"})
            add? (= verb "ADDUSER") old (users a)
            group (or (o "DFLTGRP") (:default old) "SYS1")]
        (require-group group)
        (check (and a (identity? db a) (not (groups a)) (= add? (nil? old))) "Use an existing CP or guest/local ID and the correct ADD or ALT verb")
        (check (not (and (o "REVOKE") (or (o "RESUME") (#{"MAIN" "OPERATOR" "SYSLOG" "EPROP"} a)))) "Invalid or reserved REVOKE")
        (save (assoc-in p [:users a]
                        {:default group :groups (conj (:groups old #{}) group)
                         :revoked (boolean (or (o "REVOKE") (and (:revoked old) (not (o "RESUME")))))})))
      "LISTUSER" (do (check (not b) "LISTUSER [id|*]") (show (if (= a "*") users (require-user (or a actor)))))
      "DELUSER" (do (exact 1) (require-user a) (no-refs a)
                    (check (not (:revoked (users a))) "RESUME first")
                    (save (update p :users dissoc a)))
      ("CONNECT" "REMOVE")
      (let [g ((options (rest args) #{"GROUP"}) "GROUP")]
        (require-user a) (require-group g)
        (when (= verb "REMOVE") (check (and ((:groups (users a)) g) (not= g (:default (users a)))) "Not connected or default group"))
        (save (update-in p [:users a :groups] (if (= verb "CONNECT") conj disj) g)))
      "SETROPTS" (let [o (options args #{"LIST" "CLASSACT" "NOCLASSACT"})]
                   (check (= 1 (count o)) "SETROPTS LIST | CLASSACT(class) | NOCLASSACT(class)")
                   (if (o "LIST") (show (:active p))
                     (save (update p :active (if (o "CLASSACT") conj disj) (class! (first (vals o)))))))
      "SEARCH" (let [o (options args #{"CLASS"})]
                 (show (vec (sort (keys (get-in p [:profiles (class! (o "CLASS" "DATASET"))]))))))
      "CHECK" (do (exact 4) (check (identity? db a) "Unknown identity")
                  (authorize! db a (class! b) (first tail) (level (second tail))) (show "ACCESS ALLOWED"))
      "PERMIT" (let [o (options (rest args) #{"CLASS" "ID" "ACCESS" "DELETE"})
                     k [:profiles (class! (o "CLASS" "DATASET")) a] id (o "ID")]
                 (check (and (get-in p k) (known id) (not (and (o "DELETE") (o "ACCESS")))) "Check profile and ID")
                 (save (if (o "DELETE") (update-in p (conj k :acl) dissoc id)
                         (assoc-in p (conj k :acl id) (level (o "ACCESS"))))))
      ("RDEFINE" "RALTER" "RDELETE" "RLIST" "ADDSD" "ALTDSD" "DELDSD" "LISTDSD")
      (let [ds? (not (s/starts-with? verb "R"))
            class (if ds? "DATASET" (class! a))
            raw (if ds? a b)
            n (if (and (= verb "LISTDSD") raw) (or (second (re-matches #"DATASET\((.+)\)" raw)) raw) raw)
            k [:profiles class n] old (get-in p k)
            mode (case verb ("RDEFINE" "ADDSD") :new ("RALTER" "ALTDSD") :alter ("RDELETE" "DELDSD") :delete :list)
            o (options (if ds? (rest args) tail) (case mode :list #{"ALL" "AUTHUSER"} :delete #{} #{"UACC" "OWNER"}))]
        (check (and (re-matches #"(?:\*\*|[A-Z0-9@$#-]+(?:\.[A-Z0-9@$#-]+)*(?:\.\*\*)?)" (or n ""))
                    (= (= mode :new) (nil? old))) "Invalid, duplicate or missing profile")
        (case mode
          :list (show old)
          :delete (save (update-in p [:profiles class] dissoc n))
          (let [owner (or (o "OWNER") (:owner old) actor)]
            (check (known owner) "Unknown owner")
            (save (assoc-in p k {:owner owner :acl (:acl old {}) :uacc (level (or (o "UACC") (:uacc old) "NONE"))})))))
      (throw (ex-info "Use RACF HELP" {:rc 8})))))

(defn require-delegation!
  "New powers require a named user and an exact, active profile. UACC cannot delegate."
  [db uid resource intent]
  (let [p (:racf db) u (get-in p [:users uid])
        acl (get-in p [:profiles "FACILITY" resource :acl])
        level (or (get acl uid) (apply max-key ranks "NONE" (keep #(get acl %) (:groups u))))]
    (check (and u (contains? (:active p) "FACILITY") (>= (ranks level) (ranks intent)))
           (str "ICH408I USER(" uid ") " resource " explicit " intent " grant required"))
    (authorize! db uid "FACILITY" resource intent)))
