;; assembly.clj — Assembly runs and address counters.
;; docs/OBJECT-DECK.md
(ns esa390.assembly
  (:require [esa390.os-macros :as os] [esa390.cards :as cards] [esa390.sections :as sections] [esa390.source :as source] [esa390.controls :as ctrl] [esa390.macros :as macros] [esa390.address-resolution :as addr] [esa390.literal-pools :as pools]
            [esa390.relocations :as rel]  [esa390.parser :as p] [esa390.directives :as d]
            [esa390.object-deck :as obj] [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} advance
  "Increases the address counter by the occupied length. See docs/OBJECT-DECK.md."
  [{:keys [offset dummy max-image] :as st} n bytes]
  (let [end (+ offset n)]
    (d/check (<= 0 end (or max-image 0xffffff)) "Abschnitt zu groß" end)
    (if dummy
      (-> st (assoc :offset end) (update-in [:dsects dummy] (fnil max 0) end))
      (let [at (:offset st) high (count (:bytes st))]
        (d/check (or (= high at) (not-any? #(<= at % (dec end)) (:locations st))) "ORG overlaps code" at)
        (-> st (assoc :offset end)
            (update :bytes (fn [old]
                             (if (= at high) (into old bytes)
                               (into (reduce-kv #(assoc %1 (+ at %2) %3) old
                                                (vec (take (min n (- high at)) bytes)))
                                     (drop (- high at) bytes))))))))))


(defn- ^{:static true :edit "2026-12-20"} align
  "Move the address counter to the next required limit. See docs/OBJECT-DECK.md."
  [st a]
  (let [n (mod (- (:offset st)) a)]
    (advance st n (repeat n 0))))


(defn- ^{:static true :edit "2026-12-20"} define-symbol
  "Enter an icon with its current address. See docs/OBJECT-DECK.md."
  [st label value]
  (if-not label st
    (do (d/check (not (contains? (:symbols st) label)) "Doppeltes Symbol" label)
        (-> st (assoc-in [:symbols label] value) (assoc-in [:domains label] (or (:dummy st) :code))))))


(defn- ^{:static true :edit "2026-12-20"} data-handler
  "Processes DC and DS definitions. See docs/OBJECT-DECK.md."
  [st {:keys [label data directive]}]
  (d/check (seq data) "Datenfeld erwartet" directive)
  (reduce
   (fn [state [i spec]]
     (let [a (align state (:align spec))
           b (define-symbol a (when (zero? i) label) (:offset a))
           address? (and (= directive :DC) (#{:A :Y :V :Q} (:type spec))
                         (not (get (:data-hooks st) (:type spec))) (not (get (:data-hooks st) [:DC (:type spec)])))
           b (if (and address? (not (:dummy st))) (rel/reserve b spec) b)
           unit (if address? (repeat (* (or (:length spec) (d/widths (:type spec)))
                                        (count (d/split-fields (:value spec)))) 0)
                    (d/data-unit (:data-hooks st) (assoc spec :directive directive)))
           b (if (and label (zero? i)) (assoc-in b [:lengths label] (count unit)) b)
           n (*' (:repeat spec) (count unit))]
       (if (zero? n) b
         (if (and (= :DS directive) (not (:dummy b)) (< (:offset b) (count (:bytes b))))
           (let [end (+ (:offset b) n) high (count (:bytes b))]
             (if (<= end high) (assoc b :offset end)
               (advance (assoc b :offset high) (- end high) (repeat (- end high) 0))))
           (advance b n (take n (cycle unit)))))))
   st (map-indexed vector data)))


(defn- ^{:static true :edit "2026-12-20"} section-handler
  "Switches the active section. See docs/OBJECT-DECK.md."
  [st {:keys [label directive args]}]
  (d/check (if (= directive :START) (or (empty? args) (= ["0"] args)) (empty? args))
           "Nur Startadresse 0 unterstützt" args)
  (if (= directive :DSECT)
    (do (d/check label "DSECT braucht einen Namen" label)
        (-> st (assoc :dummy label :offset 0) (assoc-in [:dsects label] 0)
            (define-symbol label 0)))
    (let [section (or label (:section st) :DEFAULT)]
      (d/check (or (nil? (:section st)) (= section (:section st))) "Zweite CSECT" label)
      (cond-> (assoc st :dummy nil :section section :offset (count (:bytes st)))
        (nil? (:section st)) (define-symbol label 0)))))


(defn- ^{:static true :edit "2026-12-20"} integer-value
  "Determines an integer operand. See docs/OBJECT-DECK.md."
  [st x]
  (first (addr/expression st x)))


(defn- ^{:static true :edit "2026-12-20"} equ
  "Binds an icon to the value of an EQU expression. See docs/OBJECT-DECK.md."
  [st {:keys [label args]}]
  (d/check (and label (= 1 (count args))) "EQU braucht Name und Wert" args)
  (try (let [[v domain] (addr/expression st (first args))]
         (assoc-in (define-symbol st label v) [:domains label] domain))
       (catch clojure.lang.ExceptionInfo e
         (if (:term (ex-data e))
           (update st :pending-equ (fnil conj []) [label (first args) (:offset st) (:dummy st)])
           (throw e)))))


(defn- ^{:static true :edit "2026-12-29"} finish-equ
  "Resolve forward EQU chains using the location at each original definition."
  [st]
  (loop [state st]
    (if-let [pending (seq (:pending-equ state))]
      (let [after (reduce (fn [m [label arg at dummy]]
                            (equ (assoc m :offset at :dummy dummy) {:label label :args [arg]}))
                          (dissoc state :pending-equ) pending)]
        (d/check (< (count (:pending-equ after)) (count pending)) "Unresolved EQU" (first pending))
        (recur (assoc after :offset (:offset st) :dummy (:dummy st))))
      state)))


(defn- ^{:static true :edit "2026-12-20"} base-registers
  "Update the basic registers available. See docs/OBJECT-DECK.md."
  [st {:keys [directive args]}]
  (let [using (= directive :USING)
        regs (if using (rest args) args)
        base (when using [(first args) (:offset st)])]
    (d/check (seq regs) "Register fehlt" args)
    (reduce (fn [state [i r]]
              (let [n (integer-value st (s/replace r #"(?i)^R(?=[0-9]+$)" ""))]
                (d/check (<= 0 n 15) "Register ungültig" r)
                (if using (-> state (assoc-in [:bases n] (conj base (* 4096 i))))
                    (update state :bases dissoc n))))
            st (map-indexed vector regs))))


(defn- ^{:static true :edit "2026-12-20"} finish
  "Closes the current assembly run. See docs/OBJECT-DECK.md."
  [st {:keys [args]}]
  (d/check (<= (count args) 1) "END erwartet maximal ein Ziel" args)
  (let [entry (if (seq args) (integer-value st (first args)) 0)]
    (d/check (and (even? entry) (or (zero? entry) (< 0 entry (count (:bytes st))))) "Einstieg ungültig" entry)
    (assoc st :ended true :entry entry)))


(defn- ^{:static true :edit "2026-12-20"} unsupported
  "Reports an unsupported statement with context. See docs/OBJECT-DECK.md."
  [_ row] (throw (ex-info "Direktive erfordert eigenen Hook" row)))


(defn- ^{:static true :edit "2026-12-20"} listing
  "Processes the control of the assembler list. See docs/OBJECT-DECK.md."
  [st row] (update st :listing conj row))


(defn- ^{:static true :edit "2026-12-20"} mode
  "Processes addressing and residence specifications. See docs/OBJECT-DECK.md."
  [st {:keys [directive args]}]
  (d/check (if (= directive :AMODE) (= args ["31"]) (contains? #{["24"] ["ANY"]} args))
           "Unsupported addressing or residence mode" args)
  (assoc st directive (first args)))


(defn- ^{:static true :edit "2026-12-20"} origin
  "Sets the address counter for ORG. See docs/OBJECT-DECK.md."
  [st {:keys [args]}]
  (let [args (remove s/blank? args)]
  (d/check (<= (count args) 1) "ORG expects at most one operand" args)
  (let [dest (if (seq args) (integer-value (update st :symbols #(merge (:forward-values st) %)) (first args))
               (if (:dummy st) (get-in st [:dsects (:dummy st)]) (count (:bytes st))))
        n (- dest (:offset st))]
    (d/check (not (neg? dest)) "Negative ORG" args)
    (if (or (neg? n) (and (not (:dummy st)) (<= dest (count (:bytes st)))))
      (assoc st :offset dest) (advance st n (repeat n 0))))))


(defn- ^{:static true :edit "2026-12-20"} cnop
  "Calculates the replenishment to the required CNOP offset. See docs/OBJECT-DECK.md."
  [st {:keys [args]}]
  (d/check (= 2 (count args)) "CNOP braucht Offset und Grenze" args)
  (let [[k boundary] (mapv #(integer-value st %) args)
        a (align st 2)]
    (d/check (and (#{4 8 16} boundary) (even? k) (<= 0 k (dec boundary))) "CNOP ungültig" args)
    (let [n (mod (- k (:offset a)) boundary)]
      (advance a n (take n (cycle [7 0]))))))


(defn- ^{:static true :edit "2026-12-20"} channel-word
  "Creates a channel command word. See docs/OBJECT-DECK.md."
  [st row]
  (let [a (align st 8)]
    (ctrl/ccw (define-symbol a (:label row) (:offset a)) row)))


(def ^{:static true :edit "2026-12-20"} directive-hooks
  "Defines directive-hooks for assembly runs and address counters."
  (merge (zipmap (keys d/directives) (repeat #'unsupported))
         (zipmap [:TITLE :SPACE :EJECT :PRINT :LTORG :ANOP] (repeat #'listing))
         {:RSECT (fn [st row] (assoc (section-handler st row) :read-only true))
          :DXD #'sections/dummy :COM #'sections/dummy
          :CCW #'channel-word :CCW0 #'channel-word :CCW1 #'channel-word
          :PUSH #'ctrl/stack-op :POP #'ctrl/stack-op :PRINT #'ctrl/print-options :MNOTE #'ctrl/note
          :ENTRY #'rel/declare-names :EXTRN #'rel/declare-names :WXTRN #'rel/declare-names
          :LTORG (fn [st row] (let [a (align st 8)] (define-symbol a (:label row) (:offset a))))
          :ORG #'origin :CNOP #'cnop :DSECT #'section-handler :CSECT #'section-handler :START #'section-handler
          :DS #'data-handler :DC #'data-handler :EQU #'equ :END #'finish
          :USING #'base-registers :DROP #'base-registers :AMODE #'mode :RMODE #'mode}))


(defn- ^{:static true :edit "2026-12-20"} build
  "Builds section data and icon information from the input lines."
  [input opts other]
   (let [table (merge directive-hooks (:directive-hooks opts))
         rows (pools/expand input)]
     (-> (reduce
      (fn [st row]
        (d/check (not (:ended st)) "Zeile nach END" row)
        (if-let [op (:directive row)]
          ((table op) st row)
          (if (and (:legacy-ex opts) (:dummy st))
            (let [a (align st 2) n (if (:op row) (addr/size (:op row)) (count (obj/encode row)))]
              (advance (define-symbol a (or (:label row) (:label (meta row))) (:offset a)) n []))
          (do (d/check (nil? (:dummy st)) "Befehl innerhalb einer DSECT" row)
              (let [a (align st 2) defer (:op row)
                    bs (if defer (repeat (addr/size defer) 0) (obj/encode row))
                    a (if defer (update a :fixups conj
                                  (assoc (select-keys a [:offset :bases :base-domains])
                                         :row row :index (count (:instructions a)))) a)]

                (-> a (define-symbol (or (:label row) (:label (meta row))) (:offset a))
                    (update :locations conj (:offset a)) (update :instructions conj row)
                    (advance (count bs) bs)))))))
      {:forward-values (into {} (for [{:keys [label directive args]} input
                                      :when (and (= :EQU directive) (re-matches #"(?:[0-9]+|X'[0-9A-F]+'|B'[01]+')" (or (first args) "")))]
                                  [label (integer-value {} (first args))]))
       :fixups [] :locations [] :addresses [] :relocations [] :entries [] :externals (into (sorted-map) (zipmap other (repeat :internal))) :bytes [] :symbols {} :offset 0 :instructions [] :listing [] :bases {}
       :max-image (:max-image opts) :dsects {} :data-hooks (merge d/data-hooks (:data-hooks opts))}
      rows) finish-equ addr/patch (as-> state (update state :bases (fn [bases] (update-vals bases (fn [[source at delta]] (+ delta (integer-value (assoc state :offset at) source))))))))))


(defn ^{:static true :edit "2026-12-20"} assemble
  "Translates source code or IR into a map with icons, positions, machine bytes and entry point."
  ([input] (assemble input {}))
  ([input opts]
   (let [report (when (string? input)
                  (macros/expand-report (cards/preprocess input (:source-format opts :auto))
                                        (:copies opts) (:macro-library opts)
                                        (assoc (:macro-options opts) :copy-hook (get-in opts [:directive-hooks :COPY]))))
         _ (when-let [observe (:on-expansion opts)] (when report (observe report)))
         rows (if report (-> (:source report)
                   (cond-> (:legacy-ex opts)
                     (s/replace #"(?im)^(\S*\s+(?:MVC|CLC|TR|TRT|XC|OC|NC|MVN|MVZ|PACK|UNPK)\s+[^,()]+\()0(?=[,)])" (fn [[_ pre]] (str pre "1"))))
                   (cond-> (:legacy-ex opts)
                     (s/replace #"(?im)^(\S*\s+(?:PACK|UNPK)\s+[^ ]+,\w+\()0(?=[,)])" (fn [[_ pre]] (str pre "1"))))
                   (cond-> (not= false (:os-macros opts)) os/expand) source/synonyms p/parse-source) input)]
     (let [dummies (set (keep #(when (= :DSECT (:directive %)) (:label %)) rows))
           inherited (atom {})
           rows (if (:legacy-ex opts)
                  (vec (mapcat (fn [{:keys [directive args] :as row}]
                                 (case directive
                                   :USING (do (doseq [r (rest args)]
                                                (if (dummies (keyword (first args)))
                                                  (swap! inherited assoc r row) (swap! inherited dissoc r))) [row])
                                   :DROP (do (swap! inherited #(apply dissoc % args)) [row])
                                   :CSECT (cons row (distinct (vals @inherited)))
                                   [row])) rows)) rows)
           parts (sections/split rows)
           tail (when (and (:legacy-ex opts) (> (count parts) 1))
                  (drop-while #(not= :DSECT (:directive %)) (:rows (last parts))))]
       (sections/assemble (if (seq tail)
                            (conj (mapv #(update % :rows into tail) (butlast parts)) (last parts)) parts)
                          #(build %1 opts %2))))))
