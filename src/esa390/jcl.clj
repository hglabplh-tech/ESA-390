;; jcl.clj — File assignments and job steps.
;; MAINTENANCE.md
(ns esa390.jcl
  "Restricted MVS JCL and DOS/VSE Job Control. No shell or host path evaluation."
  (:refer-clojure :exclude [run! num])
  (:require [esa390.rexx.vsamio :as vio] [esa390.vsam :as vsam] [clojure.string :as s] [esa390.dasd :as d] [esa390.vse :as vse]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok msg data] (when-not ok (throw (ex-info msg {:input data}))))


(defn- ^{:static true :edit "2026-12-20"} num
  "Read a numerical JCL operand."
  [s] (Integer/parseInt s))


(defn- ^{:static true :edit "2026-12-20"} fields
  "Decomposes the parameters of the control card."
  [s] (s/split s #"," -1))


(defn- ^{:static true :edit "2026-12-20"} cards
  "Makes up the sequence of job cards."
  [source]
  (loop [[line & more] (s/split-lines source) out []]
    (cond
      (nil? line) out
      (or (s/blank? line) (s/starts-with? line "//*") (s/starts-with? line "*"))
      (recur more out)
      (re-matches #"(?i)//\s+EXEC\s+(IDCAMS|VMWRITE)(?:,SIZE=AUTO)?\s*" line)
      (let [[data tail] (split-with #(not= "/*" (s/trim %)) more)]
        (check (seq tail) "Missing /*" line)
        (recur (next tail) (conj out [(str "// EXEC " (s/upper-case (second (re-find #"(?i)EXEC\s+(\w+)" line)))) (vec data)])))
      ;; SQL/DS SYSIPT includes host-language cards. Preserve mixed case and columns.
      (re-matches #"(?i)//\s+EXEC\s+(?:PGM=)?ARIPRP[BCFP](?:,SIZE=AUTO)?,PARM='PREP=[A-Z0-9@$#]{1,8}'\s*" line)
      (let [[data tail] (split-with #(not= "/*" (s/trim %)) more)]
        (check (and (seq data) (seq tail)) "ARIPRP requires SYSIPT ending in /*" line)
        (recur (next tail) (conj out [(s/upper-case (s/trim line)) (vec data)])))
      ;; A linked VSE phase can consume in-stream SYSIN. Stop at a control
      ;; card so a later step's delimiter cannot swallow the next EXEC.
      (and (re-matches #"(?i)//\s+EXEC\s+(?:PGM=)?(?!LNKEDT\b)[A-Z0-9@$#]+(?:,SIZE=AUTO)?\s*" line)
           (seq more)
           (not (re-find #"^\s*(?://|/&)" (first more))))
      (let [[data tail] (split-with #(not (re-find #"^\s*(?://|/&|/\*\s*$)" %)) more)]
        (if (= "/*" (some-> (first tail) s/trim))
          (recur (next tail) (conj out [(s/upper-case (s/trim line)) (vec data)]))
          (recur more (conj out [(s/upper-case (s/trim line)) nil]))))
      (re-matches #"(?i)//\S+\s+DD\s+\*\s*" line)
      (let [[data tail] (split-with #(not= "/*" (s/trim %)) more)]
        (check (seq tail) "Missing /*" line)
        (recur (next tail) (conj out [(s/upper-case (s/trim line)) (vec data)])))
      (s/ends-with? (s/trimr line) ",")
      (do (check (re-matches #"//\s+.+" (or (first more) "")) "Missing continuation" line)
          (recur (cons (str (s/trimr line) (s/trim (subs (first more) 2))) (next more)) out))
      :else (recur more (conj out [(s/upper-case (s/trim line)) nil])))))


(defn- ^{:static true :edit "2026-12-20"} dd-spec
  "Analyses the file definition."
  [arg data]
  (cond
    data {:data data}
    (re-matches #"DSN=&&[A-Z0-9@$#]+(?:,DISP=\((?:NEW|OLD|MOD),(?:PASS|DELETE)\))?" arg)
    {:temporary (second (re-find #"DSN=(&&[A-Z0-9@$#]+)" arg))}
    (= arg "DUMMY") {:dummy true}
    (= arg "SYSOUT=*") {:spool true}
    :else
    (let [opts (reduce (fn [m item]
                         (let [[_ k v] (re-matches #"(DSN|DSNAME|VOL|VOLUME|DISP|UNIT|SPACE|DCB|RECFM|LRECL|BLKSIZE)=(.+)" item)]
                           (check (and k (not (contains? m k))) "Invalid DD keyword" item)
                           (assoc m k v))) {} (s/split arg #",(?=[A-Z]+=)(?![^()]*\))"))
          ds (or (opts "DSN") (opts "DSNAME"))
          [_ status normal failure] (re-matches #"\(?(NEW|OLD|SHR|MOD)(?:,(CATLG|KEEP|DELETE)(?:,(DELETE|KEEP))?)?\)?"
                                               (get opts "DISP" "NEW"))
          serial (or (opts "VOL") (opts "VOLUME"))
          space (get opts "SPACE" "(TRK,1)")
          [_ unit n] (re-matches #"\((TRK|CYL),\(?(\d+)(?:,0)?\)?\)" space)
          attrs (if-let [v (opts "DCB")]
                  (do (check (re-matches #"\((?:(?:LRECL=\d+|RECFM=FB?|BLKSIZE=\d+),?)+\)" v)
                             "Only fixed DCB supported" v)
                      (into {} (map #(s/split % #"=") (fields (subs v 1 (dec (count v))))))) {})]
      (check (and ds status unit (or (nil? serial) (re-matches #"SER=[A-Z0-9]{1,6}" serial))
                  (#{"FB" "F"} (get opts "RECFM" "FB"))) "Unsupported DD" arg)
      {:name ds :serial (when serial (subs serial 4)) :status status
       :normal normal :failure failure :tracks (Math/multiplyExact (int (num n)) (int (if (= unit "CYL") 15 1)))
       :lrecl (some-> (or (opts "LRECL") (attrs "LRECL")) num)})))


(defn- ^{:static true :edit "2026-12-20"} mvs
  "Processes the MVS card syntax."
  [rows]
  (let [[_ job] (re-matches #"//(\S+)\s+JOB(?:\s+.*)?" (ffirst rows))]
    (check job "Expected MVS JOB" (first rows))
    {:job job :system :mvs
     :steps (reduce (fn [steps [line data]]
                      (let [[_ id kind arg] (re-matches #"//(\S+)\s+(EXEC|DD)\s+(.+)" line)]
                        (case kind
                       "EXEC" (let [[_ pgm parm] (re-matches #"PGM=([A-Z0-9@$#]+)(?:,PARM='HOST\(([A-Z0-9]+)\)')?" arg)]
                                   (check (or (nil? parm) (= pgm "DSNHPC")) "HOST is for DSNHPC" line)
                                   (check pgm "Expected EXEC PGM" line)
                                   (conj steps (cond-> {:step id :pgm pgm :files {}} parm (assoc :host parm))))
                          "DD" (do (check (and (seq steps) (not (get-in (peek steps) [:files id])))
                                          "DD before EXEC or duplicate DD" line)
                                   (assoc-in steps [(dec (count steps)) :files id] (dd-spec arg data)))
                          (throw (ex-info "Unsupported MVS card" {:card line})))))
                    [] (rest rows))}))


(defn- ^{:static true :edit "2026-12-20"} dos
  "Processes the DOS/VSE card syntax."
  [rows]
  (let [[_ job] (re-matches #"//\s+JOB\s+([A-Z0-9@$#]{1,8})(?:[ ,].*)?" (ffirst rows))]
    (check job "Expected DOS/VSE JOB" (first rows))
    (loop [rows (next rows) units {} files {} pending nil steps []]
      (let [line (ffirst rows)]
        (cond
          (or (nil? line) (= line "/&"))
          (do (check (and (not pending) (empty? (next rows)) (empty? files)) "Incomplete VSE job" line)
              {:job job :system :vse :steps steps})
          :else
          (let [[_ kind arg] (re-matches #"//\s+(ASSGN|DLBL|EXTENT|EXEC)\s+(.+)" line)
                [id x t seqno start size :as parts] (fields (or arg ""))]
            (check (or (nil? pending) (= kind "EXTENT")) "Expected EXTENT after DLBL" line)
            (case kind
              "ASSGN" (do (check (and x (= 2 (count parts))) "Bad ASSGN" line)
                          (recur (next rows) (assoc units id (s/replace x #"^X'([0-9A-F]{3})'$" "$1")) files nil steps))
              "DLBL" (let [[_ dd ds org len] (re-matches #"([A-Z0-9@$#]{1,8}),'([^']+)'(?:,[0-9]*,(SD|VSAM))?(?:,LRECL=(\d+))?" arg)]
                       (check (and ds (not (files dd))) "Expected DLBL name,'file',,SD" line)
                       (if (= org "VSAM")
                         (recur (next rows) units (assoc files dd {:name ds :status "OLD" :vsam true}) nil steps)
                         (recur (next rows) units files [dd ds (when len (num len))] steps)))
              "EXTENT" (let [[dd ds len] pending
                             volume (if (s/blank? x) (units id) x)
                             full (= 6 (count parts))]
                         (check (and pending volume (or (<= (count parts) 2)
                                                        (and full (#{"1" ""} t) (#{"0" ""} seqno))))
                                "Expected sequential extent" line)
                         (recur (next rows) units
                                (assoc files dd (cond-> {:name ds :serial volume :unit id :device (units id)
                                                        :status (if full "VSE" "OLD")}
                                                 len (assoc :lrecl len)
                                                 full (assoc :track (num start) :tracks (num size))))
                                nil steps))
              "EXEC" (if-let [[_ tool member] (re-matches #"(?:PGM=)?(ARIPRP[BCFP])(?:,SIZE=AUTO)?,PARM='PREP=([A-Z0-9@$#]{1,8})'" arg)]
                       (do (check (and (empty? steps) (empty? files) (seq (second (first rows))))
                                  "ARIPRP must start the job with SYSIPT" line)
                           (recur (next rows) units {} nil
                                  [{:step "STEP1" :pgm tool :compile member :sysipt (second (first rows))}]))
                       (if-let [[_ tool member parms] (re-matches #"(REXX|REXXC|RXRUN)=([A-Z0-9@$#]{1,8})(?:,PARM='([^']*)')?" arg)]
                       (recur (next rows) units {} nil
                              (conj steps {:step (str "STEP" (inc (count steps))) :pgm tool
                                           :member member :parms parms :files files}))
                       (if-let [[_ target] (re-matches #"LNKEDT(?:,PHASE=([A-Z0-9@$#]{1,8}))?" arg)]
                       (do (check (empty? files) "Unexpected file bindings on LNKEDT" line)
                           (recur (next rows) units {} nil
                                  (conj steps {:step (str "STEP" (inc (count steps))) :pgm "LNKEDT"
                                               :link true :phase target})))
                       (if-let [[_ language name phase cics] (re-matches #"(DSNHPC|PREP|DFHEDP1\$|DFHECP1\$|DFHEPP1\$|ASSEMBLY|CC|PLI|FORTVS|COBOL|CICSPLI|CICSF77|CICSCBL|CICS),SOURCE=([A-Z0-9@$#]{1,8})(?:,PHASE=([A-Z0-9@$#]{1,8})(,CICS)?)?" arg)]
                       (do (check (or (= language "ASSEMBLY") (and (nil? phase) (nil? cics))) "Use CC followed by LNKEDT" line)
                           (check (empty? files) "Unexpected file bindings on compile step" line)
                           (recur (next rows) units {} nil
                                  (conj steps {:step (str "STEP" (inc (count steps))) :pgm language
                                               :compile name :phase phase :cics (boolean cics)})))
                       (let [[_ pgm] (re-matches #"(?:PGM=)?([A-Z0-9@$#]+)(?:,SIZE=AUTO)?" arg)]
                       (check pgm "Bad EXEC" line)
                       (recur (next rows) units {} nil
                              (conj steps {:step (str "STEP" (inc (count steps))) :pgm pgm :files (if-let [data (second (first rows))] (do (check (not (files "SYSIN")) "Duplicate SYSIN binding" line) (assoc files "SYSIN" {:data data})) files)})))))))
              (throw (ex-info "Unsupported VSE card" {:card line})))))))))


(defn ^{:static true :edit "2026-12-20"} parse
  "Select the JCL syntax and create the execution plan."
  [system source]
  (let [rows (cards source)
        job (case system :mvs (mvs rows) :vse (dos rows))]
    (check (seq (:steps job)) "Job has no EXEC" source)
    (when (some :temporary (mapcat (comp vals :files) (:steps job)))
      (check (#{"DSNHPC" "DFHEDP1$" "DFHECP1$" "DFHEPP1$" "CICSF77"} (get-in job [:steps 0 :pgm])) "Temporary DD requires a preparation job" source))
    job))


(defn- ^{:static true :edit "2026-12-20"} bind-file
  "Linkes logical filenames and data carriers."
  [env spec]
  (if-not (:name spec) spec
    (let [{:keys [serial name status tracks lrecl track device]} spec
          vols (:volumes env)
          matches (when (and (nil? serial) (#{"OLD" "SHR" "MOD"} status))
                    (for [[id vol] vols
                          :when (and (= (:system env) (:system (d/label vol)))
                                     (some #(= name (:name %)) (d/directory vol)))] id))
          _ (check (<= (count matches) 1) "Ambiguous dataset, specify VOL=SER" name)
          wanted (or serial (first matches) (:default-volume env) (when (= 1 (count vols)) (ffirst vols)))
          v (get vols (get (:devices env) wanted wanted))
          _ (check (and v (= (:system env) (:system (d/label v)))) "Wrong or missing volume" wanted)
          _ (when (and device (not= "DISK" device))
              (check (= (get (:devices env) device device) (:serial (d/label v))) "ASSGN mismatch" device))
          existing (some #(when (= name (:name %)) %) (d/directory v))
          new? (or (= status "NEW") (and (not existing) (#{"MOD" "VSE"} status)))]
      (when (:vsam spec) (check (some #(= name (:name %)) (vsam/listcat v)) "Expected VSAM cluster" name))
      (when (and existing (some #(= name (:name %)) (vsam/listcat v)))
        (check (not= "DELETE" (:normal spec)) "Use IDCAMS DELETE for VSAM" name))
      (when (= status "VSE") (check (pos? track) "VSE track must be positive" track))
      (when-not new?
        (check (and existing (or (nil? lrecl) (= lrecl (:lrecl existing)))
                    (or (nil? track) (= [track tracks] ((juxt :track :tracks) existing))))
               "Missing dataset or extent/DCB mismatch" spec))
      (when new? (d/create! v name {:track (or track -1) :tracks tracks :lrecl (or lrecl 80)}))
      (assoc spec :volume v :created? new?))))


(defn ^{:static true :edit "2026-12-20"} input
  "Read the assigned input sets."
  [{:keys [volume name data dummy]}]
  (cond dummy [] data (mapv #(d/encode % 80) data) volume (do (check (not-any? #(= name (:name %)) (vsam/listcat volume)) "Use VSAM for input" name)
                         (d/records volume name))
        :else (throw (ex-info "Missing input DD" {}))))


(defn ^{:static true :edit "2026-12-20"} output!
  "Write the records to the output target."
  [{:keys [volume name spool dummy status]} rows]
  (cond dummy {} spool {:spool (mapv #(String. ^bytes % "Cp037") rows)}
        volume (do (check (not-any? #(= name (:name %)) (vsam/listcat volume)) "Use VSAM for output" name)
                   (d/store! volume name rows (= status "MOD")) {:written (count rows)})
        :else (throw (ex-info "Missing output DD" {}))))


(defn- ^{:static true :edit "2026-12-20"} copy!
  "Applies the input sets to the output file."
  [{:keys [files]}]
  (let [src (or (files "SYSUT1") (files "INFILE"))
        dst (or (files "SYSUT2") (files "OUTFILE"))]
    (check (or (nil? (files "SYSIN")) (:dummy (files "SYSIN"))) "Control cards unsupported" "SYSIN")
    (output! dst (input src))))


(def ^{:static true :edit "2026-12-20"} programs
  "Defines programs for file assignments and job steps."
   {"IEFBR14" (constantly {}) "IEBGENER" copy!
               "VMCOPY" copy! "VMALLOC" (constantly {})
               "VMPRINT" #(output! {:spool true} (input (get-in % [:files "INFILE"])))})


(defn ^{:static true :edit "2026-12-20"} step!
  "Performs a single job step."
  [env {:keys [pgm step files] :as spec}]
  (let [run (or (when (= pgm "IDCAMS") (partial vsam/idcams env)) (get-in env [:programs pgm]) (programs pgm))
        bound (atom {})]
    (check run "Unknown program" pgm)
    (let [result (try
                   (doseq [[k f] files] (swap! bound assoc k (bind-file env f)))
                   (let [r (with-open [scope (vio/job-scope @bound)] (run (assoc spec :files @bound :system (:system env))))]
                     (check (map? r) "Program must return a result map" pgm)
                     (merge {:step step :pgm pgm :rc 0} r))
                   (catch Exception x
                     (doseq [{:keys [created? volume name failure]} (vals @bound)
                             :when (and created? (not= failure "KEEP"))]
                       (d/delete! volume name))
                     (throw (ex-info "JCL step failed" {:step step :pgm pgm} x))))]
      (doseq [{:keys [normal volume name]} (vals @bound) :when (= normal "DELETE")]
        (d/delete! volume name))
      result)))


(defn ^{:static true :edit "2026-12-20"} run!
  "Binds the file assignments and performs the job steps in order."
  [env source]
  (let [job (parse (:system env) source)]
    (doseq [[id v] (:volumes env)] (check (= id (:serial (d/label v))) "Serial mismatch" id))
    (assoc job :results (mapv #(step! env %) (:steps job)))))


(defn ^{:static true :edit "2026-12-20"} vse-program
  "Determines the VSE program to be called."
  [program opts]
  (fn [{:keys [system files]}]
    (check (= system :vse) "Requires DOS/VSE" system)
    (let [cpu (vse/run program files opts)]
      {:cpu cpu :rc (bit-and 4095 (nth (:gpr cpu) 15))})))
