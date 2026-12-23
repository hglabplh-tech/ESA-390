;; runtime.clj — REXX control flow and ADDRESS.
;; MAINTENANCE.md
(ns esa390.rexx.runtime
  (:require [esa390.graphics :as graphics] [esa390.rexx.panel :as panel] [clojure.string :as s] [esa390.rexx.parse :as p] [esa390.rexx.expression :as e]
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
          (pos? depth) (recur (next xs) depth nil)
          :else (do (.append out x) (recur (next xs) depth (when (#{"'" "\""} x) x))))
        (do (p/check (and (zero? depth) (nil? quote)) "Unclosed REXX comment or quote")
            (str out))))))


(defn ^{:static true :edit "2026-12-20"} clauses
  "Separates the program into executable clauses."
  [source]
  (let [pieces (re-seq #"(?s)/\*.*?\*/|'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[^'\";/\n]+|." (remove-comments source))]
    (loop [xs pieces line "" out []]
      (if-let [x (first xs)]
        (cond (s/starts-with? x "/*") (recur (next xs) (str line " ") out)
              (and (= x "\n") (s/ends-with? (s/trimr line) ","))
              (recur (next xs) (str (subs (s/trimr line) 0 (dec (count (s/trimr line)))) " ") out)
              (#{";" "\n"} x) (recur (next xs) "" (cond-> out (not (s/blank? line)) (conj (s/trim line))))
              :else (recur (next xs) (str line x) out))
        (cond-> out (not (s/blank? line)) (conj (s/trim line)))))))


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
        [_ stage request stem] (when (and (not (:pipe-engine ctx)) (#{"CMS" "COMMAND"} env) (not= "MVS" (:initial-env ctx)))
                                 (re-matches #"(?i)PIPE\s+(CP|CMS)\s+([^|]+?)\s*\|\s*STEM\s+(\S+)\s*" line))
        env (if stage (s/upper-case stage) env)
        line (or request line)
        [_ prefix body] (when (= env "COMMAND") (re-matches #"(?is)(CP|CMS|MVS|TSO)\s+(.+)" line))
        env (if prefix (s/upper-case prefix) env)
        line (or body line)
        result (try
                 (when (and explicit stem) (throw (ex-info "Choose WITH OUTPUT or PIPE STEM, not both" {})))
                 (cond (and (= "MVS" (:initial-env ctx)) (#{"COMMAND" "TSO" "MVS"} env)
                            (:execio ctx) (re-find #"(?i)^EXECIO\s" line)) {:rc ((:execio ctx) ctx line)}
                       (and (= "MVS" (:initial-env ctx)) (= "CMS" env)) {:rc -3 :error "CMS Unknown command (unavailable in TSO)"}
                       (= "TCPIP" env) (if (:tcpip-enabled ctx) (tcp/issue (:tcp-context ctx) line) {:rc 8 :error "TCPIP unavailable"})
                       (= "GRAPHICS" env) (graphics/issue ctx line)
                       (#{"PANEL" "3270"} env) (panel/issue ctx line)
                       (= env "XEDIT") (if-let [f (:xedit ctx)] (f line vars) {:rc -3})
                       (and (:route-command ctx) (or (#{"ISPF" "ISPEXEC"} env) (and (#{"MVS" "TSO"} env) (= "MVS" (:initial-env ctx))))) ((:route-command ctx) env line vars)
                       (not (#{"CP" "CMS" "COMMAND"} env)) {:rc -3 :error (str env " Unknown command " line)}
                       (and (not= env "CP") (re-find #"(?i)^EXECIO\s" line)) {:rc (files/execio ctx ((or (:filedd ctx) identity) line))}
                       (:route-command ctx) ((:route-command ctx) env line vars)
                       :else (command (if (= env "CP") (str "CP " line) line)))
                 (catch Exception ex {:rc (or (:rc (ex-data ex)) 8) :error (.getMessage ex)}))]
        (let [host? (contains? #{"CP" "CMS" "COMMAND" "TSO" "MVS" "ISPF" "ISPEXEC" "XEDIT" "TCPIP"} env)
              trap (when (and host? (contains? #{"CP" "CMS" "COMMAND" "TSO" "MVS"} env)) @(:trap ctx))
              named (or explicit stem (when host? @command-return))
              target (or named trap (when host? "CMDRESULT."))
              data (cond (:error result) (:error result)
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
                     (or (:error result) (not (and (map? result) (:rc result)))
                         (:output result) (:response result)))
            (if (sequential? data) (doseq [row lines] (say row)) (say (str data)))))
        (p/assign vars "RC" (get result :rc 0))))))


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


(defn- ^{:static true :edit "2026-12-20"} loop-end
  "Seek the associated loop end."
  [ls]
  (loop [more ls depth 0 out []]
    (let [x (p/check (first more) "DO without END") op (first (p/tokens x))]
      (if (and (= op "END") (zero? depth)) [out (next more)]
        (recur (next more) (+ depth (case op "DO" 1 "END" -1 0)) (conj out x))))))


(defn- ^{:static true :edit "2026-12-20"} perform
  "Processes the current clause."
  [{:keys [vars queue say env prior pending stop labels] :as ctx} line]
  (let [[op a & more :as ts] (p/tokens line) tail (next ts) evalx #(e/evaluate ctx %)
        insert #(swap! pending (fn [xs] (concat % xs)))]
    (cond
      (= a ":") (when (seq more) (insert [(s/join " " more)]))
      (and (= a "=") (p/variable? op)) (p/assign vars op (evalx more))
      :else
      (case op
        "SAY" (say (evalx tail))
        "PARSE" (p/parse! ctx evalx tail)
        ("PULL" "ARG") (p/parse! ctx evalx (concat ["UPPER" op] tail))
        "PUSH" (let [x (evalx tail)] (swap! queue #(into [x] %)))
        "QUEUE" (swap! queue conj (evalx tail))
        "DROP" (doseq [id tail] (p/assign vars id nil))
        "INTERPRET" (insert (clauses (evalx tail)))
        "CALL" (p/assign vars "RESULT" (evalx (concat [a "("] more [")"])))
        "SIGNAL" (reset! pending (p/check (get labels a) "Unknown label"))
        ("EXIT" "RETURN") (reset! stop (if a (evalx tail) "0"))
        "IF" (let [[test action] (split-with #(not= "THEN" %) tail)
                   _ (p/check (seq action) "IF requires THEN")
                   [yes no] (split-with #(not= "ELSE" %) (next action))
                   selected (if (= "1" (p/check (#{"0" "1"} (evalx test)) "Logical expression required")) yes (next no))]
               (when (seq selected) (insert [(s/join " " selected)])))
        "DO" (let [[body after] (loop-end @pending)
                   _ (reset! pending after)]
               (cond
                 (= a "WHILE") (when (= "1" (evalx more)) (insert (concat body [line] body ["END"])))
                 (= a "FOREVER") (insert (concat body [line] body ["END"]))
                 (= "=" (first more))
                 (let [[start end] (split-with #(not= "TO" %) (next more))
                       _ (p/check (seq end) "DO needs TO")
                       [hi step] (split-with #(not= "BY" %) (next end))
                       incv (if (seq step) (bigint (evalx (next step))) 1N)
                       lo (bigint (evalx start)) limit (bigint (evalx hi))]
                   (p/check (not (zero? incv)) "Zero DO step")
                   (p/assign vars a lo)
                   (when ((if (pos? incv) <= >=) lo limit)
                     (insert (concat body [(str "DO " a " = " (+ lo incv) " TO " limit " BY " incv)] body ["END"]))))
                 (nil? a) (insert body)
                 :else (let [n (bigint (evalx tail))]
                         (when (pos? n) (insert (concat body [(str "DO " (dec n))] body ["END"]))))))
        "END" (throw (ex-info "END without DO" {}))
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
        vars (atom {"RC" "0"}) program (clauses source)
        stop (atom nil) pending (atom program)
        io *io*
        tcp-context (tcp/make-context)
        ctx (merge io {:tcp-context tcp-context :trap (atom nil) :command-return (atom nil) :panel-return (atom nil) :drawing (atom {:rgb 0x00ffff :shapes []}) :panel-styles (atom {}) :panel-fields (atom []) :panel-keys (atom {}) :queue queue :vars vars :pending pending :stop stop :command command
                       :labels (into {} (keep-indexed (fn [i x] (let [[k tag] (p/tokens x)]
                                                                 (when (= tag ":") [k (drop i program)]))) program))
                       :env (atom (or (:default-env io) (:initial-env io) "CMS")) :prior (atom (or (:default-env io) (:initial-env io) "CMS")) :positions (atom {})
                       :arguments (or (:arguments io) (if (seq argv) [(s/join " " argv)] []))
                       :source-id (or (:source-id io) "CMS COMMAND INLINE EXEC A")
                       :say (fn [x] (swap! output conj x) (when-let [f (:say io)] (f x)))
                       :pull (fn [use-queue]
                               (if (and use-queue (seq @queue))
                                 (let [v (first @queue)] (swap! queue #(vec (next %))) v)
                                 (or ((get io :input read-line)) (throw (ex-info "End of input" {})))))})
        fetch (fn [cpu _] (cc/put-r cpu 0 (if (or @stop (empty? @pending)) 0 10)))
        step (fn [cpu _] (let [line (first @pending)]
                           (swap! pending next)
                           (try (perform ctx line)
                                (catch Exception e (throw (ex-info (str "REXX " (.getMessage e)) {:clause line} e))))
                           cpu))
        cpu (-> (vm/initial-state) (assoc :memory (:bytes image) :program-locations (conj (:locations image) (count (:bytes image))))
                (svc/install 232 fetch) (svc/install 236 step) (svc/install 235 (fn [c _] (assoc c :halted? true))))
        end (try (vm/run (:instructions image) {:cpu cpu :max-steps 1000000})
                 (finally (tcp/close-all! tcp-context)))]
    {:rc (try (Integer/parseInt (or @stop "0")) (catch NumberFormatException _ 0))
     :result @stop :output @output :variables @vars :steps (:steps end) :language :rexx}))


(defn ^{:static true :edit "2026-12-20"} print-line
  "Outputs a line over the active output channel."
  [x] (println x) (flush))


(defn ^{:static true :edit "2026-12-20"} summary
  "Summarizes the result of execution."
  [r] (or (:console-text (meta r)) (if (:language r) (str "RC " (:rc r)) r)))
