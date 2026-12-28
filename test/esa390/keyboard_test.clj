;; See CMS-GRID.md for host keys and EBCDIC byte decoding.
(ns esa390.keyboard-test
  (:require [clojure.test :refer :all] [esa390.keyboard :as kb]
            [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Check all PF numbers, letter cases and digits without interpreting typed text as function keys."} keyboard
  (doseq [i (range 12)]
    (is (= (keyword (str "PF" (inc i))) (kb/key-code (+ 112 i))))
    (is (= (keyword (str "PF" (+ 13 i))) (kb/key-code (+ 112 i) true))))
  (is (= :ENTER (kb/key-code 10)))
  (is (= :PF7 (kb/key-code 118)))
  (is (= :v (kb/character-key \v)))
  (is (= :A (kb/key-code 65)))
  (is (= [:A nil] (kb/event 65 nil false false false)))
  (is (= [:text "a"] (kb/event :a nil false false false)))
  (is (= [:text "0"] (kb/event :0 nil false false false)))
  (is (= [:text "v"] (kb/event :text "v" false false false)))
  (is (= :PA1 (first (kb/event 49 nil false true false))))
  (doseq [page ["Cp037" "Cp273" "Cp1047" "Cp1141"]]
    (binding [t/*stream-page* page]
      (doseq [c "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"]
        (let [byte (first (t/ebcdic (str c))) k (keyword (str c))]
          (is (= k (kb/character-key c) (kb/ebcdic-key page byte)))
          (is (= (str c) (kb/typed c)))))
      (doseq [c "[]{}|@~"]
        (is (= c (kb/ebcdic-key page (first (t/ebcdic (t/check-input (str c))))))))))
  (is (thrown? Exception (kb/ebcdic-key "UTF-8" 193))))
