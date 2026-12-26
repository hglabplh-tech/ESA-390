;; schema.clj — Offline prototypes and structural reverse engineering.
;; MIGRATION.md
(ns esa390.admin.schema
  (:require [clojure.set :as sets] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-25"} check
  "Fail closed on an invalid document or failed precondition."
  [condition message]
  (when-not condition (throw (ex-info message {}))))


(defn ^{:static true :edit "2026-12-25"} valid-id?
  "Configuration IDs are deliberately distinct from disk format identifiers."
  [x]
  (and (string? x) (boolean (re-matches #"VM-CFG-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}" x))))


(def ^{:static true :edit "2026-12-25"} private-keys
  "Opaque subtrees are preserved, including credential verifiers and guest data."
  #{:credential :password :secret :lines :notes :login-screen :phases :decks :c-library :token :salt :hash})


(defn ^{:static true :edit "2026-12-25"} kind
  "Represent an observed value by a placeholder. No production scalar is exported."
  [x]
  (cond (nil? x) :dummy/nil (string? x) :dummy/string (keyword? x) :dummy/keyword
        (boolean? x) :dummy/boolean (integer? x) :dummy/integer (number? x) :dummy/number
        (uuid? x) :dummy/uuid (map? x) :dummy/map (vector? x) :dummy/vector
        (set? x) :dummy/set (list? x) :dummy/list :else :dummy/opaque))


(defn- ^{:static true :edit "2026-12-25"} prototype
  "Define a repeatable scope with typed dummy fields and an optional selector."
  [path fields & [where]]
  {:path path :fields fields :where (or where {})})


(def ^{:static true :edit "2026-12-25"} registry
  "Cover optional machine structures even when the lab has no examples yet."
  (let [u [:users :*] d [:users :* :disks :*]
        user {:role :dummy/string :system :dummy/keyword :credential :migration/preserve
              :storage :dummy/integer :max :dummy/integer :protected :dummy/boolean
              :delegate :dummy/string :disks :dummy/map :pf-profiles :dummy/map
              :grants :dummy/set :spool-options :dummy/map :drained :dummy/map}
        disk {:source :dummy/vector :mode :dummy/string :volume :dummy/string :start :dummy/integer :length :dummy/integer}
        vol {:kind :dummy/keyword :path :dummy/string :units :dummy/integer :vm-version :migration/preserve}
        spool {:owner :dummy/string :from :dummy/string :queue :dummy/keyword :id :dummy/integer
               :class :dummy/string :held? :dummy/boolean :copies :dummy/integer
               :records :dummy/integer :lines :migration/preserve}]
    (merge
     {:machine (prototype [] {:codepage :dummy/string :users :dummy/map :volumes :dummy/map
                              :notes :migration/preserve :login-screen :migration/preserve
                              :spool :dummy/map :mvs-accounts :dummy/map})
      :user (prototype u user) :operator (prototype u user {:role "OPERATOR"})
      :service (prototype u user {:role "SERVICE"})
      :cms (prototype u user {:system :cms})
      :mvs (prototype (conj u :mvs) {:address :dummy/string :serial :dummy/string :sender :dummy/string :path :dummy/string})
      :vse (prototype (conj u :vse) {:address :dummy/string :serial :dummy/string :senders :dummy/set :vsam-volumes :dummy/map})
      :cics (prototype (conj u :cics) {:transactions :dummy/map :owner :dummy/string})
      :transaction (prototype (into u [:cics :transactions :*]) {})
      :owned (prototype d disk {:selector/assignment :owned})
      :linked (prototype d disk {:selector/assignment :linked})
      :disk (prototype d disk) :read-only (prototype d disk {:mode "R"})
      :writable (prototype d disk {:mode "RW"})
      :rights (prototype u {:grants :dummy/set})
      :spool (prototype [:spool :*] spool)
      :volume (prototype [:volumes :*] vol)
      :drained (prototype (conj u :drained) {:reader :dummy/boolean :punch :dummy/boolean :printer :dummy/boolean})
      :vsam (prototype [:volumes :*] (assoc vol :vsam :dummy/boolean) {:vsam true})
      :pf (prototype (into u [:pf-profiles :*])
                     (into {} (for [i (range 1 25)] [(keyword (str "pf" i)) :dummy/string])))}
     (into {} (for [k [:fba :ckd :eckd :jcl]] [k (prototype [:volumes :*] vol {:kind k})]))
     (into {} (for [q [:reader :printer :punch]]
                [q (prototype [:spool :*] spool {:queue q})]))
     (into {} (for [q [:reader :printer :punch]]
                [(keyword (str (name q) "-options"))
                 (prototype (into u [:spool-options q])
                            {:class :dummy/string :hold :dummy/boolean :to :dummy/string :copies :dummy/integer})])))))


(defn ^{:static true :edit "2026-12-25"} matching
  "Expand wildcards over map keys or vector indices. Filters apply to the selected record."
  [db path where]
  (letfn [(walk [v p [k & more :as ks]]
            (cond (empty? ks) (when (and (map? v) (every? (fn [[a b]] (if (= a :selector/assignment)
                             (= b (if (= (:source v) [(second p) (last p)]) :owned :linked))
                             (and (contains? v a) (= b (get v a))))) where)) [p])
                  (= k :*) (mapcat #(walk (get v %) (conj p %) more)
                                   (cond (map? v) (sort-by pr-str (keys v)) (vector? v) (range (count v)) :else []))
                  (or (map? v) (vector? v)) (walk (get v k) (conj p k) more)))]
    (vec (walk db [] path))))


(defn- ^{:static true :edit "2026-12-25"} inventory
  "Collect type unions at each anonymized path, including mixed or empty collections."
  [db]
  (let [found (atom {})]
    (letfn [(walk [v path]
              (swap! found update path (fnil conj #{}) (kind v))
              (cond (map? v)
                    (doseq [[k child] v]
                      (let [p (conj path (if (keyword? k) k :*))]
                        (if (private-keys k) (swap! found assoc p #{:migration/preserve})
                          (walk child p))))
                    (coll? v) (doseq [x v] (walk x (conj path :*)))))]
      (walk db [])
      (into (sorted-map-by #(compare (pr-str %1) (pr-str %2))) @found))))


(defn ^{:static true :edit "2026-12-25"} skeleton
  "Combine registry defaults with the union of observed keys in every prototype."
  [db]
  {:skeleton-version 1 :configuration-version (:configuration-version db)
   :templates
   (into (sorted-map)
         (for [[id {:keys [path where fields] :as template}] registry]
           [id (assoc template :fields
                      (into (sorted-map)
                            (reduce (fn [m p]
                                      (merge (into {} (for [[k v] (get-in db p) :when (keyword? k)]
                                                        [k (if (private-keys k) :migration/preserve (kind v))])) m))
                                    fields (matching db path where))))]))
   :observed (inventory db) :operations []})


(defn ^{:static true :edit "2026-12-25"} validate!
  "Reject changed selectors, missing template groups and unsupported skeleton formats."
  [doc]
  (check (and (every? #{:skeleton-version :configuration-version :templates :observed :operations :description} (keys doc))
              (= 1 (:skeleton-version doc)) (valid-id? (:configuration-version doc))
              (vector? (:operations doc)) (map? (:observed doc))
              (sets/subset? (set (keys registry)) (set (keys (:templates doc))))) "Invalid skeleton")
  (doseq [[k {:keys [path where fields] :as template}] (:templates doc)]
    (check (and (= #{:path :where :fields} (set (keys template))) (keyword? k) (vector? path) (map? where) (map? fields) (every? keyword? (keys fields))
                (or (not (registry k)) (= [path where] ((juxt :path :where) (registry k)))))
           (str "Invalid template " k)))
  doc)


(defn ^{:static true :edit "2026-12-25"} dummy?
  "Placeholders may describe a field but must never become live data."
  [x]
  (boolean (some #(and (keyword? %) (#{"dummy" "migration"} (namespace %))) (tree-seq coll? seq x))))


(defn ^{:static true :edit "2026-12-25"} diff
  "Compare template fields. A missing field is a warning, never an implicit deletion."
  [a b]
  (validate! a) (validate! b)
  (check (= (:observed a) (:observed b)) "The observed inventory is read-only")
  (check (sets/subset? (set (keys (:templates a))) (set (keys (:templates b)))) "Missing template")
  (vec
   (for [[id {:keys [path fields where]}] (:templates b)
         :let [old (get-in a [:templates id :fields] {})]
         k (sort (sets/union (set (keys old)) (set (keys fields))))
         :when (or (not= (contains? old k) (contains? fields k)) (not= (old k) (fields k)))]
     (cond-> {:path (conj path k) :where where
              :op (cond (not (contains? fields k)) :omitted (not (contains? old k)) :default :else :set)}
       (contains? fields k) (assoc :value (fields k))))))


(defn ^{:static true :edit "2026-12-25"} plan
  "Translate intentional edits and explicit operations into one versioned transition."
  [a b]
  (let [changes (diff a b)]
    (check (not= (:configuration-version a) (:configuration-version b)) "Give the target a new configuration ID")
    (check (not-any? #(= :omitted (:op %)) changes) "Keep omitted fields and express deletion with :remove")
    (check (not-any? #(dummy? (:value %)) changes) "Replace changed placeholders with concrete values")
    {:migration-version 1 :from-version (:configuration-version a) :to-version (:configuration-version b)
     :operations (into changes (:operations b))}))
