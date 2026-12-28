;; cms.clj — Decoding the CMS-SVC parameters.
;; MAINTENANCE.md
(ns esa390.cms
  "Conversational Monitor System guest interface. See SVC202.md for the CP execution bridge."
  (:require [esa390.PSW :as psw] [clojure.string :as str]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok message data]
  (when-not ok (throw (ex-info message data))))


(defn ^{:static true :edit "2026-12-20"} reg
  "Read the general register indicated."
  [cpu r]
  (let [v (get (:gpr cpu) r)]
    (check (and (integer? v) (<= -2147483648 v 4294967295))
           "Missing or invalid ESA register" {:register r :value v})
    (bit-and v 0xffffffff)))


(defn ^{:static true :edit "2026-12-20"} storage
  "Validates the requested guest area and normalizes its bytes to 0 to 255."
  [cpu a n]
  (let [mem (:memory cpu)]
    (check (and (integer? a) (integer? n) (<= 0 n 65536) (<= 0 a (count mem))
                (<= n (- (count mem) a)))
           "CMS storage range unavailable" {:address a :length n :size (count mem)})
    (mapv (fn [i] (let [v (nth mem i)]
                    (check (and (integer? v) (<= -128 v 255)) "Invalid byte" {:address i})
                    (bit-and 255 v))) (range a (+ a n)))))


(defn ^{:static true :edit "2026-12-20"} word
  "Read four guestbytes as a full word."
  [cpu a] (reduce #(+ (* 256 %1) %2) 0 (storage cpu a 4)))


(defn- ^{:static true :edit "2026-12-20"} lo24
  "Isolates the lower 24 address bits."
  [v] (bit-and 0xffffff v))


(defn- ^{:static true :edit "2026-12-20"} lo31
  "Removes the top flag of a 31-bit address."
  [v] (bit-and 0x7fffffff v))


(defn- ^{:static true :edit "2026-12-20"} hi
  "Read the highest byte of the register."
  [v] (unsigned-bit-shift-right v 24))


(defn- ^{:static true :edit "2026-12-20"} addr
  "Select 24 or 31 address bits according to PSW."
  [cpu v] (if (= 1 (:amode31 (psw/snapshot cpu))) (lo31 v) (lo24 v)))


(defn- ^{:static true :edit "2026-12-20"} text
  "Decodes bytes with the CMS character set."
  [cpu bs]
  (String. (byte-array (map unchecked-byte bs)) ^String (get cpu :cms-charset (esa390.CodePage/name))))


(defn ^{:static true :edit "2026-12-20"} tokens
  "Read the command fields of the parameter list."
  [cpu a]
  ;; Only for the fenced command PLIST convention. Binary lists are separate.
  (loop [p a out []]
    (check (and (< (count out) 4096) (< (count out) (get cpu :cms-scan-limit 256)))
           "Missing PLIST fence within VM limit" {:plist a})
    (let [b (storage cpu p 8)]
      (if (every? #(= 255 %) b)
        out (recur (+ p 8) (conj out (str/replace (text cpu b) #" +$" "")))))))


(defn ^{:static true :edit "2026-12-20"} eplist
  "Decodes the extended parameter list."
  [cpu a]
  (check (pos? a) "Missing EPLIST pointer" {:address a})
  (let [[cmd start end] (map #(word cpu (+ a %)) [0 4 8])]
    {:address a :eplcmd cmd :eplargbg start :eplargnd end :epluser (word cpu (+ a 12))
     :arguments (text cpu (storage cpu start (- end start)))}))


(def ^{:static true :edit "2026-12-20"} call-types
  "Defines call-types for Data binding call types for decoding the CMS-SVC parameters."
  {0 :program 1 :exec-or-ecf 2 :subcom 3 :nonucxe 4 :nonucxt 5 :function
   6 :immediate 11 :terminal 12 :exec 13 :exec-msg 14 :exec-nomsg
   16 :exec-special 254 :end-command 255 :service})


(defn- ^{:static true :edit "2026-12-20"} params
  "Determines the parameters of the guest call."
  [cpu type p extended?]
  (let [layout (get cpu :cms-layout
                    (cond (#{2 5} type) :header
                          (#{16 254 255} type) :opaque
                          (#{0 1 3 4 11 12 13 14} type) :tokens
                          :else :opaque))
        base {:call-type type :kind (get call-types type :unknown)
              :plist p :layout layout :r0 (reg cpu 0)}
        parsed (case layout
                 :tokens (let [ts (tokens cpu p)]
                           (check (not (str/blank? (first ts))) "Missing command" {:plist p})
                           {:command (first ts) :tokens ts})
                 :opaque {}
                 :header (let [raw (storage cpu p 8)]
                           {:header raw :command (str/trimr (text cpu raw))})
                 (throw (ex-info "Unknown CMS layout" {:layout layout})))]
    (cond-> (merge base parsed)
      extended? (assoc :eplist (eplist cpu (reg cpu 0))))))


(defn ^{:static true :edit "2026-12-20"} decode-202
  "Evaluates call type and parameters of SVC 202."
  [cpu]
  (let [r1 (reg cpu 1) t (hi r1) p (lo24 r1)
        ia (or (when (:next-pc cpu) (:pc cpu)) (get (:locations cpu) (:pc cpu)) (:ia (psw/snapshot cpu)))]
    (check (< -1 ia 0x1000000) "SVC 202 must be below 16 MiB" {:ia ia})
    (check (not= 6 t) "Immediate command is not a SVC 202 call" {:type t})
    (check (pos? p) "Missing R1 PLIST address" {:r1 r1})
    (assoc (params cpu t p (get cpu :cms-eplist? (boolean (or (#{1 3 5 11} t)
                                                                  (and (= 2 t) (pos? (reg cpu 0)))))))
           :phase :before-svc :ia ia :r1 r1)))


(defn ^{:static true :edit "2026-12-20"} program-entry
  "Inspect a CMS-created callee frame. Never infer it from pre-SVC R13."
  [cpu]
  (let [a (addr cpu (reg cpu 13))
        _ (check (pos? a) "Missing USERSAVE" {:r13 a})
        [t user _ _ flags] (storage cpu (+ a 96) 5)
        cms? (bit-test flags 7)
        ext? (if cms? (bit-test flags 4)
                 (get cpu :cms-eplist? (boolean (#{1 3 5 11} t))))]
    (check (not (bit-test flags 0)) "64-bit linkage not supported" {:flags flags})
    (cond-> (assoc (params cpu t (addr cpu (reg cpu 1)) ext?)
                   :phase :callee-entry :usersave a :useuflg user :usemflg flags
                   :cmscall? cms? :caller-amode (if (bit-test flags 6) 31 24)
                   :entry-r12 (reg cpu 12) :return-r14 (reg cpu 14) :entry-r15 (reg cpu 15))
      (bit-test flags 5) (assoc :scblock (reg cpu 2)))))


(defn- ^{:static true :edit "2026-12-20"} pending
  "Stores a decoded job for later execution."
  [cpu ir args]
  (let [call (assoc (:last-svc cpu) :profile :vm-cms :stub? true :args args
                    :ir ir :gpr (:gpr cpu) :psw (psw/snapshot cpu))]
    (when (:strict-svc? cpu) (throw (ex-info "CMS execution not implemented" call)))
    (assoc cpu :last-svc call)))


(defn ^{:static true :edit "2026-12-20"} svc-202
  "Decodes the registers and parameters for CMS-SVC 202 and records the job in the CPU state."
  [cpu ir]
  (let [{:keys [command plist eplist] :as args} (decode-202 cpu)]
    ;; Standalone instruction tests can still inspect the decoded call.
    (if-let [execute (:cms-execute cpu)]
      (execute cpu args)
      (pending cpu ir args))))


(defn ^{:static true :edit "2026-12-20"} svc-203
  "Decodes the registers and parameters for CMS-SVC 203 and notes the job in the CPU state."
  [cpu ir]
  ;; No public raw ABI assumed.
  (pending cpu ir {:phase :before-svc :layout :opaque}))


(defn ^{:static true :edit "2026-12-20"} svc-204
  "Decodes the registers and parameters for CMS-SVC 204 and records the job in the CPU state."
  [cpu ir]
  ;; A VM may supply a macro-specific decoder.
  (let [args (if-let [decode (:cms-decode-204 cpu)] (decode cpu ir)
               {:phase :before-svc :layout :opaque :r0 (reg cpu 0) :r1 (reg cpu 1)})]
    (pending cpu ir args)))


(defn- ^{:static true :edit "2026-12-20"} wait-list
  "Read the list of events of a WAIT call."
  [cpu a]
  (loop [p a out []]
    (check (< (count out) 1024) "Unterminated ECB list" {:address a})
    (let [w (word cpu p) e (addr cpu w)
          result (conj out {:address e :value (word cpu e)})]
      (if (bit-test w 31) result (recur (+ p 4) result)))))


(defn ^{:static true :edit "2026-12-20"} svc-001
  "Decodes the registers and parameters for CMS-SVC 001 and notes the job in the CPU state."
  [cpu ir]
  (let [r0 (reg cpu 0) r1 (reg cpu 1) n (lo31 r0)]
    (pending cpu ir {:count n :long? (bit-test r0 31)
                     :ecbs (cond (zero? n) []
                                 (bit-test r1 31) (wait-list cpu (addr cpu (bit-not r1)))
                                 :else [{:address (addr cpu r1) :value (word cpu (addr cpu r1))}])})))


(defn ^{:static true :edit "2026-12-20"} svc-002
  "Decodes the registers and parameters for CMS-SVC 002 and notes the job in the CPU state."
  [cpu ir]
  (let [r1 (reg cpu 1) a (addr cpu r1)
        indirect (bit-test r1 31) e (if indirect (addr cpu (word cpu a)) a)]
    (pending cpu ir (cond-> {:post-code (reg cpu 0) :ecb e :old-value (word cpu e)}
                      indirect (assoc :ascb (word cpu (+ a 4)) :erret (word cpu (+ a 8)))))))


(defn ^{:static true :edit "2026-12-20"} svc-010
  "Decodes the registers and parameters for CMS-SVC 010 and notes the job in the CPU state."
  [cpu ir]
  (let [r0 (reg cpu 0) r1 (reg cpu 1) get? (bit-test r1 31)]
    (pending cpu ir (cond-> {:operation (if get? :getmain :freemain)
                             :subpool (hi r0) :length (lo24 r0)}
                      (not get?) (assoc :area (lo24 r1))))))


(defn ^{:static true :edit "2026-12-20"} svc-011
  "Decodes the registers and parameters for CMS-SVC 011 and notes the job in the CPU state."
  [cpu ir]
  (pending cpu ir {:result-field (reg cpu 0) :options (bit-and 255 (reg cpu 1))}))


(defn- ^{:static true :edit "2026-12-20"} pointer
  "Masks a register content to the guest address."
  [cpu r] (addr cpu (reg cpu r)))


(defn ^{:static true :edit "2026-12-20"} svc-000
  "Decodes the registers and parameters for CMS-SVC 000 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:iob (pointer cpu 1) :optional-r0 (reg cpu 0)}))


(defn ^{:static true :edit "2026-12-20"} svc-003
  "Decodes the registers and parameters for CMS-SVC 003 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:return-code (reg cpu 15)}))


(defn ^{:static true :edit "2026-12-20"} svc-004
  "Decodes the registers and parameters for CMS-SVC 004 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:getmain-list (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-005
  "Decodes the registers and parameters for CMS-SVC 005 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:freemain-list (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-006
  "Decodes the registers and parameters for CMS-SVC 006 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:link-list (pointer cpu 15) :user-r1 (reg cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-007
  "Decodes the registers and parameters for CMS-SVC 007 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:xctl-list (pointer cpu 15)}))


(defn ^{:static true :edit "2026-12-20"} svc-008
  "Decodes the registers and parameters for CMS-SVC 008 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:load-r0 (reg cpu 0) :dcb-and-flags (reg cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-009
  "Decodes the registers and parameters for CMS-SVC 009 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:name (text cpu (storage cpu (pointer cpu 0) 8))}))


(defn ^{:static true :edit "2026-12-20"} svc-013
  "Decodes the registers and parameters for CMS-SVC 013 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:abend-r1 (reg cpu 1) :reason-r0 (reg cpu 0)}))


(defn ^{:static true :edit "2026-12-20"} svc-014
  "Decodes the registers and parameters for CMS-SVC 014 and notes the job in the CPU state."
  [cpu ir] (pending cpu ir {:pica (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} unknown
  "Identifies an unknown CMS request."
  [cpu ir] (pending cpu ir {:layout :opaque}))


(def ^{:static true :edit "2026-12-20"} profiles
  "Defines profiles for decoding the CMS-SVC parameters."
  {0 [[:EXCP :XDAP] #'svc-000] 1 [[:WAIT] #'svc-001] 2 [[:POST] #'svc-002]
   3 [[:EXIT] #'svc-003] 4 [[:GETMAIN] #'svc-004] 5 [[:FREEMAIN] #'svc-005]
   6 [[:LINK] #'svc-006] 7 [[:XCTL] #'svc-007] 8 [[:LOAD] #'svc-008]
   9 [[:DELETE] #'svc-009] 10 [[:GETMAIN :FREEMAIN] #'svc-010]
   11 [[:TIME] #'svc-011] 13 [[:ABEND] #'svc-013] 14 [[:SPIE] #'svc-014]
   202 [[:CMS] #'svc-202] 203 [[:CMS-203] #'svc-203] 204 [[:CMSCALL] #'svc-204]})


(def ^{:static true :edit "2026-12-20"} catalog
  "Defines catalog for decoding the CMS-SVC parameters."
  (into {} (for [n (range 256)]
             [n {:code n :hex (format "%02X" n) :profile :vm-cms
                 :status (cond (#{203 204} n) :opaque (profiles n) :reference :else :unmapped)
                 :names (get-in profiles [n 0] [:UNMAPPED])}])))


(def ^{:static true :edit "2026-12-20"} jump-table
  "Defines jump-table for decoding the CMS-SVC parameters."
  (into {} (for [n (range 256)] [n (get-in profiles [n 1] #'unknown)])))


(defn ^{:static true :edit "2026-12-20"} install
  "Select this profile before installing VM-specific overrides."
  [cpu]
  (assoc cpu :svc-catalog catalog :svc-table jump-table))


(defn ^{:static true :edit "2026-12-27"} return-202
  "Restore caller linkage. A zero high byte marks an optional inline AL4 word."
  [cpu ia rc]
  (let [state (assoc-in cpu [:gpr 15] rc)
        a (+ ia 2)
        binary? (contains? cpu :next-pc)
        next-index (inc (:pc cpu))]
    (if (and (or binary? (= (+ a 4) (get (:locations cpu) next-index)))
             (<= (+ a 4) (count (:memory cpu))) (zero? (nth (:memory cpu) a)))
      (let [handler (word cpu a)
            target (if (or (zero? rc) (= 1 handler)) (+ a 4) handler)]
        (assoc state :next-pc (if binary? target (get (:address-index cpu) target))))
      state)))
