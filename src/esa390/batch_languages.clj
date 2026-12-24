;; Batch language adapters. See RELEASE-0.77.0.md.
(ns esa390.batch-languages
  (:require [clojure.string :as s] [esa390.jcl :as jcl] [esa390.dasd :as d])
  (:import [esa390.fortran Fortran77 Fortran77$Devices] [esa390.cobol Cobol72 Cobol72$Devices]))


(defn ^{:static true :edit "2026-12-24"} required
  "Reject missing assignments before any file is opened."
  [v message] (or v (throw (ex-info message {}))))


(defn ^{:static true :edit "2026-12-24"} rows
  "Decode fixed CP037 records through the existing DD or DLBL binding."
  [file]
  (mapv #(s/trimr (String. ^bytes % "Cp037")) (jcl/input (required file "Missing input binding"))))


(defn ^{:static true :edit "2026-12-24"} source
  "Read all source cards for a named compiler input."
  [files id]
  (s/join "\n" (rows (required (files id) (str "Missing input " id)))))


(defn ^{:static true :edit "2026-12-24"} compile-cobol
  "Expand COPY through authorized source members and validate the resulting deck."
  [text lookup]
  (Cobol72/compile text (reify java.util.function.Function (apply [_ id] (lookup id)))))


(defn ^{:static true :edit "2026-12-24"} output!
  "Reject read-only bindings and oversized records before replacing the output."
  [dd text spool]
  (required (and dd (not (:vsam dd)) (not= "SHR" (:status dd))
                 (or (:volume dd) (:dummy dd) (:spool dd))) "Output binding required")
  (let [n (or (:lrecl dd) (when (:volume dd) (:lrecl (d/info (:volume dd) (:name dd)))) 80)
        records (if (empty? text) [] (s/split text #"\n" -1))
        result (jcl/output! dd (mapv #(d/encode % n) records))]
    (swap! spool into (:spool result))))


(defn ^{:static true :edit "2026-12-24"} batch
  "Create a fresh run unit. No host files or CP commands are available."
  [image files cancelled?]
  (let [out (atom []) in (atom (when (files "SYSIN") (rows (files "SYSIN"))))
        input #(let [v (first @in)] (swap! in next) v)
        emit #(do (required (and (not (cancelled?)) (< (count @out) 4000)) "Cancelled or output limit")
                  (swap! out conj %))
        rc (Cobol72/run (:deck image)
             (reify Cobol72$Devices
               (input [_] (input))
               (print [_ line] (emit line))
               (program [_ name] (get-in image [:programs name]))
               (resolve [_ assignment writing]
                 (let [id (s/replace-first assignment #"^DD:" "") dd (required (files id) (str "Missing assignment " id))]
                   (when writing
                     (required (and (not= "SHR" (:status dd)) (not (:vsam dd))
                                    (or (:volume dd) (:dummy dd) (:spool dd))) "Read-only assignment"))
                   id))
               (read [_ id] (source files id))
               (write [_ id text] (output! (files id) text out))))]
    {:rc rc :spool @out}))


(defn ^{:static true :edit "2026-12-24"} cobol-jobs
  "Keep compiler results private to a single MVS job. Use step names for CALL targets."
  [cancelled?]
  (let [state (atom {})
        build (fn [{:keys [files step]}]
                (let [deck (compile-cobol (source files "SYSIN") #(source files %))]
                  (swap! state #(-> % (assoc :deck deck) (assoc-in [:programs step] deck)))
                  {:rc 0 :spool [(str "COBOL OBJECT " step)]}))]
    {"COBOL" build "IGYCRCTL" build
     "COBRUN" (fn [{:keys [files]}]
                (required (:deck @state) "COBOL step required")
                (batch @state files cancelled?))}))


(defn ^{:static true :edit "2026-12-24"} fortran
  "Compile a fixed-form input member into a validated guest deck."
  [text] (Fortran77/compile text))


(defn ^{:static true :edit "2026-12-24"} link-fortran
  "Resolve program units and require a main program."
  [decks] (Fortran77/link (vec decks)))


(defn ^{:static true :edit "2026-12-24"} run-fortran
  "Map units 5 and 6 to SYSIN and spool, and named files to step bindings."
  [deck files cancelled?]
  (let [out (atom []) in (atom (when (files "SYSIN") (rows (files "SYSIN"))))
        binding-for (fn [id] (required (files (first (s/split (s/upper-case id) #"\s+"))) (str "Missing binding " id)))
        rc (Fortran77/run deck
             (reify Fortran77$Devices
               (input [_] (let [v (first @in)] (swap! in next) v))
               (print [_ line]
                 (required (and (not (cancelled?)) (< (count @out) 4000)) "Cancelled or output limit")
                 (swap! out conj line))
               (read [_ id] (let [dd (binding-for id)]
                              (when-not (or (:dummy dd) (:spool dd) (= "NEW" (:status dd)))
                                (s/join "\n" (rows dd)))))
               (write [_ id text] (output! (binding-for id) text out))))]
    {:rc rc :spool @out}))


(defn ^{:static true :edit "2026-12-24"} fortran-jobs
  "Accumulate FORTRAN units in job order and link before each GO step."
  [cancelled?]
  (let [units (atom [])]
    {"FORTVS" (fn [{:keys [files]}]
                (swap! units conj (fortran (source files "SYSIN")))
                {:rc 0 :spool ["FORTRAN OBJECT"]})
     "FORTRUN" (fn [{:keys [files]}]
                 (run-fortran (link-fortran @units) files cancelled?))}))
