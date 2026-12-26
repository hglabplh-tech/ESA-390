;; PSW.clj — Program status word and condition code.
;; MAINTENANCE.md
(ns esa390.PSW)


;; IBM bit numbers, highest value bit first. Reserved bits implicitly 0.
(def ^{:static true :edit "2026-12-20"} reset-psw
  "Immutable reset values. Each CPU gets its own PSW atom from it."
  {:per 0 :dat 0 :io 0 :external 0 ; 1,5,6,7
   :key 0 :ec 0 :machine-check 0 :wait 0 :problem 0 ; 8..15
   :asc 0 :cc 0 ; 16..19
   :fixed-overflow 0 :decimal-overflow 0 :exponent-underflow 0 :significance 0
   :amode31 0 :ia 0}) ; 32,33..63


(def ^{:static true :edit "2026-12-20"} initial-psw
  "Alias for reset-psw."
   reset-psw)


(defn ^{:static true :edit "2026-12-20"} load-ipl
  "Eight bytes from real address 0. Checks format, no facility check."
  [octets]
  (when-not (and (= 8 (count octets))
                 (every? #(and (integer? %) (<= -128 % 255)) octets))
    (throw (ex-info "Acht PSW-Bytes erwartet" {})))
  (let [[s k p r a b c d] (map #(bit-and 255 %) octets)
        bit (fn [x i] (bit-and 1 (bit-shift-right x i)))]
    (when (or (pos? (bit-and s 0xb8)) (zero? (bit k 3))
              (pos? r) (and (< a 128) (pos? a)))
      (throw (ex-info "Ungültiges ESA/390-PSW" {:bytes octets})))
    {:per (bit s 6) :dat (bit s 2) :io (bit s 1) :external (bit s 0)
     :key (quot k 16) :ec 1 :machine-check (bit k 2) :wait (bit k 1) :problem (bit k 0)
     :asc (quot p 64) :cc (bit-and 3 (quot p 16))
     :fixed-overflow (bit p 3) :decimal-overflow (bit p 2)
     :exponent-underflow (bit p 1) :significance (bit p 0)
     :amode31 (bit a 7) :ia (+ (* (mod a 128) 16777216) (* b 65536) (* c 256) d)}))


(defn ^{:static true :edit "2026-12-20"} valid?
  "Checks the validity of the input."
  [p]
  (and (map? p) (integer? (:cc p)) (<= 0 (:cc p) 3)))


(defn ^{:static true :edit "2026-12-20"} new-psw
  "Creates an independent program status word for a CPU."
  ([] (new-psw initial-psw))
  ([p] (atom (merge initial-psw p) :validator valid?)))


(defn ^{:static true :edit "2026-12-20"} snapshot
  "Read a consistent PSW copy from the Atom or older CPU format."
  [{:keys [psw cc]}]
  (cond (instance? clojure.lang.IDeref psw) @psw
        (map? psw) psw
        :else (assoc initial-psw :cc (or cc 0))))


(defn ^{:static true :edit "2026-12-20"} ensure-atom
  "Normalizes the program status word to one atom."
  [cpu]
  (let [p (:psw cpu)
        a (if (instance? clojure.lang.Atom p) p (new-psw (snapshot cpu)))]
    (when (contains? cpu :cc)
      (when-not (valid? {:cc (:cc cpu)}) (throw (ex-info "Invalid CC" {})))
      (swap! a assoc :cc (:cc cpu)))
    (assoc (dissoc cpu :cc) :psw a)))


(defn ^{:static true :edit "2026-12-20"} cc
  "Read the condition code from the current PSW."
  [cpu] (:cc (snapshot cpu)))


(defn ^{:static true :edit "2026-12-20"} set-cc!
  "Update the condition code in the program status word."
  [cpu value]
  (when-not (valid? {:cc value}) (throw (ex-info "Invalid CC" {:cc value})))
  (swap! (:psw cpu) assoc :cc value)
  cpu)


(defn ^{:static true :edit "2026-12-20"} matches?
  "Checks the bit of the branch mask belonging to the CC position."
  [cpu mask]
  (let [c (cc cpu)]
    (when-not (and (integer? c) (<= 0 c 3) (integer? mask) (<= 0 mask 15))
      (throw (ex-info "CC oder Maske ungültig" {:cc c :mask mask})))
    (bit-test (long mask) (- 3 c))))
