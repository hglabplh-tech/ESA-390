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


(defn ^{:static true :edit "2026-12-25"} -main
  "Run independently from the VM tests."
  [& _]
  (let [summary (run-tests 'esa390.admin.tests)]
    (when-not (successful? summary) (System/exit 1))))
