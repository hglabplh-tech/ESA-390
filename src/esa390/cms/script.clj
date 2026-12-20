;; script.clj — CMS-Sprachwahl und EXEC-2-Laufzeit.
;; MAINTENANCE.md
(ns esa390.cms.script
  (:require [esa390.host-io :as hio] [esa390.rexx.runtime :as rx] [clojure.string :as s] [clojure.java.io :as io] [esa390.assembly :as asm]
            [esa390.cc :as cc] [esa390.interpreter :as vm] [esa390.svc :as svc]))


(def ^{:static true :edit "2026-12-20"} engine
  "Datenbindung engine für CMS-Sprachwahl und EXEC-2-Laufzeit."
   (delay (asm/assemble (hio/read-text (io/resource "esa390/cms/interpreter.asm")))))


(def ^{:static true :edit "2026-12-20"} masks
  "Datenbindung masks für CMS-Sprachwahl und EXEC-2-Laufzeit."
   {"=" 8 "==" 8 "<" 4 ">" 2 "<=" 12 ">=" 10 "<>" 6 "/=" 6 "\\=" 6 "NE" 6 "EQ" 8 "LT" 4 "GT" 2 "LE" 12 "GE" 10})


(def ^{:static true :edit "2026-12-20"} arithmetic
  "Datenbindung arithmetic für CMS-Sprachwahl und EXEC-2-Laufzeit."
   {"+" 2 "-" 3 "*" 4 "/" 5 "%" 5})


(defn- ^{:static true :edit "2026-12-20"} tokens
  "Zerlegt eine Skriptzeile in Operanden."
  [x] (re-seq #"'[^']*'|\"[^\"]*\"|\S+" (or x "")))


(defn- ^{:static true :edit "2026-12-20"} quoted
  "Verarbeitet in Anführungszeichen gesetzte Werte."
  [x] (and (> (count x) 1) (#{\' \"} (first x)) (= (first x) (last x))))


(defn- ^{:static true :edit "2026-12-20"} keyname
  "Normalisiert den Variablenschlüssel."
  [x] (s/upper-case (s/replace-first x #"^&" "")))


(defn ^{:static true :edit "2026-12-20"} compile-script
  "Erzeugt die Befehlsfolge für die Skriptmaschine."
  [language source]
  (let [rx (= language :rexx) code (atom []) labels (atom {}) loops (atom []) err (atom nil)
        pos #(count @code) emit #(swap! code conj %) mark #(do (when (contains? @labels %) (throw (ex-info "Duplicate label" {:label %}))) (swap! labels assoc % (pos)))
        fail #(throw (ex-info "Unsupported script syntax" {:line %}))]
    (letfn [(stmt [line]
              (let [u (s/upper-case line) [a b] (s/split line #"\s+" 2) op (s/upper-case a)
                    [_ name expr] (re-matches #"(?i)(&?[A-Z@$#][A-Z0-9@$#_]*)\s*=\s*(.+)" line)]
                (cond
                  (or (empty? line) (and (not rx) (s/starts-with? line "*"))
                      (and rx (re-matches #"/\*.*\*/" line))) nil
                  (and (not rx) (s/starts-with? op "-")) (do (mark op) (when b (stmt b)))
                  (and rx (s/ends-with? op ":")) (do (mark (subs op 0 (dec (count op)))) (when b (stmt b)))
                  (= op "&TRACE") nil
                  (= op "&ERROR") (reset! err b)
                  (#{"&EXIT" "EXIT" "RETURN"} op) (emit [0 (or b "0")])
                  (#{"&GOTO" "SIGNAL"} op) (emit [6 (s/upper-case b)])
                  (#{"&TYPE" "SAY"} op) (emit [8 b])
                  (and rx (re-find #"^(PARSE +)?ARG " u))
                  (doseq [[i k] (map-indexed vector (s/split (s/replace-first u #"^(PARSE +)?ARG +" "") #"\s+"))]
                    (emit [1 k (str "&" (inc i))]))
                  (and rx (= op "DO"))
                  (let [[_ k lo hi] (re-matches #"(?i)DO\s+(\w+)\s*=\s*(\S+)\s+TO\s+(\S+)" line)]
                    (when-not k (fail line))
                    (emit [1 (keyname k) lo]) (swap! loops conj [(pos) (keyname k)]) (emit [7 k 12 hi nil]))
                  (and rx (= op "END"))
                  (let [[idx k] (peek @loops)]
                    (when-not idx (fail line))
                    (swap! loops pop) (emit [2 k k "1"]) (emit [6 idx]) (swap! code assoc-in [idx 4] (pos)))
                  (#{"&IF" "IF"} op)
                  (let [[_ x pred y action] (re-matches #"(?i)(\S+)\s+(\S+)\s+(\S+)\s+(?:THEN\s+)?(.+)" (or b ""))
                        idx (pos) mask (masks (s/upper-case (or pred "")))]
                    (when-not mask (fail line))
                    (emit [7 x mask y nil]) (stmt action) (swap! code assoc-in [idx 4] (pos)))
                  name
                  (let [k (keyname name) [x & more] (tokens expr)]
                    (if-not more (emit [1 k x])
                      (do (when (odd? (count more)) (fail line))
                          (doseq [[i [op y]] (map-indexed vector (partition 2 more))]
                            (emit [(or (arithmetic op) (fail line)) k (if (zero? i) x (str "&" k)) y])))))
                  (s/starts-with? op "&") (fail line)
                  :else (emit [9 (if rx (s/replace-first line #"(?i)^ADDRESS\s+CMS\s+" "") line)]))))]
      (let [lines (vec (s/split-lines source))]
        (loop [i 0 ends []]
          (cond
            (= i (ffirst ends))
            (let [[_ idx var] (first ends)]
              (when var (emit [3 var (str "&" var) "1"]))
              (emit [6 idx])
              (when (= 7 (first (@code idx))) (swap! code assoc-in [idx 4] (pos)))
              (recur i (rest ends)))
            (< i (count lines))
            (let [line (s/trim (lines i))
                  [_ scope test] (re-matches #"(?i)&LOOP\s+(\S+)\s+(.+)" line)]
              (if-not scope (do (stmt line) (recur (inc i) ends))
                (let [end (if (s/starts-with? scope "-")
                            (some #(when (= (s/upper-case scope)
                                            (s/upper-case (first (s/split (s/trim (lines %)) #"\s+"))))
                                     (inc %)) (range (inc i) (count lines)))
                            (+ 1 i (Integer/parseInt scope)))
                      _ (when-not (and end (< (inc i) end) (<= end (or (ffirst ends) (count lines)))) (fail line))
                      [t x pred y] (tokens test)
                      conditional (#{"WHILE" "UNTIL"} (s/upper-case t))
                      var (when-not (or conditional (= t "*")) (str "#ITER" i))
                      _ (when var (emit [1 var t]))
                      idx (pos)]
                  (cond var (emit [7 (str "&" var) 2 "0" nil])
                        conditional (let [mask (or (masks (s/upper-case pred)) (fail line))]
                                      (emit [7 x (if (= "UNTIL" (s/upper-case t)) (bit-xor 14 mask) mask) y nil]))
                        :else (emit [6 (inc idx)]))
                  (recur (inc i) (cons [end idx var] ends))))))))
      (when (seq @loops) (fail "Missing END"))
      (emit [0 "0"])
      (let [handler (if @err (pos) -1)]
        (when @err (stmt @err) (emit [0 "&RETCODE"]))
        {:error handler :code (mapv (fn [[op x :as ins]]
                                     (if (and (= op 6) (string? x))
                                       [6 (or (@labels x) (fail x))] ins)) @code)}))))


(defn- ^{:static true :edit "2026-12-20"} int32
  "Begrenzt einen Zahlenwert auf das 32-Bit-Format."
  [v] (Integer/parseInt (str v)))


(defn- ^{:static true :edit "2026-12-20"} execute-legacy
  "Führt das ältere Skript über die Assemblerlaufzeit aus."
  [language source argv command]
  (let [{:keys [code error]} (compile-script language source)
        rx (= language :rexx)
        vars (atom (into {"N" (str (count argv)) "RC" "0" "RETCODE" "0"}
                         (map-indexed #(vector (str (inc %1)) %2) argv)))
        out (atom []) value (fn [x] (cond (quoted x) (subs x 1 (dec (count x)))
                                        (s/starts-with? x "&") (get @vars (keyname x) "")
                                        (and rx (re-matches #"(?i)[a-z@$#][a-z0-9_@$#]*" x)) (get @vars (keyname x) x) :else x))
        expand #(s/join " " (map value (tokens %)))
        at #(nth code (cc/reg % 8))
        fetch (fn [cpu _]
                (let [[op a b c d] (at cpu) state (cc/put-r cpu 0 op)]
                  (case op
                    0 (cc/put-r state 1 (int32 (value a)))
                    1 state
                    (2 3 4 5) (-> state (cc/put-r 1 (int32 (value b))) (cc/put-r 2 (int32 (value c))))
                    6 (cc/put-r state 3 a)
                    7 (let [x (value a) y (value c)
                            cmp (try (compare (int32 x) (int32 y)) (catch NumberFormatException _ (compare x y)))]
                        (-> state (cc/put-r 1 cmp) (cc/put-r 2 0) (cc/put-r 3 d) (cc/put-r 9 b)))
                    8 state
                    9 (cc/put-r state 3 error))))
        save (fn [cpu _] (let [[op k x] (at cpu)]
                           (swap! vars assoc k (if (= op 1) (value x) (str (cc/reg cpu 1)))) cpu))
        host (fn [cpu _]
               (let [[op a] (at cpu) line (expand a)]
                 (if (= op 8) (do (swap! out conj line) cpu)
                   (let [result (try (command line) (catch Exception e {:rc 8 :error (.getMessage e)}))
                         rc (get result :rc 0)]
                     (swap! vars assoc "RC" (str rc) "RETCODE" (str rc))
                     (swap! out conj (str result)) (cc/put-r cpu 15 rc)))))
        image @engine
        cpu (-> (vm/initial-state) (assoc :memory (:bytes image) :program-locations (conj (:locations image) (count (:bytes image))))
                (svc/install 232 fetch) (svc/install 233 save) (svc/install 234 host)
                (svc/install 235 (fn [cpu _] (assoc cpu :halted? true))))
        end (vm/run (:instructions image) {:cpu cpu :max-steps 100000})]
    {:rc (cc/reg end 1) :output @out :variables @vars :steps (:steps end) :language language}))


(defn ^{:static true :edit "2026-12-20"} execute
  "Wählt den Ausführungspfad für REXX oder EXEC."
  [language source argv command]
  (if (= language :rexx) (rx/execute @engine source argv command)
    (execute-legacy language source argv command)))
