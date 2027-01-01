;; batch.clj — Run JCL jobs and return their output.
;; MAINTENANCE.md
(ns esa390.vse.batch
  "One synchronous partition per installed service. No CMS or CP SVCs in its guest."
  (:require [cics.preparation :as prep] [esa390.vse.rexx :as vrx] [esa390.pli :as pli] [cics.languages :as lang] [esa390.batch-languages :as bl] [cics.cguest :as cg] [esa390.c90 :as c90] [cics.compiler :as compiler] [esa390.vse.supervisor :as sup :refer [check]]
            [esa390.dasd :as d] [esa390.vsam :as vs] [esa390.jcl :as jcl]
            [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-20"} write-cards
  "Encode each SYSIN card at the OUTFILE record length and write the sequential dataset."
  [{:keys [files]}]
  (let [{:keys [volume name vsam]} (files "OUTFILE")
        rows (:data (files "SYSIN"))]
    (check (and volume (not vsam) (some? rows)) "VMWRITE requires sequential OUTFILE and SYSIN")
    (jcl/output! (files "OUTFILE") (mapv #(d/encode % (:lrecl (d/info volume name))) rows))))


(defn- ^{:static true :edit "2026-12-20"} list-cluster
  "Creates the catalogue extract."
  [{:keys [files]}]
  (let [{:keys [volume name vsam]} (files "INFILE")]
    (check vsam "VSLIST needs VSAM INFILE")
    (with-open [h (vs/open volume name)] {:spool (mapv #(s/trimr (vs/text %)) (vs/scan h))})))


(defn ^{:static true :edit "2026-12-20"} route
  "Redirects the output to the reader or the CMS destination file."
  [source]
  ;; RETURN is accepted immediately after JOB so it cannot be confused with SYSIN.
  (let [[head & more] (s/split-lines source)
        [_ ds fnm ft mode] (re-matches #"(?i)//\s+RETURN\s+(?:FILE\s+'([^']+)'\s+)?CMS\s+([A-Z0-9@$#]{1,8})\s+([A-Z0-9@$#]{1,8})\s+([A-Z])\s*" (or (first more) ""))]
    (if fnm {:source (s/join "\n" (cons head (next more))) :target (s/upper-case (str fnm " " ft " " mode))
             :dataset (some-> ds s/upper-case)}
      {:source source})))


(defn- ^{:static true :edit "2026-12-20"} explain
  "Formats the job diagnosis."
  [ex]
  (s/join " / " (for [e (take-while some? (iterate ex-cause ex))]
                  (str (or (some-> (ex-data e) :step (str " ")) "") (.getMessage e)))))


(defn- ^{:static true :edit "2026-12-22"} mount-packs
  "Open extra packs in deterministic device order and close all mounts even after step failures."
  [pairs volumes f]
  (if-let [[_ {:keys [path serial]}] (first pairs)]
    (with-open [v (d/mount path)]
      (check (= [:vse serial] ((juxt :system :serial) (d/label v))) "Wrong DOS VSAM volume")
      (mount-packs (next pairs) (assoc volumes serial v) f))
    (f volumes)))


(defn ^{:static true :edit "2026-12-20"} execute
  "Processes the job with its file bindings and steps."
  [spec path source read-phase]
  (let [{:keys [source target dataset]} (route source)
        {:keys [address serial]} (:vse spec)
        log (atom [])]
    (try
      (with-open [v (d/mount path)]
        (check (= [:vse serial] ((juxt :system :serial) (d/label v))) "Wrong VSE volume")
        (mount-packs (seq (:vsam-mounts spec)) {serial v}
          (fn [volumes]
            (let [{:keys [job steps]} (jcl/parse :vse source)
              _ (swap! log conj (str "JOB " job " VOLUME " serial))
              builtin {"VMWRITE" write-cards "VSLIST" list-cluster}
              library (atom (or (:phases spec) {}))
              first-deck (atom nil)
              decks (atom {}) language (atom nil)
              objects (atom [])
              members (atom (:c-library spec {}))
              scripts (atom {})
              env {:system :vse :programs builtin :volumes volumes :default-volume serial
                   :devices (merge {address serial "DISK" serial} (into {} (map (fn [[addr x]] [addr (:serial x)]) (:vsam-mounts spec))))}
              published (atom nil)
              pipeline (prep/driver steps (:storage spec) read-phase (get-in spec [:cics :owner]) #(reset! published %))
              perform (fn [{:keys [compile phase pgm cics link] :as step}]
                        (cond
                          pipeline (pipeline step)
                          (and (#{"REXXC" "RXRUN" "REXX"} pgm) (:member step))
                          (let [id (:member step) storage (:storage spec) uid (:submitter spec)
                                text (when-not (= pgm "RXRUN") (read-phase id "EXEC"))
                                key [id "RXIMAGE"]]
                            (case pgm
                              "REXXC"
                              (do (check (empty? (:files step)) "No DLBL on REXXC")
                                  (swap! members assoc key (vrx/compile-member text (fn [_ n] (read-phase n "EXEC")) storage))
                                  {:pgm pgm :rc 0 :spool [(str "LINKED " id)]})
                              "RXRUN"
                              (let [image (check (@members key) "Missing compiled REXX member")
                                    run #(vrx/run-image image (:parms step) uid (:files %) storage)]
                                (jcl/step! (assoc-in env [:programs pgm] run) step))
                              (let [run #(vrx/run text (:parms step) uid (:files %))
                                    r (jcl/step! (assoc-in env [:programs pgm] run) step)]
                                (when (and (zero? (:rc r)) (not (contains? @members [id "EXEC"])))
                                  (swap! members assoc [id "EXEC"] text))
                                r)))

                          (#{"COBOL" "FORTVS"} pgm)
                          (let [deck (if (= "FORTVS" pgm) (bl/fortran (read-phase compile "FORTRAN"))
                                         (bl/compile-cobol (read-phase compile "COBOL") #(read-phase % "COPY")))]
                            (check (= pgm (or @language pgm)) "Mixed link unsupported")
                            (reset! language pgm)
                            (check (empty? @objects) "Finish assembler link first")
                            (compare-and-set! first-deck nil compile)
                            (swap! decks assoc compile deck)
                            {:pgm pgm :rc 0 :spool [(str pgm " OBJECT " compile)]})

                          (and link (seq @decks))
                          (let [entry @first-deck target (or phase entry)]
                            (check (and (empty? @objects) (not (builtin target)) (not (jcl/programs target))
                                        (not (#{"IDCAMS" "ASSEMBLY" "CC" "PLI" "FORTVS" "CICSPLI" "CICSF77" "CICSCBL" "COBOL" "CICS" "LNKEDT"} target))
                                        (not (get-in spec [:cics :programs target]))
                                        (not (some #{target} (vals (get-in spec [:cics :transactions])))))
                                   "Invalid language link target")
                            (swap! library assoc target
                                   (if (= "FORTVS" @language)
                                     {:kind :fortran :deck (bl/link-fortran (vals @decks))}
                                     {:kind :cobol :deck (@decks entry) :programs @decks}))
                            (reset! language nil)
                            (reset! first-deck nil) (reset! decks {})
                            {:pgm pgm :rc 0 :spool [(str "INSTALLED " target)]})

                          (= "CICSPLI" pgm)
                          (do (check (get-in spec [:cics :owner]) "Install CICS first")
                              (assoc (lang/execute-pli (read-phase compile "PLI")) :pgm pgm))
                          (= "CICSF77" pgm)
                          (do (check (get-in spec [:cics :owner]) "Install CICS first")
                              (assoc (lang/execute-fortran (read-phase compile "FORTRAN")) :pgm pgm))
                          (= "CICSCBL" pgm)
                          (do (check (get-in spec [:cics :owner]) "Install CICS first")
                              (assoc (lang/execute (read-phase compile "COBOL")) :pgm pgm))
                          (= "CICS" pgm)
                          (do (check (get-in spec [:cics :owner]) "Install CICS on this DOS/VSE guest first")
                              (check compile "Use EXEC CICS,SOURCE=member")
                              (assoc (cg/execute (read-phase compile "C") (:storage spec)) :pgm pgm))
                          (= "PLI" pgm)
                          (let [source (read-phase compile "PLI")
                                listing (pli/compile-source source :vse)]
                            (swap! members assoc [compile "PLI"] source [compile "ASSEMBLE"] listing)
                            (swap! objects conj [compile (sup/object-deck compile listing)])
                            {:pgm pgm :rc 0 :spool [(str "PLI OBJECT " compile)]})

                          (= "CC" pgm)
                          (let [source (read-phase compile "C")
                                listing (c90/compile-source source false :vse)
                                dependencies (concat (map second (re-seq #"DC CL8'REXX'\n +DC CL8'([A-Z0-9@$#]+)'" listing))
                                                     (map second (re-seq #"\brexx(?:_stem)?\s*\(\s*\"([A-Z0-9@$#]{1,8})\"" source)))]
                            (doseq [id (distinct dependencies)]
                              (let [exec (read-phase id "EXEC")]
                                (swap! members assoc [id "EXEC"] exec)
                                (swap! scripts assoc id exec)))
                            (swap! members assoc [compile "C"] source [compile "ASSEMBLE"] listing)
                            (swap! objects conj [compile (sup/object-deck compile listing)])
                            {:pgm pgm :rc 0 :spool [(str "C OBJECT " compile)]})

                          (and compile (nil? phase))
                          (do
                            (swap! objects conj [compile (sup/object-deck compile (read-phase compile))])
                            {:pgm pgm :rc 0 :spool [(str "OBJECT " compile)]})

                          (or compile link)
                          (let [phase (or phase (ffirst @objects))]
                            (check phase "LNKEDT requires object decks")
                            (check (not (or (builtin phase) (jcl/programs phase)
                                            (#{"IDCAMS" "ASSEMBLY" "LNKEDT" "CC" "PLI" "FORTVS" "CICSPLI" "CICSF77" "CICSCBL" "COBOL"} phase))) "Reserved phase name")
                            (check (not (get-in spec [:cics :programs phase])) "Name belongs to a CICS C program")
                            (when-not cics
                              (check (not (some #{phase} (vals (get-in spec [:cics :transactions]))))
                                     "Phase is bound to a CICS transaction"))
                            (swap! library assoc phase
                                   (if cics
                                     (compiler/application (check (get-in spec [:cics :owner]) "Install CICS first")
                                                           phase (read-phase compile) read-phase)
                                     {:kind :batch :c-execs (if link @scripts {})
                                      :image (sup/link-edit
                                               (if link (mapv second @objects)
                                                 [(sup/object-deck compile (read-phase compile))])
                                               (:storage spec))}))
                            (when link (reset! objects []) (reset! scripts {}))
                            {:pgm pgm :rc 0 :spool (cond-> [] (and compile (not cics)) (conj "LNKEDT RC=0")
                                                           true (conj (str "INSTALLED " phase)))})

                          :else
                          (let [built? (or (jcl/programs pgm) (builtin pgm) (= "IDCAMS" pgm))
                                installed (@library pgm)]
                            (check (and (not (@decks pgm)) (not-any? #(= pgm (first %)) @objects)) "Run LNKEDT before EXEC")
                            (check (not= :cics (:kind installed)) "Use CICS to start a CICS phase")
                            (jcl/step! (if built? env
                                         (assoc-in env [:programs pgm]
                                                   (case (:kind installed)
                                                     :fortran (fn [{:keys [files]}] (bl/run-fortran (:deck installed) files (constantly false)))
                                                     :cobol
                                                     (fn [{:keys [files]}] (bl/batch installed files (constantly false)))
                                                     (sup/phase (or (:image installed) (read-phase pgm)) (:storage spec) (:c-execs installed)))))
                                       step))))
              rc (reduce (fn [highest step]
                           (let [{:keys [rc pgm spool written]} (with-open [scope (esa390.sql.Sql/enter (when (esa390.sql.Sql/active) (.user (esa390.sql.Sql/current))))] (perform step))]
                             (swap! log conj (str (:step step) " " pgm " RC=" rc (when written (str " RECORDS=" written))))
                             (swap! log into (map s/trimr spool))
                             (if (>= rc 8) (reduced rc) (max highest rc)))) 0 steps)
              data (when (and dataset (zero? rc))
                     (check (not-any? #(= dataset (:name %)) (vs/listcat v)) "Use VSLIST for VSAM")
                     (d/lines v dataset))]
          {:job job :rc rc :published (when (zero? rc) @published) :c-library (when (zero? rc) @members) :library (when (zero? rc) @library) :target target :lines (or data (conj @log (str "EOJ " job " RC=" rc)))}))))
      (catch Exception e {:rc 16 :lines (conj @log (str "VSE ERROR " (explain e)) "EOJ RC=16")}))))
