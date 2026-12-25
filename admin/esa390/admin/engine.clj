;; engine.clj — Pure, versioned transformations and integrity checks.
;; MIGRATION.md
(ns esa390.admin.engine
  (:require [esa390.admin.schema :as schema :refer [check]] [clojure.string :as s]))


(def ^{:static true :edit "2026-12-25"} locked
  "Identity and payload fields are outside configuration migration."
  (into schema/private-keys #{:vm-version :vm-version-utc :configuration-version :state-root
                             :version :ipl-installed :path :units :source :volume :start :length :vsam}))


(defn- ^{:static true :edit "2026-12-25"} writable!
  "Protect both leaf values and parent operations that would discard protected descendants."
  [path old]
  (check (and (seq path) (not-any? locked path)
              (not-any? #(and (map? %) (some locked (keys %))) (tree-seq coll? seq old)))
         (str "Protected configuration path " path)))


(defn- ^{:static true :edit "2026-12-25"} convert
  "Allow only named data conversions. No plan is evaluated as Clojure code."
  [x type]
  (case type
    :string (if (keyword? x) (name x) (str x))
    :keyword (do (check (and (string? x) (re-matches #"[A-Za-z][A-Za-z0-9_-]*" x)) "Invalid keyword") (keyword x))
    :integer (or (parse-long (str x)) (throw (ex-info "Invalid integer" {})))
    :boolean (case (str x) "true" true "false" false (throw (ex-info "Invalid boolean" {})))
    (:vector :list :set) (do (check (and (coll? x) (not (map? x))) "Expected collection")
                            (case type :vector (vec x) :list (apply list x) :set (set x)))
    (throw (ex-info "Unsupported conversion" {}))))


(defn- ^{:static true :edit "2026-12-25"} change
  "Apply one concrete operation with existence checks and collision protection."
  [db path {:keys [op value to old new type if-missing] :as spec}]
  (let [parent (pop path) k (peek path) record (get-in db parent)
        exists (contains? record k) x (record k)
        put #(assoc-in db path %)
        delete #(if (empty? parent) (dissoc db k) (update-in db parent dissoc k))]
    (when-not (#{:assert :validate :preserve} op)
      (writable! path x)
      (when (#{:add :set :merge :default :replace} op)
        (writable! path (if (= op :replace) new value))))
    (when-not (#{:add :default :set :preserve} op)
      (check exists (str "Missing field " path)))
    (case op
      :preserve db
      :default (if exists db (put value))
      :add (if (and exists if-missing) db (do (check (not exists) (str "Field exists " path)) (put value)))
      :set (put value)
      :replace (if (= old x) (put new) db)
      :remove (delete)
      :merge (do (check (and (map? value) (map? x)) "MERGE requires maps") (put (merge x value)))
      :convert (put (convert x type))
      (:move :copy :rename)
      (let [dest (if (vector? to) to (conj parent to))
            m (get-in db (pop dest))]
        (writable! dest nil)
        (check (and (map? m) (not (contains? m (peek dest)))
                    (not= path (vec (take (count path) dest)))) (str "Invalid or occupied destination " dest))
        (assoc-in (if (= op :copy) db (delete)) dest x))
      (:assert :validate)
      (do (check (and (or (not (contains? spec :value)) (= value x))
                      (or (not type) (= (name type) (name (schema/kind x))))
                      (or (not (:one-of spec)) (some #(= x %) (:one-of spec))))
                 (str "Precondition failed " path)) db))))


(defn ^{:static true :edit "2026-12-25"} validate-plan!
  "Reject malformed operations even when the target machine contains no matching devices."
  [p]
  (check (and (= 1 (:migration-version p)) (schema/valid-id? (:from-version p))
              (schema/valid-id? (:to-version p)) (not= (:from-version p) (:to-version p))
              (vector? (:operations p))) "Invalid versioned plan")
  (doseq [{:keys [op path to where type] :as spec} (:operations p)]
    (check (and (every? #{:op :path :to :value :old :new :type :if-missing :one-of :where} (keys spec))
                (vector? path) (seq path) (not= :* (peek path))
                (every? #(or (keyword? %) (string? %) (integer? %)) path)
                (or (nil? where) (map? where))
                (not (schema/dummy? spec))
                (case op
                  (:set :default :add :merge) (contains? spec :value)
                  :replace (and (contains? spec :old) (contains? spec :new))
                  :convert (#{:string :keyword :integer :boolean :vector :list :set} type)
                  (:rename :move :copy) (or (keyword? to) (string? to) (and (vector? to) (seq to) (not-any? #{:*} to)))
                  (:assert :validate) (or type (contains? spec :value) (seq (:one-of spec)))
                  (:remove :preserve) true false))
           (str "Invalid operation " op " at " path)))
  p)


(defn ^{:static true :edit "2026-12-25"} validate-db!
  "Validate references, shared extents, user storage and queue consistency."
  [{:keys [users volumes spool codepage] :as db}]
  (check (and (= 1 (:version db)) (map? users) (users "MAIN") (users "OPERATOR")
              (map? volumes) (or (nil? spool) (map? spool))
              (or (nil? codepage) (#{"037" "273" "1047" "1141"} codepage)))
         "Invalid CP schema, accounts or code page")
  (doseq [[_ v] volumes]
    (check (and (#{:ckd :eckd :jcl :fba} (:kind v)) (string? (:path v)) (pos-int? (:units v))
                (= (:vm-version db) (:vm-version v))) "Invalid volume metadata"))
  (doseq [[uid u] users]
    (check (and (map? u) (string? (:role u)) (map? (:disks u))
                (or (nil? (:storage u)) (and (pos-int? (:storage u)) (<= (:storage u) (:max u Long/MAX_VALUE)))))
           (str "Invalid user " uid))
    (doseq [[addr {:keys [volume source mode start length] :as d}] (:disks u)]
      (let [[owner dev] source master (get-in users [owner :disks dev])]
        (check (and (vector? source) (= 2 (count source)) (#{"R" "RW"} mode)
                    (or (= source [uid addr]) (= mode "R"))
                    (nat-int? start) (pos-int? length) (contains? volumes volume)
                    (<= (+ start length) (get-in volumes [volume :units]))
                    (= (select-keys d [:volume :start :length :source])
                       (select-keys master [:volume :start :length :source])))
               (str "Invalid disk assignment " uid " " addr)))))
  (doseq [[_ extents] (group-by :volume
                              (for [[uid u] users [addr d] (:disks u)
                                    :when (= [uid addr] (:source d))] d))
          [a b] (partition 2 1 (sort-by :start extents))]
    (check (<= (+ (:start a) (:length a)) (:start b)) "Overlapping disk assignments"))
  (doseq [[id entry] spool]
    (check (and (= id (:id entry)) (users (:owner entry)) (#{:reader :printer :punch} (:queue entry))
                (pos-int? (:copies entry)) (<= (:copies entry) 99) (vector? (:lines entry)) (= (:records entry) (count (:lines entry))))
           "Invalid spool entry"))
  db)


(defn ^{:static true :edit "2026-12-25"} chain
  "Follow one unambiguous chain to the ID shipped in the selected JAR."
  [plans from target]
  (doseq [p plans] (validate-plan! p))
  (loop [id from seen #{} result []]
    (if (= id target) result
      (let [candidates (filter #(= id (:from-version %)) plans)]
        (check (not (seen id)) "Migration cycle")
        (check (= 1 (count candidates)) (str "Expected one successor for " id ", found " (count candidates)))
        (recur (:to-version (first candidates)) (conj seen id) (conj result (first candidates)))))))


(defn ^{:static true :edit "2026-12-25"} simulate
  "Compute the new map and an operation report without touching storage."
  [db plans]
  (reduce
   (fn [[before log] p]
     (validate-plan! p)
     (check (= (:configuration-version before) (:from-version p)) "Plan does not start at current version")
     (let [[updated report]
           (reduce
            (fn [[current rows] {:keys [op path where] :as spec}]
              (let [parents (schema/matching current (pop path) where)
                    _ (check (or (seq parents) (and (some #{:*} path) (not (#{:assert :validate} op))))
                             (str "No target " path))
                    [result n] (reduce (fn [[acc n] parent]
                                         (let [after (change acc (conj parent (peek path)) spec)]
                                           [after (if (= acc after) n (inc n))])) [current 0] parents)]
                [result (conj rows {:op op :path path :matched (count parents) :changed n})]))
            [before []] (:operations p))
           after (assoc updated :configuration-version (:to-version p))]
       (check (= (update-vals (:volumes before) :kind) (update-vals (:volumes after) :kind))
              "Changing a physical disk type requires a separate image converter")
       (validate-db! after)
       [after (conj log {:from (:from-version p) :to (:to-version p) :operations report})]))
   [db []] plans))
