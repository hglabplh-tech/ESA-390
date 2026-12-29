;; host_policy.clj — Shared CP and offline administration. See HOST.md.
(ns esa390.host-policy
  (:require [clojure.string :as s] [esa390.rights :as rights])
  (:import [java.nio.file Files Path LinkOption]))


(def sides {"UPLOAD" [:upload-dirs :upload-root :upload-default]
            "DOWNLOAD" [:download-dirs :download-root :download-default]})


(defn ^{:static true :edit "2026-12-29"} command?
  "Recognize only HOST administration, leaving other CP and CMS operands alone."
  [line]
  (boolean (re-find #"(?i)^(?:(?:DEFINE|SET|QUERY|DELETE)\s+HOST|(?:GRANT|REVOKE)\s+\S+\s+HOST\s+UPLOAD)(?:\s|$)" (s/trim line))))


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
                       " " (:path v) " USERS " (s/join "," (sort (:users v))))))))


(defn ^{:static true :edit "2026-12-29"} clean-user
  "Prevent a recreated account from inheriting alias membership."
  [db uid]
  (reduce (fn [d side]
            (reduce-kv (fn [d k entry]
                         (if (contains? (:users entry) uid)
                           (update-in d [:host-transfer side k :users] disj uid) d))
                       d (get-in d [:host-transfer side] {})))
          db [:upload-dirs :download-dirs]))


(defn- ^{:static true :edit "2026-12-29"} permission
  "Keep explicit alias grants separate from the legacy default-inbox grant."
  [db grant? uid alias]
  (let [verb (if grant? "GRANT" "REVOKE")
        path [:users uid :grants]
        rule ["HOST UPLOAD" [alias] "ANY"]
        members [:host-transfer :upload-dirs alias :users]]
    (check (and (get-in db [:users uid]) (not (#{"MAIN" "OPERATOR" "SYSLOG" "EPROP"} uid)))
           "Unknown or reserved account")
    (if alias
      (do (check (set? (get-in db members)) "Unknown upload alias")
          (-> db (update-in path (fnil (if grant? conj disj) #{}) rule)
              (update-in members (if grant? conj disj) uid)))
      (if grant? (rights/change db verb uid ["HOST" "UPLOAD"])
        (-> db (update-in path #(set (remove (fn [[op]] (= op "HOST UPLOAD")) %)))
            (clean-user uid))))))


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
      (= verb "QUERY")
      (do (check (<= (count words) 3) "QUERY HOST [UPLOAD|DOWNLOAD]") [db (listing policy side)])
      (#{"GRANT" "REVOKE"} verb)
      (do (check (and (empty? more) (or (nil? tail) (and (valid? tail) (not= "DEFAULT" tail))))
                 "GRANT|REVOKE userid HOST UPLOAD [alias]")
          (let [next (permission db (= verb "GRANT") who tail)]
            [next (rights/describe-user next who)]))
      :else
      (do (check (and dirs (valid? id)) "Expected UPLOAD or DOWNLOAD and an alias")
          (case verb
            "DEFINE"
            (let [raw (nth (s/split line #"\s+" 5) 4 nil)
                  path (or (second (re-matches #"\"([^\"]+)\"" (or raw ""))) raw)]
              (check (and path (not (re-find #"[\r\n\"]" path)) (not= id "DEFAULT") (nil? entry))
                     "Expected a new alias and directory")
              (directory base path nil)
              [(assoc-in db [:host-transfer dirs id] {:path path :users #{"MAIN" "OPERATOR"}})
               (str "DEFINED HOST " side " " id)])
            "SET"
            (do (check (and (= "DEFAULT" id) (valid? tail) (empty? more)) "SET HOST direction DEFAULT alias")
                (if (= tail "DEFAULT")
                  (check (string? (policy root)) "Missing original root")
                  (let [v (get-in policy [dirs tail])]
                    (check v "Unknown alias")
                    (directory base (:path v) nil)))
                [(update db :host-transfer #(if (= tail "DEFAULT") (dissoc % chosen) (assoc % chosen tail)))
                 (str "HOST " side " DEFAULT " tail)])
            "DELETE"
            (do (check (and (= 4 (count words)) entry (not= id "DEFAULT")) "Unknown alias or extra operands")
                (check (not= id (policy chosen)) "Select a different default first")
                [(cond-> (update-in db [:host-transfer dirs] dissoc id)
                   (= side "UPLOAD")
                   (update :users (fn [users]
                                    (into {} (for [[uid user] users]
                                               [uid (if (:grants user)
                                                      (update user :grants disj ["HOST UPLOAD" [id] "ANY"]) user)])))))
                 (str "REMOVED HOST ALIAS " side " " id)]))))))
