(ns cics.preparation
  "Job-private SQL, CICS, compiler and link-edit artifacts."
  (:require [cics.control :as control] [cics.loadlib :as lib] [cics.cguest :as cg] [cics.languages :as lang] [clojure.string :as s]
            [esa390.cdevices :as cd] [cics.tables :refer [check]])
  (:import [esa390.sql Embedded] [esa390.c GuestC Heap] [esa390.pli Pli]
           [esa390.cobol Cobol72 Cobol72$Devices] [esa390.fortran Fortran77 Fortran77$Devices]))

(def ^:private hosts {"C" :c "IBMCOB" :cb "COBOL" :cb "PLI" :pl "FORTRAN" :ft "FORT" :ft})
(def ^:private tools
  {:c  ["DFHEDP1$" #{"CC" "CCNDRVR"} "C" cg/preprocess]
   :cb ["DFHECP1$" #{"COBOL" "IGYCRCTL"} "COBOL" lang/preprocess]
   :pl ["DFHEPP1$" #{"PLI" "IBMZPLI"} "PLI" lang/preprocess-pli]
   :ft ["CICSF77" #{"FORTVS" "IEYFORT"} "FORTRAN" lang/preprocess-fortran]})

(defn- fortran-sql
  "Translate logical SQL cards and restore column six continuations."
  [text statements]
  (s/join "\n"
    (for [card (rest (s/split-lines (Fortran77/cards text))) :when (seq card)
          :let [[_ label code] (s/split card #":" 3)
                sql (second (re-matches #"(?i)\s*EXEC\s+SQL\s+(.+)" code))
                line (if sql (do (.add statements sql)
                                 (if (= "INCLUDE SQLCA" (s/upper-case sql))
                                   "INTEGER SQLCODE" (str "SQLCALL " sql))) code)]]
      (str (format "%5s " label)
           (s/join "\n     +" (map #(apply str %) (partition-all 66 line)))))))

(defn- precompile
  "Produce host text and an ordered SQL request list before CICS translation."
  [language text]
  (let [queries (java.util.ArrayList.)
        source (case language
                 :ft (fortran-sql text queries)
                 :cb (Embedded/translate (s/join "\n" (map s/triml (s/split-lines (Cobol72/normalize text)))) "COBOL" queries)
                 (Embedded/translate text (get-in tools [language 2]) queries))]
    (check (seq queries) "DSNHPC found no SQL")
    {:source source :dbrm (vec queries)}))

(defn- compile-object
  "Compile once and capture the resulting guest object or validated TEXT deck."
  [language source sites storage]
  (let [invoke #(lang/invoke sites %1 %2 %3 %4)]
    (case language
      :c (let [program (GuestC. source)]
           (fn [emit service] (.run program (Heap. 4096 storage) (cd/device {:emit emit :cics service}))))
      :pl (let [program (Pli. source)]
            (fn [emit service] (.run program (cd/device {:emit emit :cics service})
                                   (reify java.util.function.BooleanSupplier (getAsBoolean [_] false)) storage)))
      :cb (let [deck (Cobol72/compile source)]
            (fn [emit service]
              (Cobol72/run deck (reify Cobol72$Devices
                (input [_] nil) (print [_ line] (emit line))
                (cics [_ i g p] (invoke service i g p))))))
      :ft (let [deck (Fortran77/compile source)]
            (fn [emit service]
              (Fortran77/run deck (reify Fortran77$Devices
                (input [_] nil) (read [_ _] nil)
                (write [_ _ _] (throw (ex-info "No assigned file" {})))
                (print [_ line] (emit line)) (cics [_ i g p] (invoke service i g p)))))))))

(defn- wire
  "Validate job-local producer and consumer DD names before executing any code."
  [out dd in input]
  (let [id (get-in out [:files dd :temporary])]
    (check (and id (= id (get-in in [:files input :temporary])))
           (str "Missing or mismatched " dd " -> " input))))

(defn driver
  "Build a single-use step handler. Ordinary jobs retain their existing processors."
  [steps storage read-member installed? & [publish!]]
  (let [start (:pgm (first steps))
        ari (when read-member ({"ARIPRPB" :c "ARIPRPC" :cb "ARIPRPP" :pl "ARIPRPF" :ft} start))
        sql? (or ari (= start "DSNHPC") (and read-member (= start "PREP")))
        translator? (set (map first (vals tools)))]
   (when (or sql? (and (translator? start)
                       (or (not= "CICSF77" start)
                           (#{"FORTVS" "IEYFORT"} (:pgm (second steps))))))

    (let [vse? (boolean read-member) pc (first steps)
          tail (if sql? (next steps) steps)
          tx? (translator? (:pgm (first tail)))
          [tr cc lk & remaining] (if tx? tail (cons nil tail))
          bind? (= "IKJEFT01" (:pgm (first remaining)))
          go (if bind? (second remaining) (first remaining))
          save? (= "CICSLIB" (:pgm go))
          language (or ari (if (or vse? (not sql?)) (some (fn [[k [_ names]]] (when (names (:pgm cc)) k)) tools)
                       (hosts (:host pc))))
          [translator compilers ft translate] (tools language)
          module (if vse? (:phase lk) (get-in lk [:files "SYSLMOD" :temporary]))
          name (if vse? module (some-> module (subs 2)))
          package (when bind?
                    (re-matches #"BIND PACKAGE\(([A-Z0-9@$#]+)\) MEMBER\(([A-Z0-9@$#]+)\)"
                                (s/upper-case (s/trim (s/join " " (get-in (first remaining) [:files "SYSTSIN" :data]))))))
          artifacts (atom {}) index (atom 0)]
      (when save?
        (check (and tx? publish! (or vse? (not sql?) bind?)
                    (or (not ari) (= name (:compile pc)))) "CICSLIB requires installed CICS, a matching phase and SQL binding"))
      (check (or sql? (not bind?)) "BIND requires SQL")
      (check (and language (compilers (:pgm cc))) "DSNHPC HOST and compiler must agree")
      (check (or (not tx?) (and installed? (= translator (:pgm tr)))) "Wrong translator or CICS unavailable")
      (check (and (= (count remaining) (if bind? 2 1))
                  (if vse? (and (:compile pc) (:link lk) module (or save? (= module (:pgm go))) (not bind?))
                    (and (#{"IEWL" "HEWL"} (:pgm lk)) module (or save? (= "GO" (:pgm go)) (= module (str "&&" (:pgm go)))))))
             "Expected compiler, link-edit, optional BIND and execution")
      (if vse?
        (check (every? #(empty? (:files %)) steps) "Preparation job uses SOURCE and job-local work files")
        (do
          (check (and (seq (get-in pc [:files "SYSIN" :data]))
                      (or (not sql?) (get-in pc [:files "DBRMLIB" :temporary]))) "SYSIN and SQL DBRMLIB required")
          (let [outputs (keep identity [(get-in pc [:files "SYSCIN" :temporary])
                                        (get-in pc [:files "DBRMLIB" :temporary])
                                        (get-in tr [:files "SYSPUNCH" :temporary])
                                        (get-in cc [:files "SYSLIN" :temporary]) module])]
            (check (apply distinct? outputs) "Duplicate work file"))
          (when sql? (wire pc "SYSCIN" (or tr cc) "SYSIN"))
          (when tx? (wire tr "SYSPUNCH" cc "SYSIN"))
          (wire cc "SYSLIN" lk "SYSLIN")
          (when-not save? (wire lk "SYSLMOD" go "STEPLIB"))
          (when bind?
            (wire pc "DBRMLIB" (first remaining) "DBRMLIB")
            (check (and package (or (= "GO" (:pgm go)) (= (last package) (if save? name (:pgm go)))))
                   "Expected BIND PACKAGE(collection) MEMBER(program)"))))
      (fn [{:keys [step pgm files] :as current}]
        (check (= current (get steps @index)) "Out-of-order preparation step")
        (swap! index inc)
        (let [{:keys [source sites object image dbrm]} @artifacts
              log (fn [msg] {:rc 0 :pgm pgm :step step :spool [(str step " " pgm " " msg)]})]
          (cond
            (and sql? (= pc current))
            (let [raw (if vse? (if ari (s/join "\n" (:sysipt pc)) (read-member (:compile pc) ft))
                                                (s/join "\n" (get-in files ["SYSIN" :data])))
                  data (precompile language raw)]
              (reset! artifacts (assoc data :raw raw))
              (log (str "SYSCIN READY, DBRM ENTRIES " (count (:dbrm data)))))
            (= tr current)
            (let [input (or source (if vse? (read-member (:compile tr) ft)
                                                      (s/join "\n" (get-in files ["SYSIN" :data]))))
                  translated (translate
                               (if save?
                                 ;; The persistent instruction holds the successor. End the host task here.
                                 (s/replace (control/host-source language input) #"(?im)^(\s*EXEC CICS RETURN) TRANSID\(['\"][A-Z0-9]{4}['\"]\)(?: IMMEDIATE)?(?=;| END-EXEC\.|\s*$)" "$1")
                                 input))]
              (check (not= (:source translated) input) "No EXEC CICS sites")
              (swap! artifacts merge translated (when-not sql? {:raw input}))
              (log (str "SYSPUNCH READY, CICS SITES " (count (:sites translated)))))
            (= cc current)
            (do (swap! artifacts assoc :object (compile-object language source sites storage))
                (log "SYSLIN READY"))
            (= lk current)
            (do (swap! artifacts assoc :entry object :image (when tx? (cg/image sites "JCTX")))
                (log (str "LINKED " module)))
            (and bind? (= (first remaining) current))
            (do (check (seq dbrm) "Missing DBRM")
                (swap! artifacts assoc :package {:name (vec (rest package)) :requests dbrm})
                (log "LOCAL PACKAGE REGISTERED"))
            save?
            (do (check (:entry @artifacts) "Missing linked object")
                (publish! (lib/link language (:raw @artifacts) dbrm (or (second package) "VSE") name))
                (log (str "STORED " name)))
            :else
            (let [entry (:entry @artifacts) out (atom [])
                  _ (check (and entry (or (not bind?) (= dbrm (get-in @artifacts [:package :requests])))) "Unbound module")
                  result (if tx? (cg/execute-sites sites "JCTX" entry image)
                             (let [rc (entry #(swap! out conj %) nil)] {:rc rc :spool @out}))]
              (assoc result :pgm pgm :step step)))))))))
