;; runtime.clj — REXX control flow and ADDRESS.
;; MAINTENANCE.md
(ns esa390.rexx.runtime
  (:require [esa390.jdbc :as jdbc] [esa390.rexx.conditions :as traps] [esa390.graphics :as graphics] [esa390.rexx.panel :as panel] [clojure.string :as s] [esa390.rexx.parse :as p] [esa390.rexx.expression :as e]
            [esa390.rexx.files :as files] [esa390.cc :as cc] [esa390.svc :as svc]
            [esa390.interpreter :as vm] [esa390.tcpip :as tcp]))


(def ^{:dynamic true :static false :edit "2026-12-20"} *io*
  "Dynamically bound input/output context."
  {})


(defn- ^{:static true :edit "2026-12-20"} remove-comments
  "Removes nested comments without evaluating limiters in strings."
  [source]
  (let [out (StringBuilder.)]
    (loop [xs (seq (re-seq #"(?s)/\*|\*/|['\"]|[^/*'\"]+|." source)) depth 0 quote nil]
      (if-let [x (first xs)]
        (cond
          quote (do (.append out x) (recur (next xs) depth (when-not (= x quote) quote)))
          (= x "/*") (do (.append out " ") (recur (next xs) (inc depth) nil))
          (= x "*/") (do (p/check (pos? depth) "Unexpected comment end") (recur (next xs) (dec depth) nil))
          (pos? depth) (do (doseq [_ (re-seq #"\n" x)] (.append out "/*\n*/"))
                           (recur (next xs) depth nil))
          :else (do (.append out x) (recur (next xs) depth (when (#{"'" "\""} x) x))))
        (do (p/check (and (zero? depth) (nil? quote)) "Unclosed REXX comment or quote")
            (str out))))))


(def ^:dynamic *line-index*
  "Optional physical source locations while preparing one EXEC." nil)

(defn- record-clause
  "Associate the first physical line with the exact string, including repeated clauses."
  [text n]
  (let [v (String. ^String (s/trim text))]
    (when *line-index* (.put ^java.util.IdentityHashMap *line-index* v n))
    v))

(defn ^{:static true :edit "2026-12-20"} clauses
  "Separates the program into executable clauses."
  [source]
  (let [pieces (re-seq #"(?s)/\*.*?\*/|'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[^'\";/\n]+|." (remove-comments source))]
    (loop [xs pieces line "" out [] n 1 start 1]
      (if-let [x (first xs)]
        (cond (s/starts-with? x "/*")
              (let [k (+ n (count (re-seq #"\n" x)))]
                (recur (next xs) (str line " ") out k (if (s/blank? line) k start)))
              (and (= x "\n") (s/ends-with? (s/trimr line) ","))
              (recur (next xs) (str (subs (s/trimr line) 0 (dec (count (s/trimr line)))) " ") out (inc n) start)
              (#{";" "\n"} x) (let [k (if (= x "\n") (inc n) n)]
                                 (recur (next xs) "" (cond-> out (not (s/blank? line)) (conj (record-clause line start))) k k))
              :else (recur (next xs) (str line x) out n start))
        (cond-> out (not (s/blank? line)) (conj (record-clause line start)))))))


(defn- ^{:static true :edit "2026-12-22"} return-stem
  "Validate a command result destination without overwriting panel metadata."
  [name]
  (let [stem (p/stem-name name)]
    (p/check (not (#{"PANEL." "FIELD." "MODIFIED."} stem)) "Reserved panel stem")
    stem))


(defn- ^{:static true :edit "2026-12-22"} issue
  "Directs the text to the selected ADDRESS environment."
  [{:keys [command vars say command-return] :as ctx} env line explicit]
  (let [line (s/triml line)
        [_ setting] (when (= env "COMMAND")
                      (re-matches #"(?i)SET\s+RETURN\s+DATA\s+(\S+)\s*" line))]
    (if setting
      (try
        (p/check (nil? explicit) "SET RETURN DATA does not accept WITH OUTPUT")
        (reset! command-return (when-not (= "OFF" (s/upper-case setting)) (return-stem setting)))
        (p/assign vars "RC" 0)
        (catch Exception ex (p/assign vars "RC" 8) (say (.getMessage ex))))
      (let [line (s/triml line)
        [_ listing dest] (when (= env "HOST")
                           (re-matches #"(?is)(DIR(?:\s+.*?)?)\s+\(STEM\s+(\S+)\s*" line))
        [_ stage request stem] (when (and (not (:pipe-engine ctx)) (#{"CMS" "COMMAND"} env) (not= "MVS" (:initial-env ctx)))
                                 (re-matches #"(?i)PIPE\s+(CP|CMS)\s+([^|]+?)\s*\|\s*STEM\s+(\S+)\s*" line))
        env (if stage (s/upper-case stage) env)
        line (or listing request line)
        [_ prefix body] (when (= env "COMMAND") (re-matches #"(?is)(CP|CMS|MVS|TSO)\s+(.+)" line))
        env (if prefix (s/upper-case prefix) env)
        line (or body line)
        result (try
                 (when (and explicit (or stem dest)) (throw (ex-info "Choose WITH OUTPUT or PIPE STEM, not both" {})))
                 (cond (and (= "VSE" (:initial-env ctx)) (#{"VSE" "COMMAND" "JCL"} env)
                            (re-find #"(?i)^VSAMIO\s" line))
                       ((:vsam-command ctx) line vars)
                       (and (= "VSE" (:initial-env ctx)) (#{"VSE" "COMMAND"} env))
                       (if (re-find #"(?i)^EXECIO\s" line)
                         {:rc ((:execio ctx) ctx line)} ((:route-command ctx) env line vars))
                       (and (:vsam-command ctx) (not= "VSE" (:initial-env ctx))
                            (or (= env "VSAM")
                                (and (#{"CMS" "COMMAND"} env) (re-find #"(?i)^VSAMIO\s" line))))
                       ((:vsam-command ctx) (if (and (= env "VSAM") (re-find #"^(READ|WRITE|UPDATE|DELETE)\s" line))
                                              (str "VSAMIO " line) line) vars)
                       (= env "MARIADB") (if-let [f (:maria-admin ctx)] (f line vars)
                                           {:rc 12 :error "MariaDB administration unavailable"})
                       (#{"DSNREXX" "SQL" "DB2"} env) (jdbc/rexx! vars line)
                       (= env "RXENV") {:rc (if-let [control (:environment-control ctx)] (control line) 12)}
                       (= env "HOST")
                       (if-let [host (:host-command ctx)]
                         (let [name (when dest (return-stem dest))
                               reply (host line)]
                           (when name (p/collect! vars name (or (:lines reply) []) false))
                           (if name (dissoc reply :lines) reply))
                         {:rc 12 :error "HOST unavailable"})
                       (and (= "MVS" (:initial-env ctx)) (#{"COMMAND" "TSO" "MVS"} env)
                            (:execio ctx) (re-find #"(?i)^EXECIO\s" line)) {:rc ((:execio ctx) ctx line)}
                       (and (= "MVS" (:initial-env ctx)) (= "CMS" env)) {:rc -3 :error "CMS Unknown command (unavailable in TSO)"}
                       (= "TCPIP" env) (if (:tcpip-enabled ctx) (tcp/issue (:tcp-context ctx) line) {:rc 8 :error "TCPIP unavailable"})
                       (= "GRAPHICS" env) (graphics/issue ctx line)
                       (#{"PANEL" "3270"} env) (panel/issue ctx line)
                       (= env "XEDIT") (if-let [f (:xedit ctx)] (f line vars) {:rc -3})
                       (and (:route-command ctx) (or (#{"ISPF" "ISPEXEC"} env) (and (#{"MVS" "TSO"} env) (= "MVS" (:initial-env ctx))))) ((:route-command ctx) env line vars)
                       (not (#{"CP" "CMS" "COMMAND"} env))
                       (or (when-let [dispatch (:address-dispatch ctx)] (dispatch env line))
                           {:rc -3 :error (str env " Unknown command " line)})
                       (and (not= env "CP") (re-find #"(?i)^EXECIO\s" line)) {:rc (files/execio ctx ((or (:filedd ctx) identity) line))}
                       (:route-command ctx) ((:route-command ctx) env line vars)
                       :else (command (if (= env "CP") (str "CP " line) line)))
                 (catch InterruptedException ex (throw ex))
                 (catch Exception ex {:rc (or (:rc (ex-data ex)) 8) :error (.getMessage ex)}))]
        (let [host? (or (:custom-address result) (contains? #{"CP" "CMS" "COMMAND" "TSO" "MVS" "ISPF" "ISPEXEC" "XEDIT" "TCPIP" "HOST" "MARIADB"} env))
              trap (when (and host? (contains? #{"CP" "CMS" "COMMAND" "TSO" "MVS"} env)) @(:trap ctx))
              named (or explicit stem (when host? @command-return))
              target (or named trap (when host? "CMDRESULT."))
              data (cond
                         (and (= env "CMS") (re-find #"(?i)^SUBMIT\s" line) (or (:job-id result) (:id result)))
                         [(str "JOB " (or (:job-id result) (:id result))
                               (when (:reader-id result) (str " READER " (:reader-id result))))]
                         (:error result) (:error result)
                         (:query-lines (meta result)) (:query-lines (meta result))
                         (or (nil? result) (= result :ok)) nil
                         (and (map? result) (:rc result)) (or (:output result) (:response result) (:lines result) (:message result) (:text result))
                         :else result)
              rows (cond (sequential? data) data (or (nil? data) (= "" data)) [] :else [data])
              lines (vec (mapcat #(if (= "" %) [""] (s/split-lines (str %))) rows))]
          (when target (p/collect! vars target lines (and (nil? named) (some? trap))))
          ;; Default capture preserves historical screen output; explicit destinations suppress it.
          (when (and (nil? named) (nil? trap) (some? data) (not (:language result))
                     ;; A metadata-only message is available in the stem, but was not echoed
                     ;; in earlier versions (notably XEDIT's per-command status messages).
                     (or (:query-lines (meta result)) (:error result) (not (and (map? result) (:rc result)))
                         (:output result) (:response result)))
            (if (sequential? data) (doseq [row lines] (say row)) (say (str data)))))
        (let [code (get result :rc 0)]
          (p/assign vars "RC" code)
          (when (and (number? code) (not (zero? code)))
            (traps/raise! ctx (if (neg? code) "FAILURE" "ERROR") line code)))))))


(defn- ^{:static true :edit "2026-12-22"} command-clause
  "Evaluate a command expression with an optional one-shot WITH OUTPUT STEM name."
  [ctx env tokens evaluate]
  (let [suffix (vec (take-last 4 tokens))
        with? (and (= 4 (count suffix)) (= ["WITH" "OUTPUT" "STEM"] (subvec suffix 0 3)))]
    (if with?
      (let [id (peek suffix)
            target (try (return-stem (if (p/quoted? id) (p/unquote-text id) id))
                        (catch Exception ex
                          (p/assign (:vars ctx) "RC" 8)
                          ((:say ctx) (.getMessage ex))
                          nil))]
        (when target (issue ctx env (evaluate (drop-last 4 tokens)) target)))
      (issue ctx env (evaluate tokens) nil))))


(defn- ^{:static true :edit "2026-12-24"} parts
  "Split at a top-level keyword, leaving parenthesized expressions intact."
  [tokens keywords]
  (loop [[x & more :as xs] tokens depth 0 out []]
    (if (or (nil? x) (and (zero? depth) (keywords x))) [out xs]
      (recur more (+ depth (case x "(" 1 ")" -1 0)) (conj out x)))))


(defn- ^{:static true :edit "2026-12-24"} prepend
  "Return inline tokens to the clause stream without retokenizing literals."
  [tokens clauses]
  (if (seq tokens) (cons (vec tokens) clauses) clauses))


(defn- ^{:static true :edit "2026-12-24"} instruction
  "Consume exactly one instruction, binding ELSE to the nearest unmatched IF."
  [lines]
  (let [[op a & more :as ts] (p/check (first lines) "Missing instruction")
        rest-lines (next lines)]
    (cond
      (= a "=") [ts rest-lines]
      (= op "IF")
      (let [[test then] (parts (next ts) #{"THEN"})
            [header after] (if (seq then) [then rest-lines] [(first rest-lines) (next rest-lines)])
            _ (p/check (= "THEN" (first header)) "IF requires THEN")
            [yes tail] (instruction (prepend (next header) after))
            [no remaining] (if (= "ELSE" (ffirst tail))
                             (instruction (prepend (next (first tail)) (next tail))) [nil tail])]
        [(with-meta {:test test :yes yes :no no} (meta ts)) remaining])
      (= op "DO")
      (loop [xs rest-lines body []]
        (let [[k id & extra] (p/check (first xs) "DO without END")]
          (if (and (= k "END") (not= id "="))
            (do (p/check (and (empty? extra) (or (nil? id) (and (= "=" (first more)) (= a id))))
                         "Mismatched END")
                [(with-meta {:header (next ts) :body body} (meta ts)) (next xs)])
            (let [[item tail] (instruction xs)] (recur tail (conj body item))))))
      (#{"ELSE" "END" "THEN"} op) (throw (ex-info "Unexpected control keyword" {:keyword op}))
      :else (let [[item tail] (parts ts #{"ELSE"})] [(with-meta item (meta ts)) (prepend tail rest-lines)]))))


(defn- ^{:static true :edit "2026-12-24"} logical?
  "Require a REXX logical value."
  [evalx tokens]
  (= "1" (p/check (#{"0" "1"} (evalx tokens)) "Logical expression required")))


(defn- ^{:static true :edit "2026-12-24"} loop-state
  "Evaluate the initializer and loop bounds once, in source order."
  [evalx vars header]
  (let [[id eq & init] header
        controlled (= eq "=")
        [spec [kind & condition]] (parts (if controlled init header) #{"WHILE" "UNTIL"})
        count-value (fn [expr] (let [n (bigdec (evalx expr))]
                                 (p/check (and (not (neg? n)) (== n (bigint n))) "Invalid repetition count")
                                 (bigint n)))
        options (if controlled
                  (loop [tokens spec key "START" out {}]
                    (let [[expr [k & tail]] (parts tokens #{"TO" "BY" "FOR"})
                          _ (p/check (and (seq expr) (not (contains? out key))) "Invalid DO option")
                          result (assoc out key (if (= key "FOR") (count-value expr) (bigdec (evalx expr))))]
                      (if k (recur tail k result) result)))
                  (when (and (seq spec) (not= spec ["FOREVER"])) {"FOR" (count-value spec)}))]
    (when controlled
      (p/check (p/variable? id) "Invalid control variable")
      (p/assign vars id (get options "START")))
    {:id (when controlled id) :limit (get options "TO") :step (get options "BY" 1M)
     :remaining (get options "FOR") :kind kind :condition condition}))


(defn- ^{:static true :edit "2026-12-24"} advance-loop
  "Test UNTIL after the body, then increment and test TO, FOR and WHILE before entry."
  [evalx vars insert {:keys [body header state] :as node}]
  (let [{:keys [id limit step remaining kind condition] :as frame}
        (or state (loop-state evalx vars header))]
    (when-not (and state (= kind "UNTIL") (logical? evalx condition))
      (when (and state id) (p/assign vars id (+ step (bigdec (p/value vars id)))))
      (when (and (or (nil? limit) ((if (neg? step) >= <=) (bigdec (p/value vars id)) limit))
                 (or (nil? remaining) (pos? remaining))
                 (or (not= kind "WHILE") (logical? evalx condition)))
        (insert (conj body (assoc node :state (cond-> frame remaining (update :remaining dec)))))))))


(defn- ^{:static true :edit "2026-12-24"} control!
  "Schedule the selected branch or resume a loop on the VM instruction queue."
  [{:keys [vars pending] :as ctx} insert node]
  (let [evalx #(e/evaluate ctx %)]
    (cond
      (:test node) (when-let [branch (if (logical? evalx (:test node)) (:yes node) (:no node))]
                     (insert [branch]))
      (:header node) (advance-loop evalx vars insert node)
      :else (insert (:body node)))))


(declare perform)

(defn- guarded
  "Catch guest exceptions at one instruction boundary. EXIT and host limits bypass traps."
  [ctx line]
  (let [ctx (assoc ctx :lineno (or (:line (meta line)) (:lineno ctx) 1))]
    (try
      (when (or (and (traps/active? ctx "HALT") (Thread/interrupted))
                (when-let [poll (:halt-requested? ctx)] (poll)))
        (if (traps/active? ctx "HALT")
          (traps/raise! ctx "HALT" "HALT" nil)
          (throw (ex-info "REXX halted" {::exit "4"}))))
      (perform ctx line)
      (catch Exception e
        (if (or (::exit (ex-data e)) (re-find #"REXX internal .*limit" (or (.getMessage e) "")))
          (throw e)
          (traps/handle! ctx e))))))


(defn- ^{:static true :edit "2026-12-24"} exposure
  "Resolve names left to right in the new scope, including indirect lists and stem tails."
  [caller local names]
  (let [expose! (fn [id]
                  (p/check (p/variable? id) "Invalid EXPOSE name")
                  (let [key (p/resolve-name local id)]
                    (if (s/ends-with? key ".")
                      (swap! local into (filter #(s/starts-with? (first %) key) @caller))
                      (let [dot (.indexOf key ".")
                            stem (when (pos? dot) (subs key 0 (inc dot)))]
                        (when-let [value (get @caller key (get @caller stem))]
                          (swap! local assoc key value))))
                    key))]
    (loop [[id & more] names out #{}]
      (cond
        (nil? id) out
        (= id "(")
        (let [[name close & tail] more
              _ (p/check (= close ")") "Expected (name) in EXPOSE")
              key (expose! name)
              ids (re-seq #"\S+" (s/upper-case (get @local key key)))]
          (recur tail (into (conj out key) (map expose! ids))))
        :else (recur more (conj out (expose! id)))))))


(defn- ^{:static true :edit "2026-12-24"} restore-exposed!
  "Propagate assignments and drops to the immediate caller as a private scope unwinds."
  [caller local names]
  (when (seq names)
    (let [stems (filter #(s/ends-with? % ".") names)
          shared? (fn [k] (or (names k) (some #(s/starts-with? k %) stems)))]
      (swap! caller (fn [m] (into (apply dissoc m (filter shared? (keys m)))
                                  (filter #(shared? (key %)) @local)))))))


(defn- ^{:static true :edit "2026-12-24"} entry
  "Skip consecutive labels and retain any instruction on the label line."
  [lines]
  (loop [[line & more] lines]
    (when line
      (let [[_ tag & tail :as tokens] (if (string? line) (p/tokens line) line)]
        (if (= tag ":") (recur (if (seq tail) (cons (with-meta (vec tail) (meta tokens)) more) more)) (cons tokens more))))))


(defn- ^{:static true :edit "2026-12-24"} invoke-internal
  "Save the caller in its suspended invocation. Each frame owns its arguments, continuation,
  loop state, ADDRESS settings and return slot. The external data queue stays shared."
  [{:keys [vars labels depth budget] :as ctx} name args mode]
  (p/check (< depth 64) "REXX internal nesting limit (64)")
  (let [[head & body :as lines] (entry (labels name))
        private? (and (= "PROCEDURE" (first head)) (not= "=" (second head)))
        local (if private? (atom {}) vars)
        exposed (when (and private? (next head))
                  (p/check (and (= "EXPOSE" (second head)) (seq (drop 2 head))) "Expected PROCEDURE EXPOSE names")
                  (exposure vars local (drop 2 head)))
        pending (atom (if private? body lines))
        returned (atom nil)
        frame (assoc ctx :handlers (atom @(:handlers ctx)) :condition (atom @(:condition ctx)) :vars local :arguments args :pending pending :returned returned
                     :numeric (atom @(:numeric ctx)) :env (atom @(:env ctx)) :prior (atom @(:prior ctx)) :depth (inc depth))]
    (try
      (while (and (nil? @returned) (seq @pending))
        (p/check (pos? (swap! budget dec)) "REXX internal instruction limit")
        (let [line (first @pending)]
          (swap! pending next)
          (guarded frame line)))
      (when-not @returned (throw (ex-info "End of EXEC" {::exit "0"})))
      (let [value (first @returned)]
        (when (= mode :function) (p/check (some? value) "Function returned no data"))
        value)
      (finally (restore-exposed! vars local exposed)))))


(defn- ^{:static true :edit "2026-12-20"} perform
  "Processes the current clause."
  [{:keys [vars queue say env prior pending stop labels] :as ctx} line]
  (let [[op a & more :as ts] (cond (string? line) (p/tokens line) (vector? line) line) tail (next ts) evalx #(e/evaluate ctx %)
        insert #(swap! pending (fn [xs] (concat % xs)))]
    (cond
      (map? line) (control! ctx insert line)
      (= a ":") (when (seq more) (insert [(with-meta (vec more) (meta ts))]))
      (and (#{"SIGNAL" "CALL"} op) (#{"ON" "OFF"} a))
      (traps/configure! ctx op a more)
      (and (= a "=") (p/variable? op)) (p/assign vars op (evalx more))
      (and (#{"REGISTER" "UNREGISTER" "QUERY" "DROP"} op) (= a "ENVIRONMENT") (:environment-control ctx))
      (p/assign vars "RC" ((:environment-control ctx) (s/join " " ts)))
      :else
      (case op
        "SAY" (say (evalx tail))
        "PARSE" (p/parse! ctx evalx tail)
        ("PULL" "ARG") (p/parse! ctx evalx (concat ["UPPER" op] tail))
        "PUSH" (let [x (evalx tail)] (swap! queue #(into [x] %)))
        "QUEUE" (swap! queue conj (evalx tail))
        "DROP" (doseq [id tail] (p/assign vars id nil))
        "INTERPRET" (insert (map #(with-meta (vec (p/tokens %)) {:line (:lineno ctx)}) (clauses (evalx tail))))
        "CALL" (p/assign vars "RESULT" (e/evaluate (assoc ctx :subroutine a) (concat [a "("] more [")"])))
        "PROCEDURE" (throw (ex-info "PROCEDURE must begin an internal routine" {}))
        "NUMERIC" (let [settings (:numeric ctx)
                        {:keys [digits fuzz]} @settings
                        n #(if (seq more) (Integer/parseInt (evalx more)) %)]
                    (case a
                      "DIGITS" (let [d (n 9)]
                                 (p/check (< fuzz d 10001) "Invalid NUMERIC DIGITS")
                                 (swap! settings assoc :digits d))
                      "FUZZ" (let [v (n 0)]
                               (p/check (<= 0 v (dec digits)) "Invalid NUMERIC FUZZ")
                               (swap! settings assoc :fuzz v))
                      "FORM" (let [form (case (first more)
                                          nil "SCIENTIFIC"
                                          "VALUE" (s/upper-case (evalx (next more)))
                                          (first more))]
                               (p/check (#{"SCIENTIFIC" "ENGINEERING"} form) "Invalid NUMERIC FORM")
                               (swap! settings assoc :form form))
                      (throw (ex-info "Unknown NUMERIC setting" {}))))
        "NOP" nil
        "SIGNAL" (let [label (cond (= a "VALUE") (evalx more)
                                   (p/quoted? a) (p/unquote-text a) :else a)]
                   (p/assign vars "SIGL" (str (:lineno ctx)))
                   (reset! pending (p/check (get labels label) "Unknown label")))
        "RETURN" (if-let [slot (:returned ctx)]
                   (reset! slot [(when a (evalx tail))])
                   (reset! stop (if a (evalx tail) "0")))
        "EXIT" (let [value (if a (evalx tail) "0")]
                 (if (:returned ctx) (throw (ex-info "EXIT" {::exit value})) (reset! stop value)))
        ("IF" "DO")
        (let [[node tail] (instruction (cons ts (map #(if (string? %) (p/tokens %) %) @pending)))]
          (reset! pending tail)
          (control! ctx insert node))
        ("END" "ELSE" "THEN") (throw (ex-info "Unexpected control keyword" {:keyword op}))
        ("LEAVE" "ITERATE")
        (let [target (drop-while #(not (and (:state %) (or (nil? a) (= a (get-in % [:state :id]))))) @pending)]
          (p/check (seq target) "No matching repetitive DO")
          (reset! pending (if (= op "LEAVE") (next target) target)))
        "ADDRESS" (cond
                    (nil? a) (let [old @env] (reset! env @prior) (reset! prior old))
                    (and (not= a "VALUE") (seq more)) (command-clause ctx (s/upper-case (if (p/quoted? a) (p/unquote-text a) a)) more evalx)
                    :else (let [target (s/upper-case (cond (= a "VALUE") (evalx more)
                                                           (p/quoted? a) (p/unquote-text a) :else a))]
                            (reset! prior @env) (reset! env target)))
        (command-clause ctx @env ts evalx)))))


(defn ^{:static true :edit "2026-12-20"} execute
  "Executes the clauses in the REXX runtime context."
  [image source argv command]
  (let [output (atom []) queue (or (:queue *io*) (atom []))
        arena (get-in *io* [:rx-request :arena])
        saved (when arena @arena)
        vars (or (:vars saved) (atom {"RC" "0"}))
        _ (swap! vars assoc "RC" "0")
        index (java.util.IdentityHashMap.)
        program (or (:program saved)
                    (binding [*line-index* index]
                      (mapv #(with-meta (vec (p/tokens %)) {:line (.get index %)}) (clauses source))))
        resume (or (:resume saved)
                   (some (fn [[i line]] (when (= ["RXREADY" ":"] (take 2 line)) (inc i)))
                         (map-indexed vector program)) 0)
        stop (atom nil) pending (atom (if saved (drop resume program) program))
        io *io*
        tcp-context (tcp/make-context)
        ctx (merge io {:handlers (atom {}) :condition (atom nil) :numeric (atom {:digits 9 :fuzz 0 :form "SCIENTIFIC"})
                       :source-lines (vec (s/split-lines source)) :rng (java.util.Random.)
                       :clauses clauses :internal invoke-internal :depth 0 :budget (atom 1000000) :tcp-context tcp-context :trap (atom nil) :command-return (atom nil) :rexx-list (atom nil) :panel-return (atom nil) :drawing (atom {:rgb 0x00ffff :shapes []}) :panel-styles (atom {}) :panel-fields (atom []) :panel-keys (atom {}) :queue queue :vars vars :pending pending :stop stop :command command
                       :labels (into {} (keep-indexed (fn [i x] (let [[k tag] x]
                                                                 (when (= tag ":") [k (drop i program)]))) program))
                       :env (atom (or (:default-env io) (:initial-env io) "CMS")) :prior (atom (or (:default-env io) (:initial-env io) "CMS")) :positions (atom {})
                       :arguments (or (:arguments io) (if (seq argv) [(s/join " " argv)] []))
                       :source-id (or (:source-id io) "CMS COMMAND INLINE EXEC A")
                       :say (fn [x] (swap! output conj x) (when-let [f (:say io)] (f x)))
                       :pull (fn [use-queue]
                               (if (and use-queue (seq @queue))
                                 (let [v (first @queue)] (swap! queue #(vec (next %))) v)
                                 (or ((get io :input read-line)) (throw (ex-info "End of input" {::traps/kind "NOTREADY"})))))})
        fetch (fn [cpu _] (cc/put-r cpu 0 (if (or @stop (empty? @pending)) 0 10)))
        step (fn [cpu _] (let [line (first @pending)]
                           (swap! pending next)
                           (try (guarded ctx line)
                                (catch Exception e
                                  (if-let [value (::exit (ex-data e))] (reset! stop value)
                                    (throw (ex-info (str "REXX " (.getMessage e)) {:clause line} e)))))
                           cpu))
        cpu (-> (vm/initial-state) (assoc :memory (:bytes image) :program-locations (conj (:locations image) (count (:bytes image))))
                (svc/install 232 fetch) (svc/install 236 step) (svc/install 235 (fn [c _] (assoc c :halted? true))))
        end (try (vm/run (:instructions image) {:cpu cpu :max-steps 1000000})
                 (finally (tcp/close-all! tcp-context)))]
    (when arena (reset! arena {:program program :vars vars :resume resume}))
    {:rc (try (Integer/parseInt (or @stop "0")) (catch NumberFormatException _ 0))
     :result @stop :output @output :variables @vars :steps (:steps end) :language :rexx}))


(defn ^{:static true :edit "2026-12-20"} print-line
  "Outputs a line over the active output channel."
  [x] (println x) (flush))


(defn ^{:static true :edit "2026-12-25"} program-lines
  "Return guest output and signed status. Live consoles already echo each line.
   A terminal repaint needs the captured lines again after clearing its buffer."
  [r replay?]
  (when (and (map? r) (or (:language r) (:gpr r)
                          (and (contains? r :response) (contains? r :rc))))
    (let [out (if (:language r) (:output r) (:response r))
          rc (or (:rc r) (get-in r [:gpr 15]))]
      (conj (if (and replay? (sequential? out)) (vec (filter string? out)) [])
            (str "RC " rc)))))


(defn ^{:static true :edit "2026-12-25"} summary
  "Summarizes the result of execution."
  [r] (or (:console-text (meta r)) (first (program-lines r false)) r))
