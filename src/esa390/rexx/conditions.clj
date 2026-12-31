(ns esa390.rexx.conditions
  "Per-invocation REXX traps. No process-wide or cross-session state."
  (:require [clojure.string :as s] [esa390.rexx.parse :as p]))

(def ^:private kinds #{"ERROR" "FAILURE" "HALT" "NOTREADY" "NOVALUE" "SYNTAX"})

(defn configure!
  "A CALL or SIGNAL setting replaces the previous handler for this condition."
  [{:keys [handlers]} action switch [kind name label & extra]]
  (p/check (and (kinds kind) (or (= action "SIGNAL") (not (#{"NOVALUE" "SYNTAX"} kind)))
                (or (nil? name) (and (= name "NAME") label (nil? extra) (= switch "ON"))))
           "Invalid condition trap")
  (if (= switch "OFF")
    (swap! handlers dissoc kind)
    (swap! handlers assoc kind {:action action :label (cond (nil? label) kind
                                                          (p/quoted? label) (p/unquote-text label)
                                                          :else label)})))

(defn active?
  "Delayed CALL traps cannot recursively interrupt their own handler."
  [ctx kind]
  (when-let [table (:handlers ctx)]
    (let [entry (get @table kind)] (and entry (not (:delay entry))))))

(defn raise!
  "Transfer to the clause boundary. Leave untrapped command results intact."
  [ctx kind description code]
  (let [kind (if (and (= kind "FAILURE") (not (active? ctx kind))) "ERROR" kind)]
    (when (active? ctx kind)
      (throw (ex-info description {::kind kind ::code code})))))

(defn info
  "Return the current condition, description, instruction or live trap state."
  [{:keys [handlers condition]} option]
  (let [{:keys [kind action description]} (when condition @condition)]
    (case (first (s/upper-case (or option "I")))
      \C (or kind "") \D (or description "") \I (or action "")
      \S (if kind (let [entry (get @handlers kind)]
                    (cond (:delay entry) "DELAY" entry "ON" :else "OFF")) "")
      (throw (ex-info "Invalid CONDITION option" {})))))

(defn- syntax-code
  "Map known evaluator diagnostics to REXX error numbers."
  [e]
  (let [msg (or (.getMessage e) "")]
    (cond (instance? NumberFormatException e) 41
          (instance? ArithmeticException e) 42
          (re-find #"Unknown label" msg) 16
          (re-find #"Logical" msg) 34
          (re-find #"Missing \)" msg) 36
          (re-find #"(?:Unknown REXX function|Unknown function)" msg) 43
          (re-find #"Invalid CONDITION|Incorrect arguments" msg) 40
          :else 35)))

(defn handle!
  "SIGNAL replaces pending control flow. CALL runs an internal routine and resumes."
  [{:keys [vars handlers pending labels condition internal lineno] :as ctx} e]
  (let [kind (or (::kind (ex-data e))
                 (if (instance? InterruptedException e) "HALT" "SYNTAX"))
        code (if (= kind "SYNTAX") (syntax-code e) (::code (ex-data e)))
        {:keys [label action] :as trap} (get @handlers kind)
        event {:kind kind :description (or (.getMessage e) "") :action action}]
    (when-not (active? ctx kind) (throw e))
    (p/check (get labels label) (str "Unknown label " label))
    (p/assign vars "SIGL" (str lineno))
    (when code (p/assign vars "RC" (str code)))
    (if (= action "SIGNAL")
      (do (swap! handlers dissoc kind)
          (reset! condition event)
          (reset! pending (get labels label)))
      (let [local (assoc ctx :condition (atom event)
                         :handlers (atom (assoc @handlers kind (assoc trap :delay true))))]
        (internal local label [] :call)))))
