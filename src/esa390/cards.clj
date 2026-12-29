;; cards.clj — IBM fixed-column assembler input.
;; CARDS.md
(ns esa390.cards
  (:require [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-29"} operand
  "Skip spaces within quotes and nested expressions. Attribute apostrophes do not begin strings."
  [text]
  (loop [i 0 depth 0 quoted false]
    (if (>= i (count text)) text
      (let [c (nth text i)]
        (cond
          (and (= c \') (not quoted) (pos? i) (#{\T \K \N \L \D \O \S \I} (nth text (dec i)))
               (or (= \& (get text (inc i))) (and (= \L (nth text (dec i))) (or (= i 1) (#{\( \, \+ \-} (get text (- i 2))))))) (recur (inc i) depth false)
          (= c \') (recur (inc i) depth (not quoted))
          quoted (recur (inc i) depth true)
          (= c \() (recur (inc i) (inc depth) false)
          (= c \)) (recur (inc i) (dec depth) false)
          (and (zero? depth) (Character/isWhitespace ^char c)) (subs text 0 i)
          :else (recur (inc i) depth false))))))


(defn- ^{:static true :edit "2026-12-25"} statement
  "Remove remarks at the first unquoted blank after the operand."
  [line]
  (if-let [[_ head op body] (re-matches #"(\S*\s+(\S+)\s+)(.*)" line)]
    (str (s/trimr head)
         (when-not (#{"CSECT" "DSECT" "LTORG" "EJECT" "ANOP" "MEND"} (s/upper-case op))
           (str " " (operand body))))
    line))


(defn ^{:static true :edit "2026-12-25"} preprocess
  "Join columns 16–71 before removing remarks. Keep free-format input intact."
  [source mode]
  (let [rows (s/split-lines source)
        fixed (case mode
                :fixed true :free false
                :auto (let [lines (remove s/blank? rows)]
                        (and (seq lines)
                             (or (every? #(= 80 (count %)) lines)
                                 (some #(and (= 80 (count %)) (re-matches #"\d{8}" (subs % 72))) lines)
                                 (some (fn [[a b]] (and (= 72 (count a)) (not= \space (last a))
                                                        (s/starts-with? b "               ")))
                                       (partition 2 1 lines))))))]
    (if-not fixed source
      (loop [lines rows n 1 pending nil out []]
        (if-let [row (first lines)]
          (let [fail #(throw (ex-info (str "Assembler card " n ": " %) {:card n}))
                _ (when (> (count row) 80) (fail "longer than 80 columns"))
                card (str row (apply str (repeat (- 80 (count row)) " ")))
                comment (and (nil? pending) (or (s/starts-with? card "*") (s/starts-with? card ".*")))
                _ (when (and pending (not (s/blank? (subs card 0 15))))
                    (fail "continuation requires blank columns 1-15"))
                piece (subs card (if pending 15 0) 71)
                text (str pending (if (and pending (s/ends-with? pending ",")) (s/triml piece) piece))
                more (and (not comment) (not= \space (nth card 71)))]
            (recur (next lines) (inc n) (when more (if (re-find #", +$" text) (s/trimr text) text))
                   (if more out (conj out (if comment "" (statement (s/trimr text)))))))
          (if pending (throw (ex-info "Missing continuation card" {:card (dec n)}))
            (s/join "\n" out)))))))
