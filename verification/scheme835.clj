;; C90-835.md
(require '[clojure.string :as s] '[esa390.c90 :as c] '[esa390.cp :as cp]
         '[esa390.classic :as d] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(import '(esa390.c GuestC Heap Streams$Device))
(let [path (str (first *command-line-args*) "/c/")
      read-c #(slurp (str path %))
      vm (read-c "scheme48vm-32.c")
      header (read-c "prescheme.h")
      lines (fn [text first last] (s/join "\n" (subvec (vec (s/split-lines text)) (dec first) last)))
      unit (fn [name src] (GuestC/object name (c/preprocess src (constantly nil))))
      glue (unit "GLUE" (read-c "fake/glue.c"))
      env (unit "ENVIRON" (read-c "fake/environ.c"))
      code (s/join "\n" [(lines header 69 69) (lines header 98 98) (lines vm 17 21)
                         (lines vm 160 161) (lines vm 176 177) (lines vm 181 181)
                         (lines vm 226 546)
                         "int main(void){
                           char data[8],shortbuf;long n,scalar,used;
                           if(s48_call_native_procedure(0,0)!=3)return 1;
                           if(s48_invoke_native_continuation(0,0)!=3)return 2;
                           if(s48_jump_to_native_address(0,0)!=3)return 3;
                           s48_init_asm_glue();
                           if(s48_bogus_environ!=NULL)return 4;
                           if(!add_more_channels(2)||Snumber_of_channelsS!=8)return 5;
                           Svm_channelsS[1]=42;
                           if(!add_more_channels(20)||Snumber_of_channelsS!=21||Svm_channelsS[1]!=42)return 6;
                           if(!add_external_event_types(5)||Sevent_typesS[4]->uid!=4)return 7;
                           if(!encode_scalar_valueUutf_8(8364,data,8,&shortbuf,&n))return 8;
                           if(shortbuf||n!=3||data[0]!=226||data[1]!=130||data[2]!=172)return 9;
                           encode_scalar_valueUutf_8(8364,data,2,&shortbuf,&n);
                           if(!shortbuf||n!=3)return 10;
                           encode_scalar_valueUutf_16le(128512,data,8,&shortbuf,&n);
                           if(n!=4||data[0]!=61||data[1]!=216||data[2]!=0||data[3]!=222)return 11;
                           decode_scalar_valueUutf_16le(data,4,&shortbuf,&scalar,&used);
                           if(scalar!=128512||used!=4)return 12;
                           encode_scalar_valueUutf_16be(128512,data,8,&shortbuf,&n);
                           if(n!=4||data[0]!=216||data[1]!=61||data[2]!=222||data[3]!=0)return 13;
                           decode_scalar_valueUutf_16be(data,4,&shortbuf,&scalar,&used);
                           if(scalar!=128512||used!=4)return 14;
                           return 0;}"])
      program (str glue "\n" env "\n" (unit "VMTEST" code))
      driver (reify Streams$Device (transfer [_ _ _ _] (byte-array 0)))
      cancel (reify java.util.function.BooleanSupplier (getAsBoolean [_] false))]
  (println "VM input" (count vm) "characters. Unmodified macro/header build:")
  (try (unit "VM" vm) (println "compiled") (catch Exception e (println (.getMessage e))))
  (println "Two complete fallback units and VM lines 226-546")
  (println "linked listing characters" (count (c/runtime-source program :cms)))
  (let [rc (.run (GuestC. program) (Heap. 4096 1048576) driver cancel)]
    (println "Guest runtime RC" rc)
    (assert (zero? rc)))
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
           (doseq [[name body] [["GLUE" (read-c "fake/glue.c")]
                                ["ENVIRON" (read-c "fake/environ.c")]
                                ["VMTEST" code]]]
             (cp/write-member! h token (str name " C A") body)
             (println name (cmd (str "CC " name " A (OBJECT"))))
           (println "CLINK" (cmd "CLINK RUNVM A GLUE ENVIRON VMTEST"))
           (let [r (cmd "CRUN RUNVM A")]
             (println "CMS test of generated functions RC" (:rc r))
             (assert (zero? (:rc r))))))))))
(shutdown-agents)
