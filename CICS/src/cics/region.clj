;; region.clj — CICS task guidance and common resource pages.
;; CICS/COMMANDS.md
(ns cics.region
  (:refer-clojure :exclude [run!])
  (:require [esa390.rexx.vsamio :as vio] [esa390.state :as store] [esa390.host-io :as hio] [cics.compiler :as compiler] [esa390.panel-stream :as ps] [esa390.subsystem3270 :as term] [esa390.assets :as assets] [esa390.vsam :as vs] [esa390.dasd :as dasd] [clojure.java.io :as io] [cics.tables :as t :refer [check]] [clojure.string :as str]
            [cics.translate :as tr] [esa390.assembly :as asm] [esa390.cp :as cp]
            [esa390.interpreter :as vm] [esa390.cc :as cc] [esa390.svc :as svc])
  (:import [java.nio.file Files StandardCopyOption] [java.util.concurrent.locks ReentrantLock]))


(def ^{:static true :edit "2026-12-20"} build
  "Alias for compiler/build."
   compiler/build)


(defn ^{:static true :edit "2026-12-20"} open-region
  "Initialises a region with its own fair block and 4096 shared bytes."
  ([host] (open-region host (build)))
  ([host image]
   {:host host :image image :primary (get-in image [:tables :FCT 0 :dsname]) :records (atom (sorted-map)) :lock (ReentrantLock. true) :page (atom (vec (repeat 4096 0)))}))


(defn ^{:static true :edit "2026-12-20"} snapshot
  "Read a version of the region and decode active tasks, locks, journals and payloads."
  [{:keys [page records]}]
  (let [p @page rows (fn [k offset step n] (mapv #(t/unpack k p (+ offset (* % step))) (range n)))]
    {:file-state {:open? (zero? (p 20)) :enabled? (zero? (p 21))}
     :csa (t/unpack :CSA p 0)
     :tasks (filterv #(pos? (:task %)) (rows :TCA 32 80 8))
     :units (filterv #(pos? (:task %)) (rows :UOW 80 80 8))
     :locks (filterv #(pos? (:owner %)) (rows :ENQ 672 32 4))
     :journal (filterv #(pos? (:seq %)) (rows :JCT 800 32 7))
     :file (into {} (map (fn [[key data]] [(t/text key) data]) @records))
     :ts (cc/number-of (subvec p 1536 1540)) :td (cc/number-of (subvec p 2048 2052))
     :cwa (subvec p 2560 2816)}))


(defn- ^{:static true :edit "2026-12-20"} rows
  "Extracts only occupied 32-byte sets for publication in the KSDS. See CICS/COMMANDS.md."
  [p]
  (mapv (fn [a] (byte-array (map unchecked-byte (subvec p (+ a 4) (+ a 36)))))
        (filter #(= 1 (p (+ % 3))) (range 1024 1528 36))))


(defn- blank-window
  "The former 14-slot checkpoint window is no longer a data store."
  [p] (vec (concat (subvec p 0 1024) (repeat 512 0) (subvec p 1536))))

(defn- primary-tree
  "Read all primary keys as unsigned Cp037 bytes."
  [v ds]
  (with-open [h (vs/open v ds)]
    (into (sorted-map) (map (juxt :key :data) (vs/scan h)))))

(defn- disk-change
  "Run against a private copy and install only a successful, closed image."
  [host path f]
  (let [rt (:runtime host) target (.toPath (.getAbsoluteFile (io/file path)))]
    (locking (:gate rt)
      (check (not @(:closing rt)) "CP stopping")
      (let [tmp (hio/call! #(Files/createTempFile (.getParent target) ".cics-" ".tmp"
                                                   (make-array java.nio.file.attribute.FileAttribute 0)))]
        (try
          (hio/call! #(Files/copy target tmp (into-array StandardCopyOption [StandardCopyOption/REPLACE_EXISTING])))
          (let [result (with-open [v (dasd/mount (str tmp))] (f v))]
            (when (#{0 1 2} (:rc result))
              (hio/call! #(store/replace! tmp target))
              (store/mark! rt))
            result)
          (finally (hio/call! #(Files/deleteIfExists tmp))))))))

(defn- checkpoint?
  "Check for the resource and journal checkpoint."
  [v] (some #(= "CICS.STATE" (:name %)) (dasd/directory v)))

(defn- row-bytes
  "Materialize the ordered KSDS records for stale-write validation."
  [tree] (mapv #(byte-array (map unchecked-byte %)) (vals tree)))

(defn- define-missing!
  "Allocate only absent enabled clusters on a new or explicitly provisioned volume."
  [v entries file]
        (doseq [{:keys [dsname keylen reclen enable]} entries
                :when (and (or (= dsname file) (= enable 1))
                           (not-any? #(= dsname (:name %)) (vs/listcat v)))]
          (vs/define! v {:org (if (pos? keylen) :KSDS :ESDS) :name dsname
                         :keys [keylen 0] :max reclen :tracks 2})))

(defn provision-fct!
  "Explicit offline operation. Never replace a cluster or invent a missing primary."
  [host path]
  (let [image (build {} (hio/read-text (str path ".tables.asm") :encoding "UTF-8"))
        entries (get-in image [:tables :FCT]) file (:dsname (first entries))]
    (disk-change host path
      (fn [v]
        (let [before (set (map :name (vs/listcat v)))]
          (check (before file) "Primary cluster missing")
          (define-missing! v entries file)
          {:rc 0 :created (vec (remove before (map :name (vs/listcat v))))})))))

(defn disk-region
  "The first FCT entry backs the assembler demo. Additional files use the same region volume."
  [host path & [system image]]
  (let [config (io/file (str path ".tables.asm"))
        image (or image (if (.isFile config) (build {} (hio/read-text config :encoding "UTF-8")) (build)))
        r (open-region host image)
        entries (get-in image [:tables :FCT])
        file (:dsname (first entries))
        create? (not (.exists (io/file path)))]
    (when create? (dasd/format! path (or system :mvs) "CIC001" 2))
    (with-open [v (dasd/mount path)]
      (when create?
        (define-missing! v entries file))
      (let [spec (first (filter #(= file (:name %)) (vs/listcat v)))]
        (check (= [:KSDS [4 0] 32 32] ((juxt :org :keys :average :max) spec)) "FCT and KSDS disagree"))
      (reset! (:records r) (primary-tree v file))
      (when (checkpoint? v)
        (let [p (mapv #(bit-and 255 %) (first (dasd/records v "CICS.STATE")))]
          (check (= 4096 (count p)) "Invalid CICS checkpoint")
          (when (seq (rows p))
            (check (= (set (map vec (rows p))) (set (map vec (row-bytes @(:records r)))))
                   "Legacy KSDS checkpoint mismatch"))
          (reset! (:page r) (blank-window p)))))
    (assoc r :path path :primary file :publish
      (fn [old new before after]
        (when (or (not= (subvec old 8 24) (subvec new 8 24))
                  (not= (subvec old 800 3072) (subvec new 800 3072)))
          (disk-change host path
            (fn [v]
              (when-not (identical? before after)
                (with-open [h (vs/open v file)] (.publish h (row-bytes before) (row-bytes after))))
              (let [clean (concat (repeat 4 0) (subvec new 4 32) (repeat 768 0)
                                  (subvec new 800 3072) (repeat 1024 0))]
                (when-not (checkpoint? v) (dasd/create! v "CICS.STATE" {:lrecl 4096}))
                (dasd/store! v "CICS.STATE" [(byte-array (map unchecked-byte clean))] false))
              {:rc 0})))))))

(defn ^{:static true :edit "2026-12-20"} run!
  "Runs a task with private memory and releases occupied resources when cancelled."
  ([r tok term tx] (run! r tok term tx []))
  ([{:keys [host image page lock publish records]} tok term tx comm]
   (let [uid (cp/command! host tok "QUERY USERID")
         _ (check (and (re-matches #"[A-Z0-9]{4}" tx) (re-matches #"[A-Z0-9]{4}" term)
                       (<= (count comm) 256) (every? #(<= 0 % 255) comm)) "Invalid request")
         eib (t/pack :EIB {:trnid tx :trmid term :user uid :calen (count comm) :aid [0]})
         last-safe (volatile! nil)
         ;; A task keeps its own immutable tree until COMMIT. A nil tree
         ;; means that no file update has occurred in this unit of work.
         _ (check (not (and (get-in image [:symbols :OCCUPY]) (get-in image [:symbols :SCAN])))
                  "Legacy CICS kernel. Rebuild the transaction phase with 0.84.1 before running it.")
         pending (atom nil)
         selected (atom nil)
         fetch-key (fn [cpu _]
                     (let [k (cc/read-b cpu (cc/reg cpu 4) 4)
                           row (get (or @pending @records) k)]
                       (reset! selected k)
                       (cc/write-b cpu (cc/reg cpu 3)
                                   (if row (into [0 0 0 1] row) (repeat 36 0)))))
         stage-key (fn [cpu _]
                     (let [slot (cc/read-b cpu (cc/reg cpu 3) 36)
                           k @selected tree (or @pending @records)]
                       (check (and k (= (cc/number-of (subvec @page 696 700))
                                        (cc/number-of (cc/read-b cpu 12288 4)))
                                   (some pos? (subvec @page 696 700))) "File lock required")
                       (reset! pending (if (= 1 (slot 3))
                                         (do (check (= k (subvec slot 4 8)) "Changed key")
                                             (assoc tree k (subvec slot 4)))
                                         (dissoc tree k)))
                       cpu))
         enter (fn [cpu _]
                 (check (not (.isHeldByCurrentThread lock)) "Recursive region latch")
                 (.lockInterruptibly lock)
                 (assoc cpu :memory (into (into (subvec (:memory cpu) 0 8192) @page)
                                          (subvec (:memory cpu) 12288))))
         leave (fn [cpu _]
                 (check (.isHeldByCurrentThread lock) "Region latch missing")
                 (let [changed (vec (subvec (:memory cpu) 8192 12288))
                       boundary? (not= (subvec @page 8 12) (subvec changed 8 12))
                       commit? (and boundary? (= "COMMIT" (t/text (subvec changed 820 828))))
                       next-tree (if (and commit? @pending) @pending @records)
                       changed (if boundary? (blank-window changed) changed)]
                   (when publish (publish @page changed @records next-tree))
                   (when boundary?
                     (reset! records next-tree)
                     (reset! pending nil))
                   (reset! page changed))
                 (vreset! last-safe cpu)
                 (.unlock lock) cpu)
         last-panel (atom nil)
         show (fn [cpu _]
                (let [id (str/trim (ps/decode-text (cc/read-b cpu (cc/reg cpu 1) 8)))
                      stream (check (get-in image [:panels id]) (str "Missing panel " id))
                      {:keys [fields bindings]} (ps/decode stream)
                      p (term/build-panel fields)
                      reply (cp/panel-dialog! host tok p fields)
                      response (term/panel-result p reply)
                      aid (str/upper-case (name (:key response)))
                      n (cc/reg cpu 3)]
                  (reset! last-panel (assoc response :panel id :command (get bindings aid "")))
                  (when (pos? n) (check (<= (count reply) n) "Panel reply exceeds buffer"))
                  (cond-> (-> cpu (cc/write-b 12320 [(first reply)]) (cc/put-r 0 (count reply)) (cc/put-r 15 0))
                    (pos? n) (cc/write-b (cc/reg cpu 2) reply))))
         stop (fn [cpu _] (assoc cpu :halted? true))
         cpu (-> (vm/initial-state)
                 (assoc :memory (into (:bytes image) (repeat (- 16384 (count (:bytes image))) 0))
                        :strict-svc? true :pc (.indexOf (:locations image) (:entry image))
                        :program-locations (conj (:locations image) (count (:bytes image))))
                 (cc/write-b 12288 eib) (cc/write-b 12416 comm)
                 (svc/install 235 stage-key) (svc/install 236 fetch-key)
                 (svc/install 237 show) (svc/install 238 enter) (svc/install 239 leave) (svc/install 246 stop)
                 (cp/install-terminal host tok))
         execute #(vm/run (:instructions image) {:cpu %1 :max-steps %2})]
     (try
       (let [end (execute cpu (:maxstep (first (get-in image [:tables :SIT]))))
             v (:memory end) result (t/unpack :EIB v 12288)]
         (check (:halted? end) "No CICS RETURN")
         (cond-> {:rc (get-in end [:gpr 15]) :eib result :steps (:steps end)
                  :commarea (subvec v 12416 (+ 12416 (:calen result)))}
           (and (zero? (get-in end [:gpr 15])) (#{1 2} (v 12328)))
           (assoc :next (t/text (subvec v 12324 12328)) :immediate? (= 2 (v 12328)))
           @last-panel (assoc :panel (dissoc @last-panel :values))))
       (catch Exception e
         (when (.isHeldByCurrentThread lock) (.unlock lock))
         (when-let [safe @last-safe]
           (let [slot (get-in safe [:gpr 13])]
             (when (and (<= 8224 slot 8784) (= (subvec (:memory safe) 12288 12292)
                                             (subvec @page (- slot 8192) (- slot 8188)))
                        (some pos? (subvec (:memory safe) 12288 12292)))
               (execute (assoc safe :pc (.indexOf (:locations image) (get-in image [:symbols :ABORT]))) 2000))))
         (throw e))
       (finally (when (.isHeldByCurrentThread lock) (.unlock lock)))))))

(defn- file-request
  "Use the catalog entry bound by the FCT. Never accept a data set name from the caller."
  [{:keys [host path primary records page]} entry cursor vars o]
  (let [ds (:dsname entry) read? (= "READ" (:op o))
        access (fn [v]
                 (let [catalog (into {} (map (juxt :name identity) (vs/listcat v)))
                       spec (catalog ds)
                       ix (if (= :PATH (:org spec)) (catalog (:catalog spec)) spec)
                       base (if (#{:NONUNIQUE :AIX} (:org ix)) (catalog (:catalog ix)) ix)]
                   (if-not (and (= (:keylen entry) (first (:keys ix)))
                                (= (:reclen entry) (:max base))
                                (or (not= primary (:name base)) (= [0 0] (subvec @page 20 22))))
                     {:rc 8}
                     (let [result (vio/region-io v ds cursor vars o)]
                       (if (and (not read?) (#{0 1 2} (:rc result)) (= primary (:name base)))
                         (do
                           ;; Retire a legacy embedded copy in the same commit.
                           (when (checkpoint? v)
                             (let [p (mapv #(bit-and 255 %) (first (dasd/records v "CICS.STATE")))]
                               (when (seq (rows p))
                                 (dasd/store! v "CICS.STATE" [(byte-array (map unchecked-byte (blank-window p)))] false))))
                           (assoc result :tree (primary-tree v primary)))
                         result)))))]
    (cond
      (nil? path) (if (= ds primary)
                    (let [tree (atom @records)]
                      (assoc (vio/region-io tree ds cursor vars o) :tree @tree))
                    {:rc 8})
      read? (with-open [v (dasd/mount path)] (access v))
      :else (disk-change host path access))))

(defn vsam-request
  "Resolve a named file and the caller's exact FILE grant for every operation."
  [{:keys [image lock records page] :as region} uid state vars o]
  (if-not (.tryLock ^ReentrantLock lock)
    {:rc 7}
    (try
      (let [{:keys [SNT RCT FCT]} (:tables image)
            role (:role (first (filter #(and (= uid (:user %)) (= 1 (:enable %))) SNT)))
            file (o "FILENAME") entry (first (filter #(= file (:file %)) FCT))
            access (case (:op o) "READ" "READ" "DELETE" "DELETE" "WRITE")]
        (cond
          (not= 1 (:enable entry)) {:rc 8}
          (not (some #(= [role "FILE" file access] ((juxt :role :class :resource :access) %)) RCT)) {:rc 12}
          (or (some pos? (subvec @page 0 4)) (some pos? (subvec @page 672 800))) {:rc 7}
          :else
          (let [cursor (atom @state)
                result (file-request region entry cursor vars o)]
            (when (#{0 1 2} (:rc result))
              (when-let [tree (:tree result)] (reset! records tree))
              (reset! state @cursor))
            (dissoc result :tree))))
      (catch java.nio.channels.OverlappingFileLockException _ {:rc 7})
      (catch Exception _ {:rc 8})
      (finally (.unlock ^ReentrantLock lock)))))
