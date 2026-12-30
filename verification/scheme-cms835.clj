;; C90-835.md
(require '[clojure.string :as s] '[esa390.cp :as cp] '[esa390.classic :as d]
         '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(let [read-c #(slurp (str (first *command-line-args*) "/c/" %))
      vm (read-c "scheme48vm-32.c")
      adapted (-> vm (s/replace "prescheme.h" "PRE.H") (s/replace "scheme48vm-prelude.h" "VM.H"))
      pre (s/join "\n" (subvec (vec (s/split-lines (read-c "prescheme.h"))) 52 98))
      macros (s/join "\n" (filter #(s/starts-with? % "#define") (s/split-lines (read-c "scheme48vm-prelude.h"))))]
  (assert (= 723015 (count vm)) "Expected Scheme 48 1.9.3 source")
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 16384)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 16380 RW")
         (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
               put #(cp/write-member! h token %1 %2)]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (put "PRE H A" pre)
           (put "VM H A" macros)
           (put "S48VM C A" adapted)
           (doseq [line ["CC S48VM A (CPP" "CC S48VM A (OBJECT"]]
             (println line (cmd line)))
           (doseq [ft ["I" "COBJ"]]
             (let [body (cmd (str "TYPE S48VM " ft " A"))]
               (println ft (count body))
               (assert (> (count body) 600000))))
           (put "GLUE C A" (read-c "fake/glue.c"))
           (put "ENVIRON C A" (read-c "fake/environ.c"))
           (put "PROBE C A" "extern char **s48_bogus_environ; long s48_call_native_procedure(long,long); int main(void){return s48_bogus_environ!=0 || s48_call_native_procedure(1,2)!=3;}")
           (doseq [line ["CC GLUE A (OBJECT" "CC ENVIRON A (OBJECT" "CC PROBE A (OBJECT"
                         "CLINK CHECK A GLUE ENVIRON PROBE"]]
             (println line (cmd line)))
           (let [r (cmd "CRUN CHECK A")]
             (println "CRUN CHECK A" (:rc r))
             (assert (zero? (:rc r))))
           (let [result (try (cmd "CLINK SCHEME A S48VM GLUE ENVIRON PROBE") nil (catch Exception e (.getMessage e)))]
             (assert (and result (s/includes? result "Unknown functions") (s/includes? result "s48_collect")))
             (println "Whole VM incomplete, linker diagnostic:" result))))))))
(shutdown-agents)
