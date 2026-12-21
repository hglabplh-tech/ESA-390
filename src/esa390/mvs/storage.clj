;; storage.clj — Sparse Guest Virtual Addresses and Coalescing Storage Subpool.
;; MVS/SESSION.md
(ns esa390.mvs.storage)


(definterface Frames
  (resident []))


(defn ^{:static true :edit "2026-12-21"} space
  "Unmapped pages read as zero and stores allocate a private 4096-byte page."
  [limit pages]
  (proxy [clojure.lang.APersistentVector Frames] []
    (count [] limit)
    (resident [] (count pages))
    (nth [i]
      (when-not (< -1 i limit) (throw (IndexOutOfBoundsException.)))
      (get (pages (quot i 4096)) (mod i 4096) 0))
    (assocN [i value]
      (when-not (< -1 i limit) (throw (IndexOutOfBoundsException.)))
      (let [n (quot i 4096) page (or (pages n) (vec (repeat 4096 0)))]
        (space limit (assoc pages n (assoc page (mod i 4096) (bit-and value 255))))))))


(defn ^{:static true :edit "2026-12-21"} load-image
  "Installs only the image pages. The remaining virtual region has no backing frames yet."
  [limit bytes]
  (space limit (into {} (map-indexed (fn [n part] [n (vec (take 4096 (concat part (repeat 0))))])
                                     (partition-all 4096 bytes)))))


(defn ^{:static true :edit "2026-12-21"} release
  "Joins neighboring holes after FREEMAIN to make the combined space available again."
  [holes p len]
  (let [[a n] (first (rsubseq holes < p))
        following (get holes (+ p len) 0)
        join (and a (= (+ a n) p))]
    (assoc (cond-> (dissoc holes (+ p len)) join (dissoc a))
           (if join a p) (+ len following (if join n 0)))))
