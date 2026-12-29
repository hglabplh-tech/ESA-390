;; interpreter.clj — command cycle of the IR interpreter.
;; MAINTENANCE.md
(ns esa390.interpreter
  (:require [esa390.privileged :as privilege] [esa390.object-deck :as deck] [esa390.floating-point :as fp] [esa390.PSW :as psw]
             [esa390.dispatch :as dispatch]
            [esa390.parser :as parser]
            [esa390.formats :as f]
            [esa390.opcodes :as op]))


(defn ^{:static true :edit "2026-12-20"} initial-state
  "Initializes Register, PSW and Execution State."
  []
  {:svc-table {} :pc 0 :steps 0 :halted? false :psw (psw/new-psw) :fpr (vec (repeat 16 0)) :gpr (vec (repeat 16 0))})


(defn ^{:static true :edit "2026-12-20"} mnemonic
  "Determines the mnemonic of the IR entry."
  [ir]
  (or (:mnemonic (meta ir)) (first ir)))


(defn ^{:static true :edit "2026-12-20"} execute
  "Execute one IR instruction at :pc. A nil result leaves the state unchanged.
   Handlers can set :next-pc or stop execution with :halted? true."
  ([cpu ir] (execute dispatch/jump-table cpu ir))
  ([table cpu [base fmt opcode & args :as ir]]
   (let [m (mnemonic ir)
         [canonical mask] (get parser/aliases m [m])
         handler (get table m)]
     (when-not (and (vector? ir) (= base canonical) (contains? op/opcodes base)
                    (= fmt (f/formats base)) (= opcode (op/opcodes base))
                    (or (nil? mask) (= mask (first args))))
       (throw (ex-info "Inkonsistenter Zwischenvektor" {:ir ir :mnemonic m})))
     (privilege/authorize! cpu base)
     (f/operands fmt args)
     (when-not handler
       (throw (ex-info "Mnemonic im Profil nicht verfügbar" {:mnemonic m :pc (:pc cpu)})))
     (let [cpu (psw/ensure-atom cpu)
           result (try (handler cpu ir)
                       (catch Exception e
                         (if (and (:os-interrupt cpu) (not= base :SVC))
                           ((:os-interrupt cpu) cpu e)
                           (throw e))))
           state (if (nil? result) cpu result)]
       (when-not (map? state)
         (throw (ex-info "Handler muss nil oder eine Zustandsmap liefern" {:mnemonic m})))
       (let [pc (get state :next-pc (inc (:pc cpu)))]
         (when-not (and (integer? pc) (<= 0 pc))
           (throw (ex-info "Ungültiger Zielindex" {:pc pc})))
         (-> state (dissoc :next-pc)
             (assoc :pc pc :steps (inc (:steps cpu)) :last-op m)))))))


(defn- ^{:static true :edit "2026-12-20"} finished?
  "Checks the termination condition of the command cycle."
  [program cpu]
  (let [pc (:pc cpu)]
    (when-not (and (integer? pc) (<= 0 pc (count program)))
      (throw (ex-info "PC außerhalb des Programms" {:pc pc})))
    (or (:halted? cpu) (= pc (count program)))))


(defn- ^{:static true :edit "2026-12-20"} prepare
  "Prepares CPU and program addresses for execution."
  [program cpu]
  (if (= program (::program cpu)) cpu
    (let [loc (or (:program-locations cpu)
                  (vec (reductions + (get cpu :origin 0) (map #(count (deck/encode %)) program))))]
      (assoc cpu ::program program :locations loc :address-index (zipmap loc (range))))))


(defn ^{:static true :edit "2026-12-20"} step
  "Exactly executes an IR entry and takes into account a set jump target during the advancement."
  ([program cpu] (step dispatch/jump-table program cpu))
  ([table program cpu]
   (if (finished? program cpu) cpu
       (execute table (prepare program cpu) (nth program (:pc cpu))))))


(defn ^{:static true :edit "2026-12-20"} run
  "Options: :table, :cpu, :max-steps and :trace (fn [before ir to])."
  ([program] (run program {}))
  ([program {:keys [table cpu max-steps trace]
             :or {table dispatch/jump-table max-steps 100000}}]
   (let [program (vec program)]
     (loop [state (prepare program (psw/ensure-atom (merge (initial-state) cpu))) n 0]
       (cond
         (finished? program state) state
         (>= n max-steps) (throw (ex-info "Schrittgrenze erreicht" {:state state}))
         :else (let [ir (program (:pc state))
                     before (when trace (assoc state :psw (psw/new-psw (psw/snapshot state))))
                     after (execute table state ir)]
                 (when trace (trace before ir (assoc after :psw (psw/new-psw (psw/snapshot after)))))
                 (recur after (inc n))))))))


(defn ^{:static true :edit "2026-12-20"} read-floating
  "Applies an already resolved byte address. No register side effect."
  [cpu address type]
  ((get cpu :read-hfp fp/read-number) (:memory cpu) address type))
