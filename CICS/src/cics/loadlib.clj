(ns cics.loadlib
  "Persistent, data-only transaction instructions. Loading never evaluates source or deserializes Java objects."
  (:require [cics.control :as control] [clojure.string :as s] [cics.tables :refer [check]])
  (:import [esa390.sql Sql]))

(defn- instruction
  "Lower a complete physical statement. Refuse unrepresentable statements at link time."
  [line sql-index]
  (let [t (s/trim line) u (s/upper-case t)]
    (cond
      (or (empty? t)
          (re-matches #"(?:INT MAIN\(VOID\) *\{|\}|#INCLUDE <(?:STDIO|STRING)\.H>|[A-Z0-9]+: PROC OPTIONS\(MAIN\);|END [A-Z0-9]+;|PROGRAM [A-Z0-9]+|INTEGER SQLCODE|END|IDENTIFICATION DIVISION\.|PROGRAM-ID\. [A-Z0-9]+\.|DATA DIVISION\.|WORKING-STORAGE SECTION\.|PROCEDURE DIVISION\.|MAIN\.)" u)) nil
      (control/parse-line t) (control/parse-line t)
      (re-matches #"EXEC SQL .+" u)
      (do (check (not (re-find #";.+|END-EXEC\. *\S|\sEXEC (SQL|CICS) " u)) "Use one statement per line")
          [:sql (dec (swap! sql-index inc))])
      (re-matches #"EXEC CICS SYNCH?POINT(?: COMMIT)?(?:;| END-EXEC\.)?" u) [:sync true]
      (re-matches #"EXEC CICS SYNCH?POINT ROLLBACK(?:;| END-EXEC\.)?" u) [:sync false]
      (re-matches #"EXEC CICS RETURN TRANSID\(['\"][A-Z0-9]{4}['\"]\)(?: IMMEDIATE)?(?:;| END-EXEC\.)?" u)
      [:end 0 (second (re-find #"TRANSID\(['\"]([A-Z0-9]{4})" u)) (s/includes? u "IMMEDIATE")]
      (re-matches #"EXEC CICS RETURN(?:;| END-EXEC\.)?" u) [:end 0]
      (re-matches #"EXEC CICS ABEND(?:;| END-EXEC\.)?" u) [:end 12]
      (re-matches #"IF *\(SQLCODE != 0\) RETURN (8|12);" u) [:guard (if (s/ends-with? u "8;") 8 12)]
      :else
      (if-let [msg (some #(second (re-matches % t))
                         [#"printf\(\"([^\"%\\]*)\\n\"\);"
                          #"(?i)DISPLAY '([^']*)'\.?"
                          #"(?i)PUT SKIP LIST\('([^']*)'\);"
                          #"(?i)PRINT \*, *'([^']*)'"])]
        [:print msg]
        (throw (ex-info "CICSLIB unsupported statement. Use one transaction statement per line." {}))))))

(defn link
  "Create a versioned program and its package in a single publication unit."
  [lang text requests collection member]
  (let [n (atom 0) 
        text (if (= lang :cb)
               (s/replace text #"(?is)\bEXEC\s+SQL\b.*?\bEND-EXEC\." #(s/replace % #"\r?\n" " "))
               text)
        code (into [] (keep #(instruction % n)) (control/logical-lines lang text))
        requests (vec requests)]
    (check (and (re-matches #"[A-Z0-9@$#]{1,8}" member) (= @n (count requests))
                (#{:end :xctl} (first (last code))) (not-any? #(= :end (first %)) (butlast code))
                (<= (count code) 512) (<= (count text) 65536)) "CICSLIB needs final EXEC CICS RETURN or ABEND and matching SQL")
    {:format 1 :language lang :member member :instructions code
     :package (when (seq requests) {:collection collection :member member :requests requests})}))

(defn publish
  "Keep catalog members immutable. An active transaction can only change by explicit registration."
  [catalog module]
  (let [n (:member module)]
    (check (and (:owner catalog) (< (count (:loads catalog)) 128)
                (not (get-in catalog [:loads n]))) "Install CICS first, use a fresh member name and check capacity")
    (assoc-in catalog [:loads n] module)))

(defn execute [module tx & [context]]
  (control/execute module tx context))

(defn register
  "Stage definitions by group. Validate all references before activating any resource."
  [catalog phases op group id program]
  (let [g (get-in catalog [:groups group] {}) programs (:programs g #{}) tx (:transactions g {})]
    (case op
      "PROGRAM" (do (check (and (get-in catalog [:loads id]) (not (programs id))) "Missing module or duplicate definition")
                    (assoc-in catalog [:groups group :programs] (conj programs id)))
      "TRANSACTION" (do (check (and (programs program) (not (tx id))) "Define program first or check transaction ID")
                        (assoc-in catalog [:groups group :transactions id] program))
      "INSTALL" (do
                  (check (seq programs) "Unknown group")
                  (doseq [p programs]
                    (check (and (get-in catalog [:loads p]) (not (get phases p))
                                (not (get-in catalog [:programs p]))) "Program collision"))
                  (doseq [[t p] tx]
                    (check (or (not (get-in catalog [:transactions t]))
                               (= p (get-in catalog [:transactions t]))) "Transaction collision"))
                  (-> catalog (update :active-loads (fnil into #{}) programs)
                      (update :transactions merge tx))))))
