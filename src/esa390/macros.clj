;; Per-assembly macro definitions, invocation frames and conditional assembly.
;; MACRO-828.md
(ns esa390.macros
  (:require [esa390.conditions :as conds] [esa390.cards :as cards] [esa390.directives :as directives] [clojure.string :as s]
            [esa390.macro-values :as v] [esa390.directives :refer [check]]))


(defn- ^{:static true :edit "2026-12-29"} words
  "Separate a name and operation without splitting the operand into individual words."
  [line] (s/split (s/trim line) #"\s+" 3))


(defn- ^{:static true :edit "2026-12-29"} prototype
  "Keep positional order independently of keyword positions."
  [header body]
  (let [[a b c] (words header) labelled (s/starts-with? a "&")
        params (v/fields (if labelled c (second (s/split (s/trim header) #"\s+" 2))))
        pairs (mapv #(let [[k val] (s/split % #"=" 2)] [(s/upper-case (s/trim k)) val]) params)
        name (s/upper-case (if labelled b a))]
    (check (= (count pairs) (count (into {} pairs))) "Duplicate macro parameter" header)
    [name {:label (when labelled (s/upper-case a)) :body body :params pairs}]))


(defn- ^{:static true :edit "2026-12-29"} arguments
  "Bind default and supplied parameters. A quoted or nested equals sign is data."
  [params args]
  (let [positions (map first (remove second params))
        keys (into #{} (map first (filter second params)))]
    (loop [left args pos positions seen #{} values (into {} params) actual []]
      (if-let [x (first left)]
        (if-let [[_ name value] (re-matches #"(?i)([A-Z@$#][A-Z0-9@$#_]*)\s*=(.*)" x)]
          (let [k (str "&" (s/upper-case name))]
            (check (and (keys k) (not (seen k))) "Unknown or repeated macro keyword" k)
            (recur (next left) pos (conj seen k) (assoc values k value) actual))
          (recur (next left) (next pos) seen (if (seq pos) (assoc values (first pos) x) values) (conj actual x)))
        (assoc (update-vals values #(or % "")) "&SYSLIST" (str "(" (s/join "," actual) ")"))))))


(defn- ^{:static true :edit "2026-12-29"} variable
  "Read a scalar or an indexed SET symbol."
  [ctx arg]
  (let [[_ key index] (re-matches #"(?i)(&[A-Z@#$][A-Z0-9@#$_]*)(?:\((.*)\))?" arg)]
    (check key "Invalid variable" arg)
    [(s/upper-case key) (when index (v/absolute (v/subst ctx index)))]))


(defn- ^{:static true :edit "2026-12-29"} declare-vars!
  "Reserve sparse arrays and share explicitly declared global variables."
  [ctx op arg]
  (let [global (s/starts-with? op "G") table (if global (:globals ctx) (:locals ctx))
        init (if (s/ends-with? op "C") "" "0")]
    (doseq [x (v/fields arg)]
      (let [[k n] (variable ctx x)]
        (when n (check (<= 1 n 1048576) "Invalid dimension" n))
        (when global (swap! (:declared ctx) conj k))
        (when-not (contains? @table k)
          (swap! table assoc k (if n {:initial init :limit n} init)))))))


(defn- ^{:static true :edit "2026-12-29"} assign!
  "Set one scalar or successive array elements."
  [ctx target op arg]
  (let [[k n] (variable ctx target)
        table (if (contains? @(:declared ctx) k) (:globals ctx) (:locals ctx))
        values (if n (v/fields arg) [arg])]
    (check (not ((:params ctx) k)) "Parameters are read-only" k)
    (doseq [[offset term] (map-indexed vector values)]
      (let [value (v/evaluate ctx (subs op 3) term)]
        (if n
          (let [i (+ n offset) arr (@table k)]
            (check (and (map? arr) (<= 1 i (:limit arr))) "Invalid SET index" target)
            (swap! table assoc k (assoc arr i value :high (max i (:high arr 0)))))
          (do (check (not (map? (@table k))) "Array index required" target)
              (swap! table assoc k value)))))))


(defn- ^{:static true :edit "2026-12-29"} clean
  "Discard comments, retaining sequence labels."
  [source]
  (vec (remove #(re-find #"^\s*(?:$|[;*]|\.\*)" %) (s/split-lines source))))


(defn- ^{:static true :edit "2026-12-29"} register!
  "Match nested MACRO and MEND pairs at definition time."
  [ctx lines pc]
  (loop [i (+ 2 pc) level 1]
    (check (< i (count lines)) "Missing MEND or prototype" pc)
    (let [op (s/upper-case (first (words (lines i))))
          depth (+ level (case op "MACRO" 1 "MEND" -1 0))]
      (if (zero? depth)
        (do (swap! (:defs ctx) conj (prototype (lines (inc pc)) (subvec lines (+ pc 2) i))) (inc i))
        (recur (inc i) depth)))))


(declare execute!)


(defn- ^{:static true :edit "2026-12-29"} invoke!
  "Start a nested invocation with independent locals and return to the caller immediately after MEND."
  [ctx name label operands]
  (let [spec (@(:defs ctx) name)
        vars (arguments (:params spec) (v/fields operands))
        index (swap! (:counter ctx) inc)
        bindings (cond-> (assoc vars "&SYSNDX" (format "%04d" index) "&SYSMAC" name
                                "&SYSNEST" (str (inc (:depth ctx))) "&SYSLABEL" (or label ""))
                   (:label spec) (assoc (:label spec) (or label "")))]
    (check (or (not label) (:label spec)) "Macro does not accept a label" name)
    (execute! (assoc ctx :locals (atom (merge (:system ctx) bindings))
                     :declared (atom #{}) :params (set (keys vars)) :depth (inc (:depth ctx)))
              (:body spec))))


(defn- ^{:static true :edit "2026-12-29"} generate!
  "Expand calls at the point of use so nested global updates are visible to the caller."
  [ctx raw]
  (let [line (if (or (not (s/includes? raw "&")) (and (zero? (:depth ctx)) (empty? @(:declared ctx))
                      (not (re-find #"(?i)&SYS|&&" raw))
                      (not-any? #(s/includes? (s/upper-case raw) %) (remove #(s/starts-with? % "&SYS") (keys @(:locals ctx))))))
               raw (v/subst ctx raw))
        [a b c] (words line) op (s/upper-case a) second-op (some-> b s/upper-case)
        defs @(:defs ctx)
        labelled? (and b (not (re-find #"^\s" line)) (contains? directives/directives (keyword second-op)))
        library (some #(when (and % (contains? (:library ctx) %) (not (contains? defs %))) %)
                      (cond labelled? [] (s/starts-with? line " ") [op] :else [op second-op]))]
    (cond
      (and (= second-op "OPSYN") (or (defs op) (defs (some-> c s/upper-case))))
      (if c (swap! (:defs ctx) assoc op (defs (s/upper-case c))) (swap! (:defs ctx) dissoc op))
      (and (defs op) (not labelled?)) (invoke! ctx op nil (second (s/split (s/trim line) #"\s+" 2)))
      (defs second-op) (invoke! ctx second-op a c)
      (and library (not= op "COPY"))
      (let [body (cards/preprocess (force (get (:library ctx) library)) :auto)]
        (check (not (contains? (:loading ctx) library)) "Circular macro member" library)
        (execute! (-> ctx (update :loading conj library) (update :depth inc)) (clean body))
        (check (contains? @(:defs ctx) library) "Member did not define requested macro" library)
        (generate! ctx raw))
      (and (= op "COPY") (:copy-hook ctx) (not (contains? (:copies ctx) second-op))) (swap! (:out ctx) conj line)
      (= op "COPY")
      (let [member (force ((:copies ctx) second-op))]
        (check member "Missing COPY member" b)
        (execute! (update ctx :depth inc) (clean (cards/preprocess member :auto))))
      :else
      (do (when (#{"CSECT" "DSECT" "RSECT" "START"} second-op)
            (reset! (:section ctx) op))
          (when (and b (not (s/starts-with? line " "))) (swap! (:defined ctx) conj op))
          (check (< (count @(:out ctx)) 250000) "Macro output limit" op)
          (swap! (:out ctx) conj line)))))


(defn- ^{:static true :edit "2026-12-29"} execute!
  "Interpret a frame with bounded jumps and a shared assembly-wide step count."
  [ctx lines]
  (check (<= (:depth ctx) 64) "Macro or COPY nesting limit" (:depth ctx))
  (let [targets (into {} (keep-indexed (fn [i x] (when-let [k (re-find #"^\.[^\s]+" (s/trim x))]
                                                    [(s/upper-case k) i])) lines))
        remaining (volatile! 100000)
        jump (fn [target]
               (check (not (neg? (vswap! remaining dec))) "ACTR exhausted" target)
               (or (targets (s/upper-case target)) (throw (ex-info "Missing branch target" {:target target}))))]
    (loop [pc 0]
      (when (< pc (count lines))
        (check (pos? (vswap! (:budget ctx) dec)) "Assembly step limit" pc)
        (let [line (lines pc)
              raw (s/replace-first line #"^\s*\.\S+\s+" "")
              [a b c] (words raw)
              op (s/upper-case a)
              arg (when b (if c (str b " " c) b))
              set-op (some-> b s/upper-case)
              next-pc (inc pc)]
          (recur
           (cond
             (= op "MEND") (throw (ex-info "Unexpected MEND" {:line line}))
             (= op "MACRO") (register! ctx lines pc)
             (= op "MEXIT") (count lines)
             (= op "ANOP") next-pc
             (#{"AEJECT" "ASPACE"} op) (do (swap! (:listing ctx) conj raw) next-pc)
             (= op "ACTR") (do (vreset! remaining (v/absolute (v/subst ctx arg))) next-pc)
             (= op "AGO") (conds/branch (v/subst ctx arg) jump next-pc)
             (= op "AIF")
             (or (some (fn [part]
                         (let [[_ expression dest] (re-matches #"\((.*)\)\s*(\.[A-Za-z0-9@$#_]+)" part)]
                           (check dest "Invalid AIF" part)
                           (when (= "1" (v/evaluate ctx "B" expression)) (jump dest))))
                       (if (s/includes? arg "',") [arg] (s/split arg #"(?<=\w),\s*(?=\()")))
                 next-pc)
             (#{"GBLA" "GBLB" "GBLC" "LCLA" "LCLB" "LCLC"} op)
             (do (declare-vars! ctx op arg) next-pc)
             (#{"SETA" "SETB" "SETC"} set-op) (do (assign! ctx a set-op c) next-pc)
             (#{"SETAF" "SETCF"} set-op)
             (let [[fname & args] (v/fields c)
                   name (s/upper-case (s/replace fname #"^'|'$" ""))
                   handler (get (:functions ctx) name)]
               (check (fn? handler) "Unknown conditional assembly function" name)
               (let [result (apply handler (map #(v/subst ctx %) args))]
                 (assign! ctx a (subs set-op 0 4)
                          (if (= "SETAF" set-op) (str (long result))
                            (v/quoted (s/replace (str result) "&" "&&")))))
               next-pc)
             (= set-op "AREAD")
             (do (check (:reader ctx) "AREAD requires a caller" line)
                 (swap! (:locals ctx) assoc (s/upper-case a) ((:reader ctx))) next-pc)
             (= op "AINSERT")
             (let [[value where] (v/fields arg)
                   record (v/evaluate ctx "C" value)]
               (check (#{"FRONT" "BACK"} (s/upper-case (or where "BACK"))) "Invalid AINSERT" arg)
               (check (:inserts ctx) "AINSERT requires a caller" line)
               (swap! (:inserts ctx) (if (= "FRONT" (s/upper-case (or where ""))) #(into [record] %) #(conj % record)))
               next-pc)
             (and (= op "PUNCH") (s/starts-with? (or arg "") "\u0027"))
             (do (swap! (:punch ctx) conj (v/evaluate ctx "C" arg)) next-pc)
             (= op "MNOTE")
             (let [note (v/subst ctx arg)]
               (swap! (:notes ctx) conj note)
               (when-let [[_ n] (re-find #"^(\d+)," note)] (check (< (parse-long n) 8) "MNOTE" note))
               next-pc)
              :else
             (let [resume (volatile! next-pc)
                   inserts (atom [])
                   read-card (fn [] (if-let [row (get lines @resume)]
                                      (do (vswap! resume inc) row) ""))]
               (generate! (assoc ctx :reader read-card :inserts inserts) raw)
               (when (seq @inserts) (execute! (update ctx :depth inc) @inserts))
               @resume))))))))


(defn ^{:static true :edit "2026-12-29"} expand-report
  "Expand definitions, COPY and conditional assembly in a fresh compilation context."
  ([source copies library] (expand-report source copies library {}))
  ([source copies library options]
  (let [now (or (:date-time options) (java.time.LocalDateTime/now (esa390.GuestClock/clock)))
        clock (fn [pattern] (.format now (java.time.format.DateTimeFormatter/ofPattern pattern)))
        system {"&SYSDATE" (clock "MM/dd/yy") "&SYSDATC" (clock "yyyyMMdd") "&SYSTIME" (clock "HH.mm")
                "&SYSPARM" (str (:sysparm options "")) "&SYSID" "ESA390"
                "&SYSASM" "ESA390" "&SYSOPT_RENT" (if (:rent options) "1" "0")
                "&SYSNEST" "0" "&SYSNDX" "0000" "&SYSMAC" "OPEN CODE" "&SYSVER" "0.84.5"}
        ctx {:locals (atom system) :system system :globals (atom {}) :declared (atom #{})
             :section (atom "") :counter (atom 0) :defined (atom #{}) :depth 0 :params #{}
             :copy-hook (:copy-hook options) :functions (:functions options) :listing (atom [])
             :library (update-keys (or library {}) s/upper-case) :loading #{} :punch (atom []) :copies (update-keys (or copies {}) s/upper-case) :defs (atom {}) :out (atom []) :budget (volatile! 3000000) :notes (atom [])}]
    (execute! ctx (clean source))
    {:source (s/join "\n" @(:out ctx)) :notes @(:notes ctx) :punch @(:punch ctx)
     :listing @(:listing ctx) :invocations @(:counter ctx)})))


(defn ^{:static true :edit "2026-12-29"} expand
  "Return only generated assembler statements for callers that do not need diagnostics."
  ([source copies] (expand source copies nil))
  ([source copies library] (:source (expand-report source copies library))))
