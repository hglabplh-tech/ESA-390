;; ipl.clj — Starting disk and initial program load.
;; MAINTENANCE.md
(ns esa390.ipl
  (:require [esa390.vm-version :as ver] [esa390.assets :as assets] [esa390.classic :as disk] [esa390.assembly :as asm] [esa390.PSW :as psw]
            [esa390.interpreter :as vm] [esa390.svc :as svc] [esa390.parser :as parser]
            [esa390.cc :as cc] [esa390.subsystem3270 :as t] [clojure.java.io :as io]))


(def ^{:static true :edit "2026-12-20"} record1
  "Defines record1 for starter disk and initial program load."
  [0 8 0 0 0 0 4 0
   6 0 4 0 64 0 0 144
   3 0 0 0 0 0 0 1])


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [cond msg] (when-not cond (throw (ex-info msg {}))))


(defn ^{:static true :edit "2026-12-20"} build!
  "Creates the start data on the IPL disk."
  [path]
  (let [code (:bytes (asm/assemble (assets/text "native/ipl.asm")))]
    (check (<= 1 (count code) 144) "Bootstrap must fit IPL2")
    (disk/format! path :ckd "CP0249" 1)
    (with-open [d (disk/mount path :ckd true)]
      (disk/record! d 0 0 1 (t/ebcdic "IPL1") record1)
      (disk/record! d 0 0 2 (t/ebcdic "IPL2") (take 144 (concat code (repeat 0))))
      (ver/stamp-image! d))))


(defn- ^{:static true :edit "2026-12-20"} decode
  "Decodes the start information."
  [memory entry limit]
  (loop [pc entry program []]
    (check (<= (+ pc 2) limit) "IPL2 missing startup service")
    (let [[op a b c] (subvec memory pc (min limit (+ pc 4)))]
      (case op
        65 (do (check (and c (zero? (mod a 16)) (< b 16)) "IPL LA requires absolute address")
               (recur (+ pc 4) (conj program (parser/parse-line (str "LA " (quot a 16) "," (+ (* b 256) c))))))
        10 (do (check (= 243 a) "Bad boot service") (conj program (parser/parse-line "SVC 243")))
        (throw (ex-info "Unsupported IPL opcode" {:pc pc :opcode op}))))))


(defn ^{:static true :edit "2026-12-20"} load!
  "Loads the start state from the disk image."
  [path]
  (with-open [d (disk/mount path :ckd false)]
    (let [track (disk/records d 0 0)
          _ (check (= ver/current (ver/track-version track)) "Incompatible VM boot image")
          [_ a b] track
          first-record (:data a) data (:data b)]
      (check (and (= [1 2] [(:id a) (:id b)]) (= (t/ebcdic "IPL1") (:key a))
                  (= (t/ebcdic "IPL2") (:key b)) (= 24 (count first-record)) (= 144 (count data))) "Bad IPL track")
      (let [p (psw/load-ipl (subvec first-record 0 8))
            addr (cc/number-of (subvec first-record 9 12))
            n (cc/number-of (subvec first-record 14 16))]
        (check (and (= (subvec first-record 0 8) (subvec record1 0 8))
                    (= 6 (first-record 8)) (= [64 0] (subvec first-record 12 14))
                    (= 144 n) (= addr (:ia p)) (= (subvec record1 16) (subvec first-record 16))) "Invalid PSW or CCW chain")
        (let [cpu (-> (vm/initial-state)
                      (assoc :psw (psw/new-psw p) :origin addr :memory (vec (repeat 65536 0)))
                      (cc/write-b 0 first-record) (cc/write-b addr data)
                      (svc/install 243 (fn [c _]
                                         (check (= [585 370] (subvec (:gpr c) 1 3)) "Wrong IPL device or mode")
                                         (assoc c :start-cp true :halted? true))))
              end (vm/run (decode (:memory cpu) (:ia p) (+ addr n)) {:cpu cpu})]
          (check (:start-cp end) "No startup request")
          {:device "249" :entry addr :psw p :steps (:steps end) :bytes n :start-cp true})))))
