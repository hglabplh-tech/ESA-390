;; C90-835.md
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.c90 :as c])
(import '(esa390.c GuestC CImage))
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (let [disk (str root "/data")]
       (d/format! disk :fba "SCR001" 2048)
       (cp/register! h "SCR" :fba disk)
       (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 2044 RW")
       (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
             run (fn [line expected]
                   (let [result (cmd line)]
                     (println line (select-keys result [:rc :response]))
                     (assert (= 0 (:rc result)))
                     (assert (= expected (mapv s/trim (:response result))))))]
         (cmd "CMSFORMAT 191")
         (cmd "ACCESS 191 A")
         (doseq [[name ft] [["CTAB835" "C"] ["CFUN835" "H"] ["CMAIN835" "C"] ["CLIB835" "C"] ["CNUM835" "C"]]]
           (cmd (str "WRITE " name " " ft " A " (slurp (str "CMS/" name "." ft)))))
         (doseq [line ["CC CTAB835 A" "CC CNUM835 A" "CC CMAIN835 A (CPP" "CC CMAIN835 A (OBJECT"
                       "CC CLIB835 A (OBJECT" "CLINK DEMO835 A CMAIN835 CLIB835"]]
           (println line (cmd line)))
         (run "CRUN CTAB835 A" ["10"])
         (run "CRUN CNUM835 A" ["4 4 4 8 4" "0.125 1.2500"])
         (run "CRUN DEMO835 A" ["12 1"])
         (let [old (cmd "TYPE DEMO835 ASSEMBLE A")]
           (doseq [line ["CLINK DEMO835 A CMAIN835" "CLINK DEMO835 A CMAIN835 CLIB835 CLIB835"]]
             (let [error (try (cmd line) nil (catch Exception e (.getMessage e)))]
               (println line error)
               (assert (seq error))
               (assert (= old (cmd "TYPE DEMO835 ASSEMBLE A"))))))
         (let [src (str "int main(void){int i=0;\n" (apply str (repeat 11000 "i=i+1;\n"))
                        "printf(\"%d\\n\",i);return 0;}")]
           (cmd (str "WRITE CBIG835 C A " src))
           (cmd "CC CBIG835 A")
           (run "CRUN CBIG835 A" ["11000"])))))))
(doseq [src ["int main(void){goto absent;}" "int main(void){switch(1){case 1:break;case 1:break;}}"
             "int f(int); double f(int x){return 1.0;} int main(void){return 0;}"
             "int main(void){return unknown(2);}"]]
  (let [err (try (GuestC. src) nil (catch Exception e (.getMessage e)))]
    (println "Rejected:" err)
    (assert (seq err))))
(assert (try (c/preprocess "#include \"../input.h\"" (fn [_] (throw (AssertionError.)))) false (catch Exception _ true)))
(println "C90 integration passed")
(shutdown-agents)
