;; Run with the 0.82.9 JAR, input directory and optional new object directory. See OS-829.md.
(require '[clojure.java.io :as io] '[clojure.string :as s]
         '[esa390.linkage :as link] '[esa390.object-deck :as obj] '[esa390.cards :as cards] '[esa390.assembly :as asm])
(let [root (first *command-line-args*)
      read-card (fn [id] (slurp (io/file root id) :encoding "UTF-8"))
      copies (into {} (for [n ["FSAREA.mac" "WORKAREA.mac" "WAEXT.mac" "IEX50002.asm" "IEX50003.asm" "IEX50004.asm" "IEX50005.asm" "IEX50006.asm" "IEX5000C.asm" "IEX60000.asm"]]
                        [(first (s/split n #"\.")) (cards/preprocess (read-card n) :fixed)]))
      macros (map #(str % ".mac") ["ALGOL" "SGIEX001" "IEXENTRY" "IEXCGEN" "IEXCHAR" "DSTABLE"])]
  (doseq [id ["OPTIONS" "IEX00" "IEX10" "IEX11" "IEX20" "IEX21" "IEX21M" "IEX30" "IEX31" "IEX31M" "IEX40" "IEX50" "IEX51" "IEX51M"]]
    (try
      (let [source (s/join "\n" (map #(s/trimr (read-card %)) (concat (cond (= id "OPTIONS") (take 2 macros)
                                                        (.endsWith id "M") []
                                                        :else (drop 2 macros)) [(str id ".asm")])))]
        (let [image (asm/assemble source {:source-format :fixed :legacy-ex true :copies copies
              :on-expansion (fn [report]
                (println id "EXPANDED" (:invocations report) "calls" (count (s/split-lines (:source report))) "lines")
                (when-let [dir (nth *command-line-args* 2 nil)]
                  (spit (io/file dir (str id ".asm")) (:source report))))})
              cards (vec (link/deck (name (:section image)) image))]
          (assert (every? #(= 80 (count %)) cards))
          (when-let [dir (second *command-line-args*)]
            (with-open [out (java.nio.file.Files/newOutputStream (.toPath (io/file dir (str id ".TEXT")))
                             (into-array java.nio.file.OpenOption [java.nio.file.StandardOpenOption/CREATE_NEW]))]
              (doseq [card cards] (.write out ^bytes (obj/raw card)))))
          (println id "ASSEMBLED" (:section image) (count cards) "cards")))
      (catch Throwable e (println id "FAILED" (subs (str (.getMessage e)) 0 (min 140 (count (str (.getMessage e))))) (subs (pr-str (ex-data e)) 0 (min 90 (count (pr-str (ex-data e))))))))))
