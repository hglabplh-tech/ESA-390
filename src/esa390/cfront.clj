;; cfront.clj — Built-in integer C front end for installations without cross GCC.
;; See C90.md for the supported grammar and the full compiler option.
(ns esa390.cfront
  (:require [clojure.string :as s]))


(defn- ^{:static true :edit "2026-12-21"} tokens
  "Scan every character. The last alternative catches unsupported punctuation for a precise error."
  [text]
  (let [raw (re-seq #"(?s)/\*.*?\*/|\"[^\"\\\n]*\"|[A-Za-z_]\w*|\d+|\+\+|--|[-+*/&|^!=<>]=|\S" text)]
    (vec (remove #(s/starts-with? % "/*") raw))))


(defn ^{:static true :edit "2026-12-21"} parse
  "Reduce one main function to the checked integer statements consumed by the common backend."
  [text]
  (let [ts (tokens text) pos (atom 0) next-id (atom 0) names (atom #{}) out (atom [])
        peek! #(get ts @pos)
        fail #(throw (ex-info (str "C token " (inc @pos) " near " (or (peek!) "EOF") " expected " %) {}))
        pop! #(let [x (or (peek!) (fail "token"))] (swap! pos inc) x)
        accept #(when (= % (peek!)) (pop!))
        expect #(or (accept %) (fail %))
        fresh #(str "D." (swap! next-id inc))
        label #(str "<" (fresh) ">")
        emit #(swap! out conj %)
        assign (fn [id x] (emit (str id " = " x ";")) id)
        prec {"|" 1 "^" 2 "&" 3 "+" 4 "-" 4 "*" 5}]
    (letfn [(variable [] (let [x (pop!)] (or (@names x) (fail "declared int"))))
            (primary []
              (cond
                (accept "(") (let [x (expr 1)] (expect ")") x)
                (accept "-") (assign (fresh) (str "0 - " (primary)))
                (accept "rexx") (do (expect "(")
                                    (let [x (pop!)] (expect ")") (assign (fresh) (str "rexx (" x ")"))))
                (and (#{"gpr" "peek32" "poke32"} (peek!)) (= "(" (get ts (inc @pos))))
                (let [op (pop!) _ (expect "(") a (expr 1)
                      b (when (= op "poke32") (expect ",") (expr 1))]
                  (expect ")") (assign (fresh) (str op " (" a (when b (str ", " b)) ")")))
                (accept "svc") (do (expect "(")
                                   (let [n (pop!) _ (expect ",") a (expr 1) _ (expect ",") b (expr 1)
                                         args (loop [v [a b]]
                                                (if (accept ",") (recur (conj v (expr 1))) v))]
                                     (expect ")") (assign (fresh) (str "svc (" n ", " (clojure.string/join ", " args) ")"))))
                (re-matches #"(0|[1-9]\d*)" (or (peek!) ""))
                (let [v (pop!)] (when-not (parse-long v) (fail "integer literal")) v)
                :else (variable)))
            (expr [minp]
              (loop [a (primary)]
                (if-let [p (and (>= (prec (peek!) 0) minp) (prec (peek!)))]
                  (let [op (pop!) b (expr (inc p))] (recur (assign (fresh) (str a " " op " " b))))
                  a)))
            (update-var []
              (let [a (variable) op (pop!)]
                (case op
                  "=" (assign a (expr 1))
                  ("++" "--") (assign a (str a " " (first op) " 1"))
                  ("+=" "-=" "*=") (assign a (str a " " (first op) " " (expr 1)))
                  (fail "assignment"))))
            (condition [yes no]
              (let [x (expr 1) op (pop!) y (expr 1)]
                (when-not (#{"==" "!=" "<=" ">=" "<" ">"} op) (fail "comparison"))
                (emit (str "if (" x " " op " " y ") goto " yes "; else goto " no ";"))))
            (stmt []
              (cond
                (accept "{") (loop [] (when-not (accept "}") (stmt) (recur)))
                (accept "int")
                (loop []
                  (let [n (pop!)]
                    (when-not (and (re-matches #"[A-Za-z_]\w*" n) (not (@names n))
                                   (not (#{"svc" "rexx" "int" "return" "while" "if" "for"} n)))
                      (fail "new variable"))
                    (swap! names conj n)
                    (when (accept "=") (assign n (expr 1)))
                    (if (accept ",") (recur) (expect ";"))))
                (accept "return") (do (emit (str "return " (expr 1) ";")) (expect ";"))
                (accept "if")
                (let [yes (label) no (label) end (label)]
                  (expect "(") (condition yes no) (expect ")")
                  (emit (str yes ":")) (stmt) (emit (str "goto " end ";"))
                  (emit (str no ":")) (when (accept "else") (stmt)) (emit (str end ":")))
                (#{"while" "for"} (peek!))
                (let [for? (= "for" (pop!)) start (label) body (label) end (label)]
                  (expect "(")
                  (when for? (update-var) (expect ";"))
                  (emit (str start ":")) (condition body end)
                  (let [saved @out]
                    (when for? (expect ";") (update-var))
                    (let [increment (subvec @out (count saved))]
                      (reset! out saved) (expect ")")
                      (emit (str body ":")) (stmt) (swap! out into increment)
                      (emit (str "goto " start ";")) (emit (str end ":")))))
                :else (do (if (#{"svc" "rexx" "poke32"} (peek!)) (primary) (update-var)) (expect ";"))))]
      (expect "int") (expect "main") (expect "(") (accept "void") (expect ")")
      (when-not (= "{" (peek!)) (fail "function body"))
      (stmt)
      (when (peek!) (fail "end of file"))
      (when-not (some #(s/starts-with? % "return ") @out) (fail "return statement"))
      (s/join "\n" (concat ["int main ()" "{"] @out ["return 0;" "}"])))))
