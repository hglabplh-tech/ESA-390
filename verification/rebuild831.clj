;; CMS-BUILD.md
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[clojure.java.io :as io] '[clojure.string :as s])
(with-open [h (cp/open! (System/getenv "LAB"))]
 (cp/admin! h "CREATE USER SCHOLAR 1M")
 (cp/admin! h "INSTALL CMS SCHOLAR AB")
 (cp/admin! h "CREATE USER MTEST 1M")
 (cp/admin! h "INSTALL MVS MTEST 250 RES832 4 MAIN")
 (let [t (a/login h "MAIN") u (a/login h "SCHOLAR") m (a/login h "MTEST")
       main #(cp/command! h t %) cmd #(cp/command! h u %) os #(cp/command! h m %)
       build (fn [issue mode]
               (let [load (str "BUILD EXEC " mode)]
                 (println (issue (str "EXECLOAD " load)))
                 (let [r (issue (str "EXEC BUILD " mode " B NEW"))]
                   (println (:output r))
                   (assert (= 0 (:rc r)))
                   (assert (= (str "BUILD COMPLETE ON " (if (= mode "P") "B" "C")) (last (:output r)))))
                 (try (let [r (issue (str "EXEC BUILD " mode " B NEW"))]
                        (println (select-keys r [:rc :output]))
                        (assert (not= 0 (:rc r))))
                      (catch Exception e (println (.getMessage e)) (assert (s/includes? (.getMessage e) "Target exists"))))
                 (println (issue (str "EXECDROP " load)))))
       normalize (fn [id data]
                   (let [rt (= id "IHIFSAIN TEXT")
                         tokens (s/split data #" " (if rt 2 3))
                         [body symbols] (s/split (last tokens) #"\n" 2)
                         raw (.decode (java.util.Base64/getDecoder) ^String body)
                         decoded (String. raw "Cp037")
                         stamp #"\d\d/\d\d/\d\d \d\d\.\d\d"]
                     [(butlast tokens) symbols
                      (if rt
                        (do (assert (#{"IHIFSARA" "IHIFSA  "} (subs decoded 16 24)))
                            (str (subs decoded 0 16) (subs decoded 24)))
                        (do (assert (= 8 (count (re-seq stamp decoded))))
                            (s/replace decoded stamp "timestamp")))]))
       cards (fn [text] (s/join "\n" (map #(apply str %) (partition-all 72 (.encodeToString (java.util.Base64/getEncoder) (.getBytes text "UTF-8"))))))]
   (doseq [id ["ALGOL MODULE" "ALGMVS MODULE" "IHIFSAIN TEXT"]]
     (assert (empty? (main (str "FILELIST " id " C")))))
   (build main "C")
   (when-let [out (System/getenv "EXPORT832")]
     (java.nio.file.Files/copy (.toPath (io/file (get-in @(:state h) [:volumes "B00001" :path]))) (.toPath (io/file out)) (make-array java.nio.file.CopyOption 0)))
   (doseq [id ["ALGOL MODULE" "ALGMVS MODULE" "IHIFSAIN TEXT"]]
     (let [data (main (str "TYPE " id " C"))]
       (assert (= data (cmd (str "TYPE " id " P"))))
       (if (= id "IHIFSAIN TEXT") (assert (= 37 (count (s/split-lines data)))) (assert (seq (normalize id data))))
       (println id (count data) "verified")))
   (doseq [[f expected] [["INPUT" "+123"] ["PROC" nil] ["OUTPUT" "+42"]
                         ["SQRT" 3] ["SIN" (Math/sin 0.5)] ["COS" (Math/cos 0.5)]
                         ["EXP" (Math/exp 1.0)] ["LOG" (Math/log 2.0)]
                         ["ATAN" (Math/atan 1.0)] ["POWER" 8]]]
     (#'cp/cms-command h u (str "WRITE " f " ALGOL A") (slurp (str "guest/algol/" f ".ALGOL")))
     (assert (= 0 (:rc (cmd (str "ALGOL " f)))))
     (when (= f "INPUT")
       (#'cp/cms-command h u "WRITE NUMBER DATA A" " 123;")
       (cmd "FILEDEF SYSIN DISK NUMBER DATA A"))
     (when (string? expected) (cmd (str "FILEDEF ALGLDD01 DISK " f " DATA A")))
     (let [r (cmd (str "RUN " f))]
       (println f (select-keys r [:rc :steps :fpr]))
       (assert (= 0 (:rc r)))
       (when (number? expected)
         (assert (< (Math/abs (- (double expected) (double (first (:fpr r))))) 1e-5)))
       (when (string? expected)
         (let [data (cmd (str "TYPE " f " DATA A"))]
           (println "ALGLDD01" data)
           (assert (= expected (s/trim data))))
         (cmd "FINIS ALGLDD01")
         (cmd "FINIS SYSIN"))))
       (doseq [f ["MINIMAL" "ASSIGN" "REAL" "LOOP" "INVALID"]]
         (#'cp/cms-command h u (str "WRITE " f " ALGOL A") (slurp (str "guest/algol/" f ".ALGOL")))
         (let [bad (= f "INVALID") result (cmd (str "ALGOL " f))]
           (println f result)
           (assert (= (if bad 8 0) (:rc result)))
           (if bad
             (assert (s/includes? (cmd "TYPE INVALID LISTING A") "IEX081I"))
             (do
               (assert (zero? (:rc (cmd (str "LOAD " f)))))
               (doseq [op ["START" (str "RUN " f)]]
                 (let [r (cmd op)]
                   (println f op (:rc r) (:steps r))
                   (assert (zero? (:rc r)))
                   (when (= f "REAL") (assert (== 10 (first (:fpr r)))))))))))
       (assert (= 12 (:rc (cmd "ALGOL LOOP"))))
   (let [jcl (str "//DEMO JOB\n//BUILD EXEC PGM=ALGMVS\n//STEPLIB DD *\n" (cards (main "TYPE ALGMVS MODULE C"))
                  "\n/*\n//SYSPRINT DD SYSOUT=*\n//SYSIN DD *\n" (s/trimr (slurp "guest/algol/LOOP.ALGOL"))
                  "\n/*\n//GO EXEC PGM=LOADER\n//IHIFSAIN DD *\n" (cards (main "TYPE IHIFSAIN TEXT C")) "\n/*")]
     (#'cp/cms-command h t "WRITE ALGLOOP JCL C" jcl)
     (println (os "IPL 250"))
     (let [job (main "SUBMIT ALGLOOP JCL C TO MTEST")]
       (loop [left 900]
         (let [r (os (str "D JOB " (:id job)))]
           (if (:active r)
             (do (assert (pos? left)) (Thread/sleep 100) (recur (dec left)))
             (do (println (dissoc r :output)) (assert (= [0 0] (mapv :rc (:steps r))))))))))
   (build cmd "P")
   (doseq [id ["ALGOL MODULE" "ALGMVS MODULE" "IHIFSAIN TEXT"]]
     (when-not (= id "IHIFSAIN TEXT") (assert (= (normalize id (cmd (str "TYPE " id " P"))) (normalize id (cmd (str "TYPE " id " B")))))))
   (println "Shared and private rebuild passed")))
(shutdown-agents)
