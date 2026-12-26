;; rxenv.clj — Session-local REXX command environments and guest service 242.
;; RXENV.md
(ns esa390.rxenv
  (:require [clojure.string :as s] [esa390.assembly :as asm] [esa390.cc :as cc]
            [esa390.interpreter :as vm] [esa390.PSW :as psw] [esa390.subsystem3270 :as term])
  (:import [esa390.c GuestC Heap] [esa390.pli Pli] [java.util.function BooleanSupplier]))


(def ^:dynamic *scope*
  "The current guest invocation owns transient entries. A nested EXEC inherits this binding."
  nil)


(def ^:dynamic *active*
  "Reject a callback cycle before constructing another guest activation."
  #{})


(def ^:private reserved
  "Built-in names cannot be intercepted, even if a service is currently unavailable."
  #{"COMMAND" "CMS" "CP" "MVS" "TSO" "ISPF" "ISPEXEC" "XEDIT" "PANEL" "3270"
    "HOST" "RXENV" "GRAPHICS" "TCPIP" "VALUE" "SYSTEM" "EXECIO"})


(defn- ^{:static true :edit "2026-12-26"} require!
  "Report a supervisor return code to the guest rather than a host exception."
  [ok rc]
  (when-not ok (throw (ex-info "RXENV" {:rc rc}))))


(defn- ^{:static true :edit "2026-12-26"} text
  "Read a counted EBCDIC buffer inside the guest address space."
  [cpu address length]
  (require! (and (<= 0 address) (<= 0 length 4096)) 16)
  (String. (byte-array (map unchecked-byte (cc/read-b cpu address length))) (term/encoding)))


(defn ^{:static true :edit "2026-12-26"} service
  "SVC 242 takes the byte count in R0 and the control record address in R1."
  [control]
  (fn [cpu _]
    (cc/put-r cpu 15
              (try (control (text cpu (cc/reg cpu 1) (cc/reg cpu 0)))
                   (catch Exception _ 16)))))


(defn- ^{:static true :edit "2026-12-26"} assemble
  "Prepare a bounded single-section leaf routine with no privileged or I/O services."
  [source]
  (let [{:keys [sections instructions locations bytes entry] :as program}
        (asm/assemble source {:max-image 49152})
        allowed #{:LA :L :LR :LHI :LH :ST :STH :STC :LM :STM :A :AH :AHI :AR :S :SH :SR
                  :M :MH :MS :MSR :CR :C :CH :CHI :LTR :NR :N :OR :O :XR :X
                  :SLL :SRL :SLA :SRA :MVC :CLC :MVI :CLI :BCR :BC :BAS :BASR :BAL :BALR :BCT :BCTR}]
    (require! (and (nil? sections) (<= 1 (count bytes) 49152)
                   (<= 0 (.indexOf locations entry)) (every? #(allowed (first %)) instructions)) 16)
    program))


(defn- ^{:static true :edit "2026-12-26"} assembler-command
  "Bind request registers to a private problem-state memory image. R2 points at a 4096-byte reply area and R3 returns its length."
  [{:keys [instructions locations bytes entry symbols]} name command word arena]
  (term/check-input command)
  (let [end (count bytes) input (term/ebcdic command)
        entry (if (and arena @arena) (get symbols :RXREADY entry) entry)
        cpu (-> (vm/initial-state)
                (assoc :pc (.indexOf locations entry) :psw (psw/new-psw {:problem 1 :amode31 1})
                       :program-locations (conj locations end)
                       :memory (or (when arena @arena) (into (vec bytes) (repeat (- 65536 end) 0))))
                (cc/write-b 49152 input) (cc/write-b 57344 (term/ebcdic (format "%-8s" name)))
                (cc/put-r 0 (count input)) (cc/put-r 1 49152) (cc/put-r 2 53248)
                (cc/put-r 3 0) (cc/put-r 4 57344) (cc/put-r 5 @word) (cc/put-r 13 57600)
                (cc/put-r 14 end) (cc/put-r 15 entry))
        returned (atom false)
        result (vm/run instructions {:cpu cpu :max-steps 10000
                                     :trace (fn [before ir after]
                                              (when (= (count instructions) (:pc after))
                                                (reset! returned (and (= :BCR (first ir))
                                                                      (= [15 14] (subvec ir 3))
                                                                      (= end (cc/reg before 14))))))})
        n (cc/reg result 3)]
    (require! @returned 16)
    (when arena
      ;; Never retain the previous command or reply in the ABI scratch buffers.
      (reset! arena (:memory (cc/write-b result 49152 (repeat 8192 0)))))
    (reset! word (cc/reg result 5))
    {:rc (cc/reg result 15) :output (if (zero? n) [] [(text result (cc/reg result 2) n)])}))


(defn ^{:static true :edit "2026-12-26"} enter
  "Create a child scope. Only nested calls in this same VM may see its parents."
  [token]
  {:token token :entries (atom {}) :parent (when (= token (:token *scope*)) *scope*)})


(defn- ^{:static true :edit "2026-12-26"} tables
  "A system extension has priority over local registrations, including older ones."
  [token resident system]
  (let [local (when (= token (:token *scope*)) *scope*)]
    (concat (when system [system]) (map :entries (take-while some? (iterate :parent local))) [resident])))


(defn- ^{:static true :edit "2026-12-26"} locate
  "Return the table containing the visible name."
  [stores name]
  (some #(when (contains? @% name) %) stores))


(defn- ^{:static true :edit "2026-12-26"} record-text
  "Decode RXE1 with fixed character fields so adjacent full-width operands stay distinct."
  [request]
  (if (and (= 48 (count request)) (s/starts-with? request "RXE1"))
    (let [[op name language member scope]
          (map #(s/trim (subs request %1 %2)) [4 12 20 28 36] [12 20 28 36 48])]
      (require! (#{"REGISTER" "QUERY" "DROP"} op) 16)
      (s/join " " [op name language member scope]))
    request))


(defn ^{:static true :edit "2026-12-26"} control
  "Install a source snapshot with an explicit lifetime. Only the trusted supervisor sets admin?."
  [token resident request lookup execute & [system admin?]]
  (try
    (require! (and (string? request) (<= 1 (count request) 4096)
                   (not (re-find #"[\r\n\x00]" request))) 16)
    (let [request (record-text request)
          tokens (s/split (s/upper-case (s/trim request)) #"\s+")
          [verb name language member lifetime initial & extra]
          (if (and (#{"REGISTER" "QUERY" "DROP" "UNREGISTER"} (first tokens))
                   (= "ENVIRONMENT" (second tokens)))
            (cons (first tokens) (drop 2 tokens)) tokens)
          op (if (= verb "UNREGISTER") "DROP" verb)
          stores (tables token resident system)
          monitor (or system resident)]
      (require! (and name (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" name)) 16)
      (require! (or (= op "EXEC") (not (reserved name))) 12)
      (case op
        "EXEC" (let [[_ _ tail] (s/split (s/trim request) #"\s+" 3)]
                 (or (execute name tail) 0))
        "REGISTER"
        (let [type ({"C" "C" "PLI" "PLI" "ASM" "ASSEMBLE" "REXX" "EXEC"} language)
              target (case lifetime
                       "TRANSIENT" (when (= token (:token *scope*)) (:entries *scope*))
                       "RESIDENT" resident
                       "SYSTEM" (do (require! (and system admin? (empty? *active*)) 12) system)
                       nil)
              value (if initial (Integer/parseInt initial) 0)]
          (require! (and type target member (not extra) (re-matches #"[A-Z0-9@$#]{1,8}" member)) 16)
          (require! (not (locate stores name)) 4)
          (require! (< (count @target) 32) 28)
          ;; No registry lock during disk access, compilation or guest execution.
          (let [source (try (lookup member type) (catch Exception _ nil))]
            (require! (seq source) 8)
            (require! (<= (count source) 65536) 28)
            (let [arena (when (not= lifetime "TRANSIENT") (atom nil))
                  image (case language "C" (let [program (GuestC. source)] (if arena program source))
                              "PLI" (Pli. source) "ASM" (assemble source) "REXX" source)]
              (locking monitor
                (require! (not (locate stores name)) 4)
                (require! (< (count @target) 32) 28)
                (swap! target assoc name {:name name :language language :member member
                                          :lifetime lifetime :arena arena :image image :word (atom value) :busy (atom false) :queue (atom [])})
                0))))
        ("QUERY" "DROP")
        (locking monitor
          (let [table (locate stores name)]
            (require! (nil? language) 16)
            (require! table 8)
            (when (= op "DROP")
              (require! (or (not (identical? table system)) (and admin? (empty? *active*))) 12)
              (let [e (get @table name)] (require! (and (not @(:busy e)) (empty? @(:queue e))) 12))
              (swap! table dissoc name))
            0))
        16))
    (catch Exception e (or (:rc (ex-data e)) 16))))


(defn- ^{:static true :edit "2026-12-26"} invoke-handler
  "Deliver a request to the owning program. Commit only the guest state word after a normal return."
  [{:keys [language image word name member arena]} command driver script]
  (let [staged (atom @word)
        request {:arena arena :command command :name name :word staged}
        reply (case language
                "REXX" (select-keys (script member image request) [:rc :output])
                "ASM"
                (assembler-command image name command staged arena)
                (let [out (atom []) device (driver out request)
                      cancel (reify BooleanSupplier (getAsBoolean [_] (.isInterrupted (Thread/currentThread))))
                      rc (cond
                           (and arena (= language "C"))
                           (.event ^GuestC image device cancel (into-array String [name command]))
                           arena (.event ^Pli image device cancel)
                           (= language "C")
                           (.runCommand (GuestC. image) (Heap. 4096 1048576) device cancel
                                        (into-array String [name command]))
                           :else (.run ^Pli image device cancel 1048576))]
                  {:rc rc :output @out}))]
    (reset! word @staged)
    reply))


(defn- ^{:static true :edit "2026-12-26"} claim
  "Serialize SYSTEM requests in arrival order. Never block a nested handler on another busy service."
  [monitor e]
  (let [q (:queue e) ticket (Object.)]
    (cond
      (and (empty? @q) (compare-and-set! (:busy e) false true)) e
      (or (not= "SYSTEM" (:lifetime e)) (seq *active*)) :busy
      :else
      (do
        (swap! q conj ticket)
        (try
          (loop []
            (cond
              (not (identical? e (get @monitor (:name e)))) :busy
              (and (identical? ticket (first @q)) (compare-and-set! (:busy e) false true)) e
              :else (do (.wait ^Object monitor) (recur))))
          (catch InterruptedException _ (.interrupt (Thread/currentThread)) :busy)
          (finally
            (swap! q #(filterv (fn [item] (not (identical? ticket item))) %))
            (.notifyAll ^Object monitor)))))))


(defn ^{:static true :edit "2026-12-26"} dispatch
  "Claim a registration briefly under the registry monitor. Execute guest code outside that lock."
  [token resident name command driver system script]
  (let [entry (locking system
                (when-let [e (some #(get @% name) (tables token resident system))]
                  (claim system e)))]
    (cond
      (nil? entry) nil
      (= :busy entry) {:rc 12 :custom-address true}
      :else
      (assoc
       (try
         (require! (and (< (count *active*) 8) (not (*active* [token name]))) 12)
         (require! (and (<= (count command) 4096) (not (s/includes? command "\u0000"))) 16)
         (binding [*active* (conj *active* [token name])
                   *scope* (enter token)]
           (invoke-handler entry command driver script))
         (catch Exception e {:rc (or (:rc (ex-data e)) 24) :error "ADDRESS handler failed"})
         (finally (locking system (reset! (:busy entry) false) (.notifyAll ^Object system))))
       :custom-address true))))
