;; Link the compiler phases independently. See OS-829.md.
(require '[esa390.os-phases :as phases] '[esa390.cms.module :as module]
         '[clojure.java.io :as io] '[esa390.cc :as cc])
(let [root (first *command-line-args*) capacity 4194304
      groups [["ALGOL" ["IEX00" "OPTIONS"] ["IEX00000" "IEX00001"]]
              ["IEX10" ["IEX10"] ["IEX10000"]] ["IEX11000" ["IEX11"]]
              ["IEX20000" ["IEX20"]] ["IEX21000" ["IEX21" "IEX21M"]]
              ["IEX30000" ["IEX30"]] ["IEX31" ["IEX31" "IEX31M"] ["IEX31000"]]
              ["IEX40000" ["IEX40"]] ["IEX50000" ["IEX50"]]
              ["IEX51000" ["IEX51" "IEX51M"] ["IEX51002" "IEX51ER1" "IEX51ER2"]]]
      plan (mapv (fn [[name files exports]]
                   (let [decks (mapv #(module/text-file (java.nio.file.Files/readAllBytes
                                        (.toPath (io/file root (str % ".TEXT"))))) files)
                         info (module/link decks capacity)]
                     (println name "LINK" (count (:bytes info)) (:symbols info))
                     {:name name :decks decks :exports exports})) groups)
      image (phases/link plan capacity)
      card #(mapv (fn [x] (bit-and 255 x)) (.getBytes (format "%-80s" %) "Cp037"))
      input (second *command-line-args*) dest (nth *command-line-args* 2)
      negative? (= "expect-error" (nth *command-line-args* 3 nil))
      lines (clojure.string/split-lines (slurp input :encoding "UTF-8"))
      _ (assert (every? #(and (<= (count %) 80) (.canEncode (.newEncoder (java.nio.charset.Charset/forName "Cp037")) ^String %)) lines))
      dd (atom {"SYSIN" (mapv card lines)})
      entered (atom [])
      trace (fn [_ data _]
              (when (re-find #"^(LINK|XCTL)\|" data)
                (swap! entered conj (last (clojure.string/split data #"\|")))))
      result (phases/run (assoc image :trace-os trace) capacity dd println)
      rc (cc/reg result 15)
      records (@dd "SYSLIN")
      decode (fn [r] (String. (byte-array (map unchecked-byte r)) "Cp037"))
      kinds (mapv #(subs (decode %) 1 4) records)]
  (println "ENTRIES" (:symbols image))
  (println "TRANSFERS" @entered)
  (println "STOP" (:steps result) "RC" rc)
  (println "RECORDS" (update-vals @dd count))
  (println "SYSLIN" kinds)
  (spit (str dest ".lst") (clojure.string/join "\n" (map decode (@dd "SYSPRINT"))) :encoding "UTF-8")
  (if negative?
    (do (assert (= 8 rc))
        (assert (some #(clojure.string/includes? (decode %) "IEX081I") (@dd "SYSPRINT")))
        (println "EXPECTED IEX081I, RC 8"))
    (do
      (when-not (zero? rc) (throw (ex-info "Compiler returned an error. Read the listing." {:rc rc})))
      (assert (and (seq records) (every? #(= 80 (count %)) records)
                   (some #{"TXT"} kinds) (= "END" (last kinds))))
      (let [cards (module/cards (module/text-file (mapcat identity records)))]
        (println "Checked" (count cards) "FB80 object cards"))
      (with-open [out (java.nio.file.Files/newOutputStream (.toPath (io/file (str dest ".obj")))
                       (into-array java.nio.file.OpenOption [java.nio.file.StandardOpenOption/CREATE_NEW]))]
        (doseq [r records] (.write out (byte-array (map unchecked-byte r))))))))
