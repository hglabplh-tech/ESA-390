;; ispf.clj — TSO line environment, REXX bindings and ISPF panels.
;; MVS/SESSION.md
(ns esa390.mvs.ispf
  (:require [esa390.c90 :as c90] [esa390.cc :as cc] [esa390.xedit.core :as x] [esa390.xedit.panel :as xp] [clojure.string :as s] [esa390.mvs.supervisor :as sup :refer [check]]
            [esa390.subsystem3270 :as t] [esa390.panel-stream :as ps] [esa390.assets :as assets]
            [esa390.dasd :as d] [esa390.vsam :as vs] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [esa390.rexx.parse :as parse] [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-21"} show!
  "Displays a real 3270 stream and returns its AID buffer without keeping the volume or CP locked."
  [panel fields]
  (let [screen (atom (t/write-stream (t/blank) (:stream panel)))
        input (fn [action & args] (apply swap! screen (case action :text t/type-text :move t/move
                                                      :backspace t/backspace :press t/press :tab t/tab) args))]
    ((check (:panel-driver rx/*io*) "DISPLAY requires Swing") #(deref screen) input fields)
    (check (:reply @screen) "Terminal closed")))


(defn- ^{:static true :edit "2026-12-21"} dataset
  "Resolves short names inside the authenticated profile's private volume."
  [id]
  (check (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}(?:\.[A-Z@$#][A-Z0-9@$#]{0,7})*" (or id ""))
         "Expected data set name") id)


(defn- ^{:static true :edit "2026-12-21"} disk!
  "Serializes access to the profile volume. Each newly created profile receives its own physical backing file."
  [{:keys [path runtime]} f]
  (locking (or (:gate runtime) (.intern ^String path))
    (when runtime (check (not @(:closing runtime)) "CP stopping"))
    (when-not (.exists (io/file path)) (d/format! path :mvs "TSO001" 8))
    (with-open [v (d/mount path)] (f v))))


(defn- ^{:static true :edit "2026-12-21"} source
  "Reads a private member or one of the packaged starter examples."
  [ctx name]
  (case name
    "WELCOME" "Welcome to MVS. Use ISPF, LISTDS, TIME, PROFILE, EXEC HELLO and HELP."
    "GRAPH.EXEC" (assets/text "CMS/GRAPH.EXEC")
    "HELLO.EXEC" (assets/text "MVS/samples/HELLO.EXEC")
    "HELLO.PANEL" (assets/text "MVS/HELLO.PANEL")
    (disk! ctx #(s/join "\n" (d/lines % (dataset name))))))


(defn- ^{:static true :edit "2026-12-21"} edit!
  "Edits one sequential data set with the common full-screen editor and optimistic conflict detection."
  [context id]
  (dataset id)
  (let [driver (check (:panel-driver rx/*io*) "EDIT requires Swing")
        read! (fn [v] (when (some #(= id (:name %)) (d/directory v)) (d/lines v id)))
        original (disk! (context) read!)
        write! (fn [base lines]
                 (disk! (context)
                        (fn [v]
                          (check (= base (read! v)) "Data set changed")
                          (when-not base (d/create! v id {:lrecl 132}))
                          (d/write-lines! v id lines))))]
    (loop [e (x/init id (when original (s/join "\n" original))) base original]
      (let [screen (atom (assoc (xp/render e) :ispf-editor true))
            send (fn [op & args]
                   (case op
                     :stroke (apply swap! screen xp/stroke args)
                     :press (swap! screen assoc :reply (first args))
                     (apply swap! screen (case op :text t/type-text :move t/move :tab t/tab :backspace t/backspace) args)))
            _ (driver #(deref screen) send nil)
            aid (check (:reply @screen) "Terminal closed")
            [next line] (xp/receive e @screen)
            cmd (case aid :pf3 "QUIT" :pf6 "SAVE" :pf7 "BACKWARD" :pf8 "FORWARD"
                      :pf12 "FILE" :clear "QQUIT" :enter (s/upper-case (s/trim line)) "")
            rows (:lines next)]
        (case cmd
          "QQUIT" :discarded
          "QUIT" (if (= (vec base) rows) :ok (recur (assoc next :message "Use FILE to save or QQUIT to discard") base))
          "FILE" (do (write! base rows) :saved)
          "SAVE" (do (write! base rows) (recur (assoc next :original (x/contents next) :message "Saved") rows))
          "" (recur next base)
          (let [[op arg] (s/split cmd #"\s+" 2)]
            (recur (try (x/command next op (or arg "") nil)
                        (catch Exception err (assoc next :message (.getMessage err)))) base)))))))


(defn- ^{:static true :edit "2026-12-21"} devices
  "Installs a shared 3270 buffer and the local RDR, PUN and PRT service convention for a foreground ASM job."
  [spool]
  (let [driver (:panel-driver rx/*io*) screen (atom (t/blank)) cards (atom [])
        send (fn [op & args] (apply swap! screen (case op :text t/type-text :move t/move
                                                 :backspace t/backspace :press t/press :tab t/tab) args))
        put-data (fn [cpu data]
                   (check (<= (count data) (cc/reg cpu 0)) "Short I/O buffer")
                   (-> (cc/write-b cpu (cc/reg cpu 1) (vec data)) (cc/put-r 0 (count data)) (cc/put-r 15 0)))
        write-row (fn [cmd cpu]
                    (let [data (cc/read-b cpu (cc/reg cpu 1) (cc/reg cpu 0))]
                      (spool (str cmd " " (ps/decode-text data))) (cc/put-r cpu 15 0)))]
    {248 (fn [c _] (swap! screen t/write-stream (cc/read-b c (cc/reg c 1) (cc/reg c 0))) (cc/put-r c 15 0))
     245 (fn [c _] ((check driver "3270 required") #(deref screen) send nil)
           (let [r (check (:reply @screen) "Terminal closed")] (swap! screen dissoc :reply) (put-data c r)))
     246 (fn [c _] (assoc c :halted? true :exit 0))
     250 (fn [c _] (when (empty? @cards) (reset! cards (:lines (spool "READ RDR"))))
           (if-let [row (first @cards)]
             (let [out (put-data c (t/ebcdic row))] (swap! cards next) out) (cc/put-r c 15 4)))
     251 (fn [c _] (write-row "PUNCH" c))
     252 (fn [c _] (write-row "PRINT" c))}))


(defn- ^{:static true :edit "2026-12-21"} compile-c!
  "Compile outside the volume lock. Recheck the source before publishing into a separate private data set."
  [ctx id args]
  (let [id (dataset id)
        [_ out gnu] (re-matches #"(\S+)(?: +\((GNU)\)?)?" (s/upper-case (or args "")))
        out (dataset (or out ""))
        _ (check (not= out id) "Use distinct input and output data sets")
        original (disk! ctx #(d/lines % id))
        rows (s/split-lines (c90/compile-source (s/join "\n" original) (boolean gnu) :mvs))]
    (disk! ctx
      (fn [v]
        (check (= original (d/lines v id)) "Source changed during compilation")
        (let [existing (first (filter #(= out (:name %)) (d/directory v)))
              len (or (:lrecl existing) 132)
              data (mapv #(d/encode % len) rows)]
          (when-not existing (d/create! v out {:lrecl len :tracks (inc (quot (count rows) 400))}))
          (d/store! v out data false))))
    (str out " " (count rows) " RECORDS RC=0")))


(defn- ^{:static true :edit "2026-12-21"} volume-command
  "Implements sequential record, assembler and VSAM operations in a private TSO data space."
  [ctx op name args]
  (disk! ctx
    (fn [v]
      (case op
        ("LISTDS" "LISTCAT") (s/join "\n" (for [e (d/directory v) :when (s/starts-with? (:name e) (or name ""))]
                                             (format "%-44s %5d records  LRECL %d" (:name e) (:count e) (:lrecl e))))
        ("ALLOC" "ALLOCATE") (d/create! v (dataset name) {:lrecl 132 :tracks 1})
        "DELETE" (d/delete! v (dataset name))
        ("WRITE" "APPEND") (let [id (dataset name)]
                             (d/store! v id [(d/encode (or args "") (:lrecl (d/info v id)))] (= op "APPEND")) :ok)
        "VSAM" (let [[cluster data] (s/split (or args "") #"\s+" 2)
                     id (s/upper-case cluster)]
                 (case name
                   "LISTCAT" (vs/listcat v)
                   "DEFINE" (vs/define! v {:name (dataset id) :org :KSDS :keys [4 0] :max 80})
                   "DELETE" (vs/delete! v (dataset id))
                   (with-open [h (vs/open v (dataset id))]
                     (case name
                       "PUT" (vs/put! h 0 (d/encode (check data "VSAM PUT requires a record") 80))
                       "GET" (vs/text (vs/fetch h data))
                       "SCAN" (s/join "\n" (map vs/text (vs/scan h)))
                       "ERASE" (vs/erase! h data)))))
        "ASM" (let [program (if (= name "PANELDEMO") (assets/text "examples/panel.asm") (s/join "\n" (d/lines v (dataset name))))
                    out (atom []) run (fn [extra]
                                         (assoc (sup/execute program (:storage ctx) #(swap! out conj %)
                                                             (constantly false) (assoc (:config ctx) :services-extra (merge (devices (:spool ctx))
                                            {203 (c90/rexx-service
                                                  (fn [id] (s/join "\n" (d/lines v (dataset (str id ".EXEC")))))
                                                  #(swap! out conj %))} extra)))
                                                :output @out))]
                (if args (with-open [h (vs/open v (dataset (s/upper-case args)))]
                           (run {247 (partial vs/service {1 h})})) (run {})))))))


(defn- ^{:static true :edit "2026-12-21"} member-panel
  "Maps named 3270 fields and the AID key back to REXX variables."
  [ctx name vars]
  (let [fields (:fields (ps/parse-source (source ctx (str (dataset name) ".PANEL"))))
        panel (t/build-panel fields)
        {:keys [key values]} (t/panel-result panel (show! panel fields))]
    (parse/assign vars "AID" (s/upper-case (clojure.core/name key)))
    (doseq [f (filter :input fields)] (parse/assign vars (:id f) (get values (:id f) "")))
    {:rc (if (= key :enter) 0 8)}))


(defn- ^{:static true :edit "2026-12-21"} page
  "Builds a pageable result panel with an unprotected command line."
  [rows offset]
  (t/build-panel
   (into [{:row 1 :col 3 :width 74 :bright true :text "ISPF    Results / TSO command"}
          {:row 3 :col 3 :width 10 :text "Command"}
          {:row 3 :col 15 :width 62 :id "OPTION" :input true :cursor true}
          {:row 24 :col 3 :width 72 :text "F3 Menu     F7 Previous     F8 Next     Enter Run"}]
         (map-indexed (fn [i line] {:row (+ 5 i) :col 3 :width 76 :text line})
                      (take 18 (drop offset rows))))))


(defn ^{:static true :edit "2026-12-21"} menu!
  "Runs the primary option menu and TSO command panel until PF3 or X."
  [run]
  (let [home (ps/build (:fields (ps/parse-source (assets/text "MVS/ISPF.PANEL"))))]
    (loop [rows nil offset 0]
      (let [panel (if rows (page rows offset) home)
            {:keys [key values]} (t/panel-result panel (show! panel nil))
            option (s/trim (get values "OPTION" ""))
            [op arg] (s/split (s/upper-case option) #"\s+" 2)]
        (cond
          (or (#{:pf3 :clear} key) (= "X" op)) (if rows (recur nil 0) :ok)
          (= key :pf7) (recur rows (max 0 (- offset 18)))
          (= key :pf8) (recur rows (if (< (+ offset 18) (count rows)) (+ offset 18) offset))
          (s/blank? option) (recur rows offset)
          :else (let [cmd (if rows option (case op "0" "PROFILE" "1" (str "BROWSE " (or arg "WELCOME"))
                                             "2" (str "EDIT " arg) "3.4" "LISTDS" "6" nil "S" "STATUS" "V" "VSAM LISTCAT" option))
                      result (try (if cmd (str (run cmd)) "Enter a TSO command above.")
                                  (catch Exception e (.getMessage e)))]
                  (recur (vec (mapcat #(re-seq #".{1,76}" %) (s/split-lines (or result "")))) 0)))))))


(defn ^{:static true :edit "2026-12-21"} command!
  "Runs a TSO request. Each nested REXX command revalidates the session. CP requests use a read-only allowlist."
  [context basic spool line]
  (letfn [(run [line]
            (let [ctx (context) [op arg args] (s/split (s/trim line) #"\s+" 3)
                  op (s/upper-case op) id (some-> arg s/upper-case)]
              (case op
                "CC" (compile-c! ctx id args)
                "CRUN" (volume-command (assoc ctx :spool spool) "ASM" id nil)
                ("LISTDS" "LISTCAT" "ALLOC" "ALLOCATE" "DELETE" "WRITE" "APPEND" "VSAM" "ASM")
                (volume-command (assoc ctx :spool spool) op id args)
                "EDIT" (edit! context id)
                ("TYPE" "BROWSE") (source ctx id)
                ("PUNCH" "PRINT" "READ" "QUERY" "SPOOL") (spool line)
                "HELP" (str (basic "HELP") "\nISPF EXEC CC CRUN LISTDS ALLOC WRITE APPEND BROWSE DELETE VSAM ASM PUNCH PRINT READ QUERY")
                "USERID" (:uid ctx)
                (basic line))))
          (host [env command vars]
            (let [ctx (context) cmd (s/upper-case (s/trim command))]
              (case env
                "CP" (case cmd "QUERY USERID" (:guest ctx) "QUERY TIME" (str (java.time.Instant/now))
                       "QUERY SYSTEM" "MVS" (throw (ex-info "CP query not authorized" {})))
                ("MVS" "TSO" "COMMAND") (run command)
                ("ISPF" "ISPEXEC") (if-let [[_ name] (re-matches #"DISPLAY\s+PANEL\(([A-Z0-9@$#]+)\)" cmd)]
                                    (member-panel ctx name vars) (throw (ex-info "DISPLAY PANEL(name)" {})))
                (throw (ex-info "Unknown environment" {})))))]
    (let [[op name args] (s/split (s/trim line) #"\s+" 3)]
      (case (s/upper-case op)
        ("ISPF" "PDF") (do (context) (menu! run))
        ("EXEC" "REXX") (let [ctx (context) id (s/upper-case (or name ""))]
                          (binding [rx/*io* (merge rx/*io* {:initial-env "MVS" :panel-io show! :route-command host
                                                           :source-id (str "MVS EXEC " id)})]
                            (let [r (script/execute :rexx (source ctx (if (s/ends-with? id ".EXEC") id (str id ".EXEC")))
                                                    (if args [args] []) run)]
                              (str (s/join "\n" (:output r)) "\nRC " (:rc r)))))
        (run line)))))
