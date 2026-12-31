;; compiler.clj — In-storage REXX launcher. See REXXC.md.
(ns esa390.rexx.compiler
  (:require [clojure.string :as s] [esa390.cc :as cc]
            [esa390.rexx.runtime :as rx]))


(defn expand
  "Expand compiler comments only. The caller supplies a guest-only member resolver."
  [text resolve-member]
  (let [out (StringBuilder.)
        append! (fn [x]
                  (when (> (+ (.length out) (count x)) 65536)
                    (throw (ex-info "Expanded REXX source exceeds 64 KiB" {})))
                  (.append out ^String x))
        remaining (atom 512)]
    (letfn [(scan [src stack]
              (let [tokens (re-matcher #"(?s)/\*|\*/|'|\"|[^/'\"*]+|." src)]
                (loop [depth 0 quote nil start 0]
                  (if (.find tokens)
                    (let [t (.group tokens)]
                      (cond
                        quote (do (append! t) (recur depth (when-not (= quote t) quote) start))
                        (= t "/*") (recur (inc depth) nil (if (zero? depth) (.start tokens) start))
                        (and (= t "*/") (pos? depth))
                        (do
                          (when (= depth 1)
                            (let [comment (subs src start (.end tokens))]
                              (if (re-find #"(?i)^/\*%INCLUDE\b" comment)
                                (let [[_ dd qualified plain] (re-matches #"(?is)/\*%INCLUDE\s+(?:([A-Z0-9@$#]{1,8})\(([A-Z0-9@$#]{1,8})\)|([A-Z0-9@$#]{1,8}))\s*(?:/\*.*\*/\s*)?\*/" comment)
                                      member (or qualified plain)
                                      key [(some-> dd s/upper-case) (some-> member s/upper-case)]]
                                  (when-not member
                                    (throw (ex-info "Invalid %INCLUDE directive" {})))
                                  (when (or (stack key) (>= (count stack) 32) (neg? (swap! remaining dec)))
                                    (throw (ex-info (str "Recursive or excessive %INCLUDE " member) {})))
                                  (let [body (apply resolve-member key)]
                                    (when-not (string? body) (throw (ex-info (str "Missing %INCLUDE " member) {})))
                                    (when (and (pos? (.length out)) (not= \newline (.charAt out (dec (.length out)))))
                                      (append! "\n"))
                                    (scan body (conj stack key))
                                    (when (and (< (.end tokens) (count src))
                                               (not= \newline (nth src (.end tokens)))) (append! "\n"))))
                                (append! comment))))
                          (recur (dec depth) nil start))
                        (pos? depth) (recur depth nil start)
                        :else (do (append! t) (recur 0 (when (#{"'" "\""} t) t) start))))
                    (when (pos? depth) (throw (ex-info "Unclosed REXX comment" {})))))))]
      (scan text #{})
      (str out))))

(defn ^{:static true :edit "2026-12-29"} assembly
  "Emit short hexadecimal constants so quotes, newlines and case survive both assemblers."
  [source]
  (let [data (.getBytes ^String source "UTF-8")]
    (when-not (<= 1 (alength data) 65536)
      (throw (ex-info "REXX source must occupy 1 to 65536 bytes" {})))
    (rx/clauses source)
    (s/join "\n"
            (concat ["RXENTRY  CSECT" "         USING RXENTRY,12"
                     "         L 0,RXLEN" "         LA 1,RXDATA" "         SVC 239"
                     (str "RXLEN    DC F'" (alength data) "'")]
                    (map-indexed
                     (fn [i chunk]
                       (str (if (zero? i) "RXDATA   " "         ") "DC X'"
                            (apply str (map #(format "%02X" (bit-and 255 %)) chunk)) "'"))
                     (partition-all 24 data))
                    ["         END RXENTRY"]))))


(defn ^{:static true :edit "2026-12-29"} service
  "Validate the guest range and tail-call the current session's interpreter."
  [invoke output]
  (fn [cpu _]
    (let [size (cc/reg cpu 0) address (cc/reg cpu 1)]
      (when-not (and (<= 1 size 65536) (<= 0 address (- (count (:memory cpu)) size)))
        (throw (ex-info "Invalid REXX source range" {})))
      (let [data (byte-array (map unchecked-byte (cc/read-b cpu address size)))
            source (str (.decode (.newDecoder java.nio.charset.StandardCharsets/UTF_8)
                                 (java.nio.ByteBuffer/wrap data)))
            result (invoke source)
            rc (int (:rc result))]
        (swap! output into (:output result))
        (assoc (cc/put-r cpu 15 rc) :exit rc :halted? true)))))
