;; SCHEME48-837.md
;; Compile the Makefile groups independently. Never open an existing state.
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[clojure.java.io :as io])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/data") dir "scheme48/deck"
           manifest (mapv #(s/split % #" ") (s/split-lines (slurp (io/file dir "S48MAP.DATA"))))]
       (d/format! disk :fba "SCR001" 65536)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 65532 RW")
       (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
             put (fn [n ft]
                   (cp/write-member! h token (str n " " ft " A") (slurp (io/file dir (str n "." ft)))))]
         (cmd "CMSFORMAT 191")
         (cmd "ACCESS 191 A")
         (doseq [f (.listFiles (io/file "guest/s48unix"))
                 :when (re-matches #"[A-Z0-9]+\.(H|MAP)" (.getName f))]
           (cp/write-member! h token (str (s/replace (.getName f) "." " ") " A") (slurp f)))
         (doseq [[n ft] manifest :when (= ft "H")] (put n ft))
         (println "Mapped headers staged on disposable A")
         (let [units (filterv #(and (= "C" (second %))
                                   (or (empty? *command-line-args*)
                                       (some #{(first %)} *command-line-args*))) manifest)
               built (reduce
                       (fn [ok [n ft path]]
                         (put n ft)
                         (let [result (try (cmd (str "CC " n " A (OBJECT MAP"))
                                           (catch Exception e (.getMessage e)))]
                           (println n path result)
                           (flush)
                           (if (= result :ok) (conj ok n) ok))) [] units)]
           (println "CMS object count" (count built) "of" (count units))
           (when (seq *command-line-args*)
             (assert (= (set *command-line-args*) (set built)) "Requested CMS object missing"))
           (println "Partial CLINK with all successful units"
                    (try (cmd (str "CLINK S48ALL A " (s/join " " built)))
                         (catch Exception e (.getMessage e))))))))))
(shutdown-agents)
