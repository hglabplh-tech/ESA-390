;; cms.clj — Dekodierung der CMS-SVC-Parameter.
;; MAINTENANCE.md
(ns esa390.cms
  "Conversational Monitor System guest interface. No guest service is executed."
  (:require [esa390.PSW :as psw] [clojure.string :as str]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [ok message data]
  (when-not ok (throw (ex-info message data))))


(defn ^{:static true :edit "2026-12-20"} reg
  "Liest das angegebene allgemeine Register."
  [cpu r]
  (let [v (get (:gpr cpu) r)]
    (check (and (integer? v) (<= -2147483648 v 4294967295))
           "Missing or invalid ESA register" {:register r :value v})
    (bit-and v 0xffffffff)))


(defn ^{:static true :edit "2026-12-20"} storage
  "Validiert den angeforderten Gastbereich und normalisiert seine Bytes auf 0 bis 255."
  [cpu a n]
  (let [mem (:memory cpu)]
    (check (and (integer? a) (integer? n) (<= 0 n 65536) (<= 0 a (count mem))
                (<= n (- (count mem) a)))
           "CMS storage range unavailable" {:address a :length n :size (count mem)})
    (mapv (fn [i] (let [v (nth mem i)]
                    (check (and (integer? v) (<= -128 v 255)) "Invalid byte" {:address i})
                    (bit-and 255 v))) (range a (+ a n)))))


(defn ^{:static true :edit "2026-12-20"} word
  "Liest vier Gastbytes als Vollwort."
  [cpu a] (reduce #(+ (* 256 %1) %2) 0 (storage cpu a 4)))


(defn- ^{:static true :edit "2026-12-20"} lo24
  "Isoliert die unteren 24 Adressbits."
  [v] (bit-and 0xffffff v))


(defn- ^{:static true :edit "2026-12-20"} lo31
  "Entfernt das oberste Flag einer 31-Bit-Adresse."
  [v] (bit-and 0x7fffffff v))


(defn- ^{:static true :edit "2026-12-20"} hi
  "Liest das höchste Byte des Registers."
  [v] (unsigned-bit-shift-right v 24))


(defn- ^{:static true :edit "2026-12-20"} addr
  "Wählt 24 oder 31 Adressbits gemäß PSW."
  [cpu v] (if (= 1 (:amode31 (psw/snapshot cpu))) (lo31 v) (lo24 v)))


(defn- ^{:static true :edit "2026-12-20"} text
  "Dekodiert Bytes mit dem CMS-Zeichensatz."
  [cpu bs]
  (String. (byte-array (map unchecked-byte bs)) ^String (get cpu :cms-charset "Cp037")))


(defn ^{:static true :edit "2026-12-20"} tokens
  "Liest die Kommandofelder der Parameterliste."
  [cpu a]
  ;; Only for the fenced command PLIST convention. Binary lists are separate.
  (loop [p a out []]
    (check (and (< (count out) 4096) (< (count out) (get cpu :cms-scan-limit 256)))
           "Missing PLIST fence within VM limit" {:plist a})
    (let [b (storage cpu p 8)]
      (if (every? #(= 255 %) b)
        out (recur (+ p 8) (conj out (str/replace (text cpu b) #" +$" "")))))))


(defn ^{:static true :edit "2026-12-20"} eplist
  "Dekodiert die erweiterte Parameterliste."
  [cpu a]
  (check (pos? a) "Missing EPLIST pointer" {:address a})
  (let [[cmd start end] (map #(word cpu (+ a %)) [0 4 8])]
    {:address a :eplcmd cmd :eplargbg start :eplargnd end
     :arguments (text cpu (storage cpu start (- end start)))}))


(def ^{:static true :edit "2026-12-20"} call-types
  "Datenbindung call-types für Dekodierung der CMS-SVC-Parameter."
  {0 :program 1 :exec-or-ecf 2 :subcom 3 :nonucxe 4 :nonucxt 5 :function
   6 :immediate 11 :terminal 12 :exec 13 :exec-msg 14 :exec-nomsg
   16 :exec-special 254 :end-command 255 :service})


(defn- ^{:static true :edit "2026-12-20"} params
  "Ermittelt die Parameter des Gastaufrufs."
  [cpu type p extended?]
  (let [layout (get cpu :cms-layout
                    (cond (#{2 5 16 254 255} type) :opaque
                          (#{0 1 3 4 11 12 13 14} type) :tokens
                          :else :opaque))
        base {:call-type type :kind (get call-types type :unknown)
              :plist p :layout layout :r0 (reg cpu 0)}
        parsed (case layout
                 :tokens (let [ts (tokens cpu p)]
                           (check (not (str/blank? (first ts))) "Missing command" {:plist p})
                           {:command (first ts) :tokens ts})
                 :opaque {}
                 :header {:header (storage cpu p 8)}
                 (throw (ex-info "Unknown CMS layout" {:layout layout})))]
    (cond-> (merge base parsed)
      extended? (assoc :eplist (eplist cpu (reg cpu 0))))))


(defn ^{:static true :edit "2026-12-20"} decode-202
  "Wertet Aufruftyp und Parameter von SVC 202 aus."
  [cpu]
  (let [r1 (reg cpu 1) t (hi r1) p (lo24 r1)
        ia (or (get (:locations cpu) (:pc cpu)) (:ia (psw/snapshot cpu)))]
    (check (< -1 ia 0x1000000) "SVC 202 must be below 16 MiB" {:ia ia})
    (check (not= 6 t) "Immediate command is not a SVC 202 call" {:type t})
    (check (pos? p) "Missing R1 PLIST address" {:r1 r1})
    (assoc (params cpu t p (get cpu :cms-eplist? (boolean (#{1 3 5 11} t))))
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
  "Speichert einen dekodierten Auftrag zur späteren Ausführung."
  [cpu ir args]
  (let [call (assoc (:last-svc cpu) :profile :vm-cms :stub? true :args args
                    :ir ir :gpr (:gpr cpu) :psw (psw/snapshot cpu))]
    (when (:strict-svc? cpu) (throw (ex-info "CMS execution not implemented" call)))
    (assoc cpu :last-svc call)))


(defn ^{:static true :edit "2026-12-20"} svc-202
  "Dekodiert die Register und Parameter für CMS-SVC 202 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  (let [{:keys [command plist eplist] :as args} (decode-202 cpu)]
    ;; TODO enqueue the requested command, provide linkage and return R15.
    (pending cpu ir args)))


(defn ^{:static true :edit "2026-12-20"} svc-203
  "Dekodiert die Register und Parameter für CMS-SVC 203 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  ;; No public raw ABI assumed.
  (pending cpu ir {:phase :before-svc :layout :opaque}))


(defn ^{:static true :edit "2026-12-20"} svc-204
  "Dekodiert die Register und Parameter für CMS-SVC 204 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  ;; A VM may supply a macro-specific decoder. Raw and callee frames differ.
  (let [args (if-let [decode (:cms-decode-204 cpu)] (decode cpu ir)
               {:phase :before-svc :layout :opaque :r0 (reg cpu 0) :r1 (reg cpu 1)})]
    (pending cpu ir args)))


(defn- ^{:static true :edit "2026-12-20"} wait-list
  "Liest die Liste der Ereignisse eines WAIT-Aufrufs."
  [cpu a]
  (loop [p a out []]
    (check (< (count out) 1024) "Unterminated ECB list" {:address a})
    (let [w (word cpu p) e (addr cpu w)
          result (conj out {:address e :value (word cpu e)})]
      (if (bit-test w 31) result (recur (+ p 4) result)))))


(defn ^{:static true :edit "2026-12-20"} svc-001
  "Dekodiert die Register und Parameter für CMS-SVC 001 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  (let [r0 (reg cpu 0) r1 (reg cpu 1) n (lo31 r0)]
    (pending cpu ir {:count n :long? (bit-test r0 31)
                     :ecbs (cond (zero? n) []
                                 (bit-test r1 31) (wait-list cpu (addr cpu (bit-not r1)))
                                 :else [{:address (addr cpu r1) :value (word cpu (addr cpu r1))}])})))


(defn ^{:static true :edit "2026-12-20"} svc-002
  "Dekodiert die Register und Parameter für CMS-SVC 002 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  (let [r1 (reg cpu 1) a (addr cpu r1)
        indirect (bit-test r1 31) e (if indirect (addr cpu (word cpu a)) a)]
    (pending cpu ir (cond-> {:post-code (reg cpu 0) :ecb e :old-value (word cpu e)}
                      indirect (assoc :ascb (word cpu (+ a 4)) :erret (word cpu (+ a 8)))))))


(defn ^{:static true :edit "2026-12-20"} svc-010
  "Dekodiert die Register und Parameter für CMS-SVC 010 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  (let [r0 (reg cpu 0) r1 (reg cpu 1) get? (bit-test r1 31)]
    (pending cpu ir (cond-> {:operation (if get? :getmain :freemain)
                             :subpool (hi r0) :length (lo24 r0)}
                      (not get?) (assoc :area (lo24 r1))))))


(defn ^{:static true :edit "2026-12-20"} svc-011
  "Dekodiert die Register und Parameter für CMS-SVC 011 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir]
  (pending cpu ir {:result-field (reg cpu 0) :options (bit-and 255 (reg cpu 1))}))


(defn- ^{:static true :edit "2026-12-20"} pointer
  "Maskiert einen Registerinhalt zur Gastadresse."
  [cpu r] (addr cpu (reg cpu r)))


(defn ^{:static true :edit "2026-12-20"} svc-000
  "Dekodiert die Register und Parameter für CMS-SVC 000 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:iob (pointer cpu 1) :optional-r0 (reg cpu 0)}))


(defn ^{:static true :edit "2026-12-20"} svc-003
  "Dekodiert die Register und Parameter für CMS-SVC 003 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:return-code (reg cpu 15)}))


(defn ^{:static true :edit "2026-12-20"} svc-004
  "Dekodiert die Register und Parameter für CMS-SVC 004 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:getmain-list (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-005
  "Dekodiert die Register und Parameter für CMS-SVC 005 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:freemain-list (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-006
  "Dekodiert die Register und Parameter für CMS-SVC 006 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:link-list (pointer cpu 15) :user-r1 (reg cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-007
  "Dekodiert die Register und Parameter für CMS-SVC 007 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:xctl-list (pointer cpu 15)}))


(defn ^{:static true :edit "2026-12-20"} svc-008
  "Dekodiert die Register und Parameter für CMS-SVC 008 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:load-r0 (reg cpu 0) :dcb-and-flags (reg cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} svc-009
  "Dekodiert die Register und Parameter für CMS-SVC 009 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:name (text cpu (storage cpu (pointer cpu 0) 8))}))


(defn ^{:static true :edit "2026-12-20"} svc-013
  "Dekodiert die Register und Parameter für CMS-SVC 013 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:abend-r1 (reg cpu 1) :reason-r0 (reg cpu 0)}))


(defn ^{:static true :edit "2026-12-20"} svc-014
  "Dekodiert die Register und Parameter für CMS-SVC 014 und vermerkt den Auftrag im CPU-Zustand."
  [cpu ir] (pending cpu ir {:pica (pointer cpu 1)}))


(defn ^{:static true :edit "2026-12-20"} unknown
  "Kennzeichnet eine unbekannte CMS-Anforderung."
  [cpu ir] (pending cpu ir {:layout :opaque}))


(def ^{:static true :edit "2026-12-20"} profiles
  "Datenbindung profiles für Dekodierung der CMS-SVC-Parameter."
  {0 [[:EXCP :XDAP] #'svc-000] 1 [[:WAIT] #'svc-001] 2 [[:POST] #'svc-002]
   3 [[:EXIT] #'svc-003] 4 [[:GETMAIN] #'svc-004] 5 [[:FREEMAIN] #'svc-005]
   6 [[:LINK] #'svc-006] 7 [[:XCTL] #'svc-007] 8 [[:LOAD] #'svc-008]
   9 [[:DELETE] #'svc-009] 10 [[:GETMAIN :FREEMAIN] #'svc-010]
   11 [[:TIME] #'svc-011] 13 [[:ABEND] #'svc-013] 14 [[:SPIE] #'svc-014]
   202 [[:CMS] #'svc-202] 203 [[:CMS-203] #'svc-203] 204 [[:CMSCALL] #'svc-204]})


(def ^{:static true :edit "2026-12-20"} catalog
  "Datenbindung catalog für Dekodierung der CMS-SVC-Parameter."
  (into {} (for [n (range 256)]
             [n {:code n :hex (format "%02X" n) :profile :vm-cms
                 :status (cond (#{203 204} n) :opaque (profiles n) :reference :else :unmapped)
                 :names (get-in profiles [n 0] [:UNMAPPED])}])))


(def ^{:static true :edit "2026-12-20"} jump-table
  "Datenbindung jump-table für Dekodierung der CMS-SVC-Parameter."
  (into {} (for [n (range 256)] [n (get-in profiles [n 1] #'unknown)])))


(defn ^{:static true :edit "2026-12-20"} install
  "Select this profile before installing VM-specific overrides."
  [cpu]
  (assoc cpu :svc-catalog catalog :svc-table jump-table))
