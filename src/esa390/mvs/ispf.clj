;; ispf.clj — TSO line environment, REXX bindings and ISPF panels.
;; MVS/SESSION.md
(ns esa390.mvs.ispf
  (:require [esa390.rexx.compiler :as rxc] [esa390.cdevices :as cd] [esa390.commands :as cmd] [esa390.mvs.command :as cli] [esa390.rexx.files :as files] [esa390.c90 :as c90] [esa390.cc :as cc] [esa390.xedit.core :as x] [esa390.xedit.host :as xh] [esa390.xedit.panel :as xp] [clojure.string :as s] [esa390.mvs.supervisor :as sup :refer [check]]
            [esa390.subsystem3270 :as t] [esa390.panel-stream :as ps] [esa390.assets :as assets]
            [esa390.dasd :as d] [esa390.vsam :as vs] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [esa390.rexx.parse :as parse] [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-21"} show!
  "Displays a real 3270 stream and returns its AID buffer without keeping the volume or CP locked."
  [panel fields]
  (let [screen (atom (assoc (t/write-stream (t/blank) (:stream panel)) :status-clock true))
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
  [{:keys [path runtime writable? cancelled? racf-check] :or {writable? true}} f]
  (locking (or (:gate runtime) (.intern ^String path))
    (when runtime (check (not @(:closing runtime)) "CP stopping"))
    (when cancelled? (check (not (cancelled?)) "TSO session ended"))
    (when-not (.exists (io/file path)) (check writable? "Read-only volume") (d/format! path :mvs "TSO001" 8))
    (binding [d/*access* racf-check] (with-open [v (d/mount path writable?)] (f v)))))


(defn- ^{:static true :edit "2026-12-21"} source
  "Reads a private member or one of the packaged starter examples."
  [ctx name]
  (case name
    "WELCOME" "Welcome to MVS. Use ISPF, LISTDS, TIME, PROFILE, EXEC HELLO and HELP."
    "TRAP.EXEC" (assets/text "MVS/TRAP.EXEC")
    "CMDSTEM.EXEC" (assets/text "MVS/samples/CMDSTEM.EXEC")
    "TSOIPC.EXEC" (assets/text "MVS/samples/TSOIPC.EXEC")
    "GETPAIR.EXEC" (assets/text "CMS/GETPAIR.EXEC")
    "GRAPH.EXEC" (assets/text "CMS/GRAPH.EXEC")
    "HELLO.EXEC" (assets/text "MVS/samples/HELLO.EXEC")
    "SHOWMAP.EXEC" (assets/text "MVS/samples/SHOWMAP.EXEC")
    "HELLO.PANEL" (assets/text "MVS/HELLO.PANEL")
    (disk! ctx #(s/join "\n" (d/lines % (dataset name))))))


(defn- ^{:static true :edit "2026-12-22"} panel-file
  "Resolve a short panel name or fully qualified ESA390 PANEL/STREAM data set."
  [id type]
  (let [name (dataset (s/upper-case (or id ""))) suffix (str "." type)]
    (dataset (if (s/ends-with? name suffix) name (str name suffix)))))


(defn- ^{:static true :edit "2026-12-22"} panel-text
  "Prefer private member data; expose only the packaged HELLO panel as a fallback."
  [v name]
  (if (some #(= name (:name %)) (d/directory v))
    (s/join "\n" (d/lines v name))
    (when (= name "HELLO.PANEL") (assets/text "MVS/HELLO.PANEL"))))


(defn- ^{:static true :edit "2026-12-22"} panel-definition
  "Resolve PANEL before STREAM; an invalid source never falls back to stale compiled data."
  [v id]
  (if-let [text (panel-text v (panel-file id "PANEL"))]
    (ps/parse-source text)
    (ps/decode (check (panel-text v (panel-file id "STREAM")) "Panel member missing"))))


(defn- ^{:static true :edit "2026-12-22"} panel-convert!
  "Compile or decompile on the authenticated TSO volume, validating before publication."
  [ctx op id args]
  (let [compile? (= op "PANELC")
        in (if compile? "PANEL" "STREAM") out (if compile? "STREAM" "PANEL")
        src (panel-file id in)
        [_ target] (when args (re-matches #"(?i)AS\s+(\S+)" args))
        _ (check (or (nil? args) target) "PANELC name [AS target]")
        dest (panel-file (or target (subs src 0 (- (count src) (inc (count in))))) out)]
    (check (:writable? ctx true) "Read-only volume")
    (disk! ctx
      (fn [v]
        (let [data (check (panel-text v src) (str "Missing " src))
              result (if compile? (ps/encode (ps/parse-source data)) (ps/source (ps/decode data)))
              rows (s/split-lines result)
              existing (some #(= dest (:name %)) (d/directory v))]
          (check (or compile? (not existing)) "PANEL already exists")
          (when-not existing (d/create! v dest {:recfm "V" :lrecl 264 :tracks 2}))
          (try
            (d/write-lines! v dest rows)
            (catch Exception e (when-not existing (d/delete! v dest)) (throw e)))
          (str dest " RC=0"))))))


(defn ^{:static true :edit "2026-12-22"} edit-dialog!
  "Run a full-screen editor on either guest, using caller-provided optimistic record writes."
  [id original attrs write!]
  (let [driver (check (:panel-driver rx/*io*) "EDIT requires a 3270 terminal")]
    (loop [e (-> (x/init id (when original (s/join "\n" original)))
                (assoc :ins? true :ispf true :lrecl (:lrecl attrs) :recfm (:recfm attrs))
                (assoc-in [:settings :pf] {3 "QUIT" 6 "SAVE" 7 "BACKWARD" 8 "FORWARD" 12 "FILE"}))
           base original]
      (let [screen (atom (assoc (xp/render e) :ispf-editor true))
            send (fn [op & args]
                   (case op
                     :stroke (apply swap! screen xp/stroke args)
                     :press (swap! screen assoc :reply (first args))
                     (apply swap! screen (case op :text t/type-text :move t/move :tab t/tab :backspace t/backspace) args)))
            _ (driver #(deref screen) send nil)
            aid (check (:reply @screen) "Terminal closed")
            [next line] (xp/receive e @screen)
            cmd (case aid :clear "QQUIT" :enter (s/upper-case (s/trim line))
                      (if-let [[_ n] (re-matches #"pf([0-9]{1,2})" (name aid))]
                        (get-in next [:settings :pf (parse-long n)] "") ""))
            raw (if (= aid :enter) (s/trim line) cmd)
            raw (s/replace-first raw #"(?i)^MACRO\s+" "")
            cmd (case (s/upper-case raw) "CANCEL" "QUIT" "CANCEL CONFIRM" "QQUIT" (s/upper-case raw))
            rows (:lines next)]
        (if (and (#{"SAVE" "FILE"} cmd) (x/overflow next))
          (recur (assoc next :message (x/overflow next)) base)
          (case cmd
          "QQUIT" :discarded
          "QUIT" (if (= (vec base) rows) :ok (recur (assoc next :message "Use FILE to save or QQUIT to discard") base))
          ("FILE" "SAVE")
          (let [error (try (write! base rows) nil (catch Exception err (.getMessage err)))]
            (cond error (recur (assoc next :message error) base)
                  (= cmd "FILE") :saved
                  :else (recur (assoc next :original (x/contents next) :message "Saved") rows)))
          "" (recur next base)
          (let [[op arg] (xh/split-command raw)]
            (recur (try (x/command next op (or arg "") nil)
                        (catch Exception err (assoc next :message (.getMessage err)))) base))))))))


(defn- ^{:static true :edit "2026-12-22"} edit!
  "Edit one private TSO data set with conflict detection and no lock held across input."
  [context id]
  (dataset id)
  (let [read! (fn [v] (when (some #(= id (:name %)) (d/directory v)) (d/lines v id)))
        original (disk! (context) read!)
        attrs (if original (disk! (context) #(d/info % id)) {:lrecl 132 :recfm "F"})
        write! (fn [base lines]
                 (disk! (context)
                        (fn [v]
                          (check (= base (read! v)) "Data set changed")
                          (when-not base (d/create! v id {:lrecl 132}))
                          (d/write-lines! v id lines))))]
    (edit-dialog! id original attrs write!)))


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


(defn- ^{:static true :edit "2026-12-22"} c-driver
  "Resolve TSO streams with a short mount for each data operation, never over a blocking IPC call."
  [ctx with-volume out]
  (let [emit #(swap! out conj %) spool (:spool ctx) input (:input rx/*io*)
        member (fn [id suffix] (with-volume #(s/join "\n" (d/lines % (dataset (str id suffix))))))]
    (cd/device
     {:emit emit :mvs true :guest-command (:guest-command ctx) :named-ipc (:named-ipc ctx)
      :panel (bound-fn [id] (cd/show-panel (ps/encode (with-volume #(panel-definition % id))) show! true))
      :exec (bound-fn [id]
              (cd/linked-exec id #(member % ".EXEC") emit
                             {:initial-env "MVS" :tcpip-enabled true :panel-io show! :panel-driver (:panel-driver rx/*io*)}))
      :input (when input #(cd/raw (str (input) "\n"))) :reader #(:lines (spool "READ RDR"))
      :publish (fn [name rows]
                 (check (not-any? #(s/includes? % "|") rows) "Spool delimiter in data")
                 (spool (str (if (= name "PUNCH") "PUNCH " "PRINT ") (s/join "|" rows))))
      :resolve (fn [n mode data]
                 (when (cd/writable? mode) (check (:writable? ctx true) "Read-only volume"))
                 (let [dd (if (s/starts-with? n "DD:")
                            (check (get-in @(:local ctx) [:dd (subs n 3)]) "Unknown DD")
                            {:name (dataset (s/replace-first n #"^VSAM:" ""))})]
                   (with-volume
                     (fn [v]
                       (cd/dataset (assoc dd :volume v :status (:disp dd)
                                     :vsam (boolean (some #(= (:name dd) (:name %)) (vs/listcat v))))
                               mode data emit)))))})))


(defn- ^{:static true :edit "2026-12-22"} crun!
  "Snapshot a private load member, then run in the current MVS IPC generation outside volume locks."
  [ctx name]
  (let [program (disk! ctx #(s/join "\n" (d/lines % (dataset name))))
        out (atom []) emit #(swap! out conj %)
        cancelled? (or (:cancelled? ctx) (constantly false))
        lookup #(source ctx (str (dataset %) ".EXEC"))
        driver (c-driver ctx #(disk! ctx %) out)]
    (check (not (cancelled?)) "TSO session ended")
    (assoc (sup/execute program (:storage ctx) emit cancelled?
              (assoc (:config ctx) :services-extra
                     (merge (devices (:spool ctx))
                            {254 (cd/service driver cancelled?)
                             203 (c90/rexx-service lookup emit)})))
           :output @out)))


(defn- ^{:static true :edit "2026-12-21"} volume-command
  "Implements sequential record, assembler and VSAM operations in a private TSO data space."
  [ctx op name args]
  (disk! ctx
    (fn [v]
      (case op
        ("LISTDS" "LISTCAT") (s/join "\n" (for [e (d/directory v) :when (s/starts-with? (:name e) (or name ""))]
                                             (format "%-44s %5d records  LRECL %d  %s" (:name e) (:count e) (:lrecl e) (:recfm e))))
        "DELETE" (d/delete! v (dataset name))
        ("WRITE" "APPEND") (let [id (dataset name) {:keys [lrecl recfm]} (d/info v id)
                                  size (if (= recfm "V") (min lrecl (count args)) lrecl)]
                             (d/store! v id [(d/encode (or args "") size)] (= op "APPEND")) :ok)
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
                                            {254 (cd/service (c-driver (dissoc ctx :named-ipc) (fn [f] (f v)) out))
                                             203 (c90/rexx-service
                                                  (fn [id] (s/join "\n" (d/lines v (dataset (str id ".EXEC")))))
                                                  #(swap! out conj %))} extra)))
                                                :output @out))]
                (if args (with-open [h (vs/open v (dataset (s/upper-case args)))]
                           (run {247 (partial vs/service {1 h})})) (run {})))))))


(defn- ^{:static true :edit "2026-12-21"} member-panel
  "Maps named 3270 fields and the AID key back to REXX variables."
  [ctx name vars]
  (let [fields (:fields (disk! ctx #(panel-definition % name)))
        panel (t/build-panel fields)
        {:keys [key values]} (t/panel-result panel (show! panel fields))]
    (parse/assign vars "AID" (s/upper-case (clojure.core/name key)))
    (doseq [f (filter :input fields)] (parse/assign vars (:id f) (get values (:id f) "")))
    {:rc (if (= key :enter) 0 8)}))


(defn- ^{:static true :edit "2026-12-22"} page
  "Build a pageable full-screen results or directory workspace with row selection fields."
  [rows offset guest mode]
  (let [directory? (= mode "Directory")]
    (t/build-panel
     (into [{:row 1 :col 3 :width 74 :bright true :text (str "ISPF    " mode " / " guest)}
            {:row 2 :col 3 :width 74 :text (format "Rows %d-%d of %d" (if (seq rows) (inc offset) 0) (min (+ offset 18) (count rows)) (count rows))}
            {:row 3 :col 3 :width 10 :text "Command"}
            {:row 3 :col 15 :width 62 :id "OPTION" :input true :cursor true}
            {:row 24 :col 3 :width 74 :text (if directory? "B Browse  E Edit  I Information  D Delete | F3 Back F7/8 Scroll"
                                               "F3 Back     F7 Previous     F8 Next     Enter Run")}]
           (mapcat (fn [[i line]]
                     (if directory?
                       [{:row (+ 5 i) :col 2 :width 2 :id (str "ROW" i) :input true}
                        {:row (+ 5 i) :col 6 :width 72 :text (subs line 0 (min 72 (count line)))}]
                       [{:row (+ 5 i) :col 3 :width 76 :text line}]))
                   (map-indexed vector (take 18 (drop offset rows))))))))


(defn- ^{:static true :edit "2026-12-22"} row-command
  "Resolve a single typed row action to the exact protected CMS identifier or MVS data set."
  [rows offset cms? values]
  (let [actions (for [i (range 18) :let [v (s/upper-case (s/trim (get values (str "ROW" i) "")))]
                      :when (seq v)] [i v])]
    (when (seq actions)
      (check (= 1 (count actions)) "Enter one row action at a time")
      (let [[i op] (first actions)
            tokens (s/split (s/trim (get rows (+ offset i) "")) #"\s+")
            id (if cms? (s/join " " (take 3 tokens)) (first tokens))]
        (check (and (seq id) (#{"B" "E" "I" "D"} op)) "Use B, E, I or D beside a file")
        (when (= op "D")
          (let [fields [{:row 3 :col 4 :width 70 :bright true :text "Confirm delete"}
                        {:row 5 :col 4 :width 70 :text id}
                        {:row 7 :col 4 :width 30 :text "Type YES to delete, F3 cancels"}
                        {:row 8 :col 4 :width 8 :id "ANSWER" :input true :cursor true}]
                p (t/build-panel fields) r (t/panel-result p (show! p fields))]
            (check (and (= :enter (:key r)) (= "YES" (s/upper-case (s/trim (get-in r [:values "ANSWER"] ""))))) "Delete cancelled")))
        (str (case op "B" "BROWSE" "E" "EDIT" "I" (if cms? "FILEATTR" "LISTDS")
                   "D" (if cms? "ERASE" "DELETE")) " " id)))))


(def ^:dynamic *menu-active* false)


(defn ^{:static true :edit "2026-12-22"} menu!
  "Run full-screen ISPF in either guest, preserving directory selection and parent panels."
  ([run] (menu! run :mvs))
  ([run variant]
   (check (not *menu-active*) "ISPF is already active")
   (binding [*menu-active* true]
     (let [cms? (= variant :cms) guest (if cms? "CMS" "TSO")
           home (ps/build (:fields (ps/parse-source (assets/text (if cms? "CMS/ISPFVM.PANEL" "MVS/ISPF.PANEL")))))
           response (fn [v]
                      (let [lines (cond (sequential? v) (map str v) (map? v) [(pr-str v)] :else (s/split-lines (str v)))]
                        (vec (take 10000 (mapcat #(or (seq (re-seq #".{1,76}" %)) [""]) lines)))))
           exec (fn [cmd] (try (run cmd) (catch Exception e {:error (.getMessage e)})))]
       (loop [current nil parents []]
         (let [{:keys [rows offset mode query] :or {offset 0}} current
               panel (if current (page rows offset guest mode) home)
               {:keys [key values]} (t/panel-result panel (show! panel nil))
               option (s/trim (get values "OPTION" ""))
               [op arg] (s/split option #"\s+" 2)
               op (s/upper-case op)
               row-action (when (and (= key :enter) (s/blank? option) (= mode "Directory"))
                            (try (row-command rows offset cms? values)
                                 (catch Exception e {:error (.getMessage e)})))]
           (cond
             (= key :clear) :ok
             (or (= key :pf3) (= "X" op) (= "EXIT" op))
             (if current (recur (peek parents) (if (seq parents) (pop parents) [])) :ok)
             (= key :pf7) (recur (when current (assoc current :offset (max 0 (- offset 18)))) parents)
             (= key :pf8) (recur (when current (assoc current :offset (if (< (+ offset 18) (count rows)) (+ offset 18) offset))) parents)
             (and (s/blank? option) (nil? row-action)) (recur current parents)
             :else
             (let [[cmd title hint] (if current [(or row-action option) (if row-action "Results" mode) nil]
                                     (case op
                                       "0" [(if cms? "QUERY PROFILE" "PROFILE") "Profile" nil]
                                       "1" [(str "BROWSE " (or arg (if cms? "PROFILE EXEC A" "WELCOME"))) "Browse" nil]
                                       "2" [(when arg (str "EDIT " arg)) "Edit" "Enter EDIT followed by the file or data set."]
                                       "3" [nil "Utilities" (if cms? "COPY, RENAME, ERASE, LISTFILE, QUERY DISKS" "ALLOC, FREE, COPY, RENAME, DELETE, LISTDS")]
                                       "3.4" [(str (if cms? "LISTFILE" "LISTDS") (when arg (str " " arg))) "Directory" nil]
                                       "6" [arg "Command" "Enter a command in the command field."]
                                       "S" [(if cms? "QUERY RDR" "STATUS") "Status" nil]
                                       "V" [(when-not cms? "VSAM LISTCAT") "VSAM" "VSAM is available in MVS and DOS/VSE."]
                                       [option "Command" nil]))
                   reply (cond (map? cmd) cmd cmd (exec cmd) :else hint)
                   change? (and (string? cmd) (re-find #"(?i)^(EDIT|ERASE|DELETE|RENAME|COPY|COPYFILE)\s" cmd))
                   edited? (and (string? cmd) (re-find #"(?i)^EDIT\s" cmd) (#{:ok :saved :discarded} reply))
                   refreshed (when (and query change? (not (:error reply)))
                               (let [next (response (exec query))]
                                 (assoc current :rows next :offset (min offset (* 18 (quot (max 0 (dec (count next))) 18))))))
                   current (or refreshed current)]
               (cond
                 edited? (recur current parents)
                 (and row-action change? (not (:error reply))) (recur current parents)
                 :else (let [directory? (and (not current) (= title "Directory") (not (:error reply)))
                             result {:rows (response reply) :offset 0 :mode (if directory? "Directory" (if (= title "Directory") "Results" title))
                                     :query (when directory? cmd)}]
                         (recur result (if (and current (= mode "Directory")) (conj parents current) parents))))))))))))


(defn- ^{:static true :edit "2026-12-21"} allocate!
  "Apply DD allocations inside this TSO session. SHR opens a read-only DD."
  [{:keys [local] :as ctx} text]
  (let [{:keys [name dd disp attrs using]} (cli/allocation text)
        name (dataset name)
        base (when using (check (get-in @local [:attributes using]) "Unknown ATTRIB"))]
    (locking local
      (when dd (check (nil? (get-in @local [:dd dd])) "DD allocated. FREE first"))
      (let [info (disk! ctx (fn [v] (if (= disp "NEW")
                                      (d/create! v name (merge {:lrecl 132} base attrs))
                                      (d/info v name))))]
        (when dd (swap! local assoc-in [:dd dd] {:name name :disp disp}))
        info))))


(defn- ^{:static true :edit "2026-12-21"} dd-operation
  "Bind one DD and recheck disposition at the write boundary."
  [context exec-ctx line]
  (let [[_ amount action dd tail] (check (re-matches #"(?i)EXECIO\s+(\*|\d+)\s+(DISKR|DISKW)\s+([A-Z@$#][A-Z0-9@$#]{0,7})(.*)" line)
                                         "EXECIO count DISKR|DISKW dd [position] (STEM name. FINIS")
        ctx (context) local (:local ctx) dd (s/upper-case dd)]
    (locking local
      (let [{:keys [name disp]} (check (get-in @local [:dd dd]) "DD not allocated")]
        (disk! ctx
          (fn [v]
            (let [rows (d/lines v name)
                  callbacks (assoc exec-ctx :read-file (fn [_] (when (seq rows) (s/join "\n" rows)))
                                   :empty-records? (empty? rows)
                                   :write-file (fn [_ text]
                                                 (check (not= disp "SHR") "Read-only DD")
                                                 (d/write-lines! v name (s/split text #"\n" -1))))]
              (files/execio callbacks (str "EXECIO " amount " " action " " dd " DATA A" tail)))))))))


(defn- ^{:static true :edit "2026-12-21"} data-op
  "Operate on the caller's private sequential data sets without exposing host paths."
  [ctx op id args]
  (let [src (dataset id) dest (dataset (s/upper-case (or args "")))]
    (disk! ctx
      (fn [v]
        (let [meta (d/info v src)]
          (check (not (some #(= src (:name %)) (vs/listcat v))) "Use VSAM for clusters")
          (if (= op "COMPARE")
            (if (= (d/lines v src) (d/lines v dest)) {:rc 0 :equal true} {:rc 4 :equal false})
            (let [rows (d/records v src)
                  sorted (when (= op "SORT") (sort (d/lines v src)))]
              (d/create! v dest (select-keys meta [:lrecl :recfm :tracks]))
              (try
                (if sorted (d/write-lines! v dest sorted) (d/store! v dest rows false))
                (catch Exception err (d/delete! v dest) (throw err)))
              (when (= op "RENAME") (d/delete! v src))
              :ok)))))))


(def ^:dynamic *exec-depth* 0)


(defn ^{:static true :edit "2026-12-21"} command!
  "Run the TSO line, ISPF menu and REXX through one guest processor."
  [context basic spool line]
  (letfn [(run [line]
            (let [{:keys [local] :as ctx} (context)
                  [op id args tail] (cli/decode line)
                  canonical (str op (when tail (str " " tail)))]
              (case op
                "TSOLIB" (case id
                           "ACTIVATE" (do (swap! local assoc :library (dataset (s/upper-case (or args "")))) :ok)
                           "DEACTIVATE" (do (swap! local dissoc :library) :ok)
                           ("DISPLAY" nil) (:library @local "DEFAULT")
                           (cmd/unknown "TSOLIB" id #{}))
                "TSOEXEC" (do (check (and (seq tail) (not= "TSOEXEC" (first (cli/decode tail)))) "TSOEXEC command")
                              (run tail))
                ("PANELC" "PANELD") (panel-convert! ctx op id args)
                "CC" (compile-c! ctx id args)
                "CRUN" (binding [cd/*command-words* (cd/command-words id args)] (crun! (assoc ctx :spool spool
                              :guest-command (fn [env line]
                                               (check (#{"MVS" "TSO" "CP" "COMMAND"} env) "Unknown TSO environment")
                                               (binding [*exec-depth* (inc *exec-depth*)]
                                                 (host env line nil)))) id))
                "ALLOC" (allocate! ctx tail)
                "ATTRIB" (let [[_ fmt n] (check (re-matches #"(?i)RECFM\(([FV])B?\)\s+LRECL\((\d+)\)" (or args ""))
                                               "ATTRIB key RECFM(F) LRECL(80)")]
                           (check (<= 1 (parse-long n) 32760) "Invalid LRECL")
                           (swap! local assoc-in [:attributes id] {:recfm (s/upper-case fmt) :lrecl (parse-long n)}) :ok)
                "FREE" (let [key (or (second (re-matches #"(?:FI|FILE|DDNAME)\((.+)\)" (or id ""))) id)]
                         (check (get-in @local [:dd key]) "DD not allocated")
                         (swap! local update :dd dissoc key) :ok)
                "LISTALC" (:dd @local {})
                ("COPY" "RENAME" "SORT" "COMPARE") (data-op ctx op id args)
                ("LISTDS" "LISTCAT" "DELETE" "WRITE" "APPEND" "VSAM" "ASM")
                (volume-command (assoc ctx :spool spool) op id args)
                "EDIT" (edit! context id)
                ("TYPE" "BROWSE") (source ctx id)
                ("SEND" "LISTBC" "RECEIVE") ((:mail ctx) canonical)
                "TRANSMIT" (let [[_ to ds] (check (re-matches #"(?i)([A-Z0-9@$#]+)\s+(?:DA|DATASET)\(([A-Z0-9@$#.]+)\)" tail)
                                                 "TRANSMIT userid DATASET(name)")
                                 ds (dataset (s/upper-case ds))
                                 rows (disk! ctx #(d/lines % ds))]
                             ((:mail ctx) {:dest (s/upper-case to) :dataset ds :lines rows}))
                "PRINTDS" (let [rows (disk! ctx #(d/lines % (dataset id)))]
                            (check (and (seq rows) (not-any? #(s/includes? % "|") rows)) "Empty input or spool delimiter in data")
                            (spool (str "PRINT " (s/join "|" rows))))
                ("PUNCH" "PRINT" "READ" "SPOOL" "HOLD" "PURGE" "DRAIN") (spool canonical)
                "QUERY" (case id
                          "USERID" (:uid ctx)
                          "SYSTEM" "MVS"
                          "TIME" (basic "TIME")
                          "STORAGE" (:storage ctx)
                          ("RDR" "READER" "PUN" "PUNCH" "PRT" "PRINTER") (spool canonical)
                          (cmd/unknown "TSO QUERY" id #{}))
                "TERMINAL" {:rows 24 :columns 80 :type "3278-2"}
                "HELP" (cmd/help "TSO" cli/tso-verbs cmd/tso-reference tail)
                "USERID" (:uid ctx)
                "ISPF" (menu! run)
                "EXECIO" (throw (ex-info "Use EXECIO in REXX" {}))
                "REXXC"
                (let [src (dataset id) dest (dataset (s/upper-case (or args "")))
                      ;; This guest models libraries as qualified sequential data sets.
                      include (fn [dd member]
                                (let [base (get-in @local [:dd (or dd "SYSLIB") :name])
                                      parent (second (re-matches #"(.+)\.[^.]+" src))
                                      candidates (remove nil? [(when base (str base "." member))
                                                                (when-not dd (if parent (str parent "." member) member))])
                                      names (disk! ctx #(set (map :name (d/directory %))))]
                                  (when-let [name (some names candidates)] (source ctx name))))
                      rows (s/split-lines (rxc/assembly (rxc/expand (source ctx src) include)))]
                  (disk! ctx
                    (fn [v]
                      (check (not (some #(= dest (:name %)) (d/directory v))) "Target exists")
                      (d/create! v dest {:lrecl 80 :tracks (inc (quot (count rows) 400))})
                      (try (d/write-lines! v dest rows)
                           (catch Exception e (d/delete! v dest) (throw e)))))
                  dest)
                ("EXEC" "REXX" "RXRUN")
                (do (check (< *exec-depth* 16) "Nested EXEC limit")
                    (let [compiled? (= op "RXRUN")
                          id (if (and (not compiled?) (:library @local) id (not (s/includes? id ".")))
                               (str (:library @local) "." id) id)
                          program (source ctx (if (or compiled? (s/ends-with? id ".EXEC")) id (str id ".EXEC")))]
                      (binding [*exec-depth* (inc *exec-depth*)
                                rx/*io* (merge rx/*io* {:initial-env "MVS" :tcpip-enabled true :default-env "COMMAND" :panel-io show! :route-command host
                                                       :execio #(dd-operation context %1 %2)
                                                       :userid (:uid ctx) :source-id (str "MVS EXEC " id)})]
                        (let [invoke (bound-fn [text]
                                       (with-open [scope (esa390.sql.Sql/enter (str (:guest ctx) "/" (:uid ctx)))]
                                         (script/execute :rexx text (if args [args] []) run)))
                              r (if compiled?
                                  (let [out (atom [])
                                        ;; Preserve the signed REXX code independently of the
                                        ;; supervisor's nonnegative task maximum.
                                        returned (atom nil)
                                        service (rxc/service #(reset! returned (invoke %)) out)
                                        result (sup/execute program (:storage ctx) #(swap! out conj %)
                                                            (or (:cancelled? ctx) (constantly false))
                                                            (assoc (:config ctx) :services-extra {239 service}))]
                                    (assoc result :output @out :rc (get @returned :rc (:rc result))))
                                  (invoke program))]
                          (if (> *exec-depth* 1) r (str (s/join "\n" (:output r)) "\nRC " (:rc r)))))))
                (if (cli/tso-basic op) (basic canonical) (cmd/unknown "TSO" op cmd/tso-reference)))))
          (dispatch [line]
            (let [[op tail] (cmd/split-line line)
                  [a _] (cmd/split-line tail)]
              (cond
                (= op "CP") (cli/cp-query (context) tail)
                (#{"MVS" "TSO"} op) (run (or tail ""))
                (= op "CMS") (cmd/unknown "CMS" a #{})
                (and (cmd/cp-line? line)
                     (or (not (cli/tso-verbs op))
                         (and (= op "QUERY") (not (or (cmd/spool-devices a)
                                                       (#{"USERID" "SYSTEM" "TIME" "STORAGE"} a))))))
                (cli/cp-query (context) line)
                :else (run line))))
          (host [env command vars]
            (let [ctx (context) [op tail] (cmd/split-line command)]
              (case env
                "CP" (cli/cp-query ctx command)
                ("MVS" "TSO") (run command)
                "COMMAND" (dispatch command)
                ("ISPF" "ISPEXEC") (if-let [[_ name] (re-matches #"DISPLAY\s+PANEL\(([A-Z0-9@$#]+)\)" (s/upper-case (s/trim command)))]
                                    (member-panel ctx name vars) (throw (ex-info "DISPLAY PANEL(name)" {})))
                (cmd/unknown "TSO environment" env #{}))))]
    (let [ctx (context)]
      (with-open [scope (esa390.sql.Sql/enter (str (:guest ctx) "/" (:uid ctx)))]
        (dispatch line)))))
