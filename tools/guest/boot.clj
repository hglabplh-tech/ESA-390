;; GUEST-830.md
;; Offline packager for absolute modules on a fresh FBA volume.
(require '[esa390.assembly :as asm] '[esa390.cms.module :as m] '[esa390.c90 :as c]
         '[esa390.classic :as disk] '[esa390.cc :as cc] '[clojure.java.io :as io])
(let [[path & members] *command-line-args*
      _ (assert (and path (seq members) (not (.exists (io/file path)))))
      decks (mapv (fn [f]
                    (let [source (if (re-find #"(?i)\.c$" f)
                                   (c/lower (esa390.cfront/parse (slurp f)) :cms) (slurp f))
                          obj (asm/assemble source)]
                      (m/object-file (name (:section obj)) obj))) members)
      image (m/link decks 1048320)
      header (concat [69 83 65 66 79 79 84 49] (cc/octets (count (:bytes image))) (cc/octets (:entry image)))
      rows (cons header (partition-all 512 (:bytes image)))]
  (disk/format! path :fba "GUEST1" 4096)
  (with-open [d (disk/mount path :fba true)]
    (doseq [[i row] (map-indexed vector rows)]
      (disk/block! d (+ 2 i) (take 512 (concat row (repeat 0))))))
  (println path (:symbols image) "entry" (:entry image) "bytes" (count (:bytes image))))
