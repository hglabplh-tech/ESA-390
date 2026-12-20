;; conditions.clj — bedingte Assemblierung.
;; MAINTENANCE.md
(ns esa390.conditions
  (:require [esa390.expressions :as expr] [clojure.string :as s]
            [esa390.directives :refer [check]]))


(defn- ^{:static true :edit "2026-12-20"} top
  "Bestimmt den Operator außerhalb geschachtelter Ausdrücke."
  [x op]
  (loop [i 0 depth 0 q false]
    (when (< i (count x))
      (let [c (nth x i)]
        (cond
          (= c \') (recur (inc i) depth (not q))
          q (recur (inc i) depth q)
          (= c \() (recur (inc i) (inc depth) q)
          (= c \)) (recur (inc i) (dec depth) q)
          (and (zero? depth) (.regionMatches ^String x true i op 0 (count op)))
          [(subs x 0 i) (subs x (+ i (count op)))]
          :else (recur (inc i) depth q))))))


(defn- ^{:static true :edit "2026-12-20"} term
  "Wertet einen einzelnen Bedingungsterm aus."
  [x]
  (let [v (s/trim x)]
    (if (re-matches #"'(?:[^']|'')*'" v)
      (s/replace (subs v 1 (dec (count v))) "''" "'")
      (expr/absolute v))))


(defn ^{:static true :edit "2026-12-20"} test-value
  "Ermittelt den Wahrheitswert der Assemblerbedingung."
  [text]
  (let [x (s/trim text)
        _ (check (< 0 (count x) 2048) "Invalid condition size" x)
        [op l r] (some (fn [k] (when-let [[a b] (top x (str " " k " "))] [k a b]))
                       ["OR" "XOR" "AND" "EQ" "NE" "LT" "LE" "GT" "GE"])]
    (case op
      "OR" (or (test-value l) (test-value r))
      "AND" (and (test-value l) (test-value r))
      "XOR" (not= (test-value l) (test-value r))
      nil (cond (re-find #"(?i)^NOT\s+" x) (not (test-value (subs x 4)))
                (and (s/starts-with? x "(") (s/ends-with? x ")"))
                (test-value (subs x 1 (dec (count x))))
                :else (not (zero? (expr/absolute x))))
      (let [n (compare (term l) (term r))]
        (case op "EQ" (zero? n) "NE" (not (zero? n)) "LT" (neg? n)
              "GT" (pos? n) "LE" (<= n 0) "GE" (>= n 0))))))


(defn ^{:static true :edit "2026-12-20"} branch
  "Wertet die Sprungbedingung aus und bestimmt die Fortsetzung."
  [arg jump fallback]
  (if-let [[_ x targets] (re-matches #"\((.+)\)\s*(\..+)" arg)]
    (let [i (dec (expr/absolute x)) names (s/split targets #"\s*,\s*")]
      (if-let [dest (get names i)] (jump dest) fallback))
    (jump arg)))
