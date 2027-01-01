;; channel.clj — Channel programs and device accesses.
;; MAINTENANCE.md
(ns esa390.channel
  "Synchronous ECKD subset with format-0 CCW command chaining."
  (:require [esa390.cp :as cp] [esa390.classic :as d]))


(defn- ^{:static true :edit "2026-12-20"} u16
  "Read a half-word as an unsigned integer."
  [v i] (+ (* (v i) 256) (v (inc i))))


(defn- ^{:static true :edit "2026-12-20"} require!
  "Raise an error if the required condition fails."
  [ok] (when-not ok (throw (ex-info "Unsupported or invalid CCW chain" {}))))


(defn- ^{:static true :edit "2026-12-20"} track
  "Determines the addressed track."
  [v i] (let [h (u16 v (+ 2 i))] (require! (< h 15)) (+ (* 15 (u16 v i)) h)))


(defn ^{:static true :edit "2026-12-20"} start!
  "Starts processing the channel commands for the virtual device."
  [host token device ccw]
  (locking host
    (require! (not (:busy (get @(:live host) token))))
    (let [;; A channel addresses a CP device even without a CMS file mode.
          spec (get (cp/command! host token "CP QUERY DISK") device)
          _ (require! (and spec (pos? (:length spec))))
          read #(cp/peek-memory host token %1 %2)]
      (loop [pc ccw ext nil loc nil calls []]
        (require! (and (< (count calls) 256) (zero? (mod pc 8))))
        (let [b (read pc 8) op (b 0) p (+ (* 65536 (b 1)) (u16 b 2))
              flags (b 4) n (u16 b 6) link (bit-test flags 6) calls (conj calls op)
              _ (require! (and (pos? n) (zero? (bit-and flags 0xbf))))
              [ext loc] (case op
                99 (let [v (read p n) perm (bit-shift-right (v 0) 6)]
                     (require! (and (= n 16) (#{1 2} perm) link))
                     [(assoc (d/define-extent (* 15 (:length spec)) (track v 8) (track v 12)
                                            (if (= perm 1) :r :rw)) :perm perm) nil])
                71 (let [v (read p n) c (u16 v 8) h (u16 v 10) r (v 12) action (bit-and 63 (v 0))]
                     (require! (and ext link (= n 16) (= 1 (v 3)) (= (track v 4) (track v 8))
                                    (= action (if (= 1 (:perm ext)) 6 1))))
                     (d/locate-record ext c h r (if (= action 6) :read :write))
                     [ext [c h r action]])
                (5 6 133 134)
                (let [[c h r action] loc writing (= 5 (bit-and op 127))]
                  (require! (and loc (= action (if writing 1 6))))
                  (let [{:keys [key data]} (cp/io! host token device :read c h r)]
                    (require! (= n (count data)))
                    (if writing (cp/io! host token device :write c h r key (read p n))
                        (cp/load! host token p data)))
                  [ext nil])
                (throw (ex-info "Unknown channel command" {:opcode op :pc pc})))]
          (if link (recur (+ pc 8) ext loc calls)
              {:next-ccw (+ pc 8) :commands calls :unit-status 12 :residual 0}))))))
