(ns cics.control
  "Program control for installed CICS modules. All lengths are guest bytes."
  (:require [esa390.racf :as racf] [clojure.string :as s] [cics.tables :refer [check]] [esa390.subsystem3270 :as term])
  (:import [esa390.sql Sql]))

(defn- size [n]
  (let [x (parse-long (or n ""))]
    (check (and x (<= 1 x 32763)) "LENGERR expected 1..32763 bytes") x))

(defn- bytes-of [text]
  (let [b (term/ebcdic text)]
    (check (= text (String. (byte-array b) (term/encoding))) "Character outside guest code page")
    b))

(defn- init [name n value]
  (let [n (size n) value (or value "")]
    (check (<= (count value) n) "Initial value exceeds buffer")
    [:buffer (s/upper-case name) n value]))

(defn- declaration [t]
  (or
    (when-let [[_ name n v] (re-matches #"char\s+(\w+)\[(\d*)\]\s*(?:=\s*\"([^\"\\]*)\")?;" t)]
      (init name (if (seq n) n (str (count v))) v))
    (when-let [[_ name n v] (re-matches #"(?i)DCL\s+(\w+)\s+CHAR(?:ACTER)?\((\d+)\)(?:\s+INIT\('([^']*)'\))?;" t)]
      (init name n v))
    (when-let [[_ name n v] (re-matches #"(?i)(?:01|77)\s+([\w-]+)\s+PIC X\((\d+)\)(?: VALUE '([^']*)')?\." t)]
      (init name n v))
    (when-let [[_ n name] (re-matches #"(?i)CHARACTER\*(\d+)\s+(\w+)" t)]
      (init name n ""))))

(defn- assignment [t]
  (or
    (when-let [[_ name v n] (re-matches #"memcpy\((\w+),\s*\"([^\"]*)\",\s*(\d+)\);" t)]
      (check (= (size n) (count v)) "memcpy needs matching literal length")
      [:move (s/upper-case name) v :prefix])
    (when-let [[_ v name] (re-matches #"(?i)MOVE '([^']*)' TO ([\w-]+)\.?" t)]
      [:move (s/upper-case name) v])
    (when-let [[_ name v] (re-matches #"(\w+)\s*=\s*'([^']*)';?" t)]
      [:move (s/upper-case name) v])))

(defn- options [text]
  (loop [left (s/trim text) args {}]
    (if (empty? left) args
      (let [[all key raw] (re-find #"^([A-Z]+)\s*\(\s*('[A-Z0-9@$#]+'|\"[A-Z0-9@$#]+\"|[A-Z0-9@$#_-]+)\s*\)\s*" left)]
        (check (and key (not (contains? args key))) "Invalid or duplicate CICS operand")
        (recur (subs left (count all)) (assoc args key raw))))))

(defn- resource [name limit]
  (check (and name (re-matches #"['\"][A-Z0-9@$#]+['\"]" name)
              (if (= limit 4) (re-matches #"['\"][A-Z0-9]{4}['\"]" name) (<= (count name) 10)))
         "Expected quoted CICS resource")
  (subs name 1 (dec (count name))))

(defn- command [verb tail]
  (let [args (options tail) ks (set (keys args))
        data (or (args "COMMAREA") (args "FROM") (args "INTO"))
        n (when data (size (args "LENGTH")))]
    (when data (check (re-matches #"[A-Z][A-Z0-9_-]*" data) "Expected buffer identifier"))
    (case verb
      ("LINK" "XCTL")
      (do (check (or (= ks #{"PROGRAM"}) (= ks #{"PROGRAM" "COMMAREA" "LENGTH"})) "PROGRAM and optional COMMAREA LENGTH required")
          [(if (= verb "LINK") :link :xctl) (resource (args "PROGRAM") 8) data n])
      "START"
      (do (check (or (= ks #{"TRANSID"}) (= ks #{"TRANSID" "FROM" "LENGTH"})
                     (= ks #{"TRANSID" "COMMAREA" "LENGTH"})) "START TRANSID with optional FROM LENGTH")
          [:start (resource (args "TRANSID") 4) data n (contains? args "COMMAREA")])
      "RETRIEVE"
      (do (check (= ks #{"INTO" "LENGTH"}) "RETRIEVE INTO LENGTH") [:retrieve data n])
      "SEND TEXT"
      (do (check (= ks #{"FROM" "LENGTH"}) "SEND TEXT FROM LENGTH") [:send data n]))))

(defn parse-line
  "Return a portable instruction or nil for the existing language and SQL parser."
  [t]
  (or (declaration t) (assignment t)
      (when-let [[_ verb tail] (re-matches #"EXEC CICS (LINK|XCTL|START|RETRIEVE|SEND TEXT) (.*)"
                                          (-> t s/upper-case (s/replace #"\s+" " ") (s/replace #"(;| END-EXEC\.?)$" "")))]
        (command verb tail))))

(defn logical-lines [lang source]
  (s/split-lines
    (case lang
      :cb (s/replace source #"(?is)\bEXEC\s+(?:SQL|CICS)\b.*?\bEND-EXEC\.?" #(s/replace % #"\r?\n\s*" " "))
      :ft (s/replace source #"\r?\n     [^ 0]\s*" " ")
      source)))

(defn host-source
  "Remove statements owned by the portable linker before host syntax validation."
  [lang source]
  (s/join "\n"
    (for [line (logical-lines lang source)
          :let [t (s/trim line) op (first (parse-line t))
                ret (case lang :cb "           EXEC CICS RETURN END-EXEC."
                           :ft "      EXEC CICS RETURN" "EXEC CICS RETURN;")]]
      (cond
        (= op :xctl) ret
        (#{:link :start :retrieve :send} op) ""
        (and (= op :move) (s/includes? (s/upper-case t) "DFHCOMMAREA")) ""
        :else line))))

(defn- buf [env id n]
  (let [v (get env id)]
    (check (and v (<= n (count v))) (str "LENGERR " id))
    (subvec v 0 n)))

(defn- write-buf [env id data]
  (let [v (get env id)]
    (check (and v (<= (count data) (count v))) (str "LENGERR " id))
    (assoc env id (into (vec data) (subvec v (count data))))))

(defn- resolve-load [catalog program]
  (check (contains? (:active-loads catalog) program) (str "PGMIDERR " program))
  (check (get-in catalog [:loads program]) "Missing load module"))

(defn- resolve-tx [catalog tx]
  (let [p (get-in catalog [:transactions tx])]
    (check (and p (not (contains? (:disabled catalog) tx))) (str "TRANSIDERR " tx))
    (resolve-load catalog p)))

(defn tasks [cp guest]
  (get @(:cics-tasks cp) guest (sorted-map)))

(declare execute)

(defn- start!
  "Schedule independent, non-terminal work on the CP executor. Never share a JDBC task."
  [{:keys [cp guest budget] :as ctx} tx payload alias?]
  (let [records (:cics-tasks cp) pool (:pool cp) user (.user (Sql/current))
        _ (check (and records pool guest) "START needs a live CICS region")
        _ (racf/authorize! @(:state cp) user "ACICSPCT" tx "READ")
        _ (resolve-tx (get-in @(:state cp) [:users guest :cics]) tx)
        _ (check (not (neg? (swap! budget dec))) "START task family limit")
        id (locking records
             (let [rows (tasks cp guest) id (inc (or (last (keys rows)) 0))
                   oldest (some (fn [[k v]] (when (:rc v) k)) rows)]
               (check (or (< (count rows) 128) oldest) "CICS task queue full")
               (swap! records assoc guest (assoc (if (< (count rows) 128) rows (dissoc rows oldest))
                                                 id {:tx tx :status :queued}))
               id))
        mark #(swap! records assoc-in [guest id] (assoc % :tx tx))]
    (try
      (.execute ^java.util.concurrent.ExecutorService pool
        ^Runnable
        (fn []
          (try
            (mark {:status :running})
            (with-open [scope (Sql/enter user)]
              (racf/authorize! @(:state cp) user "ACICSPCT" tx "READ")
              (let [module (resolve-tx (get-in @(:state cp) [:users guest :cics]) tx)
                    r (execute module tx (assoc ctx :payload (when-not alias? payload)
                                                     :comm (if alias? payload []) :background true))]
                (mark {:rc (:rc r) :status :complete :output (vec (take 32 (:output r)))})))
            (catch Exception e (mark {:status :failed :rc 16 :error (.getMessage e)})))))
      (catch Exception e (mark {:status :failed :rc 16}) (throw e)))
    id))

(def ^:dynamic *edf*
  "Session-bound debugger callback. Executor threads do not inherit terminal access."
  nil)

(defn- trace! [phase m tx op env depth]
  (when (and *edf* (#{:link :xctl :start :retrieve :send :sync :end} op))
    (*edf* {:phase phase :member (:member m) :tx tx :op (if (= op :end) :return op)
            :depth depth :length (count (env "DFHCOMMAREA"))
            :buffers (into (sorted-map)
                           (for [[k v] env :when (seq v)]
                             [k (String. (byte-array (take 48 v)) (term/encoding))]))})))

(defn execute
  "An explicit stack shares the task SQL context. XCTL replaces only the current level."
  [module tx context]
  (let [{:keys [cp guest comm payload] :as ctx} (merge {:budget (atom 64) :comm []} context)
        catalog (get-in @(:state cp) [:users guest :cics])
        frame (fn [area] {"DFHCOMMAREA" (vec area)})]
    (with-open [db (Sql/task)]
      (loop [m module code (:instructions module) env (frame comm) stack [] out [] inbox payload fuel 8192]
        (check (and (= 1 (:format m)) (pos? fuel)) "Invalid module or task instruction limit")
        (let [[[op a b c d] & more] code fuel (dec fuel)
              done (fn [e] (trace! "AFTER" m tx op e (count stack)) e)]
          (trace! "BEFORE" m tx op env (count stack))
          (case op
            :buffer (let [v (bytes-of c)]
                      (recur m more (if (= a "DFHCOMMAREA") env
                                      (assoc env a (into v (repeat (- b (count v)) 64)))) stack out inbox fuel))
            :move (let [v (bytes-of b) len (count (get env a))]
                    (recur m more (write-buf env a (if c v (into v (repeat (- len (count v)) 64)))) stack out inbox fuel))
            :send (let [v (buf env a b)]
                    (recur m more (done env) stack (conj out (String. (byte-array v) (term/encoding))) inbox fuel))
            :sql (let [q (get-in m [:package :requests a])]
                   (check (string? q) "Missing DBRM request")
                   (when-not (= "INCLUDE SQLCA" (s/upper-case q)) (.run db q))
                   (recur m more env stack out inbox fuel))
            :guard (recur m (if (zero? (.code db)) more [[:end a]]) env stack out inbox fuel)
            :sync (do (.sync db a) (recur m more (done env) stack out inbox fuel))
            :print (recur m more env stack (conj out a) inbox fuel)
            (:link :xctl)
            (let [child (resolve-load catalog a) area (if b (buf env b c) [])
                  link? (= op :link)
                  _ (check (or (not link?) (< (count stack) 32)) "LINK depth limit")
                  frames (if link? (conj stack [m more env b c])
                             (if (and (seq stack) (not= b "DFHCOMMAREA"))
                               (conj (pop stack) (assoc (peek stack) 3 nil)) stack))]
              (recur child (:instructions child) (frame area) frames out inbox fuel))
            :start (let [id (start! ctx a (when b (buf env b c)) d)]
                     (recur m more (done env) stack (conj out (str "START " a " TASK " id)) inbox fuel))
            :retrieve (do (check inbox "ENDDATA no pending START data")
                          (check (<= (count inbox) b) "LENGERR RETRIEVE")
                          (buf env a b)
                          (recur m more (done (write-buf env a inbox)) stack out nil fuel))
            :end
            (if (and (seq stack) (zero? a))
              (let [[parent rest-code saved dest n] (peek stack)
                    _ (check (nil? b) "INVREQ RETURN TRANSID at LINK level")
                    updated (if dest (write-buf saved dest (env "DFHCOMMAREA")) saved)]
                (trace! "AFTER" parent tx :link updated (dec (count stack)))
                (recur parent rest-code updated (pop stack) out inbox fuel))
              (let [rc (if (neg? (.code db)) 12 a)]
                (check (not (and b (:background ctx))) "INVREQ background RETURN TRANSID")
                (.sync db (zero? rc))
                {:rc rc :output (conj out (str tx " " (:member m) " SQLCODE=" (.code db) " RC=" rc))
                 :ceci (when (= "CECI" (:member module)) (when-let [v (env "CECIDATA")] (String. (byte-array v) (term/encoding))))
                 :next (when (zero? rc) b) :immediate? (boolean c)
                 :eib {:trnid tx :calen (count (env "DFHCOMMAREA"))}}))
            (throw (ex-info "Bad load instruction" {}))))))))

(defn interpret
  "Check or execute one supported CICS request. Syntax checks never look up or invoke programs."
  [text syntax? context]
  (let [raw (s/replace-first (s/trim text) #"^EXEC CICS\s+" "")
        [_ kind value] (re-find #"(?:^| )(COMMAREA|FROM)\('([^']*)'\)" raw)
        text (if kind (s/replace raw (str kind "('" value "')") (str kind "(CECIDATA)")) raw)
        op (case text
             ("SYNCPOINT" "SYNCPOINT COMMIT") [:sync true]
             "SYNCPOINT ROLLBACK" [:sync false]
             "RETURN" [:end 0]
             (parse-line (str "EXEC CICS " text)))
        _ (check (and op (not= :retrieve (first op))) "CECI expects LINK, XCTL, START, SEND TEXT, SYNCPOINT or RETURN")
        _ (when (#{:link :xctl :start :send} (first op))
            (let [length (if (= :send (first op)) (nth op 2) (nth op 3))]
              (check (or (nil? length) (and value (<= length (count value)))) "Use a quoted literal and matching LENGTH")))
        code (cond-> [] value (conj (init "CECIDATA" (str (count value)) value))
                     true (conj op) (not (#{:xctl :end} (first op))) (conj [:end 0]))]
    (if syntax? {:rc 0 :output ["SYNTAX OK"]}
      (let [r (execute {:format 1 :member "CECI" :instructions code} "CECI" context)]
        (cond-> r (:ceci r) (update :output conj (str "DATA=" (:ceci r))))))))
