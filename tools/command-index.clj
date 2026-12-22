;; See COMMAND-INDEX.md in the project root.
;; Generate a comparison of the source dictionaries and runtime handlers.
(require '[esa390.commands :as c] '[esa390.cms.command :as cms] '[esa390.mvs.command :as m]
         '[clojure.string :as s])
(with-open [w (clojure.java.io/writer "COMMAND-INDEX.md")]
  (binding [*out* w]
    (println (str "# Command coverage in ESA/390 " (second (re-find #"defproject\s+esa390\s+\"([^\"]+)\"" (slurp "project.clj"))) "\n"))
    (println "See [documentation](DOCUMENTATION.md) and [command lines](COMMAND-LINES.md) for operand restrictions, references and security boundaries. A handler means some functionality is implemented. An alias shares a handler. Reference-only names are not counted as executable. The index covers command names, not all operands, subcommands, optional products or external EXECs.\n")
    (doseq [[env ref implemented aliases] [["CMS" c/cms-reference cms/supported cms/aliases]
                                           ["TSO" c/tso-reference m/tso-verbs m/tso-alias]
                                           ["MVS console" c/mvs-reference m/supported {}]]]
      (println (str "## " env "\n"))
      (println (format "%d supported spellings including %d aliases in the alias table. %d of %d names in the reference inventory have a route.\n"
                       (count implemented) (count aliases) (count (filter ref implemented)) (count ref)))
      (println "| Verb | In reference inventory | Implementation |\n|---|---|---|")
      (doseq [op (sort (into ref implemented))]
        (println (format "| %s | %s | %s |" op (if (ref op) "Yes" "—")
                         (cond (= op "CP") "Environment prefix only"
                               (aliases op) (str "Alias of " (aliases op))
                               (not (implemented op)) "Reference only"
                               (= op "EXECIO") "REXX only"
                               (= op "LOGOFF") "Terminal command"
                               :else "Handler"))))
      (when-not (= env "MVS console") (println)))))
