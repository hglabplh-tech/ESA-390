;; tests.clj — Offline CLI regression tests with synthetic configuration.
;; MIGRATION.md
(ns esa390.admin.tests
  (:require [clojure.test :refer :all] [clojure.java.io :as io] [clojure.string :as s]
            [esa390.admin.schema :as schema] [esa390.admin.storage :as store]
            [esa390.admin.engine :as eng] [esa390.admin.cli :as cli]))


(def ^{:static true :edit "2026-12-25"} v1 "VM-CFG-10000000-0000-4000-8000-000000000001")


(def ^{:static true :edit "2026-12-25"} v2 "VM-CFG-10000000-0000-4000-8000-000000000002")


(def ^{:static true :edit "2026-12-25"} stamp
  {:vm-version "VM-VER-0208b3fb-ec51-4a31-94ce-3d8e288217f0" :vm-version-utc "2026-12-25T00:00:00Z"})


(def ^{:static true :edit "2026-12-25"} db
  (let [disk {:source ["MAIN" "191"] :mode "RW" :volume "PACK" :start 1 :length 8}]
    (merge stamp
           {:version 1 :configuration-version v1
            :volumes {"PACK" {:kind :fba :path "/PRIVATE-PATH" :units 40 :vm-version (:vm-version stamp)}}
            :users {"MAIN" {:role "USER" :disks {"191" disk} :storage 100 :credential {:secret "CREDENTIAL-SAMPLE"}}
                    "OPERATOR" {:role "OPERATOR" :disks {"195" (assoc disk :mode "R")}
                                :pf-profiles {:xedit {:pf1 "HIDDEN-COMMAND"}} :grants #{["RULE" [] "ANY"]}}}
            :spool {1 {:id 1 :owner "MAIN" :queue :reader :lines ["PRIVATE-DATA"] :records 1 :copies 1}}
            :notes {"MAIN" ["PERSONAL"]} :extra '("TEXT") :enabled false :n nil})))


(defn- ^{:static true :edit "2026-12-25"} step
  "Build a synthetic, data-only transition."
  [a b ops] {:migration-version 1 :from-version a :to-version b :operations ops})


(deftest ^{:doc "Check anonymity, registry completeness and non-destructive template comparison."} templates
  (let [old (schema/skeleton db) new (-> old (assoc :configuration-version v2)
                                        (assoc-in [:templates :fba :fields :block-size] 512))
        p (schema/plan old new)
        [out log] (eng/simulate db [p])]
    (doseq [secret ["CREDENTIAL-SAMPLE" "PERSONAL" "PRIVATE-DATA" "PRIVATE-PATH" "HIDDEN-COMMAND" "MAIN" "PACK"]]
      (is (not (s/includes? (pr-str old) secret))))
    (doseq [k [:ckd :eckd :vsam :reader :printer :punch :linked :owned :operator :pf :rights :mvs :vse :cics]]
      (is (contains? (:templates old) k)))
    (is (= 512 (get-in out [:volumes "PACK" :block-size])))
    (is (= 1 (get-in log [0 :operations 0 :matched])))
    (is (= (:users db) (:users out)))
    (is (thrown? Exception (schema/plan old (update-in new [:templates :user :fields] dissoc :role))))
    (is (= 1 (count (schema/matching db [:users :* :disks :*] {:selector/assignment :linked}))))))


(deftest ^{:doc "Exercise ordered multi-hop operations, collisions and protected fields."} transformations
  (let [a (step v1 v2 [{:op :add :path [:value] :value "42"}
                       {:op :convert :path [:value] :type :integer}
                       {:op :rename :path [:value] :to :number}
                       {:op :default :path [:number] :value 0}
                       {:op :copy :path [:number] :to [:second]}
                       {:op :replace :path [:second] :old 42 :new 43}
                       {:op :move :path [:second] :to :moved}
                       {:op :assert :path [:moved] :value 43}
                       {:op :remove :path [:moved]}])
        b (step v2 (cli/expected) [{:op :validate :path [:number] :type :integer}
                                    {:op :preserve :path [:notes]}
                                    {:op :add :path [:demo] :value {:a 1}}
                                    {:op :merge :path [:demo] :value {:b 2}}])
        chain (eng/chain [b a] v1 (cli/expected))
        out (first (eng/simulate db chain))]
    (is (= [a b] chain))
    (is (= 42 (:number out)))
    (is (= {:a 1 :b 2} (:demo out)))
    (is (= (:notes db) (:notes out)))
    (is (not (contains? out :moved)))
    (is (thrown? Exception (eng/chain [a a] v1 v2)))
    (is (thrown? Exception (eng/chain [a] v1 (cli/expected))))
    (is (thrown? Exception (eng/chain [a (step v2 v1 [])] v1 (cli/expected))))
    (doseq [bad [{:op :rename :path [:users] :to :volumes}
                 {:op :set :path [:users :* :credential] :value nil}
                 {:op :set :path [:spool 1 :lines] :value []}
                 {:op :set :path [:volumes :* :kind] :value :eckd}
                 {:op :remove :path [:users "OPERATOR" :disks "195" :mode]}
                 {:op :set :path [:enabled] :value :dummy/string}
                 {:op :assert :path [:version] :value 9}]]
      (is (thrown? Exception (eng/simulate db [(step v1 v2 [bad])]))))))


(deftest ^{:doc "Prove dry-run isolation, exclusive locking, backup integrity and guarded rollback."} persistence
  (let [root (.toFile (java.nio.file.Files/createTempDirectory "ESA admin " (make-array java.nio.file.attribute.FileAttribute 0)))
        cp (io/file root "cp.edn") state (io/file root "state.edn") disk (io/file root "main.fba")
        text (str (pr-str db) "\n") plan (io/file root "plan.edn")
        cmd #(cli/command ["MIGRATE" % (str root) (str plan)])]
    (try
      (spit cp text) (spit disk "NO DISK WRITES")
      (spit state (pr-str (assoc stamp :phase :stopped :generation 123)))
      (spit plan (pr-str (step v1 (cli/expected) [{:op :add :path [:test] :value 123}])))
      (is (= :possible (:status (cmd "CHECK"))))
      (is (= text (slurp cp)))
      (is (not (.exists (io/file root "migration"))))
      (with-open [raf (java.io.RandomAccessFile. (io/file root "directory.lock") "rw") l (.lock (.getChannel raf))]
        (is (thrown? Exception (cmd "APPLY"))))
      (let [backup (:backup (cmd "APPLY")) after (slurp cp)
            rollback #(cli/command ["MIGRATE" "ROLLBACK" (str root) backup])]
        (is (= 123 (:test (store/document cp))))
        (is (= :current (:status (cmd "APPLY"))))
        (with-open [z (java.util.zip.ZipFile. backup)]
          (is (= #{"manifest.edn" "cp.edn" "state.edn" "plans.edn"} (set (map #(.getName %) (enumeration-seq (.entries z)))))))
        (spit cp (str after " "))
        (is (thrown? Exception (rollback)))
        (spit cp after)
        (is (= :committed (:status (rollback))))
        (is (= text (slurp cp)))
        (is (= 2 (count (cli/command ["MIGRATE" "HISTORY" (str root)]))))
        (is (= "NO DISK WRITES" (slurp disk))))
      (finally (doseq [f (reverse (file-seq root))] (io/delete-file f))))))


(deftest ^{:doc "Preserve all volumes, shared assignments and external TSO files and refuse destructive restores."} disk-backup
  (let [dir (.toFile (java.nio.file.Files/createTempDirectory "vm backup " (make-array java.nio.file.attribute.FileAttribute 0)))
        root (io/file dir "state") disk (io/file root "a.fba") ext (io/file dir "data.unusual")
        mvs (io/file dir "mvs.data") side (str "." (java.util.UUID/randomUUID) ".dasd")
        archive (io/file dir "offline.zip") clone (io/file dir "restored")
        command (fn [& args] (cli/command (mapv str args)))
        save #(command "backup" root archive)
        restore #(command "restore" archive clone)
        data (-> db (assoc :state-root (.getCanonicalPath root))
                 (assoc-in [:volumes "PACK" :path] (.getCanonicalPath disk))
                 (assoc-in [:volumes "EXT"] {:path (.getCanonicalPath ext) :kind :ckd})
                 (assoc-in [:volumes "SYS"] {:path (.getCanonicalPath mvs) :kind :jcl})
                 (assoc-in [:users "GUEST" :mvs] {:serial "SYS" :path (.getCanonicalPath mvs)}))]
    (try
      (.mkdir root)
      (spit (io/file root "cp.edn") (pr-str data))
      (spit (io/file root "state.edn") (pr-str (assoc stamp :phase :stopped)))
      (spit disk "local")
      (spit mvs "system")
      (spit (str mvs side) "private")
      (spit (io/file root "GUEST-CICS.img") "cics")
      (is (thrown? Exception (save)))
      (is (not (.exists archive)))
      (spit ext "external")
      (with-open [raf (java.io.RandomAccessFile. (io/file root "directory.lock") "rw") l (.lock (.getChannel raf))]
        (is (thrown? Exception (save))))
      (is (= 3 (:volumes (save))))
      (is (thrown? Exception (save)))
      (is (= :verified (:status (command "verify" archive))))
      (spit ext "newer")
      (is (thrown? Exception (command "restore" archive root)))
      (is (= :restored (:status (restore))))
      (is (thrown? Exception (restore)))
      (let [copy (store/document (io/file clone "cp.edn"))
            path #(get-in copy [:volumes % :path])]
        (is (= "local" (slurp (path "PACK"))))
        (is (= "external" (slurp (path "EXT"))))
        (is (= "newer" (slurp ext)))
        (is (= "system" (slurp (path "SYS"))))
        (is (= (path "SYS") (get-in copy [:users "GUEST" :mvs :path])))
        (is (= "private" (slurp (str (path "SYS") side))))
        (is (= "cics" (slurp (io/file clone "GUEST-CICS.img"))))
        (is (= (get-in data [:users "OPERATOR"]) (get-in copy [:users "OPERATOR"]))))
      (with-open [raf (java.io.RandomAccessFile. archive "rw")]
        (.seek raf (dec (.length raf))) (.write raf (int 0)))
      (is (thrown? Exception (command "verify" archive)))
      (is (thrown? Exception (command "restore" archive (io/file dir "bad"))))
      (is (not (.exists (io/file dir "bad"))))
      (finally (doseq [f (reverse (file-seq dir))] (io/delete-file f))))))


(deftest ^{:doc "Check every offline HOST verb, cross-process persistence and exclusive ownership."} host-commands
  (let [root (.toFile (java.nio.file.Files/createTempDirectory "ESA admin " (make-array java.nio.file.attribute.FileAttribute 0)))
        cp (io/file root "cp.edn") state (io/file root "state.edn")
        command (fn [& args] (cli/command (into ["HOST" (str root)] args)))
        policy {:enabled true :users #{"MAIN" "OPERATOR"} :upload-root "host-upload" :download-root "host-download"
                :allow-replace false :upload-dirs {} :download-dirs {}}
        src (io/file root "Mixed input") dest (io/file root "Saved output")]
    (try
      (.mkdir src) (.mkdir dest)
      (spit (io/file src "KEEP") "preserve")
      (spit cp (pr-str (-> db (assoc :host-transfer policy) (assoc-in [:users "DEV"] {:role "USER"}))))
      (spit state (pr-str (assoc stamp :phase :stopped :generation 123)))
      (with-open [raf (java.io.RandomAccessFile. (io/file root "directory.lock") "rw") l (.lock (.getChannel raf))]
        (is (thrown? Exception (command "DEFINE" "HOST" "UPLOAD" "SRC" "Mixed input"))))
      (command "DEFINE" "HOST" "UPLOAD" "SRC" "Mixed input")
      (command "DEFINE" "HOST" "DOWNLOAD" "OUT" (.getCanonicalPath dest))
      (command "SET" "HOST" "UPLOAD" "DEFAULT" "SRC")
      (command "SET" "HOST" "DOWNLOAD" "DEFAULT" "OUT")
      (command "GRANT" "DEV" "HOST" "UPLOAD" "SRC")
      (is (s/includes? (command "QUERY" "HOST") "SRC * Mixed input USERS DEV,MAIN,OPERATOR"))
      (is (s/includes? (command "QUERY" "HOST" "DOWNLOAD") "OUT * "))
      (is (not (s/includes? (command "QUERY" "HOST" "UPLOAD") "Saved output")))
      (let [before (slurp cp)]
        (is (thrown? Exception (command "DELETE" "HOST" "DOWNLOAD" "OUT")))
        (is (thrown? Exception (command "GRANT" "DEV" "HOST" "DOWNLOAD" "UNKNOWN")))
        (is (thrown? Exception (command "SET" "HOST" "UPLOAD" "DEFAULT" "UNKNOWN")))
        (is (thrown? Exception (command "DEFINE" "HOST" "UPLOAD" "BAD" ".")))
        (is (= before (slurp cp))))
      (command "REVOKE" "DEV" "HOST" "UPLOAD" "SRC")
      (is (empty? (get-in (store/document cp) [:users "DEV" :grants])))
      (command "GRANT" "DEV" "HOST" "UPLOAD" "SRC")
      (doseq [[side alias] [["UPLOAD" "SRC"] ["DOWNLOAD" "OUT"]]]
        (command "SET" "HOST" side "DEFAULT" "DEFAULT")
        (command "DELETE" "HOST" side alias))
      (is (= policy (:host-transfer (store/document cp))))
      (is (empty? (get-in (store/document cp) [:users "DEV" :grants])))
      (is (= "preserve" (slurp (io/file src "KEEP"))))
      (finally (doseq [f (reverse (file-seq root))] (io/delete-file f))))))


(deftest ^{:doc "Check HOST discovery and export rules with alias collisions, bare verbs and offline cleanup."} host-discovery
  (let [root (.toFile (java.nio.file.Files/createTempDirectory "ESA grants " (make-array java.nio.file.attribute.FileAttribute 0)))
        cp (io/file root "cp.edn")
        cmd (fn [& args] (cli/command (into ["HOST" (str root)] args)))
        rules #(get-in (store/document cp) [:users "HGLABPLH" :grants])
        grant (fn [& args] (apply cmd "GRANT" "HGLABPLH" "HOST" args))
        revoke (fn [& args] (apply cmd "REVOKE" "HGLABPLH" "HOST" args))]
    (try
      (spit (io/file root "state.edn") (pr-str (assoc stamp :phase :stopped)))
      (spit cp (pr-str (-> db (assoc :host-transfer {:enabled true :upload-dirs {} :download-dirs {}})
                           (assoc-in [:users "HGLABPLH"] {:grants #{}}))))
      (doseq [side ["UPLOAD" "DOWNLOAD"]]
        (.mkdir (io/file root side))
        (cmd "DEFINE" "HOST" side "WORK" side))
      (is (thrown? Exception (grant "EXISTS" "WORK")))
      (is (thrown? Exception (grant "DIR" "BAD")))
      (is (thrown? Exception (grant "DOWNLOAD" "WORK" "EXTRA")))
      (is (empty? (rules)))
      (cmd "GRANT" "HGLABPLH" "QUERY" "HOST")
      (is (= #{["QUERY HOST" [] "ANY"]} (rules)))
      (is (thrown? Exception (cmd "GRANT" "HGLABPLH" "QUERY" "HOST" "ALL")))
      (cmd "REVOKE" "HGLABPLH" "QUERY" "HOST")
      (is (empty? (rules)))
      (grant "DIR" "WORK")
      (grant "EXISTS" "UPLOAD" "WORK")
      (grant "DOWNLOAD" "WORK")
      (grant "EXISTS" "DOWNLOAD" "WORK")
      (is (= 4 (count (rules))))
      (doseq [side ["UPLOAD" "DOWNLOAD"]]
        (let [key (if (= side "UPLOAD") :upload-dirs :download-dirs)
              current #(get-in (store/document cp) [:host-transfer key "WORK"])
              original (rules)]
          (is (= "PRIVATE" (:mode (current))))
          (cmd "SET" "HOST" side "WORK" "SHARED")
          (is (= "SHARED" (:mode (current))))
          (.mkdir (io/file root (str side " New")))
          (cmd "DEFINE" "HOST" side "WORK" (str side " New"))
          (is (= (str side " New") (:path (current))))
          (is (= "SHARED" (:mode (current))))
          (is (thrown? Exception (cmd "DEFINE" "HOST" side "WORK" "absent" "PRIVATE")))
          (is (= "SHARED" (:mode (current))))
          (cmd "DEFINE" "HOST" side "WORK" side "PRIVATE")
          (is (= "PRIVATE" (:mode (current))))
          (is (= original (rules)))))
      (is (not (contains? (get-in (store/document cp) [:host-transfer :upload-dirs "WORK" :users]) "HGLABPLH")))
      (cmd "DELETE" "HOST" "UPLOAD" "WORK")
      (is (= #{["HOST DOWNLOAD" ["WORK"] "ANY"] ["HOST EXISTS" ["DOWNLOAD" "WORK"] "ANY"]} (rules)))
      (revoke "EXISTS" "WORK")
      (is (= 1 (count (rules))))
      (cmd "DELETE" "HOST" "DOWNLOAD" "WORK")
      (is (empty? (rules)))
      (doseq [op ["DOWNLOAD" "DIR" "EXISTS"]]
        (grant op)
        (is (= 1 (count (rules))))
        (revoke op)
        (is (empty? (rules))))
      (finally (doseq [f (reverse (file-seq root))] (io/delete-file f))))))


(defn ^{:static true :edit "2026-12-25"} -main
  "Run independently from the VM tests."
  [& _]
  (let [summary (run-tests 'esa390.admin.tests)]
    (when-not (successful? summary) (System/exit 1))))
