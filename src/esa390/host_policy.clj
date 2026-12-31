;; host_policy.clj — Shared CP and offline administration. See HOST.md.
(ns esa390.host-policy
  (:require [clojure.string :as s] [esa390.rights :as rights])
  (:import [java.nio.file Files Path LinkOption]))


(def sides {"UPLOAD" [:upload-dirs :upload-root :upload-default]
            "DOWNLOAD" [:download-dirs :download-root :download-default]})


(defn ^{:static true :edit "2026-12-29"} command?
  "Recognize only HOST administration, leaving other CP and CMS operands alone."
  [line]
  (boolean (re-find #"(?i)^(?:(?:DEFINE|SET|QUERY|DELETE)\s+HOST|(?:GRANT|REVOKE)\s+\S+\s+(?:QUERY\s+HOST|HOST\s+(?:UPLOAD|DOWNLOAD|DIR|EXISTS|SCHEME48)))(?:\s|$)" (s/trim line))))


(defn- ^{:static true :edit "2026-12-29"} check
  "Reject invalid configuration before the caller publishes any changes."
  [ok message]
  (when-not ok (throw (ex-info message {:rc 8}))))


(defn ^{:static true :edit "2026-12-29"} directory
  "Validate against the state root at definition time and at each transfer."
  [^Path base configured inbox]
  (let [require! (fn [ok rc] (when-not ok (throw (ex-info "HOST directory unavailable or unsafe" {:rc rc}))))]
    (require! (and (string? configured) (not (s/blank? configured))) 12)
    (let [root (.normalize (.resolve base ^String configured))
          path (if inbox (.resolve root ^String inbox) root)]
      (require! (and (.getParent root) (not (.startsWith base root))) 12)
      (loop [p path]
        (when p
          (require! (not (Files/isSymbolicLink p)) 12)
          (recur (.getParent p))))
      (require! (Files/isDirectory path (into-array LinkOption [LinkOption/NOFOLLOW_LINKS])) 8)
      path)))


(defn- ^{:static true :edit "2026-12-29"} listing
  "Show configured roots, active defaults and alias membership to administrators."
  [policy side]
  (check (or (nil? side) (sides side)) "QUERY HOST [UPLOAD|DOWNLOAD]")
  (s/join "\n"
          (cons (str "HOST " (if (:enabled policy) "ENABLED" "DISABLED")
                     " USERS " (s/join "," (sort (:users policy))))
                (for [d (if side [side] ["UPLOAD" "DOWNLOAD"])
                      :let [[dirs root chosen] (sides d)]
                      [k v] (cons ["DEFAULT" {:path (policy root) :users (:users policy)}]
                                  (sort-by key (policy dirs)))]
                  (str d " " k (when (= k (get policy chosen "DEFAULT")) " *")
                       " " (:path v) " USERS " (s/join "," (sort (:users v))) " " (get v :mode "PRIVATE"))))))


(defn ^{:static true :edit "2026-12-29"} clean-user
  "Prevent a recreated account from inheriting alias membership."
  [db uid]
  (reduce (fn [d side]
            (reduce-kv (fn [d k entry]
                         (if (contains? (:users entry) uid)
                           (update-in d [:host-transfer side k :users] disj uid) d))
                       d (get-in d [:host-transfer side] {})))
          db [:upload-dirs :download-dirs]))


(defn- ^{:static true :edit "2026-12-29"} grant-side
  "Bind discovery to the input directory and qualify existence checks by direction."
  [op scope]
  (case op
    ("HOST UPLOAD" "HOST DIR") "UPLOAD"
    "HOST DOWNLOAD" "DOWNLOAD"
    "HOST EXISTS" (first scope)
    nil))


(defn- ^{:static true :edit "2026-12-29"} discard-alias
  "Remove rights when a mapping disappears, even if its name is later reused."
  [db side alias]
  (reduce-kv
   (fn [d uid user]
     (if (:grants user)
       (update-in d [:users uid :grants]
                  #(set (remove (fn [[op scope]]
                                  (and (= side (grant-side op scope)) (= alias (last scope)))) %)))
       d))
   db (:users db)))


(defn ^{:static true :edit "2026-12-29"} permissions
  "Share the effective transfer rules between the execution and display paths."
  [db uid]
  (let [grants (get-in db [:users uid :grants] #{})
            policy (:host-transfer db)]
    (fn [operation direction selected]
                     (let [scope (if (= selected "DEFAULT") [] [selected])
                           rule? (fn [op args] (contains? grants [(str "HOST " op) args "ANY"]))]
                       (case operation
                         "UPLOAD" (and (or (empty? scope)
                                           (contains? (get-in policy [:upload-dirs selected :users]) uid))
                                       (or (rule? "UPLOAD" []) (rule? "UPLOAD" scope)))
                         "EXISTS" (rule? "EXISTS" [(if (= direction :upload-root) "UPLOAD" "DOWNLOAD") selected])
                         ("DOWNLOAD" "DIR") (rule? operation scope)
                         false)))))


(defn ^{:static true :edit "2026-12-29"} private-listing
  "List only assigned aliases. Never render paths, membership lists or other users."
  [db uid line]
  (let [[valid side] (re-matches #"QUERY\s+HOST(?:\s+(UPLOAD|DOWNLOAD))?" (s/upper-case (s/trim line)))
        policy (:host-transfer db)
        allowed (permissions db uid)]
    (check (and valid (contains? (get-in db [:users uid :grants]) ["QUERY HOST" [] "ANY"]))
           "CP authorization required for HOST")
    (s/join "\n"
      (cons (if (:enabled policy) "HOST ENABLED" "HOST DISABLED")
            (for [d (if side [side] ["UPLOAD" "DOWNLOAD"])
                  :let [[dirs root] (sides d)]
                  alias (sort (conj (set (keys (policy dirs))) "DEFAULT"))
                  :let [ops (if (= d "UPLOAD") ["UPLOAD" "DIR" "EXISTS"] ["DOWNLOAD" "EXISTS"])
                        visible (filter #(allowed % root alias) ops)]
                  :when (seq visible)]
              (s/join " " (concat [d alias] (when (= "SHARED" (get-in policy [dirs alias :mode])) ["SHARED"]) (map #(case % "UPLOAD" "READ" "DOWNLOAD" "WRITE" %) visible))))))))


(defn- ^{:static true :edit "2026-12-29"} permission
  "Keep explicit grants per operation. General revocation clears that verb only."
  [db grant? uid verb args]
  (let [path [:users uid :grants]
        op (str "HOST " verb)
        [a b] args
        qualified? (and (= verb "EXISTS") (sides a) b)
        alias (if qualified? b (or a "DEFAULT"))
        candidates (filter #(get-in db [:host-transfer (first (sides %)) alias]) (keys sides))
        side (case verb
               "EXISTS" (cond qualified? a (= alias "DEFAULT") "UPLOAD"
                              (= 1 (count candidates)) (first candidates)
                              :else nil)
               "DIR" "UPLOAD" verb)
        members [:host-transfer (first (sides side)) alias :users]
        scope (cond (= verb "EXISTS") [side alias] (= alias "DEFAULT") [] :else [alias])
        rule [op scope "ANY"]]
    (check (and (get-in db [:users uid]) (not (#{"MAIN" "OPERATOR" "SYSLOG" "EPROP"} uid)))
           "Unknown or reserved account")
    (check (and (sides side) (<= (count args) (if qualified? 2 1))
                (re-matches #"[A-Z][A-Z0-9_-]{0,31}" alias)
                (or (= alias "DEFAULT") (set? (get-in db members))))
           "Expected an existing alias or DEFAULT. Qualify ambiguous EXISTS with UPLOAD or DOWNLOAD.")
    (if (and (not grant?) (empty? args))
      (cond-> (update-in db path #(set (remove (fn [[action]] (= op action)) %)))
        (= verb "UPLOAD") (clean-user uid))
      ;; Only upload grants use the legacy membership list. Adding DIR must
      ;; never extend an existing unscoped UPLOAD grant to another alias.
      (cond-> (update-in db path (fnil (if grant? conj disj) #{}) rule)
        (and (= verb "UPLOAD") (not= alias "DEFAULT"))
        (update-in members (if grant? conj disj) uid)))))


(defn scheme-trusted?
  "Apply live account overrides before the legacy launcher defaults."
  [db uid]
  (let [account (get-in db [:users uid])]
    (and account
         (if (contains? account :scheme48-trusted)
           (true? (:scheme48-trusted account))
           (boolean (some #(= uid (s/upper-case (s/trim %)))
                          (s/split (or (System/getenv "ESA390_S48_USERS") "MAIN") #",")))))))

(defn ^{:static true :edit "2026-12-29"} execute
  "Return the proposed directory and response. The caller owns authorization, locking and commit."
  [base db line]
  (let [line (s/trim line)
        policy (:host-transfer db)
        [verb who side id tail & more :as words] (s/split (s/upper-case line) #"\s+")
        [dirs root chosen] (sides side)
        valid? #(and (string? %) (re-matches #"[A-Z][A-Z0-9_-]{0,31}" %))
        entry (get-in policy [dirs id])]
    (check (map? policy) "Missing HOST policy. Start this release once.")
    (check (command? line) "Unknown HOST command")
    (cond
      (or (and (= verb "QUERY") (= side "SCHEME48"))
          (and (#{"GRANT" "REVOKE"} verb) (= side "HOST") (= id "SCHEME48")))
      (let [uid (if (= verb "QUERY") id who)]
        (check (and (= 4 (count words)) (get-in db [:users uid])
                    (not (#{"SYSLOG" "EPROP"} uid)))
               "Expected an existing user for HOST SCHEME48")
        (let [next (if (= verb "QUERY") db
                     (assoc-in db [:users uid :scheme48-trusted] (= verb "GRANT")))]
          [next (str "HOST SCHEME48 " uid (if (scheme-trusted? next uid) " TRUSTED" " DENIED"))]))
      (and (#{"GRANT" "REVOKE"} verb) (= side "QUERY"))
      (do (check (and (= 4 (count words)) (= id "HOST") (get-in db [:users who])
                      (not (#{"MAIN" "OPERATOR" "SYSLOG" "EPROP"} who))) "Expected ordinary user and QUERY HOST")
          (let [next (update-in db [:users who :grants] (fnil (if (= verb "GRANT") conj disj) #{})
                                ["QUERY HOST" [] "ANY"])]
            [next (rights/describe-user next who)]))
      (= verb "QUERY")
      (do (check (<= (count words) 3) "QUERY HOST [UPLOAD|DOWNLOAD]") [db (listing policy side)])
      (#{"GRANT" "REVOKE"} verb)
      (let [next (permission db (= verb "GRANT") who id (drop 4 words))]
        [next (rights/describe-user next who)])
      :else
      (do (check (and dirs (valid? id)) "Expected UPLOAD or DOWNLOAD and an alias")
          (case verb
            "DEFINE"
            (let [raw (nth (s/split line #"\s+" 5) 4 "")
                  [_ quoted plain mode] (re-matches #"(?i)(?:\"([^\"]+)\"|([^\"\r\n]+?))(?:\s+(PRIVATE|SHARED))?" raw)
                  path (or quoted plain)
                  mode (if mode (s/upper-case mode) (get entry :mode "PRIVATE"))]
              (check (and path (not= id "DEFAULT") (not (re-find #"[\r\n]" path)))
                     "DEFINE HOST direction alias directory [PRIVATE|SHARED]")
              (check (or (nil? entry) (not= path (:path entry)) (not= mode (get entry :mode "PRIVATE")))
                     "Alias already has this directory and mode")
              (directory base path nil)
              [(assoc-in db [:host-transfer dirs id]
                         (assoc (or entry {:users #{"MAIN" "OPERATOR"}}) :path path :mode mode))
               (str (if entry "REDEFINED" "DEFINED") " HOST " side " " id " " mode)])
            "SET"
            (if (= "DEFAULT" id)
              (do (check (and (valid? tail) (empty? more)) "SET HOST direction DEFAULT alias")
                  (if (= tail "DEFAULT")
                    (check (string? (policy root)) "Missing original root")
                    (let [v (get-in policy [dirs tail])]
                      (check v "Unknown alias")
                      (directory base (:path v) nil)))
                  [(update db :host-transfer #(if (= tail "DEFAULT") (dissoc % chosen) (assoc % chosen tail)))
                   (str "HOST " side " DEFAULT " tail)])
              (do (check (and entry (#{"PRIVATE" "SHARED"} tail) (empty? more))
                         "SET HOST direction alias PRIVATE|SHARED")
                  (directory base (:path entry) nil)
                  [(assoc-in db [:host-transfer dirs id :mode] tail)
                   (str "HOST " side " " id " " tail)]))
            "DELETE"
            (do (check (and (= 4 (count words)) entry (not= id "DEFAULT")) "Unknown alias or extra operands")
                (check (not= id (policy chosen)) "Select a different default first")
                [(discard-alias (update-in db [:host-transfer dirs] dissoc id) side id)
                 (str "REMOVED HOST ALIAS " side " " id)]))))))
