;; C90-835.md
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[clojure.java.io :as io])

(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/data")]
       (d/format! disk :fba "SCR001" 65536)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 65532 RW")
       (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
         (cmd "CMSFORMAT 191")
         (cmd "ACCESS 191 A")
         (let [dir (first *command-line-args*)]
           (doseq [f (file-seq (io/file dir)) :when (and (.isFile f)
                          (re-matches #"(?:CHEADERS\.MAP|S48(?:H[0-9]{4}\.H|(?:V00[0167]|V012|E00[12]|TEST)\.C|META\.H|MAKE\.EXEC))" (.getName f)))]
             (cp/write-member! h token (str (s/replace (.getName f) "." " ") " A") (slurp f)))
           (let [r (cmd "EXEC S48MAKE CHECK")]
             (println "REXX" r)
             (assert (and (zero? (:rc r)) (s/includes? (str r) "CMS cell 4"))))
           (let [r (cmd "EXEC S48MAKE CORE")]
             (println "REXX CORE" r)
             (assert (zero? (:rc r)))
             (doseq [name ["S48V000" "S48V001" "S48V006" "S48V007" "S48E001" "S48E002"]]
               (let [text (cmd (str "TYPE " name " COBJ A"))]
                 (assert (s/includes? text (str "ESA-C1 " name)))
                 (println name (count text)))))
           (let [msg (try (cmd "CLINK S48PROBE A S48V000 S48V001 S48V006 S48V007 S48E001") nil
                          (catch Exception e (.getMessage e)))]
             (println "Partial link diagnostic" msg))))))))
(shutdown-agents)
