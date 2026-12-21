;; supervisor.clj — MVS guest with cooperating and time-slice-controlled task change.
;; MVS/README.md
(ns esa390.mvs.supervisor
  (:require [esa390.mvs.storage :as storage] [esa390.assets :as assets] [esa390.vsam :as vs] [esa390.assembly :as asm] [esa390.cc :as cc] [esa390.svc :as svc]
            [esa390.PSW :as psw] [esa390.interpreter :as vm]))


(defn ^{:static true :edit "2026-12-20"} check
  "If the guest order breaks off in a controlled manner in the case of an invalid parameter."
  [x msg] (when-not x (throw (ex-info msg {}))) x)


(defn- ^{:static true :edit "2026-12-20"} event
  "Read an aligned ECB in the common address space."
  [cpu p]
  (check (and (>= p 0) (zero? (mod p 4))) "Invalid ECB")
  (cc/number-of (cc/read-b cpu p 4)))


(defn- ^{:static true :edit "2026-12-20"} service
  "Processes an SVC request using the local register conventions from MVS/README.md."
  [cpu [_ _ _ code]]
  (let [p (cc/reg cpu 1) n (cc/reg cpu 0) ok (cc/put-r cpu 15 0)]
    (case code
      1 (if (bit-test (event cpu p) 30) ok (assoc ok :waiting p))
      2 (do (event cpu p) (cc/write-b ok p (cc/octets (bit-or 0x40000000 (bit-and n 0x3fffffff)))))
      3 (assoc cpu :halted? true :exit (bit-and 4095 (cc/reg cpu 15)))
      4 (let [bytes (* 8 (quot (+ n 7) 8))
              [a len] (first (filter #(>= (val %) bytes) @(:free cpu)))]
          (if (and (pos? n) a)
            (do (swap! (:free cpu) #(cond-> (dissoc % a) (> len bytes) (assoc (+ a bytes) (- len bytes))))
                (swap! (:allocated cpu) assoc a bytes)
                (cc/put-r ok 1 a))
            (cc/put-r cpu 15 4)))
      5 (if-let [len (get @(:allocated cpu) p)]
          (do (swap! (:allocated cpu) dissoc p)
              (swap! (:free cpu) storage/release p len) ok)
          (cc/put-r cpu 15 8))
      11 (let [ms (System/currentTimeMillis)]
           (-> ok (cc/put-r 0 (quot (mod ms 86400000) 10)) (cc/put-r 1 (quot ms 86400000))))
      13 (throw (ex-info (str "ABEND " n) {:code n}))
      35 (do (check (and (<= 1 n 126) (>= p 0)) "WTO address or length")
             ((:wto cpu) (String. (byte-array (map unchecked-byte (cc/read-b cpu p n))) "Cp037")) ok)
      180 (let [idx (.indexOf (:entries cpu) p)]
            (if (neg? idx) (cc/put-r cpu 15 22) (assoc ok :attach idx :pthread true)))
      181 (cond (= p (:tid cpu)) (cc/put-r cpu 15 35)
                (not (contains? @(:threads cpu) p)) (cc/put-r cpu 15 3)
                (contains? @(:joined cpu) p) (cc/put-r cpu 15 22)
                :else (do (swap! (:joined cpu) conj p) (assoc ok :joining p)))
      182 (assoc cpu :halted? true :exit 0 :thread-result n)
      183 (cc/put-r ok 1 (:tid cpu))
      42 (let [idx (.indexOf (:entries cpu) p)]
           (check (>= idx 0) "Invalid ATTACH entry")
           (assoc ok :attach idx))
      44 (do (check (<= 0 n 255) "Invalid CHAP priority") (assoc ok :priority n))
      56 (let [owner (get @(:locks cpu) p)]
           (cond (= owner (:tid cpu)) (cc/put-r cpu 15 8)
                 owner (assoc ok :blocked p)
                 :else (do (swap! (:locks cpu) assoc p (:tid cpu)) ok)))
      48 (if (= (get @(:locks cpu) p) (:tid cpu))
           (do (swap! (:locks cpu) dissoc p) ok) (cc/put-r cpu 15 8))
      62 (if (contains? @(:ended cpu) p)
           (do (swap! (:ended cpu) dissoc p) ok)
           (cc/put-r cpu 15 8)))))


(def ^{:static true :edit "2026-12-20"} services
  "SVC numbers of the local MVS environment, independent of CMS and VSE."
  (zipmap [1 2 3 4 5 11 13 35 42 44 48 56 62 180 181 182 183] (repeat #'service)))


(defn- ^{:static true :edit "2026-12-21"} instruction
  "Shares immutable memory snapshots. Retry a conflicting store from the saved PSW. Never replay a supervisor call."
  [program cpu memory]
  (check (< (:pc cpu) (count program)) "Expected EXIT SVC")
  (let [svc? (= :SVC (first (program (:pc cpu))))
        run #(vm/step program (assoc cpu :memory %))]
    (if svc?
      (locking memory
        (let [out (run @memory)]
          (reset! memory (:memory out))
          (assoc out :dispatch true)))
      (let [before @memory snapshot (psw/snapshot cpu) after (run before)]
        (if (identical? before (:memory after)) after
          (locking memory
            (let [out (if (identical? before @memory) after
                        (do (reset! (:psw cpu) snapshot) (run @memory)))]
              (reset! memory (:memory out)) out)))))))


(defn- ^{:static true :edit "2026-12-21"} slice
  "Run up to one quantum on a worker. Yield at interrupts, contention and service boundaries."
  [program memory cpu quantum signal]
  (loop [c (dissoc cpu :waiting :blocked) left quantum]
    (let [out (instruction program c memory)]
      (if (or (:halted? out) (:dispatch out) (= left 1) @signal)
        (do (when (:dispatch out) (reset! signal true))
            (dissoc out :memory :dispatch))
        (recur out (dec left))))))


(defn- ^{:static true :edit "2026-12-21"} dispatch
  "Selects the highest ready priorities, grants available locks and rotates equal-priority TCBs."
  [program initial memory cpus quantum cancelled? executor]
  (let [locks (:locks initial) done (:ended initial)]
    (loop [queue [initial] next-id 2 steps 0 rc 0 rounds 0 peak 0]
      (check (not (cancelled?)) "Job cancelled")
      (check (< steps 1000000) "MVS instruction limit")
      (if (empty? queue)
        {:rc rc :tasks (dec next-id) :pthreads (count @(:threads initial)) :instructions steps :dispatches rounds :peak-cpus peak
         :frames (.resident ^esa390.mvs.storage.Frames @memory) :free-bytes (reduce + (vals @(:free initial)))}
        (let [active (->> (sort-by :priority > queue)
                          (filter (fn [c]
                                    (cond (:joining c) (contains? @done (:joining c))
                                          (:waiting c) (bit-test (event {:memory @memory} (:waiting c)) 30)
                                          (:blocked c) (not (contains? @locks (:blocked c)))
                                          :else true))))
              chosen (reduce (fn [v c]
                               (cond (= cpus (count v)) (reduced v)
                                     (and (:blocked c) (get @locks (:blocked c))) v
                                     :else (do (when-let [key (:blocked c)] (swap! locks assoc key (:tid c)))
                                               (conj v (if-let [child (:joining c)]
                                                         (-> c (dissoc :joining) (cc/put-r 0 (@done child)))
                                                         c))))) [] active)
              _ (check (seq chosen) "WAIT deadlock")
              ids (set (map :tid chosen)) pending (filterv #(not (ids (:tid %))) queue)
              signal (atom false) run #(slice program memory % quantum signal)
              results (if (= 1 (count chosen)) [(run (first chosen))]
                        (mapv (fn [f] (try (.get f) (catch java.util.concurrent.ExecutionException e (throw (.getCause e)))))
                              (.invokeAll executor (mapv (fn [c] (reify java.util.concurrent.Callable (call [_] (run c)))) chosen))))
              [ready next-id] (reduce
                                (fn [[v id] c]
                                  (cond
                                    (:halted? c)
                                    (do (swap! done assoc (:tid c) (get c :thread-result (:exit c)))
                                        (swap! locks #(into {} (remove (fn [[_ owner]] (= owner (:tid c))) %))) [v id])
                                    (:attach c)
                                    (let [base (dissoc c :attach :pthread)]
                                      (when (:pthread c) (swap! (:threads c) conj id))
                                      (check (<= id 256) "ATTACH limit")
                                      [(conj v (cc/put-r base 1 id)
                                             (assoc base :tid id :pc (:attach c) :steps 0
                                                    :psw (psw/new-psw (psw/snapshot c)))) (inc id)])
                                    :else [(conj v c) id])) [pending next-id] results)]
          (recur ready next-id (+ steps (reduce + (map #(- (:steps %1) (:steps %2)) results chosen)))
                 (apply max rc (map #(:exit % 0) results)) (inc rounds) (max peak (count chosen))))))))


(defn ^{:static true :edit "2026-12-21"} execute
  "Builds one address space and runs TCBs on one to four real Java workers with independent PSWs."
  [source storage output cancelled? & [{:keys [cpus quantum services-extra]
                                       :or {cpus 2 quantum 64}}]]
  (check (and (<= 1 cpus 4) (<= 1 quantum 4096)) "Invalid dispatcher settings")
  (let [{:keys [instructions bytes locations entry sections]}
        (asm/assemble source {:copies {"PANEL" (assets/text "src/esa390/PANEL.mac")
                                      "TASK" (assets/text "MVS/TASK.mac")
                                      "VSAM" (assets/text "src/esa390/VSAM.mac")}})
        start (.indexOf locations entry) heap (* 8 (quot (+ (count bytes) 7) 8))
        _ (check (and (nil? sections) (>= start 0) (<= heap storage)) "Invalid MVS load module")
        initial (assoc (vm/initial-state) :pc start :priority 128 :locks (atom {})
                       :strict-svc? true :svc-table (merge services services-extra)
                       :entries locations :program-locations (conj locations (count bytes))
                       :free (atom (sorted-map heap (- storage heap))) :allocated (atom {})
                       :threads (atom #{}) :joined (atom #{}) :ended (atom {}) :wto output :tid 1)
        memory (atom (storage/load-image storage bytes))
        executor (java.util.concurrent.Executors/newFixedThreadPool cpus)]
    (swap! (:psw initial) assoc :problem 1)
    (try (dispatch instructions initial memory cpus quantum cancelled? executor)
         (finally (.shutdownNow executor)))))
