;; ALGOL-830.md
;; General offline binder. No language semantics are implemented here.
(require '[esa390.os-phases :as p] '[esa390.cms.module :as m]
         '[esa390.assembly :as a] '[clojure.java.io :as io] '[clojure.edn :as edn])
(let [[src obj dest] *command-line-args*
      bind (fn [n] (m/object-file n (a/assemble (slurp (io/file dest (str n ".ASSEMBLE")))
                                                 {:source-format :fixed :legacy-ex true})))
      plan (for [[name members exports] (edn/read-string (slurp (io/file src "phases.edn")))]
             {:name name :exports exports
              :decks (mapv #(m/text-file (java.nio.file.Files/readAllBytes
                                          (.toPath (io/file obj (str % ".TEXT"))))) members)})]
  (doseq [[name kind out] (edn/read-string (slurp (io/file src "bind.edn")))]
    (let [deck (bind name)
          data (if (= kind :command)
                 (m/encode (p/link (cons {:name name :decks [deck]} plan) 4194304))
                 deck)]
      (spit (io/file dest out) data)
      (println out (count data)))))
