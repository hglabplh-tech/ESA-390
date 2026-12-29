;; expressions.clj — relative and absolute assembly expressions.
;; MAINTENANCE.md
(ns esa390.expressions
  (:require [clojure.string :as s] [esa390.directives :refer [check]]))


;; A constant and a sparse map of signed relocation coefficients.
(defn- ^{:static true :edit "2026-12-20"} scale
  "Scales the terms of the expression."
  [[v m] k] [(* v k) (update-vals m #(* k %))])


(defn- ^{:static true :edit "2026-12-20"} combine
  "Link values and relocation components."
  [[x a] [y b]]
  [(+ x y) (into {} (remove (comp zero? val) (merge-with + a b)))])


(defn ^{:static true :edit "2026-12-20"} evaluate
  "Calculate the expression with the available symbols."
  [st text]
  (let [source (s/upper-case (s/replace (s/trim text) #"(?i)\bC'(''|[^'])'"
                     (fn [[_ ch]] (str (bit-and 255 (first (.getBytes (if (= ch "''") "'" ch) (esa390.CodePage/name))))))))
        ts (vec (re-seq #"B'[01]+'|X'[0-9A-F]+'|[A-Z@#$][A-Z0-9@#$_]*|\d+|\S" source))
        pos (volatile! 0)
        peek! #(get ts @pos)
        eat! #(let [t (peek!)] (vswap! pos inc) t)]
    (check (< 0 (count ts) 512) "Expression size" text)
    (letfn [(primary []
              (let [t (eat!) k (keyword t)]
                (cond
                  (= t "(") (let [v (sum)] (check (= ")" (eat!)) "Missing )" text) v)
                  (= t "-") (scale (primary) -1)
                  (= t "+") (primary)
                  (= t "*") [(:offset st) {(or (:dummy st) :code) 1}]
                  (and t (re-matches #"\d+" t)) [(Long/parseLong t) {}]
                  (and t (re-matches #"B'[01]+'" t)) [(Long/parseLong (subs t 2 (dec (count t))) 2) {}]
                  (and t (re-matches #"X'[0-9A-F]+'" t))
                  [(Long/parseLong (subs t 2 (dec (count t))) 16) {}]
                  (contains? (:symbols st) k)
                  [(get-in st [:symbols k]) (if-let [dom (get-in st [:domains k])] {dom 1} {})]
                  (contains? (:exports st) k)
                  (let [[section value] (get-in st [:exports k])] [value {section 1}])
                  (contains? (:externals st) k) [0 {k 1}]
                  :else (throw (ex-info "Unknown term" {:term t :source text})))))
            (product []
              (loop [[v m :as a] (primary)]
                (if (#{"*" "/"} (peek!))
                  (let [op (eat!) [w n] (primary)]
                    (check (and (empty? m) (empty? n)) "Product requires absolute values" text)
                    (recur [((if (= op "*") * quot) v w) {}]))
                  a)))
            (sum []
              (loop [a (product)]
                (if (#{"+" "-"} (peek!))
                  (let [sign (if (= "-" (eat!)) -1 1)]
                    (recur (combine a (scale (product) sign))))
                  a)))]
      (let [result (sum)] (check (nil? (peek!)) "Trailing input" text) result))))


(defn ^{:static true :edit "2026-12-20"} absolute
  "Requests a result without remaining relocation."
  [text]
  (let [[n terms] (evaluate {} text)]
    (check (empty? terms) "Absolute expression required" text) n))
