(ns esa390.vse.rexx
  "Run a REXX member within a single DOS/VSE step."
  (:require [esa390.rexx.compiler :as rcx] [esa390.vse.supervisor :as sup] [esa390.vse :as base] [esa390.mvs.storage :as space] [esa390.cms.script :as script] [esa390.rexx.runtime :as rx]
            [esa390.rexx.files :as rf] [esa390.rexx.vsamio :as vio]
            [clojure.string :as s] [esa390.dasd :as d] [esa390.vsam :as vs]))

(defn- sequential
  "Translate sequential DLBLs into the common EXECIO callbacks."
  [files ctx line]
  (let [[_ n op dd tail] (re-matches #"(?i)EXECIO\s+(\*|\d+)\s+(DISKR|DISKW)\s+(\w+)(.*)" line)
        {:keys [volume name vsam]} (files (s/upper-case (or dd "")))]
    (if (or (not volume) vsam (some #(= name (:name %)) (vs/listcat volume))) 8
      (let [rows (d/lines volume name)]
        (rf/execio (assoc ctx :empty-records? (empty? rows)
                     :read-file (fn [_] (when (seq rows) (s/join "\n" rows)))
                     :write-file (fn [_ text] (d/write-lines! volume name (s/split text #"\n" -1))))
                   (str "EXECIO " n " " op " " dd " DATA A" tail))))))

(defn run
  "Isolate REXX variables and positions. Preserve SAY output and the program RC."
  [source args uid files]
  (let [positions (atom {})
        route (fn [_ line _] (case (s/upper-case line)
                               "USERID" {:rc 0 :lines [uid]}
                               "LISTIO" {:rc 0 :lines (vec (sort (keys files)))}
                               {:rc -3 :error (str "Unknown VSE command " line)}))]
    (binding [rx/*io* {:initial-env "VSE" :userid uid :source-id "VSE EXEC"
                       :route-command route :execio #(sequential files %1 %2)
                       :vsam-command #(vio/batch files positions %2 %1)}]
      (let [r (script/execute :rexx source (if args [args] []) #(route "VSE" % nil))]
        {:rc (:rc r) :spool (:output r)}))))

(defn compile-member
  "Expand includes and link the assembler wrapper into a VSE guest image."
  [text lookup storage]
  (sup/assemble (rcx/assembly (rcx/expand text lookup)) storage))

(defn run-image
  "Execute the loaded wrapper. SVC 239 receives the guest address and byte count."
  [{:keys [binary? entry bytes locations instructions mnemonics] :as image} args uid files storage]
  (let [out (atom []) result (atom nil)
        handler (rcx/service (fn [text]
                               (let [r (run text args uid files)]
                                 (reset! result r)
                                 (assoc r :output (:spool r)))) out)
        ir (mapv (fn [i m] (if m (with-meta i {:mnemonic m}) i)) instructions mnemonics)]
    (base/run (if binary? image ir) files
              {:max-steps 100000 :services {239 handler}
               :cpu {:output [] :pc (if binary? entry (.indexOf locations entry))
                     :memory (space/load-image storage bytes)
                     :program-locations (conj locations (count bytes))}})
    (sup/check @result "REXX wrapper did not invoke SVC 239")))
