;; Run from the examples directory with the release JAR and its test paths.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.es9000 :as es]
         '[esa390.cp-test :refer [sandbox]] '[clojure.string :as s])
(defn contains! [v text] (assert (s/includes? (str v) text) (str v)))
(binding [*command-line-args* nil] (load-file "MVS/allocate.clj"))
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
   (doseq [line ["INSTALL CMS MAIN ABC" "INSTALL VSAM MAIN 291 LAB291 4 LAB.CAT" "CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 8 MAIN"
                 "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN"
                 "INSTALL VSAM VSE 151 VSAM01 4 DOS.CAT"]]
    (cp/admin! h line))
   (allocate-lab h root "MVSG")
   (assert (try (allocate-lab h root "MVSG") false (catch Exception e (= "LAB.BATCH already exists" (.getMessage e)))))
   (let [main (a/login h "MAIN") c #(cp/command! h main %)
         put (fn [dir name ext] (cp/write-member! h main (str name " " ext " A") (slurp (str dir "/" name "." ext))))
         g (a/login h "MVSG") pw (.toCharArray (str (java.util.UUID/randomUUID)))
         m (atom {:cp h :phase :running}) tso #(es/issue! m % (fn [f] (f pw)))
         stage (fn [id]
                 (let [ds (str id ".EXEC")]
                   (tso (str "ALLOC FI(SRC) DA(" ds ") NEW RECFM(V) LRECL(100)"))
                   (doseq [line (s/split-lines (slurp (str "MVS/TSO/" ds)))] (tso (str "APPEND " ds " " line)))
                   (tso "FREE FI(SRC)")
                   (tso (str "EXEC " id))))
         vse (fn [job] (put "VSE" job "JCL")
               (let [r (c (str "SUBMIT " job " JCL A TO VSE"))] (assert (= 0 (:rc r)) (str r (c "RECEIVE VSE"))))
               (let [r (c "RECEIVE VSE")] (println job r) r))
         mvs (fn [job] (put "MVS" job "JCL")
               (let [id (:id (c (str "SUBMIT " job " JCL A TO MVSG")))]
                 (loop [n 500]
                   (let [r (c (str "RECEIVE MVS MVSG " id))]
                     (if (and (:active r) (pos? n)) (do (Thread/sleep 20) (recur (dec n)))
                       (do (println job r) (assert (= 0 (:rc r))) r))))))]
    (cp/command! h g "IPL 250")
    (cp/tso! h "MVSG" :init g "ADMIN" pw)
    (tso "TSO MVSG ADMIN")
    (println (tso "VSAM DEFINE LAB.KEY"))
    (println (tso "VSAM LISTCAT"))
    (let [r (stage "RKEY")] (println r) (contains! r "0199REXX"))
    (let [stage-asm (fn [id]
                      (tso (str "ALLOC FI(SRC) DA(" id ") NEW RECFM(V) LRECL(100)"))
                      (doseq [line (s/split-lines (slurp (str "MVS/TSO/" id ".ASM")))]
                        (tso (str "APPEND " id " " line)))
                      (tso "FREE FI(SRC)"))]
      (stage-asm "AVSAM")
      (println (tso "ASM AVSAM LAB.KEY"))
      (contains! (tso "VSAM GET LAB.KEY 0188") "0188HARRY")
      (println (c "VSAM 291 DEFINE CLUSTER (NAME(LAB.TEST) INDEXED KEYS(4 0) RECORDSIZE(8 40))"))
      (put "CMS" "VCRUD" "EXEC")
      (put "CMS" "AVSAM" "ASSEMBLE")
      (c "ASSEMBLE AVSAM")
      (let [r (c "RUN AVSAM")] (println r) (contains! r "0001SECOND"))
      (when (= ["sql"] (vec *command-line-args*))
        (stage "RTXLAB")
        (stage-asm "ASQL")
        (let [r (tso "ASM ASQL")] (println r) (contains! r "AFTER 42"))
        (put "CMS" "RTXLAB" "EXEC")
        (put "CMS" "ASQL" "ASSEMBLE")
        (c "ASSEMBLE ASQL")
        (let [r (c "RUN ASQL")] (println r) (contains! r "AFTER 42"))
        (put "VSE" "ASQL" "ASSEMBLE")
        (put "CMS" "FROMVS" "EXEC")
        (contains! (vse "ASQLV") "AFTER 42")))
    (contains! (vse "ALLOCF") "LAB.KEY")
    (put "VSE" "VCLIENT" "ASSEMBLE")
    (contains! (vse "ASMFILE") "0001HARRY")
    (doseq [[l ext] [["C" "C"] ["B" "COBOL"] ["P" "PLI"] ["F" "FORTRAN"]]]
      (put "CMS" (str "KEY" l) ext)
      (contains! (vse (str "KEY" l "V")) "A103BBNEXT")
      (contains! (mvs (str "KEY" l "M")) "0103BBNEXT"))
    (when (= ["sql"] (vec *command-line-args*))
      (contains! (stage "RCREATE") "AFTER 57")
      (doseq [[l ext] [["C" "C"] ["B" "COBOL"] ["P" "PLI"] ["F" "FORTRAN"]]]
        (put "CMS" (str l "CRUD") ext)
        (contains! (vse (str l "CRUDV")) "AFTER 57")
        (contains! (mvs (str l "CRUDM")) "AFTER 57")))))))
(println :guest-examples-pass)
(shutdown-agents)
