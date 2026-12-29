;; host_transfer.clj — Restricted CMS REXX transfers for one authenticated session.
;; HOST.md
(ns esa390.host-transfer
  (:require [esa390.host-policy :as hp] [clojure.string :as s] [esa390.cp :as cp] [esa390.transfer :as transfer])
  (:import [java.nio.file Files Path LinkOption OpenOption FileAlreadyExistsException
            NoSuchFileException AccessDeniedException InvalidPathException]))


(defn- ^{:static true :edit "2026-12-26"} require!
  "Reject a failed precondition without exposing local paths in guest diagnostics."
  [ok rc]
  (when-not ok (throw (ex-info "HOST" {:rc rc}))))


(defn- ^{:static true :edit "2026-12-26"} directory
  "Resolve trusted configuration relative to the locked state. Reject linked components."
  [host configured inbox]
  (hp/directory (.getParent ^Path (:path host)) configured inbox))


(defn- ^{:static true :edit "2026-12-26"} safe-name?
  "Keep the guest namespace flat and exclude hidden names, streams and device aliases."
  [name]
  (and (re-matches #"[\p{L}\p{N}_@$#-][\p{L}\p{N}_@$# .+-]{0,199}" name)
       (not (re-find #"(?i)^(CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9]) *(\.|$)|[. ]$" name))))


(defn- ^{:static true :edit "2026-12-26"} unquote-name
  "Accept a single optional pair of double quotes."
  [text]
  (or (second (re-matches #"\"([^\"]+)\"" text)) text))


(defn- ^{:static true :edit "2026-12-26"} local-file
  "Accept only direct children. Absolute paths must identify the configured directory."
  [^Path root text]
  (let [name (unquote-name text)
        file (.resolve root ^String name)]
    (require! (and (= root (.getParent file)) (safe-name? (str (.getFileName file)))
                   (not (Files/isSymbolicLink file))) 12)
    file))


(defn- ^{:static true :edit "2026-12-26"} regular?
  "Ignore directories, pipes and symbolic links."
  [file]
  (Files/isRegularFile file (into-array LinkOption [LinkOption/NOFOLLOW_LINKS])))


(defn- ^{:static true :edit "2026-12-26"} listing
  "Match a simple glob and bound memory use before creating a REXX stem."
  [^Path root pattern]
  (let [glob (unquote-name (or pattern "*"))]
    (require! (and (re-matches #"[\p{L}\p{N}_@$# .*?+-]{1,128}" glob)
                   (<= (count (filter #{\*} glob)) 3)) 16)
    (with-open [stream (Files/newDirectoryStream root ^String glob)]
      (let [rows (->> (iterator-seq (.iterator stream))
                      (filter regular?) (map #(str (.getFileName ^Path %)))
                      (filter safe-name?) (take 4097) vec)]
        (require! (<= (count rows) 4096) 28)
        {:rc 0 :lines (vec (sort rows))}))))


(defn- ^{:static true :edit "2026-12-26"} convert
  "Translate codec failures to a guest return code without leaking host details."
  [f]
  (try (second (f)) (catch Exception _ (require! false 20))))


(defn- ^{:static true :edit "2026-12-26"} copy-member
  "Validate the live disk assignment before any file lookup. Only administrators may replace."
  [host tok me policy admin? upload? args]
  (let [[_ n t m fmt replace path]
        (re-matches #"(?i)([A-Z0-9@$#]{1,8})\s+([A-Z0-9@$#]{1,8})\s+([A-Z])1?\s+(?:(AUTO|UTF8|UTF-8|TEXT273|TEXT|ASCII273|ASCII|BINARY|DECK|RAW)\s+)?(?:(REPLACE)\s+)?(.+)" (or args ""))]
    (require! path 16)
    (require! (or (not replace) (and upload? admin? (true? (:allow-replace policy)))) 12)
    (let [mode (s/upper-case m) id (s/upper-case (str n " " t " " mode))
          codec (s/upper-case (or fmt "AUTO"))
          [address disk] (get-in me [:modes mode])]
      (require! (and disk (or (not upload?) (and (= "RW" (:mode disk))
                                           (not (contains? (:read-modes me) mode))))
                     (or admin? (let [db @(:state host)
                                      current (get-in db [:users (:uid me) :disks address])]
                                  (and (= [(:uid me) address] (:source disk))
                                       (= disk (merge (get-in db [:volumes (:volume current)]) current)))))) 12)
      (require! (not (and upload? (= codec "RAW"))) 16)
      (let [dir (directory host (if upload? (:upload-root policy) (:download-root policy))
                           (when-not admin? (:uid me)))
            file (local-file dir path)
            present (some #{id} (cp/command! host tok (str "FILELIST " mode)))]
        (if upload?
          (do
            (require! (or replace (not present)) 4)
            (require! (regular? file) 8)
            (let [bytes (with-open [in (Files/newInputStream file (into-array OpenOption [LinkOption/NOFOLLOW_LINKS]))]
                          (.readNBytes in 4194305))]
              (require! (<= (alength bytes) 4194304) 28)
              (cp/write-member! host tok id (convert #(transfer/pack bytes id codec)))))
          (do
            (require! present 8)
            (require! (not (Files/exists file (into-array LinkOption [LinkOption/NOFOLLOW_LINKS]))) 4)
            (let [member (cp/stored-member host tok id)]
              (transfer/publish! file (convert #(transfer/unpack member codec))))))
        {:rc 0}))))


(defn- ^{:static true :edit "2026-12-27"} selected-root
  "Named directories narrow the current CP authority. Never retain a resolved path."
  [policy side alias uid]
  (if (= alias "DEFAULT")
    (get policy side)
    (let [entry (get-in policy [(if (= side :upload-root) :upload-dirs :download-dirs) alias])]
      (require! (and (map? entry) (set? (:users entry)) (or (nil? uid) (contains? (:users entry) uid))) 12)
      (:path entry))))


(defn- ^{:static true :edit "2026-12-27"} select-directory!
  "Switch one direction for this EXEC only, after validating access and availability."
  [host policy selection uid admin? grant? args]
  (let [[_ direction alias] (re-matches #"(UPLOAD|DOWNLOAD)\s+([A-Z][A-Z0-9_-]{0,31})" (s/upper-case (or args "")))
        upload? (= direction "UPLOAD") side (if upload? :upload-root :download-root)]
    (require! alias 16)
    (require! (or admin? (some #(grant? % side alias) (if upload? ["UPLOAD" "DIR" "EXISTS"] ["DOWNLOAD" "EXISTS"]))) 12)
    (directory host (selected-root policy side alias (when admin? uid)) (when-not admin? uid))
    (swap! selection assoc side alias)
    {:rc 0}))


(defn ^{:static true :edit "2026-12-26"} issue
  "Resolve the current principal and grants for every command under the CP monitor."
  [host tok line selection]
  (locking host
    (try
      (let [me (get @(:live host) tok) uid (:uid me) db @(:state host)
            policy (:host-transfer db) users (:users policy)
            admin? (and (#{"MAIN" "OPERATOR"} uid) (set? users) (contains? users uid))
            grants (get-in db [:users uid :grants] #{})
            grant? (fn [operation direction selected]
                     (let [scope (if (= selected "DEFAULT") [] [selected])
                           rule? (fn [op args] (contains? grants [(str "HOST " op) args "ANY"]))]
                       (case operation
                         "UPLOAD" (and (or (empty? scope)
                                           (contains? (get-in policy [:upload-dirs selected :users]) uid))
                                       (or (rule? "UPLOAD" []) (rule? "UPLOAD" scope)))
                         "EXISTS" (rule? "EXISTS" [(if (= direction :upload-root) "UPLOAD" "DOWNLOAD") selected])
                         ("DOWNLOAD" "DIR") (rule? operation scope)
                         false)))
            [verb args] (s/split (s/trim line) #"\s+" 2)
            op (s/upper-case verb)
            side (if (or (= op "DOWNLOAD")
                         (and (= op "EXISTS") (re-find #"(?i)^DOWNLOAD\s+" (or args ""))))
                   :download-root :upload-root)
            alias (get @selection side
                       (if admin?
                         (get policy (if (= side :upload-root) :upload-default :download-default) "DEFAULT")
                         "DEFAULT"))]
        (require! (and (string? uid) (re-matches #"[A-Z0-9@$#]{1,8}" uid) (true? (:enabled policy))
                       (or admin? (= op "USE") (grant? op side alias))) 12)
        (let [policy (if (#{"DIR" "EXISTS" "UPLOAD" "DOWNLOAD"} op)
                       (assoc policy side (selected-root policy side alias (when admin? uid)))
                       policy)]
         (case op
          "USE" (select-directory! host policy selection uid admin? grant? args)
          "MIGRATE" (let [[_ m action] (re-matches #"(?i)DATES\s+([A-Z])1?\s+(CHECK|APPLY)" (or args ""))]
                      (require! m 16)
                      (let [mode (s/upper-case m) apply? (= "APPLY" (s/upper-case action))
                            [total n] (cp/migrate-dates! host tok mode apply?)]
                        {:rc 0 :output [(format "DISK %s FILES %d %s %d" mode total
                                               (if apply? "UPDATED" "PENDING") n)]}))
          "DIR" (listing (directory host (:upload-root policy) (when-not admin? uid)) args)
          "EXISTS" (let [[_ side name] (re-matches #"(?i)(?:(UPLOAD|DOWNLOAD)\s+)?(.+)" (or args ""))
                         key (if (= "DOWNLOAD" (s/upper-case (or side ""))) :download-root :upload-root)]
                     (require! name 16)
                     {:rc (if (regular? (local-file (directory host (key policy) (when-not admin? uid)) name)) 0 8)})
          ("UPLOAD" "DOWNLOAD") (copy-member host tok me policy admin? (= op "UPLOAD") args)
          {:rc 16})))
      (catch NoSuchFileException _ {:rc 8})
      (catch AccessDeniedException _ {:rc 12})
      (catch InvalidPathException _ {:rc 16})
      (catch FileAlreadyExistsException _ {:rc 4})
      (catch Exception e
        {:rc (or (:rc (ex-data e))
                 (cond (re-find #"(?i)full|no space" (str (.getMessage e))) 28
                       (re-find #"target exists" (str (.getMessage e))) 4
                       :else 24))}))))
