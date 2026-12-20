;; vse.clj — VSE-Gastlaufzeit.
;; MAINTENANCE.md
(ns esa390.vse
  (:require [esa390.cms.decode :as decode] [esa390.interpreter :as vm] [esa390.dasd :as d] [esa390.svc :as svc]))


(defn ^{:static true :edit "2026-12-20"} eoj
  "Beendet den Gastjob."
  [cpu _] (assoc cpu :halted? true :termination :eoj))


(defn ^{:static true :edit "2026-12-20"} unsupported
  "Meldet den nicht verfügbaren Dienst."
  [cpu ir]
  (throw (ex-info "DOS/VSE SVC not implemented" {:ir ir :pc (:pc cpu)})))


(def ^{:static true :edit "2026-12-20"} catalog
  "Datenbindung catalog für VSE-Gastlaufzeit."
  (into {} (for [n (range 256)]
             [n {:profile :vse :code n :names [(get {0 :EXCP 14 :EOJ 240 :GET 241 :PUT 242 :PRINT 247 :VSAM} n :unmapped)]}])))


(defn ^{:static true :edit "2026-12-20"} install
  "Bindet die VSE-Dienste an die virtuelle CPU."
  [cpu devices]
  (assoc cpu :devices devices :svc-catalog catalog
         :svc-table (assoc (zipmap (range 256) (repeat #'unsupported)) 14 #'eoj)))


(defn ^{:static true :edit "2026-12-20"} record-service
  "Optional VM extension, not an IBM SVC. Bind a logical file to a private code.
   R1 = buffer address, R0 = zero-based record index for read, R15 = 0 or EOF 4."
  [operation dd]
  (fn [cpu _]
    (let [{:keys [volume name]} (get-in cpu [:devices dd])
          {:keys [lrecl count]} (d/info volume name)
          p (bit-and (nth (:gpr cpu) 1) (if (= 1 (:amode31 @(:psw cpu))) 0x7fffffff 0xffffff))
          idx (bit-and 0xffffffff (nth (:gpr cpu) 0))
          mem (vec (:memory cpu))
          end (+ p lrecl)]
      (when (> end (clojure.core/count mem))
        (throw (ex-info "Record buffer outside guest memory" {:address p :size lrecl})))
      (case operation
        :read (if (>= idx count) (assoc-in cpu [:gpr 15] 4)
                (let [data (.record ^esa390.dasd.Volume volume name (int idx))]
                  (-> cpu (assoc-in [:gpr 15] 0)
                      (assoc :memory (reduce-kv #(assoc %1 (+ p %2) (bit-and 255 %3)) mem (vec data))))))
        :append (do (d/store! volume name [(byte-array (map unchecked-byte (subvec mem p end)))] true)
                    (assoc-in cpu [:gpr 15] 0))))))


(defn ^{:static true :edit "2026-12-20"} run
  "Führt das VSE-Gastprogramm aus."
  [program devices opts]
  (let [guest (install (merge (vm/initial-state) (:cpu opts)) devices)
        ready (reduce-kv svc/install guest (get opts :services {}))]
    (if (:binary? program)
      (decode/execute ready program)
      (vm/run program (assoc opts :cpu ready)))))
