(ns esa390.rexx.vsamio
  "VSAMIO for CMS private packs and VSE step-scoped DLBLs."
  (:require [clojure.string :as s] [esa390.rexx.parse :as p]
            [esa390.dasd :as d] [esa390.vsam :as vs]))

(defn- check "Return an operand-specific RC without exposing host paths." [ok rc]
  (when-not ok (throw (ex-info "VSAMIO" {:rc rc}))))

(def ^:private flags #{"OPEN_READ" "OPEN_UPDATE" "OPEN_WRITE" "CLOSE"})
(def ^:private operands {"STEM" 22 "FILENAME" 23 "PASSWORD" 24 "CICS_APPLID" 24
                        "STARTKEY" 25 "STARTREC" 26 "PROCESSED" 20 "RECORDS" 20
                        "FILETYPE" 20 "RECLEN" 20 "KEYLEN" 20 "KEYPOS" 20})

(defn- parse "Preserve case and embedded spaces in key operands." [line]
  (let [[verb op & args] (re-seq #"(?i)X?'(?:''|[^'])*'|\S+" line)
        op (s/upper-case (or op ""))]
    (check (= "VSAMIO" (s/upper-case (or verb ""))) 20)
    (check (#{"WRITE" "UPDATE" "READ" "DELETE"} op) 21)
    (loop [[word & more] args o {:op op}]
      (if word
        (let [k (s/upper-case word) flag (flags k) rc (operands k)]
          (check (and (or flag rc) (not (o k))) 20)
          (check (or flag (seq more)) rc)
          (recur (if flag more (next more)) (assoc o k (or flag (first more)))))
        (let [o (update o "FILENAME" #(s/upper-case (or % "")))]
          (check (re-matches #"[A-Z@$#][A-Z0-9@$#]{0,7}" (o "FILENAME")) 23)
          (check (or (and (= op "DELETE") (nil? (o "STEM")))
                     (re-matches #"(?i)[a-z@$#][\w@$#]*\." (or (o "STEM") ""))) 22)
          (check (<= (count (filter o ["OPEN_READ" "OPEN_UPDATE" "OPEN_WRITE"])) 1) 20)
          (doseq [k ["PASSWORD" "CICS_APPLID"] :when (o k)] (check (<= 1 (count (o k)) 8) 24))
          (check (not (o "PASSWORD")) 8)
          (doseq [k ["PROCESSED" "RECLEN" "KEYPOS" "KEYLEN" "FILETYPE"] :when (o k)]
            (check (re-matches #"(?i)[a-z@$#][\w@$#]*" (o k)) 20))
          o)))))

(defn- bytes-of "Convert text without accepting replacement characters." [v]
  (check (.canEncode (.newEncoder (java.nio.charset.Charset/forName "Cp037")) (str v)) 8)
  (mapv #(bit-and 255 %) (.getBytes (str v) "Cp037")))

(defn- search-key "Accept quoted, hexadecimal or generic keys." [word]
  (if-let [[_ hex] (re-matches #"(?i)X'([0-9A-F]+)'" word)]
    (do (check (even? (count hex)) 25)
        (mapv #(bit-and 255 %) (.parseHex (java.util.HexFormat/of) hex)))
    (let [[_ plain] (re-matches #"'(.*)'" word)]
      (bytes-of (if plain (s/replace plain "''" "'") word)))))

(defn- projection "Resolve a PATH or AIX to its current base and effective key." [v ds]
  (let [catalog (into {} (map (juxt :name identity) (vs/listcat v)))
        obj (catalog ds) ix (if (= :PATH (:org obj)) (catalog (:catalog obj)) obj)
        alt (#{:AIX :NONUNIQUE} (:org ix)) base (if alt (catalog (:catalog ix)) ix)]
    (check (#{:KSDS :ESDS :RRDS :VRRDS} (:org base)) 8)
    [base (:keys ix) alt]))

(defn- slice-key "Extract bytes by the catalog offset." [data len off]
  (check (<= (+ off len) (count data)) 8)
  (subvec data off (+ off len)))

(defn- inputs "Read and validate stem lengths before changing storage." [vars stem n]
  (mapv (fn [i] (let [id (str stem (inc i))]
                  (check (contains? @vars id) 22)
                  (str (p/value vars id)))) (range n)))

(defn- perform "Process one request and preserve the cursor for the next command."
  [v ds state vars o cms?]
  (let [live? (instance? clojure.lang.Atom v)
        [base [len off] alt] (if live? [{:org :KSDS :max 32 :average 32} [4 0] nil] (projection v ds))
        {:keys [org max average]} base
        rr (#{:RRDS :VRRDS} org) keyed (pos? len) op (:op o)
        read? (= op "READ") write? (= op "WRITE") del? (= op "DELETE")
        input? (or write? (= op "UPDATE"))
        stem (s/upper-case (o "STEM" "")) dd (o "FILENAME")
        [prior mode] (get @state dd)
        reopen (some o ["OPEN_READ" "OPEN_WRITE" "OPEN_UPDATE"])
        access (or reopen mode (if read? "OPEN_READ" "OPEN_UPDATE"))
        key (when-let [x (o "STARTKEY")] (search-key x))
        rec (when-let [x (o "STARTREC")] (parse-long x))
        count0 (get @vars (str stem "0"))
        arg (o "RECORDS" (if (and input? count0) (str count0) "1"))
        all (= "*" arg)
        n (if all (if input? (if count0 (parse-long (str count0))
                                 (count (take-while #(seq (get @vars (str stem %))) (range 1 10002)))) 10000)
              (parse-long arg))]
    (check (and n (<= 0 n)) 20)
    (check (<= n 10000) 16)
    (check (or (not key) (and keyed (<= 1 (count key) len) (or read? del?))) 25)
    (check (or (not (o "STARTREC")) (and rec (pos? rec) (not keyed) (not write?) (or (not rr) read? del?))) 26)
    (check (or (zero? n) read? (not= access "OPEN_READ")) 12)
    (check (not (and del? (= org :ESDS))) 8)
    (when (and cms? del? (pos? n))
      (check (and (= n 1) (if keyed (= len (count key)) rec)) 25))
    (check (or live? (:region o) (<= (count dd) 7)) 23)
    (with-open [h (if live? (reify java.io.Closeable (close [_])) (vs/open v (:name base)))]
      (let [project #(slice-key (:data %) len off)
            rows (vec (cond->> (if live? (map (fn [[k b]] {:key k :data b}) @v) (vs/scan h)) alt (sort-by project)))
            idx (cond key (count (take-while #(neg? (compare (subvec (project %) 0 (count key)) key)) rows))
                      (and rr rec) (count (take-while #(< (:address %) rec) rows))
                      rec (dec rec) reopen 0 :else (or prior 0))
            selected (vec (take n (drop idx rows)))
            truncated (atom false) done (atom 0)
            progress (fn []
                       (swap! done inc)
                       (when-let [id (o "PROCESSED")]
                         (p/assign vars (s/upper-case id) @done)))
            result (fn [rc]
                     (doseq [[k value] {"PROCESSED" @done "FILETYPE" (if alt (if (= org :KSDS) "KSDP" "ESDP") (name org))
                                        "RECLEN" max "KEYPOS" off "KEYLEN" len}]
                       (when-let [id (o k)] (p/assign vars (s/upper-case id) value)))
                     {:rc rc})]
        (when read? (p/collect! vars stem [] false))
        (check (not (and (empty? rows) (= access "OPEN_READ") (or reopen (nil? mode)))) 4)
        (when (or key (and rr rec))
          (check (< idx (count rows)) 3)
          (when (or cms? (:exact o)) (check (if key (= (project (rows idx)) key) (= rec (:address (rows idx)))) 3)))
        ;; Never guess which base record a duplicate alternate key identifies.
        (when (and (= alt :NONUNIQUE) del?)
          (check (and key (= len (count key)) (= n 1)
                      (= 1 (count (filter #(= key (project %)) rows)))) 3))
        (when (= reopen "OPEN_WRITE")
          (check (and (not alt) write? (not cms?)) 12))
        (cond
          read? (do (p/collect! vars stem
                      (mapv #(str (when rr (format " %010d " (:address %))) (vs/text %)) selected) false)
                    (reset! done (count selected)))
          del? (doseq [row selected]
                 (if live? (swap! v dissoc (:key row)) (vs/erase! h (if (= org :KSDS) (:key row) (:address row)))) (progress))
          :else
          (let [records (inputs vars stem n)]
            (when (= reopen "OPEN_WRITE") (.clear h))
            (doseq [text records]
              (let [adr (when (and rr (>= (count text) 12)) (parse-long (s/trim (subs text 0 12))))
                    _ (when rr (check (and adr (pos? adr)) 3))
                    data (bytes-of (if rr (subs text 12) text))
                    _ (check (seq data) 8)
                    k (when keyed (slice-key data len off))
                    old (when-not write?
                          (cond keyed (let [matches (filter #(= k (project %)) rows)]
                                        (when (= alt :NONUNIQUE) (check (= 1 (count matches)) 3))
                                        (first matches))
                                rr (first (filter #(= adr (:address %)) rows))
                                :else (get selected @done)))
                    _ (when-not write? (check old 3))
                    width (if (and old (= org :ESDS)) (count (:data old)) max)
                    _ (when (> (count data) width) (reset! truncated true))
                    data (vec (take width (concat data (cond
                              (and old (or (= org :ESDS) (= org :RRDS))) (drop (count data) (:data old))
                              (= average max) (repeat 64)))))]
                (cond live? (do (when write?
                                  (check (not (contains? @v k)) 9))
                                (swap! v assoc k data))
                      write? (vs/put! h (or adr 0) data)
                  :else (vs/update! h (if (= org :KSDS) (:key old) (:address old)) data))
                (progress)))))
        (if (o "CLOSE") (swap! state dissoc dd)
          (swap! state assoc dd [(if (or write? del?) idx (+ idx @done)) access]))
        (result (cond @truncated 1 (and (or del? read?) (< @done n) (not all)) 2 :else 0))))))

(defn- guarded "Map file-system errors to REXX return codes." [f]
  (try (f)
    (catch esa390.dasd.Vsam$Feedback e {:rc ({12 9 8 3} (.-code e) 8)})
    (catch java.nio.channels.OverlappingFileLockException _ {:rc 7})
    (catch Exception e {:rc (or (:rc (ex-data e)) 8)})))

(def ^:dynamic *server* nil)

(defn- remote
  "Keep the application binding until CLOSE, never fall back to a local DD on failure."
  [state vars o app]
  (check *server* 8)
  (let [dd (o "FILENAME")
        app (s/upper-case app)
        previous (get @state [:app dd])
        _ (check (or (nil? previous) (= previous app)) 24)
        cursor (atom (if previous @state (dissoc @state dd)))
        result (*server* app cursor vars o)]
    (when (#{0 1 2} (:rc result))
      (reset! state (if (o "CLOSE") (dissoc @cursor [:app dd]) (assoc @cursor [:app dd] app))))
    result))

(defn- request
  "Initialize the progress counter even when opening or locating a record fails."
  [line vars]
  (let [o (parse line)]
    (when-let [id (o "PROCESSED")] (p/assign vars (s/upper-case id) 0))
    o))

(defn batch "Run against a DLBL already resolved by the job step." [files state vars line]
  (guarded (fn [] (let [o (request line vars) {:keys [volume name vsam]} (files (o "FILENAME"))]
                    (if-let [app (or (o "CICS_APPLID") (get @state [:app (o "FILENAME")]))]
                      (remote state vars o app)
                      (do (check (<= (count (o "FILENAME")) 7) 23)
                          (check (and volume vsam) 8)
                          (check (or (= "READ" (:op o)) (not= "SHR" (:status (files (o "FILENAME"))))) 12)
                          (perform volume name state vars o false)))))))

(defn private-pack "Recheck the current CMS user's private RW mapping." [db uid addr f]
  (let [u (get-in db [:users uid]) serial (get-in u [:cms-vsam addr])
        m (get-in u [:disks addr]) vol (get-in db [:volumes serial])]
    (check (and serial (:vsam vol) (= serial (:volume m)) (= [uid addr] (:source m)) (= "RW" (:mode m))) 8)
    (with-open [v (d/mount (:path vol))]
      (check (= serial (:serial (d/label v))) 8)
      (f v))))

(defn issue "Bind per-EXEC DLBLs and invoke the shared access method." [db uid state vars line]
  (guarded
    (fn []
      (if-let [[_ dd addr ds] (re-matches #"DLBL\s+([A-Z][A-Z0-9]{0,6})\s+([0-9A-F]{3})\s+(\S+)" line)]
        (private-pack db uid addr
          (fn [v] (projection v ds) (swap! state #(-> % (assoc [:file dd] [addr ds]) (dissoc dd))) {:rc 0}))
        (let [o (request line vars) [addr ds] (get @state [:file (o "FILENAME")])]
          (if-let [app (or (o "CICS_APPLID") (get @state [:app (o "FILENAME")]))]
            (remote state vars o app)
            (do (check (<= (count (o "FILENAME")) 7) 23)
                (private-pack db uid addr #(perform % ds state vars o true)))))))))

(defn keyed-scope
  "Bind EXEC VSAM to one resolver. DELETE always requires a full exact key."
  [resolve-dd]
  (esa390.dasd.Keyed.
    (reify java.util.function.Function
      (apply [_ request]
        (let [[dd op key data] request
              vars (atom (if data {"REC.1" data} {}))
              result (guarded
                       (fn []
                         (resolve-dd dd op
                           (fn [v name]
                             (let [[base [len off] alt] (projection v name)]
                               (check (pos? len) 25)
                               (when key (check (= len (count (bytes-of key))) 25))
                               (when data
                                 (check (<= (+ off len) (count (bytes-of data)) (:max base)) 8))
                               (perform v name (atom {}) vars
                                        (cond-> {:op op :exact true "STEM" "REC." "FILENAME" dd "CLOSE" true}
                                          key (assoc "STARTKEY" (str "X'" (.formatHex (java.util.HexFormat/of)
                                                                           (.getBytes ^String key "Cp037")) "'")))
                                        false))))))]
          (into-array String [(str (:rc result)) (get @vars "REC.1" "")]))))))

(defn job-scope
  "Allow access exclusively through mounted job definitions, honoring DISP=SHR."
  [files]
  (keyed-scope
    (fn [dd op f]
      (let [{:keys [volume name status]} (files dd)]
        (check (and volume name) 8)
        (check (or (= op "READ") (not= status "SHR")) 12)
        (f volume name)))))

(defn region-io
  "Stage changes on a private page copy. A CICS open never resets the cluster."
  [data ds state vars o]
  (guarded #(perform data ds state vars
                     (cond-> (assoc o :region true)
                       (o "OPEN_WRITE") (dissoc "OPEN_WRITE")
                       (o "OPEN_WRITE") (assoc "OPEN_UPDATE" true)
                       (= "DELETE" (:op o)) (assoc :exact true)) false)))
