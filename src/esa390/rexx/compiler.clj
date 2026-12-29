;; compiler.clj — In-storage REXX launcher. See REXXC.md.
(ns esa390.rexx.compiler
  (:require [clojure.string :as s] [esa390.cc :as cc]
            [esa390.rexx.runtime :as rx]))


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
