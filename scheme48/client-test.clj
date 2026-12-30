;; SCHEME48-837.md
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.rexx.runtime :as rx] '[clojure.java.io :as io])
(let [[home export] *command-line-args*]
 (sandbox
  (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/data")]
       (d/format! disk :fba "SCR001" 2048)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 2044 RW")
       (let [token (a/login h "MAIN") cmd #(cp/command! h token %)]
         (cmd "CMSFORMAT 191")
         (cmd "ACCESS 191 A")
         (doseq [f ["SCHEME48.EXEC" "S48MAKE.EXEC" "S48CLI.ASSEMBLE"]]
           (cp/write-member! h token (str (s/replace f "." " ") " A") (slurp (str "scheme48/deck/" f))))
         (let [result (cmd "EXEC S48MAKE MODULE")]
           (println "Build" (:rc result) (:output result))
           (assert (zero? (:rc result))))
         (let [payload (cp/stored-member h token "S48CLI MODULE A")]
           (assert (s/starts-with? payload "ESAMOD1 "))
           (when export (java.nio.file.Files/writeString (.toPath (io/file export)) payload
                          (into-array java.nio.file.OpenOption [java.nio.file.StandardOpenOption/CREATE_NEW]))))
         (println "LOADMOD" (select-keys (cmd "LOADMOD S48CLI") [:rc :entry]))
         (when home
           (let [proc (.start (ProcessBuilder. ^java.util.List ["python3" "scheme48/session.py"
                           (str home "/scheme48vm") (str home "/scheme48.image")]))]
             (try
               (let [key (last (s/split (.readLine (io/reader (.getInputStream proc))) #" "))
                     lines (atom [key "(define Answer 40)" "(+ Answer 2)" "(* Answer 3)" ";quit"])
                     output (atom [])
                     result (binding [rx/*io* {:input (fn [] (let [x (first @lines)]
                                                         (assert x "Extra read")
                                                         (swap! lines rest) x))
                                               :echo #(swap! output conj %)}]
                              (cmd "S48CLI"))]
                 (println "Guest console" @output (select-keys result [:rc :response]))
                 (assert (every? (set @output) ["42" "120"]))
                 (assert (.waitFor proc 5 java.util.concurrent.TimeUnit/SECONDS)))
               (finally (.destroyForcibly proc)))))))))))
(shutdown-agents)
