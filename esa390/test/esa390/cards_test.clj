;; cards_test.clj — Fixed-column input and linked FORTRAN math.
;; CARDS.md
(ns esa390.cards-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cards :as cards] [esa390.assembly :as asm]
            [esa390.cms.module :as m] [esa390.cms.decode :as decode]
            [esa390.interpreter :as vm] [esa390.cc :as cc]
            [esa390.execute :as ex] [esa390.floating-point :as fp]))


(deftest ^{:doc "Check column boundaries, quoting, continuation diagnostics and free-form escape."} layout
  (let [source (str (format "%-71s" (str "DATA" (apply str (repeat 57 " ")) "DC CL6'ABC")) "X00000010\n"
                    "               DEF'  REMARK")]
    (is (= "DATA DC CL6'ABCDEF'" (s/replace (cards/preprocess source :auto) #" +" " ")))
    (is (= "A DC C'It''s a test'" (cards/preprocess "A DC C'It''s a test' remark" :fixed)))
    (is (= source (cards/preprocess source :free)))
    (is (thrown? Exception (cards/preprocess (subs source 0 80) :fixed)))
    (is (thrown? Exception (cards/preprocess (str (subs source 0 81) "BAD") :fixed)))
    (is (= 771 (get-in (asm/assemble "A EQU X'302'+1\n END") [:symbols :A])))))


(deftest ^{:doc "Exercise unnormalized subtraction, carry, zero, and exact stored characteristics."} unnormalized
  (let [start (assoc (vm/initial-state) :memory [65 16 0 0 0 0 0 0 65 15 0 0 0 0 0 0])
        loaded (-> start (ex/floating [:LD :RX 104 0 [0 0 0]]) (ex/floating [:LD :RX 104 2 [8 0 0]]))
        store #(cc/read-b (ex/floating % [:STD :RX 96 0 [0 0 0]]) 0 8)
        sub (ex/floating loaded [:SWR :RR 47 0 2])]
    (is (= [65 1 0 0 0 0 0 0] (store sub)))
    (is (= [65 16 0 0 0 0 0 0] (store (ex/floating sub [:AW :RX 110 0 [8 0 0]]))))
    (is (= (repeat 8 0) (store (ex/floating loaded [:SWR :RR 47 0 0]))))
    (is (= [66 16 0 0 0 0 0 0]
           (store (ex/floating (assoc-in loaded [:fpr 0] 15M) [:AW :RX 110 0 [0 0 0]]))))))


(deftest ^{:doc "Assemble the original card deck, relocate it, then execute real machine instructions."} complex-absolute
  (let [deck (m/object-file "IHCCLABS" (asm/assemble (slurp "examples/cards/IHCCLABS.src")))
        image (m/link-runtime [deck] 65536)
        caller (m/object-file "ABSTEST" (asm/assemble (slurp "examples/cards/ABSTEST.ASSEMBLE")))
        linked (m/link-runtime [caller deck] 65536)
        initial #(assoc (vm/initial-state) :memory (into (:bytes %) (repeat 2048 0)))]
    (is (= 9 (count (m/cards deck))))
    (is (contains? (:symbols image) "DSQRT"))
    (is (= 0 (get-in (decode/execute (initial linked) linked) [:gpr 15])))
    (doseq [[x y expected] [[3 4 5] [0 0 0] [-12 5 13] [8 15 17] [1 1 (Math/sqrt 2)] [0 -7 7]]]
      (let [cpu (-> (initial image) (cc/put-r 1 512) (cc/put-r 13 640)
                    (cc/write-b 512 [128 0 3 0])
                    (cc/write-b 768 (concat (fp/encode :DH (str x)) (fp/encode :DH (str y)))))
            result (decode/execute cpu image)]
        (is (< (abs (- (double (first (:fpr result))) expected)) 1e-12))
        (is (zero? (nth (:fpr result) 2)))))))
