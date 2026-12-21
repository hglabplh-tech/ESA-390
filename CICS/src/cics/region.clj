;; region.clj — CICS task guidance and common resource pages.
;; CICS/COMMANDS.md
(ns cics.region
  (:refer-clojure :exclude [run!])
  (:require [esa390.state :as store] [esa390.host-io :as hio] [cics.compiler :as compiler] [esa390.panel-stream :as ps] [esa390.subsystem3270 :as term] [esa390.assets :as assets] [esa390.vsam :as vs] [esa390.dasd :as dasd] [clojure.java.io :as io] [cics.tables :as t :refer [check]] [clojure.string :as str]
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
   {:host host :image image :lock (ReentrantLock. true) :page (atom (vec (repeat 4096 0)))}))


(defn ^{:static true :edit "2026-12-20"} snapshot
  "Read a version of the region and decode active tasks, locks, journals and payloads."
  [{:keys [page]}]
  (let [p @page rows (fn [k offset step n] (mapv #(t/unpack k p (+ offset (* % step))) (range n)))]
    {:file-state {:open? (zero? (p 20)) :enabled? (zero? (p 21))}
     :csa (t/unpack :CSA p 0)
     :tasks (filterv #(pos? (:task %)) (rows :TCA 32 80 8))
     :units (filterv #(pos? (:task %)) (rows :UOW 80 80 8))
     :locks (filterv #(pos? (:owner %)) (rows :ENQ 672 32 4))
     :journal (filterv #(pos? (:seq %)) (rows :JCT 800 32 7))
     :file (into {} (for [i (range 14) :let [a (+ 1024 (* 36 i))] :when (= 1 (p (+ a 3)))]
                      [(t/text (subvec p (+ a 4) (+ a 8))) (subvec p (+ a 4) (+ a 36))]))
     :ts (cc/number-of (subvec p 1536 1540)) :td (cc/number-of (subvec p 2048 2052))
     :cwa (subvec p 2560 2816)}))


(defn- ^{:static true :edit "2026-12-20"} rows
  "Extracts only occupied 32-byte sets for publication in the KSDS. See CICS/COMMANDS.md."
  [p]
  (mapv (fn [a] (byte-array (map unchecked-byte (subvec p (+ a 4) (+ a 36)))))
        (filter #(= 1 (p (+ % 3))) (range 1024 1528 36))))


(defn ^{:static true :edit "2026-12-20"} disk-region
  "Checks FCT and KSDS, loads the common page and publishes data sets and CICS.STATE in a single image replacement."
  [host path & [system]]
  (let [r (open-region host)
        file (:dsname (first (get-in r [:image :tables :FCT])))
        create? (not (.exists (io/file path)))]
    (when create? (dasd/format! path (or system :mvs) "CIC001" 2))
    (with-open [v (dasd/mount path)]
      (when create? (vs/define! v {:org :KSDS :name file :keys [4 0] :max 32 :tracks 2}))
      (let [spec (first (filter #(= file (:name %)) (vs/listcat v)))]
        (check (= [:KSDS [4 0] 32 32] ((juxt :org :keys :average :max) spec)) "FCT and KSDS disagree"))
      (with-open [h (vs/open v file)]
        (let [records (vs/scan h)]
          (check (<= (count records) 14) "Demo FCT capacity exceeded")
          (doseq [[idx row] (map-indexed vector records)]
            (swap! (:page r) (fn [p] (:memory (cc/write-b {:memory p} (+ 1024 (* idx 36))
                                            (concat [0 0 0 1] (:data row))))))))))
    (let [target (.toPath (.getAbsoluteFile (io/file path)))
          rt (:runtime host)
          present? (fn [v] (some #(= "CICS.STATE" (:name %)) (dasd/directory v)))]
      (with-open [v (dasd/mount path)]
        (when (present? v)
          (let [p (mapv #(bit-and 255 %) (first (dasd/records v "CICS.STATE")))]
            (check (= 4096 (count p)) "Invalid CICS checkpoint")
            (check (= (set (map vec (rows p))) (set (map vec (rows @(:page r))))) "KSDS checkpoint mismatch")
            (reset! (:page r) p))))
      (assoc r :publish
        (fn [old new]
          (when (or (not= (subvec old 8 24) (subvec new 8 24))
                    (not= (subvec old 800 3072) (subvec new 800 3072)))
            (locking (:gate rt)
              (check (not @(:closing rt)) "CP stopping")
              ;; Keep committed resources and journal. Discard task slots and locks.
              (let [clean (concat (repeat 4 0) (subvec new 4 32) (repeat 768 0)
                                  (subvec new 800 3072) (repeat 1024 0))
                    tmp (hio/call! #(Files/createTempFile (.getParent target) ".cics-" ".tmp"
                                                   (make-array java.nio.file.attribute.FileAttribute 0)))]
                (try
                  (hio/call! #(Files/copy target tmp (into-array StandardCopyOption [StandardCopyOption/REPLACE_EXISTING])))
                  (with-open [v (dasd/mount (str tmp))]
                    (when-not (= (subvec old 1024 1536) (subvec new 1024 1536))
                      (with-open [h (vs/open v file)] (.publish h (rows old) (rows new))))
                    (when-not (present? v) (dasd/create! v "CICS.STATE" {:lrecl 4096}))
                    (dasd/store! v "CICS.STATE" [(byte-array (map unchecked-byte clean))] false))
                  (hio/call! #(store/replace! tmp target))
                  (store/mark! rt)
                  (finally (hio/call! #(Files/deleteIfExists tmp))))))))))))


(defn ^{:static true :edit "2026-12-20"} run!
  "Runs a task with private memory and releases occupied resources when cancelled."
  ([r tok term tx] (run! r tok term tx []))
  ([{:keys [host image page lock publish]} tok term tx comm]
   (let [uid (cp/command! host tok "QUERY USERID")
         _ (check (and (re-matches #"[A-Z0-9]{4}" tx) (re-matches #"[A-Z0-9]{4}" term)
                       (<= (count comm) 256) (every? #(<= 0 % 255) comm)) "Invalid request")
         eib (t/pack :EIB {:trnid tx :trmid term :user uid :calen (count comm) :aid [0]})
         last-safe (volatile! nil)
         enter (fn [cpu _]
                 (check (not (.isHeldByCurrentThread lock)) "Recursive region latch")
                 (.lockInterruptibly lock)
                 (assoc cpu :memory (into (into (subvec (:memory cpu) 0 8192) @page)
                                          (subvec (:memory cpu) 12288))))
         leave (fn [cpu _]
                 (check (.isHeldByCurrentThread lock) "Region latch missing")
                 (let [changed (vec (subvec (:memory cpu) 8192 12288))]
                   (when publish (publish @page changed))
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
