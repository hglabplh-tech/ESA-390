;; See EXTENSIONS.md in the project root.
;; extensions_test.clj — Mixed workers, controller and graphics regression checks.
(ns esa390.extensions-test
  (:require [esa390.login :as signin] [esa390.rexx.runtime :as rx] [esa390.cms.script :as script] [esa390.c90 :as c90] [esa390.cdevices :as cd] [esa390.vsam :as vs] [esa390.dasd :as d] [clojure.test :refer :all] [esa390.es9000 :as es] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]] [esa390.cp :as cp]
            [esa390.controller3270 :as ctl] [esa390.subsystem3270 :as t]
            [esa390.mvs.supervisor :as sup] [clojure.string :as s]))


(deftest ^{:doc "Exercise mixed operations across processor configurations."} mixed
  (doseq [n [1 2 4]]
    (let [r (sup/execute (slurp "MVS/PTHREAD.ASSEMBLE") 1048576 println (constantly false) {:cpus n})]
      (is (= [0 3 1] ((juxt :rc :tasks :pthreads) r))))))


(deftest ^{:doc "Run a client against a loopback controller."} loopback
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           cmd #(es/issue! m % nil)]
       (try
         (cmd "POWER ON") (cmd "IPL 249")
         (cp/password! (:cp @m) "MAIN" (char-array "temporary-passphrase"))
         (cmd "NET3270 START 0")
         (with-open [socket (ctl/connect "127.0.0.1" (get-in @m [:listener :port]))]
           (let [in (java.io.DataInputStream. (.getInputStream socket))
                 out (java.io.DataOutputStream. (.getOutputStream socket))
                 screen (atom (t/blank))
                 send! (fn [event] (when-let [v (ctl/exchange in out event)] (reset! screen v)))
                 hit #(send! [% (char 0) false false])
                 type! (fn [text] (doseq [c text] (send! [0 c false false])))
                 wait! (fn [pred] (loop [n 200]
                                    (send! nil)
                                    (cond (pred @screen) true (zero? n) (throw (ex-info "Terminal timeout" {:first (first (t/display @screen))}))
                                          :else (do (Thread/sleep 20) (recur (dec n))))))]
             (is (wait! #(s/includes? (str (t/display %)) "UserID")))
             (hit 10)
             (is (wait! #(= 1761 (:cursor %))))
             (type! "QUERY USERID") (hit 10)
             (is (wait! #(s/includes? (str (t/display %)) "NOT LOGGED ON")))
             (type! "CMS FILELIST") (hit 10)
             (is (wait! #(s/includes? (str (t/display %)) "UNKNOWN CP COMMAND")))
             (type! "LOGON") (hit 10)
             (is (wait! #(s/includes? (str (t/display %)) "UserID")))
             (type! "MAIN") (hit 9) (type! "temporary-passphrase")
             (is (not (s/includes? (String. (byte-array (map unchecked-byte (:cells @screen))) "Cp037") "temporary")))
             (hit 10)
             (is (wait! #(s/includes? (str (t/display %)) "MAIN  CMS READY")))
             (type! "EXEC GRAPH") (hit 10)
             (is (wait! #(seq (:graphics %))))
             (is (= 5 (count (:graphics @screen))))
             (hit 10)
             (is (wait! #(s/includes? (str (t/display %)) "ENTER")))
             (is (some #(s/includes? % "CMS") (:lines (ctl/printer (t/blank) (ctl/stream @screen)))))))
         (finally (es/stop! m)))))))


(deftest ^{:doc "Compile and execute guest C when a compiler is configured."} guest-c
  (when (System/getProperty "esa390.cc")
    (sandbox
     (fn [root]
       (with-open [host (cp/open! (lab/create! (str root "/data")))]
         (let [pass (char-array "temporary-passphrase")
               _ (cp/password! host "MAIN" pass)
               token (cp/logon! host "MAIN" pass)
               cmd #(cp/command! host token %)]
           (cmd "CC CDEMO A")
           (let [reply (cmd "CRUN CDEMO A")]
             (is (= 10 (:rc reply)))
             (is (= :rexx (get-in reply [:response :language]))))
           (cmd "WRITE SIMPLE C A int main(void) { return 7; }")
           (cmd "CC SIMPLE A (GNU")
           (is (s/includes? (cmd "TYPE SIMPLE GNUASM A") ".machinemode"))
           (cmd "WRITE CALLSVC C A int main(void) { svc(246,0,0); return 42; }")
           (cmd "CC CALLSVC A")
           (is (s/includes? (cmd "TYPE CALLSVC ASSEMBLE A") "SVC 246"))
           (is (not= 42 (:rc (cmd "CRUN CALLSVC A"))))))))))


(deftest ^{:doc "Exercise printer output through the service interface."} printer-svc
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)]
         (cp/execute! host tok "PRINTME CSECT\n USING PRINTME,12\n LHI 0,7\n LA 1,DATA\n SVC 253\n SVC 246\nDATA DC X'F5C2C8C5D3D3D6'\n END PRINTME")
         (is (= "HELLO" (first (:lines (cp/command! host tok "READ PRT"))))))))))


(deftest ^{:doc "Check C program execution across guest environments."} cross-guest-c
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/cross"))
           pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! home)]
         (doseq [id ["MAIN" "VSE" "MVSG"]]
           (when-not (= id "MAIN") (cp/admin! host (str "CREATE USER " id " 1M")))
           (cp/password! host id pw))
         (cp/admin! host "INSTALL VSE VSE 150 VSE001 8 MAIN")
         (cp/admin! host "INSTALL MVS MVSG 250 MVS001 4 MAIN")
         (let [token (cp/logon! host "MAIN" pw)
               cms #(cp/command! host token %)
               vse-id (cp/logon! host "VSE" pw)
               vse #(cp/command! host vse-id %)
               owner (cp/logon! host "MVSG" pw)
               mvs #(cp/command! host owner %)
               m (atom {:cp host :phase :running})
               tso #(es/issue! m % (fn [f] (f pw)))]
           (is (thrown? Exception (cms "CICS RUN CICSC")))
           (cp/admin! host "INSTALL CICS VSE")
           (is (thrown? Exception (cms "CICS RUN CICSC TO MVSG")))
           (doseq [line ["CICS RUN CICSC" "CMS CICS RUN CICSC TO VSE"]]
             (let [r (cms line)]
               (is (= [0 "VSE"] ((juxt :rc :vse) r)))
               (is (some #{"Hello from CICS"} (:output r)))))
           (is (= 0 (:rc (cms "SUBMIT CICSVSE JCL A TO VSE"))))
           (is (s/includes? (cms "RECEIVE VSE") "Hello from CICS"))
           (cms "CC ASMCALL A")
           (is (= 0 (:rc (cms "CRUN ASMCALL A"))))
           (is (= 0 (:rc (cms "SUBMIT ASMIVSE JCL A TO VSE"))))
           (cms "RECEIVE VSE")
           (is (= 0 (get-in (cp/execute! host token (slurp "CMS/CALLASM.ASSEMBLE")) [:gpr 15])))
           (is (= 0 (:rc (cms "EXEC ASMSVC"))))
           (cms "CC CALLC A")
           (is (= ["REXX called from C"] (get-in (cms "CRUN CALLC A") [:response :output])))
           (is (= 0 (:rc (cms "SUBMIT CBUILD JCL A TO VSE"))))
           (is (s/includes? (cms "RECEIVE VSE") "REXX called from C"))
           (is (s/includes? (vse "CLIST CALLC") "SVC 14"))
           (is (s/includes? (vse "CC CALLC") "LNKEDT RC=0"))
           (vse "CSOURCE LOCAL int main(void) { return 5; }")
           (is (s/includes? (vse "CC LOCAL") "INSTALLED LOCAL"))
           (is (s/includes? (vse "RUN LOCAL") "RC=5"))
           (vse "CSOURCE STREAM int main(void) { printf(\"VSE %d\\n\",42); return 0; }")
           (is (s/includes? (vse "CC STREAM") "INSTALLED STREAM"))
           (is (s/includes? (vse "CRUN STREAM") "VSE 42"))
           (vse "CSOURCE LOCAL broken")
           (is (s/includes? (vse "CC LOCAL") "RC=16"))
           (is (s/includes? (vse "RUN LOCAL") "RC=5"))
           (mvs "IPL 250")
           (cp/tso! host "MVSG" :init owner "ADMIN" pw)
           (tso "TSO MVSG ADMIN")
           (is (s/includes? (tso "EXEC TRAP") "0 0 2"))
           (is (s/includes? (tso "EXEC CMDSTEM") "1 0"))
           (tso "ALLOC RETVAL.EXEC")
           (tso "WRITE RETVAL.EXEC /* REXX */ items.0=1; items.1='0007'; exit 4")
           (tso "ALLOC TEST.C")
           (tso "WRITE TEST.C int main(void){char *v[2];")
           (tso "APPEND TEST.C int rc=rexx_stem(\"RETVAL\",\"ITEMS.\",v,2);")
           (tso "APPEND TEST.C printf(\"%s\",v[0]);return rc;}")
           (tso "CC TEST.C TEST.ASM")
           (is (s/includes? (tso "CRUN TEST.ASM") "0007"))
           (doseq [member ["CICSMVS" "CLOCK" "POSIX" "NATIVE" "PROCESS" "PROCCTL" "SYNC" "SHMEM" "PIPEIPC" "MSGQUE" "ASMIX"]]
             (let [id (:id (cms (str "SUBMIT " member " JCL A TO MVSG")))]
               (loop [left 300]
                 (let [job (mvs (str "D JOB " id))]
                   (if (and (:active job) (pos? left))
                     (do (Thread/sleep 20) (recur (dec left)))
                     (do (is (= 0 (:rc job)) (str member " " job))
                         (when (= member "CICSMVS") (is (some #{"Hello from CICS"} (:output job))))))))))
           (tso "ALLOC CMSG.EXEC")
           (tso "WRITE CMSG.EXEC /* REXX */ say 'REXX called from C'; exit 0")
           (tso "ALLOC MAIN.C")
           (tso "WRITE MAIN.C int main(void) { return rexx(\"CMSG\"); }")
           (is (s/includes? (tso "CC MAIN.C MAIN.ASM") "RC=0"))
           (is (s/includes? (tso "BROWSE MAIN.ASM") "SVC 3"))
           (is (s/includes? (tso "CRUN MAIN.ASM") "REXX called from C"))
           (tso "ALLOC FI(OUT) DA(C.DATA) NEW RECFM(V) LRECL(80)")
           (tso "ALLOC DEMO.C")
           (tso "WRITE DEMO.C int main(void){FILE *f=fopen(\"DD:OUT\",\"w\");")
           (tso "APPEND DEMO.C if (!f) return 8; fprintf(f,\"TSO %d\\n\",42); return fclose(f);}")
           (tso "CC DEMO.C DEMO.ASM")
           (is (s/includes? (tso "CRUN DEMO.ASM") ":rc 0"))
           (is (s/includes? (tso "BROWSE C.DATA") "TSO 42"))
           (let [id (:id (cms "SUBMIT CIO JCL A TO MVSG"))]
             (loop [left 300]
               (let [job (mvs (str "D JOB " id))]
                 (if (and (:active job) (pos? left))
                   (do (Thread/sleep 20) (recur (dec left)))
                   (do (is (= 0 (:rc job)) (str job))
                       (is (some #{"GUEST 0042"} (:output job))))))))
           (let [id (:id (cms "SUBMIT CBATCH JCL A TO MVSG"))]
             (loop [left 300]
               (let [job (mvs (str "D JOB " id))]
                 (if (and (:active job) (pos? left))
                   (do (Thread/sleep 20) (recur (dec left)))
                   (do (is (= 0 (:rc job)))
                       (is (some #{"REXX called from C"} (:output job))))))))))
       (with-open [host (cp/open! home)]
         (let [t (cp/logon! host "VSE" pw)]
           (is (s/includes? (cp/command! host t "CRUN CALLC") "REXX called from C"))))))))


(deftest ^{:doc "Move two cards through guest FILE streams and test both allocation regions."} c-device-io
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/data")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             token (cp/logon! host "MAIN" pw)
             cms #(cp/command! host token %)
             run (fn [n]
                   (cms (str "WRITE " n " C A " (slurp (str "CMS/" n ".C"))))
                   (cms (str "CC " n " A"))
                   (cms (str "CRUN " n " A")))]
         (cms "SPOOL PUN TO MAIN")
         (cms "PUNCH ABC|HELLO")
         (cms "SPOOL PUN TO OFF")
         (is (= {:rc 0 :response ["Copied 2 cards"]} (run "CARDS")))
         (is (= ["ABC" "HELLO"] (mapv s/trimr (:lines (cms "READ PUN")))))
         (is (= ["Cards copied: 0002"] (:lines (cms "READ PRT"))))
         (cms "FILEDEF OUT DISK SAMPLE DATA A")
         (is (= 0 (:rc (run "DDFILE"))))
         (is (= "DATA 0042\n" (cms "TYPE SAMPLE DATA A")))
         (cms "FILEDEF OUT DISK SAMPLE DATA P")
         (is (= 4 (:rc (run "DDFILE"))))
         (cms "ACCESS 191 B (RO")
         (cms "FILEDEF OUT DISK SAMPLE DATA B")
         (is (= 4 (:rc (run "DDFILE"))))
         (is (= "DATA 0042\n" (cms "TYPE SAMPLE DATA A")))
         (cp/mount-het! host token "examples/demo.het")
         (cms "WRITE TAPETST C A int main(void){ char b[4]; FILE *f=fopen(\"TAPE181\",\"rb\"); return fread(b,1,4,f)!=4 || memcmp(b,\"ABCD\",4); }")
         (cms "CC TAPETST A")
         (is (= 0 (:rc (cms "CRUN TAPETST A"))))
         (is (= 4 (:rc (run "HIGH"))))
         (cms "DEFINE STORAGE 20M")
         (let [source "TEST CSECT\n LA 0,64\n SVC 120\n LR 2,1\n SR 0,0\n SVC 120\n SVC 246\n END TEST"
               result (cp/execute! host token source)]
           (is (= 16777216 (get-in result [:gpr 2])))
           (is (zero? (get-in result [:gpr 15]))))
         (is (= {:rc 0 :response ["Result=42 63"]} (run "HIGH"))))))))


(deftest ^{:doc "Check heap exhaustion, invalid frees and VSAM stream order under a batch DD."} c-library
  (let [driver (cd/batch {} println)
        run (fn [body]
              (.run (esa390.c.GuestC. (str "int main(void){" body "}"))
                    (esa390.c.Heap. 4096 20971520) driver))]
    (is (zero? (run "char *p = malloc31(64); int rc = (int)p < 16777216; free(p); return rc;")))
    (is (zero? (run "return calloc(0x40000000,4)!=NULL || malloc24(16777216)!=NULL;")))
    (is (zero? (run "char *p=malloc(8); strcpy(p,\"ABC\"); if(realloc(p,30000000))return 1; return strcmp(p,\"ABC\");")))
    (is (thrown-with-msg? Exception #"Invalid free" (run "int *p=malloc(4);free(p);free(p);return 0;")))
    (is (thrown-with-msg? Exception #"storage violation" (run "char *p=malloc(4);memset(p,0,5);return 0;")))
    (is (zero? (run "return fopen(\"/tmp/guest.bin\",\"w\")!=NULL;"))))
  (sandbox
   (fn [root]
     (let [path (str root "/vsam.vol")]
       (d/format! path :mvs "CDEV01" 2)
       (with-open [v (d/mount path)]
         (vs/define! v {:name "CLIENTS" :org :KSDS :max 80 :keys [4 0]})
         (let [driver (cd/batch {"F" {:volume v :name "CLIENTS" :vsam true :status "OLD"}} println)
               source (str "int main(void){char buf[20];FILE *f=fopen(\"DD:F\",\"a\");"
                           "if(!f)return 1;fprintf(f,\"0002Two\\n\");if(fflush(f))return 2;"
                           "fprintf(f,\"0001One\\n\");if(fclose(f))return 3;"
                           "f=fopen(\"DD:F\",\"r\");if(!fgets(buf,20,f))return 4;"
                           "return strcmp(buf,\"0001One\\n\");}")]
           (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 65536) driver)))))))))


(deftest ^{:doc "Check anonymous CP isolation, ordered panel data and nonzero EXEC status."} guest-returns
  (is (= "NOT LOGGED ON" (signin/anonymous "QUERY USERID")))
  (is (= "RC 8 AUTHENTICATION REQUIRED" (signin/anonymous "FORCE MAIN")))
  (is (= "RC -3 UNKNOWN CP COMMAND" (signin/anonymous "CMS FILELIST A")))
  (sandbox
   (fn [root]
     (with-open [host (cp/open! (lab/create! (str root "/data")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)
             cms #(cp/command! host tok %)]
         (binding [rx/*io* {:panel-driver (fn [_ send _]
                                            (send :text "A") (send :tab) (send :text "B")
                                            (send :tab) (send :text "C") (send :press :enter))}]
           (cms "CC SHOWPAIR A")
           (cms "PANELC PAIR A AS BINARY A")
           (cms "WRITE BINSHOW C A int main(void){char *v[3]; int rc=panel(\"BINARY\",v,3); if(rc || return_count()!=3)return 9; printf(\"%s%s%s\\n\",v[0],v[1],v[2]);return 0;}")
           (cms "CC BINSHOW A")
           (is (= {:rc 0 :response ["ABC"]} (cms "CRUN BINSHOW A")))
           (is (= {:rc 0 :response ["A" "B" "C"]} (cms "CRUN SHOWPAIR A")))
           (is (= ["B" "A" "C"] (:output (cms "EXEC GETPAIR"))))
           (cms "CC STEMCALL A")
           (is (= {:rc 4 :response ["0007" "Berlin"]} (cms "CRUN STEMCALL A")))
           (is (= "1" (get-in (cms "EXEC CAPTURE") [:variables "WHO.0"])))
           (let [r (cms "EXEC CMDSTEM")]
             (is (= 0 (:rc r)))
             (is (= "1" (get-in r [:variables "WHO.0"])))
             (is (pos? (parse-long (get-in r [:variables "RESULTS.0"])))))))))))


(deftest ^{:doc "Execute MVS sample sources via the guest compiler and supervisor."} mvs-workers
  (doseq [id ["CLOCK" "POSIX" "NATIVE" "PROCESS" "PROCCTL" "SYNC" "SHMEM" "PIPEIPC" "MSGQUE"]]
    (let [listing (c90/compile-source (slurp (str "MVS/" id ".C")) false :mvs)
          driver (cd/device {:mvs true :emit println})]
      (is (= 0 (:rc (sup/execute listing 1048576 println (constantly false)
                                 {:services-extra {254 (cd/service driver)}}))) id)))
  (binding [rx/*io* {:initial-env "MVS" :default-env "COMMAND"
                     :route-command (fn [env _ _] {:rc 4 :output [env]})}]
    (is (= ["4 4 2" "MVS" "CP"] (:output (script/execute :rexx (slurp "MVS/TRAP.EXEC") [] identity))))))


(deftest ^{:doc "Verify empty and hidden fields, trap reset, bounded arrays and independent RC."} return-limits
  (let [driver (cd/device {:panel (constantly ["one" "two"])})
        code "int main(void){char *a[1]; a[0]=\"old\"; int rc=panel(\"PAIR\",a,1); return rc!=34 || return_count()!=0 || strcmp(a[0],\"old\");}"]
    (is (zero? (.run (esa390.c.GuestC. code) (esa390.c.Heap. 4096 65536) driver))))
  (is (= ["ok"] (esa390.rexx.panel/filled [{:input true :row 1 :col 1 :id 1 :hidden true}
                                            {:input true :row 2 :col 1 :id 2}
                                            {:input true :row 2 :col 4 :id 3}]
                                           {1 "secret" 2 "  " 3 "ok"} false)))
  (binding [rx/*io* {:initial-env "CMS" :default-env "COMMAND"
                     :route-command (fn [_ line _] (if (= line "BAD") {:rc 8 :error "denied"} "A\nB"))}]
    (let [r (script/execute :rexx "address cms 'PIPE CP LIST | STEM R.'; say r.2; address cms 'PIPE CP BAD | STEM R.'; exit rc" [] identity)]
      (is (= ["B"] (:output r)))
      (is (= 8 (:rc r)))
      (is (= ["1" "denied" nil] (mapv (:variables r) ["R.0" "R.1" "R.2"]))))))


(deftest ^{:doc "Verify both scalar C/assembler directions, signed results, invalid and privileged helpers."} scalar-interop
  (let [driver (cd/device {:mvs true :emit println})
        services {:services-extra {254 (cd/service driver)}}
        execute #(sup/execute % 1048576 println (constantly false) services)
        run (fn [body]
              (.run (esa390.c.GuestC. (str "int main(void){" body "}"))
                    (esa390.c.Heap. 4096 65536) driver))]
    (is (zero? (:rc (execute (c90/compile-source (slurp "CMS/ASMCALL.C") false :mvs)))))
    (is (zero? (:rc (execute (s/replace (slurp "CMS/CALLASM.ASSEMBLE") "SVC 246" "SVC 3")))))
    (is (= -42 (cd/call-assembler "SUB CSECT\n LHI 15,-42\n BR 14\n END SUB" [])))
    (is (thrown? Exception (cd/call-assembler "BAD CSECT\n SVC 3\n BR 14\n END BAD" [])))
    (is (thrown? Exception (cd/call-assembler "BAD CSECT\n LHI 15,0\n END BAD" [])))
    (is (thrown? Exception (cd/call-assembler "BAD CSECT\n B BAD\n END BAD" [])))
    (is (zero? (run "int result=123; int rc=asm_call(\"BAD CSECT\\n SVC 3\\n END BAD\",0,0,&result); return rc!=8 || result!=123;")))
    (is (zero? (run "int result=123; return asm_call(\"bad\",0,17,&result)!=22 || result!=123;")))
    (is (thrown? Exception
                 (.runWithArgs (esa390.c.GuestC. "int main(int *p){return 0;}")
                               (esa390.c.Heap. 4096 65536) driver (int-array [1]))))
    (is (= -42 (.runWithArgs (esa390.c.GuestC. "int main(int a,int b){return a-b;}")
                              (esa390.c.Heap. 4096 65536) driver (int-array [1 43]))))))


(deftest ^{:doc "Check line output versus captured output and reject panel stem collisions."} rexx-data-routing
  (binding [rx/*io* {:initial-env "CMS" :default-env "COMMAND"
                     :route-command (fn [_ _ _] {:rc 4 :output ["First" "Second"]})}]
    (let [r (script/execute :rexx "address cp 'QUERY SYSTEM'; saved=rc; old=outtrap('L.'); address cp 'QUERY SYSTEM'; exit rc" [] identity)]
      (is (= ["First" "Second"] (:output r)))
      (is (= 4 (:rc r)))
      (is (= ["4" "2" "First" "Second"] (mapv (:variables r) ["SAVED" "L.0" "L.1" "L.2"])))))
  (let [r (script/execute :rexx "address panel 'SET RETURN DATA FIELD.'; exit rc" [] identity)]
    (is (= 8 (:rc r))))
  (let [driver (cd/batch {} println true (constantly "items.0=1; items.1=address(); exit 4"))
        source "int main(void){char *a[1]; int rc=rexx_stem(\"TEST\",\"ITEMS.\",a,1); return rc!=4 || strcmp(a[0],\"COMMAND\");}"]
    (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 65536) driver)))))


(deftest ^{:doc "Prove simultaneous execution of two real Java workers for each MVS C task kind."} true-c-parallelism
  (doseq [[kind create join body]
          [["POSIX" "pthread_create(&a,0,worker,(void*)1);pthread_create(&b,0,worker,(void*)2);"
            "pthread_join(a,&x)||pthread_join(b,&y)"
            "void *worker(void *n){int out; if(asm_call(\"probe\",0,0,&out))return 0;return n;}"]
           ["native" "a=mvs_attach(worker,1);b=mvs_attach(worker,2);"
            "mvs_wait(a,&x)||mvs_wait(b,&y)"
            "int worker(int n){int out;if(asm_call(\"probe\",0,0,&out))return -1;return n;}"]
           ["process" "a=mvs_spawn(worker,1);b=mvs_spawn(worker,2);"
            "mvs_waitpid(a,&x)||mvs_waitpid(b,&y)"
            "int worker(int n){int out;if(asm_call(\"probe\",0,0,&out))return -1;return n;}"]]]
    (let [barrier (java.util.concurrent.CountDownLatch. 2)
          threads (atom #{})
          main (Thread/currentThread)
          driver (reify esa390.c.Streams$Device
                   (transfer [_ _ _ _] (byte-array 0))
                   (invoke [_ _ _ _] (into-array String ["0"]))
                   (assemble [_ _ _]
                     (swap! threads conj (Thread/currentThread))
                     (.countDown barrier)
                     (if (.await barrier 3 java.util.concurrent.TimeUnit/SECONDS)
                       (int-array [42]) (int-array 0))))
          source (str body " int main(void){int a,b,x,y;" create "if(a<=0||b<=0)return 9;"
                      "if(" join ")return 8;return x!=1||y!=2;}")
          program (esa390.c.GuestC. source)]
      (is (zero? (.run program (esa390.c.Heap. 4096 1048576) driver)) kind)
      (is (= 2 (count @threads)) kind)
      (is (not (contains? @threads main)) kind)
      (doseq [t @threads] (.join ^Thread t 1000) (is (not (.isAlive ^Thread t)) kind)))))


(deftest ^{:doc "Check mutex errors, wait status, ownership, nested workers, cancellation, and cleanup."} c-worker-lifecycle
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    (is (zero? (run "int lock=0;int main(void){if(pthread_mutex_init(&lock,0))return 1;if(pthread_mutex_lock(&lock))return 2;if(pthread_mutex_trylock(&lock)!=35)return 3;if(pthread_mutex_destroy(&lock)!=16)return 4;if(pthread_mutex_unlock(&lock))return 5;if(pthread_mutex_unlock(&lock)!=1)return 6;if(pthread_mutex_destroy(&lock))return 7;return pthread_mutex_lock(&lock)!=22;}")))
    (is (zero? (run "int worker(int n){return n;}int main(void){int a=mvs_attach(worker,42);int r=0;if(mvs_waitpid(a,&r)!=3)return 1;if(mvs_wait(a,&r)||r!=42)return 2;return mvs_wait(a,&r)!=3;}")))
    (is (zero? (run "int worker(int n){int *p=0;return *p;}int main(void){int a=mvs_attach(worker,1);int status=99;return mvs_wait(a,&status)!=8||status!=99;}")))
    (is (zero? (run "int worker(int n){return n;}int parent(int n){int a=mvs_attach(worker,n);int r;if(mvs_wait(a,&r))return -1;return r;}int main(void){int a=mvs_spawn(parent,42);int r;return mvs_waitpid(a,&r)||r!=42;}")))
    (is (zero? (run "int lock=0;int worker(int n){mvs_lock(&lock);return n;}int main(void){int a=mvs_attach(worker,42);int r;if(mvs_wait(a,&r)||r!=42)return 1;return mvs_lock(&lock)!=130;}"))))
  (let [started (java.util.concurrent.CountDownLatch. 1)
        worker (atom nil)
        driver (reify esa390.c.Streams$Device
                 (transfer [_ _ _ _] (byte-array 0))
                 (invoke [_ _ _ _] (into-array String ["0"]))
                 (assemble [_ source _]
                   (if (= "worker" source)
                     (do (reset! worker (Thread/currentThread)) (.countDown started) (int-array [1]))
                     (if (.await started 3 java.util.concurrent.TimeUnit/SECONDS)
                       (int-array [1]) (int-array 0)))))
        source "int worker(int n){int r;asm_call(\"worker\",0,0,&r);while(1){mvs_sleep(10);}return n;}int main(void){int r;int tid=mvs_attach(worker,1);if(tid<0)return 8;return asm_call(\"root\",0,0,&r);}"
        p (esa390.c.GuestC. source)]
    (is (zero? (.run p (esa390.c.Heap. 4096 1048576) driver)))
    (is (some? @worker))
    (is (not (.isAlive ^Thread @worker)))))


(deftest ^{:doc "Capture host command returns in default, one-shot, configured and OUTTRAP stems."} command-stem-routing
  (doseq [env ["CMS" "MVS"]]
    (binding [rx/*io* {:initial-env env :default-env "COMMAND"
                       :route-command (fn [e c _] (case c
                                                    "EMPTY" {:rc 0 :output []}
                                                    "BAD" {:rc 12 :error "failed"}
                                                    {:rc 4 :output [e c]}))}]
      (let [src (str "address cp 'QUERY USERID'; "
                     "address cp 'SECOND' with output stem ONE.; "
                     "address command 'SET RETURN DATA RET.'; "
                     "address " env " 'FIRST'; address " env " 'BAD'; "
                     "saved=rc; say ret.0 ret.1 saved; address " env " 'EMPTY'; "
                     "address command 'SET RETURN DATA OFF'; "
                     "old=outtrap('TRAP.'); address cp 'A'; address cp 'B'; "
                     "old=outtrap('OFF'); exit saved")
            r (script/execute :rexx src [] identity)
            v (:variables r)]
        (is (= ["CP" "QUERY USERID" "1 failed 12"] (:output r)))
        (is (= 12 (:rc r)))
        (is (= ["2" "CP" "QUERY USERID"] (mapv v ["CMDRESULT.0" "CMDRESULT.1" "CMDRESULT.2"])))
        (is (= ["2" "CP" "SECOND"] (mapv v ["ONE.0" "ONE.1" "ONE.2"])))
        (is (= ["0" nil nil] (mapv v ["RET.0" "RET.1" "RET.2"])))
        (is (= ["4" "CP" "A" "CP" "B"] (mapv v ["TRAP.0" "TRAP.1" "TRAP.2" "TRAP.3" "TRAP.4"]))))))
  (binding [rx/*io* {:route-command (fn [& _] {:rc 0 :message "Ready"})}]
    (let [r (script/execute :rexx "address cp 'QUERY SYSTEM'; exit rc" [] identity)]
      (is (= [] (:output r)))
      (is (= "Ready" (get-in r [:variables "CMDRESULT.1"])))))
  (let [called (atom false)]
    (binding [rx/*io* {:route-command (fn [& _] (reset! called true) {:rc 0})}]
      (is (= 8 (:rc (script/execute :rexx "address cp 'BAD' with output stem FIELD.; exit rc" [] identity))))
      (is (false? @called)))))


(deftest ^{:doc "Bound outstanding C tasks and interrupt a running worker when the owning job is cancelled."} c-worker-bounds
  (let [driver (cd/device {:mvs true :emit println})
        source "int lock=0;int worker(int n){if(mvs_lock(&lock))return -1;mvs_unlock(&lock);return n;}int main(void){int ids[16];int i,r;if(mvs_lock(&lock))return 1;for(i=0;i<16;i++){ids[i]=mvs_attach(worker,i);if(ids[i]<0)return 2;}if(mvs_attach(worker,0)!=-1)return 3;if(mvs_unlock(&lock))return 4;for(i=0;i<16;i++){if(mvs_wait(ids[i],&r)||r!=i)return 5;}return 0;}"]
    (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) driver))))
  (let [cancelled (atom false)
        thread (atom nil)
        driver (reify esa390.c.Streams$Device
                 (transfer [_ _ _ _] (byte-array 0))
                 (invoke [_ _ _ _] (into-array String ["0"]))
                 (assemble [_ _ _]
                   (reset! thread (Thread/currentThread))
                   (reset! cancelled true)
                   (int-array [0])))
        source "int worker(int n){int r;asm_call(\"probe\",0,0,&r);while(1){mvs_sleep(10);}return n;}int main(void){int a=mvs_attach(worker,1);int status;return mvs_wait(a,&status);}"
        p (esa390.c.GuestC. source)]
    (is (= 4 (.run p (esa390.c.Heap. 4096 1048576) driver
                   (reify java.util.function.BooleanSupplier (getAsBoolean [_] @cancelled)))))
    (is (some? @thread))
    (is (not (.isAlive ^Thread @thread)))))


(deftest ^{:doc "Process suspend acknowledges all member threads, resume restarts progress, and kill reaps the address space."} process-control
  (let [progress (java.util.concurrent.atomic.AtomicInteger.)
        children (atom #{})
        driver (reify esa390.c.Streams$Device
                 (transfer [_ _ _ _] (byte-array 0))
                 (invoke [_ _ _ _] (into-array String ["0"]))
                 (assemble [_ source _]
                   (case source
                     "step" (do (swap! children conj (Thread/currentThread))
                                (int-array [(.incrementAndGet progress)]))
                     "members" (int-array [(count @children)])
                     "count" (int-array [(.get progress)]))))
        source (str
                "int step(int n){int r;while(1){asm_call(\"step\",0,0,&r);mvs_sleep(1);}return n;}"
                "int proc(int n){int t=mvs_attach(step,n);return step(n);}"
                "int main(void){int p,s,r,a,b,i;p=mvs_spawn(proc,0);if(p<1)return 1;"
                "for(i=0;i<2000;i++){asm_call(\"members\",0,0,&r);if(r==2)break;mvs_sleep(1);}"
                "if(r!=2||mvs_suspend(p))return 2;"
                "for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_SUSPENDED)break;mvs_sleep(1);}"
                "if(s!=MVS_SUSPENDED)return 3;asm_call(\"count\",0,0,&a);mvs_sleep(80);"
                "asm_call(\"count\",0,0,&b);if(a!=b)return 4;"
                "if(mvs_resume(p))return 5;"
                "for(i=0;i<2000;i++){asm_call(\"count\",0,0,&b);if(b>a)break;mvs_sleep(1);}"
                "if(b<=a||mvs_suspend(p))return 6;"
                "for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_SUSPENDED)break;mvs_sleep(1);}"
                "if(s!=MVS_SUSPENDED||mvs_kill(p))return 7;"
                "for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_KILLED)break;mvs_sleep(1);}"
                "if(s!=MVS_KILLED||r!=137||mvs_resume(p)!=3)return 8;"
                "if(mvs_waitpid(p,&r)||r!=137)return 9;"
                "return mvs_status(p,&s,&r)!=3;}")]
    (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) driver)))
    (is (= 2 (count @children)))
    (doseq [t @children] (.join ^Thread t 1000) (is (not (.isAlive ^Thread t)))))
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    (is (zero? (run "int f(int x){return x;}int main(void){int p=mvs_spawn(f,42);int s,r,i;for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_EXITED)break;mvs_sleep(1);}if(s!=MVS_EXITED||r!=42||mvs_kill(p)!=3)return 1;return mvs_waitpid(p,&r)||r!=42;}")))
    (is (zero? (run "int f(int x){int *p=0;return *p;}int main(void){int p=mvs_spawn(f,42);int s,r=0,i;for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_FAILED)break;mvs_sleep(1);}if(s!=MVS_FAILED||r!=8)return 1;r=99;return mvs_waitpid(p,&r)!=8||r!=99;}")))
    (is (zero? (run "int f(int x){while(1)mvs_sleep(20);return x;}int main(void){int p=mvs_attach(f,0);return mvs_suspend(p)!=3||mvs_kill(0)!=3||mvs_resume(p)!=3;}")))))


(deftest ^{:doc "Check semaphore counts and errors, and condition broadcast with mutex reacquisition."} synchronization
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    (is (zero? (run (slurp "MVS/SYNC.C"))))
    (is (zero? (run "sem_t s;int main(void){int n;if(sem_init(&s,1,1)!=22)return 1;if(sem_init(&s,0,2)||sem_wait(&s)||sem_trywait(&s))return 2;if(sem_trywait(&s)!=11||sem_getvalue(&s,&n)||n)return 3;if(sem_post(&s)||sem_getvalue(&s,&n)||n!=1)return 4;if(sem_destroy(&s)||sem_post(&s)!=22)return 5;if(sem_init(&s,0,2147483647)||sem_post(&s)!=75)return 6;return sem_destroy(&s);}")))
    (is (zero? (run (str "pthread_mutex_t m=0;pthread_cond_t c=0;sem_t entered;int go=0,done=0;"
                        "void *w(void *x){pthread_mutex_lock(&m);sem_post(&entered);while(!go){if(pthread_cond_wait(&c,&m))return (void*)1;}done++;if(pthread_mutex_unlock(&m))return (void*)2;return x;}"
                        "int main(void){pthread_t a,b;void *r,*s;if(sem_init(&entered,0,0))return 1;"
                        "if(pthread_create(&a,0,w,0)||pthread_create(&b,0,w,0))return 2;"
                        "sem_wait(&entered);sem_wait(&entered);pthread_mutex_lock(&m);"
                        "if(pthread_cond_destroy(&c)!=16)return 3;go=1;pthread_cond_broadcast(&c);pthread_mutex_unlock(&m);"
                        "if(pthread_join(a,&r)||pthread_join(b,&s)||r||s||done!=2)return 4;"
                        "if(pthread_cond_wait(&c,&m)!=1||pthread_cond_destroy(&c))return 5;"
                        "if(pthread_cond_init(&c,0)||pthread_cond_destroy(&c))return 6;return sem_destroy(&entered);}"))))))


(deftest ^{:doc "A process suspended during a semaphore or condition wait acknowledges suspension and kills cleanly."} blocked-process-control
  (doseq [wait-code ["sem_wait(&gate);" "pthread_mutex_lock(&lock);pthread_cond_wait(&cv,&lock);"]]
    (let [entered (java.util.concurrent.CountDownLatch. 1)
          child (atom nil)
          driver (reify esa390.c.Streams$Device
                   (transfer [_ _ _ _] (byte-array 0))
                   (invoke [_ _ _ _] (into-array String ["0"]))
                   (assemble [_ source _]
                     (if (= source "enter")
                       (do (reset! child (Thread/currentThread)) (.countDown entered) (int-array [0]))
                       (if (.await entered 3 java.util.concurrent.TimeUnit/SECONDS) (int-array [0]) (int-array 0)))))
          source (str "sem_t gate;pthread_mutex_t lock=0;pthread_cond_t cv=0;"
                      "int proc(int x){int n;sem_init(&gate,0,0);asm_call(\"enter\",0,0,&n);"
                      wait-code "return 99;}"
                      "int main(void){int p=mvs_spawn(proc,0);int n,s,r,i;"
                      "if(asm_call(\"await\",0,0,&n))return 1;mvs_sleep(30);"
                      "if(mvs_suspend(p))return 2;"
                      "for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_SUSPENDED)break;mvs_sleep(1);}"
                      "if(s!=MVS_SUSPENDED||mvs_kill(p))return 3;"
                      "return mvs_waitpid(p,&r)||r!=137;}")]
      (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) driver)))
      (is (some? @child))
      (when @child (.join ^Thread @child 1000) (is (not (.isAlive ^Thread @child)))))))


(deftest ^{:doc "Run independent C processes against shared pages, checking CAS, mapped address isolation and removal lifetime."} ipc-shared-memory
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 16777216) driver)]
    (is (zero? (run (slurp "MVS/SHMEM.C"))))
    (is (zero? (run (str
                    "int child(int id){int *p;void *space=malloc24(128);p=mvs_shm_attach(id);"
                    "if(!p||p[1]!=42)return 1;"
                    "if((int)p==p[0]||mvs_shm_destroy(id)!=1)return 2;"
                    "p[2]=84;if(mvs_shm_cas(id,1,0,1)!=-22)return 3;"
                    "if(mvs_shm_cas(id,4,43,9)!=0)return 4;"
                    "free(space);return 0;}"
                    "int main(void){int id=mvs_shm_create(12);int *p=mvs_shm_attach(id);int t,r;"
                    "if(!p||mvs_shm_attach(id)!=p)return 1;p[0]=(int)p;p[1]=42;"
                    "t=mvs_spawn(child,id);if(mvs_waitpid(t,&r)||r)return 2;"
                    "if(p[2]!=84||p[1]!=42)return 3;"
                    "if(mvs_shm_destroy(id)||mvs_shm_attach(id))return 4;"
                    "if(p[2]!=84||mvs_shm_detach(id))return 5;"
                    "return mvs_shm_detach(id)!=9;}"))))
    ;; Destroy with a live mapping retains its accounting until detach.
    (is (zero? (run "int main(void){int id[4];int i;int *p;for(i=0;i<4;i++){id[i]=mvs_shm_create(1048576);if(id[i]<0)return 1;}p=mvs_shm_attach(id[0]);if(!p||mvs_shm_destroy(id[0]))return 2;if(mvs_shm_create(1)!=-28)return 3;if(mvs_shm_detach(id[0]))return 4;return mvs_shm_create(1)<0;}")))
    ;; A raw heap free must not release a mapping.
    (is (thrown-with-msg? IllegalArgumentException #"Invalid free"
          (run "int main(void){int id=mvs_shm_create(4);void *p=mvs_shm_attach(id);free(p);return 0;}")))))


(deftest ^{:doc "Verify binary pipe data, ring wrap, no partial write, nonblocking backpressure, EOF and broken pipe."} ipc-pipe
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    (is (zero? (run (slurp "MVS/PIPEIPC.C"))))
    (is (zero? (run (str
                    "int main(void){int p=mvs_pipe_create(4);char a[4];char b[4];"
                    "a[0]='A';a[1]=0;a[2]='B';a[3]='C';"
                    "if(mvs_pipe_read(p,b,4,MVS_IPC_NOWAIT)!=-11)return 1;"
                    "if(mvs_pipe_write(p,a,4,0)!=4)return 2;"
                    "if(mvs_pipe_write(p,a,1,MVS_IPC_NOWAIT)!=-11)return 3;"
                    "if(mvs_pipe_read(p,0,1,0)!=-14)return 4;"
                    "if(mvs_pipe_read(p,b,2,0)!=2||b[0]!='A'||b[1])return 5;"
                    "if(mvs_pipe_write(p,a,2,0)!=2)return 6;"
                    "if(mvs_pipe_read(p,b,4,0)!=4||b[0]!='B'||b[1]!='C'||b[2]!='A'||b[3])return 7;"
                    "if(mvs_pipe_write(p,a,5,0)!=-90)return 8;"
                    "if(mvs_pipe_close(p,MVS_PIPE_WRITE)||mvs_pipe_read(p,b,1,0)!=0)return 9;"
                    "if(mvs_pipe_close(p,MVS_PIPE_READ)||mvs_pipe_close(p,MVS_PIPE_READ)!=9)return 10;"
                    "p=mvs_pipe_create(4);if(mvs_pipe_close(p,MVS_PIPE_READ))return 11;"
                    "return mvs_pipe_write(p,a,1,0)!=-32||mvs_pipe_close(p,MVS_PIPE_WRITE);}"))))
    ;; Child gets a snapshot of open rights, not the right closed before spawn.
    (is (zero? (run (str "int child(int p){char c;return mvs_pipe_write(p,&c,1,0)!=-9;}"
                         "int main(void){int p=mvs_pipe_create(4);int t,r;"
                         "if(mvs_pipe_close(p,MVS_PIPE_WRITE))return 1;"
                         "t=mvs_spawn(child,p);return mvs_waitpid(t,&r)||r;}"))))))


(deftest ^{:doc "Verify message boundaries, queue capacity, undersized receive, ACL, resource bounds and a fresh job namespace."} ipc-message-queues
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    (is (zero? (run (slurp "MVS/MSGQUE.C"))))
    (is (zero? (run (str "int child(int q){return mvs_mq_destroy(q)!=1;}"
                         "int main(void){int q=mvs_mq_create(1,3);char b[3];int t,r;"
                         "b[0]='X';b[1]=0;b[2]='Y';"
                         "if(mvs_mq_send(q,b,3,0)!=3)return 1;"
                         "if(mvs_mq_send(q,b,1,MVS_IPC_NOWAIT)!=-11)return 2;"
                         "if(mvs_mq_send(q,b,4,0)!=-90)return 3;"
                         "if(mvs_mq_receive(q,b,2,0)!=-90)return 4;"
                         "if(mvs_mq_receive(q,0,3,0)!=-14)return 5;"
                         "if(mvs_mq_receive(q,b,3,0)!=3||b[0]!='X'||b[1]||b[2]!='Y')return 6;"
                         "t=mvs_spawn(child,q);if(mvs_waitpid(t,&r)||r)return 7;"
                         "return mvs_mq_destroy(q)||mvs_mq_send(q,b,1,0)!=-9;}"))))
    (is (zero? (run "int main(void){int a[32];int i;for(i=0;i<32;i++){a[i]=mvs_mq_create(1,4);if(a[i]<0)return 1;}if(mvs_pipe_create(1)!=-28)return 2;if(mvs_mq_destroy(a[0]))return 3;return mvs_pipe_create(1)<0;}")))
    (is (= 1001 (run "int main(void){return mvs_mq_create(2,8);}")))
    (is (zero? (run "int main(void){char buf[1];return mvs_mq_receive(1001,buf,1,MVS_IPC_NOWAIT)!=-9;}")))
    (is (= -22 (.run (esa390.c.GuestC. "int main(void){return mvs_mq_create(1,1);}")
                     (esa390.c.Heap. 4096 1048576) (cd/device {:emit println}))))))


(deftest ^{:doc "Suspension and kill interrupt all four IPC blocking paths and release inherited pipe ends before waitpid returns."} ipc-blocked-processes
  (doseq [[kind op parent-end]
          [["pipe-read" "mvs_pipe_read(id,b,1,0)" "MVS_PIPE_READ"]
           ["pipe-write" "mvs_pipe_write(id,b,1,0)" "MVS_PIPE_WRITE"]
           ["queue-read" "mvs_mq_receive(id,b,1,0)" nil]
           ["queue-write" "mvs_mq_send(id,b,1,0)" nil]]]
    (let [pipe? (some? parent-end)
          writing? (s/ends-with? kind "write")
          marker (java.util.concurrent.CountDownLatch. 1)
          child (atom nil)
          driver (reify esa390.c.Streams$Device
                   (transfer [_ _ _ _] (byte-array 0))
                   (invoke [_ _ _ _] (into-array String ["0"]))
                   (assemble [_ source _]
                     (case source
                       "enter" (do (reset! child (Thread/currentThread)) (.countDown marker) (int-array [0]))
                       "blocked" (int-array [(if (and @child (= java.lang.Thread$State/TIMED_WAITING (.getState ^Thread @child))) 1 0)])
                       (if (.await marker 3 java.util.concurrent.TimeUnit/SECONDS) (int-array [0]) (int-array 0)))))
          source (str
                   "int proc(int id){char b[1];int n;asm_call(\"enter\",0,0,&n);"
                   op ";return 99;}"
                   "int main(void){char b[1];int id,p,n,s,r,i;"
                   (if pipe? "id=mvs_pipe_create(1);" "id=mvs_mq_create(1,1);")
                   (when writing? (if pipe? "mvs_pipe_write(id,b,1,0);" "mvs_mq_send(id,b,1,0);"))
                   "p=mvs_spawn(proc,id);if(p<0||asm_call(\"wait\",0,0,&n))return 1;for(i=0;i<2000;i++){asm_call(\"blocked\",0,0,&n);if(n)break;mvs_sleep(1);}if(!n)return 7;"
                   "if(mvs_suspend(p))return 2;"
                   "for(i=0;i<2000;i++){mvs_status(p,&s,&r);if(s==MVS_SUSPENDED)break;mvs_sleep(1);}"
                   "if(s!=MVS_SUSPENDED||mvs_resume(p))return 3;mvs_sleep(20);"
                   "if(mvs_kill(p)||mvs_waitpid(p,&r)||r!=137)return 4;"
                   (if pipe?
                     (str "if(mvs_pipe_close(id," (if writing? "MVS_PIPE_READ" "MVS_PIPE_WRITE")
                          "))return 5;"
                          (if writing? "if(mvs_pipe_write(id,b,1,0)!=-32)return 6;"
                                       "if(mvs_pipe_read(id,b,1,0)!=0)return 6;")
                          "return mvs_pipe_close(id," parent-end ");}")
                     "return mvs_mq_destroy(id);}"))]
      (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) driver)) kind)
      (is (some? @child) kind)
      (when @child (.join ^Thread @child 1000) (is (not (.isAlive ^Thread @child)) kind)))))


(deftest ^{:doc "Destroy wakes a blocked receiver, and child-owned IPC is reclaimed when its process exits."} ipc-lifecycle
  (let [driver (cd/device {:mvs true :emit println})
        run #(.run (esa390.c.GuestC. %) (esa390.c.Heap. 4096 1048576) driver)]
    ;; Segment owner exits but an existing attachment survives until detach.
    (is (zero? (run (str
                    "int child(int q){int id=mvs_shm_create(4);int *p=mvs_shm_attach(id);char a;"
                    "if(!p)return 1;*p=77;if(mvs_mq_send(q,&id,4,0)!=4)return 2;"
                    "while(1){if(mvs_shm_cas(id,0,88,99)==1)break;mvs_sleep(1);}return 0;}"
                    "int main(void){int q=mvs_mq_create(1,4);int t=mvs_spawn(child,q);"
                    "int id,r;int *p;if(mvs_mq_receive(q,&id,4,0)!=4)return 1;"
                    "p=mvs_shm_attach(id);if(!p||*p!=77)return 2;"
                    "*p=88;if(mvs_waitpid(t,&r)||r||*p!=99)return 3;"
                    "if(mvs_shm_attach(id)||mvs_shm_detach(id))return 4;return mvs_mq_destroy(q);}"))))
    (is (zero? (run (str "int child(int q){int x=mvs_mq_create(1,4);return mvs_mq_send(q,&x,4,0)!=4;}"
                         "int main(void){int q=mvs_mq_create(1,4);int p=mvs_spawn(child,q);int id,r;"
                         "if(mvs_mq_receive(q,&id,4,0)!=4||mvs_waitpid(p,&r)||r)return 1;"
                         "return mvs_mq_receive(id,&r,4,MVS_IPC_NOWAIT)!=-9;}")))))
  (let [marker (java.util.concurrent.CountDownLatch. 1)
        child (atom nil)
        driver (reify esa390.c.Streams$Device
                 (transfer [_ _ _ _] (byte-array 0))
                 (invoke [_ _ _ _] (into-array String ["0"]))
                 (assemble [_ source _]
                   (case source
                     "enter" (do (reset! child (Thread/currentThread)) (.countDown marker) (int-array [0]))
                     "blocked" (int-array [(if (and @child (= java.lang.Thread$State/TIMED_WAITING (.getState ^Thread @child))) 1 0)])
                     (if (.await marker 3 java.util.concurrent.TimeUnit/SECONDS) (int-array [0]) (int-array 0)))))
        source (str "int child(int q){int r;char b[1];asm_call(\"enter\",0,0,&r);"
                    "if(mvs_mq_receive(q,b,1,0)==-43)return 0;return 1;}"
                    "int main(void){int q=mvs_mq_create(1,1);int p=mvs_spawn(child,q);int n,r,i;"
                    "if(asm_call(\"wait\",0,0,&n))return 1;"
                    "for(i=0;i<2000;i++){asm_call(\"blocked\",0,0,&n);if(n)break;mvs_sleep(1);}if(!n)return 3;"
                    "if(mvs_mq_destroy(q))return 2;return mvs_waitpid(p,&r)||r;}")]
    (is (zero? (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) driver)))))


(deftest ^{:doc "Independent C address spaces share named objects only within one IPL generation."} named-ipc
  (with-open [ns1 (esa390.c.NamedIpc.) ns2 (esa390.c.NamedIpc.)]
    (let [run (fn [ns source]
                (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576)
                      (cd/device {:mvs true :named-ipc ns :emit println})))]
      (is (zero? (run ns1 (str "int main(void){int sh=mvs_shm_named_create(\"PAGE\",4);"
                                "int *p=mvs_shm_attach(sh);int q=mvs_mq_named_create(\"QUEUE\",2,4);"
                                "int pipe=mvs_pipe_named_create(\"PIPE\",4,3);int value=99;"
                                "if(sh<0||!p||q<0||pipe<0)return 1;*p=42;"
                                "if(mvs_shm_named_create(\"page\",4)!=-17)return 2;"
                                "if(mvs_shm_named_create(\"bad/name\",4)!=-22)return 3;"
                                "return mvs_mq_send(q,&value,4,0)!=4;}"))))
      (is (zero? (run ns2 "int main(void){return mvs_shm_named_open(\"page\")!=-2||mvs_mq_named_open(\"queue\")!=-2||mvs_pipe_named_open(\"pipe\",1)!=-2;}")))
      (is (zero? (run ns1 (str "int main(void){int sh,q,pipe,*p,*p2,replacement,value;char c;"
                                "if(mvs_shm_attach(100001)||mvs_mq_receive(100002,&value,4,1)!=-9)return 1;"
                                "sh=mvs_shm_named_open(\"page\");q=mvs_mq_named_open(\"queue\");"
                                "pipe=mvs_pipe_named_open(\"pipe\",1);p=mvs_shm_attach(sh);"
                                "if(!p||*p!=42||mvs_shm_cas(sh,0,42,84)!=1)return 2;"
                                "if(mvs_mq_receive(q,&value,4,0)!=4||value!=99)return 3;"
                                "if(mvs_mq_receive(q,&value,4,1)!=-11)return 4;"
                                "if(mvs_pipe_read(pipe,&c,1,0)!=0)return 5;"
                                "if(mvs_pipe_named_open(\"PIPE\",2)!=pipe||mvs_pipe_close(pipe,1))return 6;"
                                "if(mvs_pipe_write(pipe,&c,1,1)!=-32)return 7;"
                                "if(mvs_pipe_unlink(\"PIPE\")||mvs_pipe_close(pipe,2))return 8;"
                                "if(mvs_shm_unlink(\"PAGE\")||mvs_shm_named_open(\"PAGE\")!=-2)return 9;"
                                "replacement=mvs_shm_named_create(\"PAGE\",4);p2=mvs_shm_attach(replacement);"
                                "if(!p2||replacement==sh||*p2||*p!=84)return 10;"
                                "if(mvs_named_close(sh)||mvs_shm_unlink(\"PAGE\")||mvs_named_close(replacement))return 11;"
                                "if(mvs_mq_unlink(\"QUEUE\")||mvs_mq_named_open(\"QUEUE\")!=-2)return 12;"
                                "return mvs_pipe_named_open(\"PIPE\",1)!=-2;}"))))
      (is (zero? (run ns1 "int main(void){return mvs_shm_named_create(\"RESET\",4)<0;}")))
      (.close ns1)
      (is (zero? (run ns1 "int main(void){return mvs_shm_named_open(\"RESET\")!=-38;}")))
      (is (zero? (run ns2 "int main(void){return mvs_shm_named_open(\"RESET\")!=-2;}")))
      (is (zero? (run nil "int main(void){return mvs_shm_named_open(\"PAGE\")!=-38;}"))))))


(deftest ^{:doc "Separate submitted MVS jobs exchange mapped bytes, binary pipe data and messages without a SYSRES deadlock."} named-batch-jobs
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/named"))
           pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! home)]
         (cp/admin! host "CREATE USER MVSG 1M")
         (doseq [id ["MAIN" "MVSG"]] (cp/password! host id pw))
         (cp/admin! host "INSTALL MVS MVSG 250 MVS001 4 MAIN")
         (let [cms-token (cp/logon! host "MAIN" pw)
               mvs-token (cp/logon! host "MVSG" pw)
               cms #(cp/command! host cms-token %)
               mvs #(cp/command! host mvs-token %)
               submit #(cms (str "SUBMIT " % " JCL A TO MVSG"))
               poll (fn [id] (loop [left 1000]
                               (let [job (mvs (str "D JOB " id))]
                                 (if (and (:active job) (pos? left))
                                   (do (Thread/sleep 20) (recur (dec left)))
                                   job))))]
           (mvs "IPL 250")
           (doseq [[first-job second-job] [["NIPCSRV" "NIPCCLI"] ["NIPCCLI" "NIPCSRV"]]]
             (let [a (submit first-job)
                   _ (Thread/sleep 150)
                   _ (is (:active (mvs (str "D JOB " (:id a)))))
                   b (submit second-job)]
               (is (and (:id a) (:id b) (not= (:id a) (:id b))))
               (doseq [[member result] [[first-job (poll (:id a))] [second-job (poll (:id b))]]]
                 (is (= 0 (:rc result)) (str member " " result))
                 (is (some #{(if (= member "NIPCSRV") "NAMED IPC SERVER OK" "NAMED IPC CLIENT OK")} (:output result))
                     (str member " " result)))))
           (is (= 0 (:rc (poll (:id (submit "NIPCCLR"))))))
           ;; A blocked job can be cancelled; a published object survives it.
           (let [jcl (fn [id lines] (str "//" id " JOB\n//BUILD EXEC PGM=CC\n//SYSIN DD *\n"
                                         (s/join "\n" lines) "\n/*\n//RUN EXEC PGM=CRUN"))
                 write-jcl (fn [id lines] (cms (str "WRITE " id " JCL A " (jcl id lines))))]
             (write-jcl "NIPCWAIT" ["int main(void){" "int q=mvs_mq_named_create(\"GEN.QUEUE\",1,4);"
                                    "int r;if(q<0)return 8;" "return mvs_mq_receive(q,&r,4,0);}"])
             (write-jcl "NIPCPROB" ["int main(void){int q=-2,i;"
                                    "for(i=0;i<5000;i++){q=mvs_mq_named_open(\"GEN.QUEUE\");"
                                    "if(q>0)return mvs_named_close(q);"
                                    "if(q!=-2)return 8;mvs_sleep(1);}return 9;}"])
             (write-jcl "NIPCREST" ["int main(void){return"
                                    "mvs_mq_named_open(\"GEN.QUEUE\")!=-2;}"])
             (let [waiting (:id (submit "NIPCWAIT"))]
               (is (= 0 (:rc (poll (:id (submit "NIPCPROB"))))))
               (is (:active (mvs (str "D JOB " waiting))))
               (is (= :requested (mvs (str "CANCEL " waiting))))
               (is (= 16 (:rc (poll waiting))))
               (is (= 0 (:rc (poll (:id (submit "NIPCPROB"))))))
               (is (= :stopped (mvs "Z EOD")))
               (is (s/includes? (mvs "IPL 250") "MVS READY"))
               (is (= 0 (:rc (poll (:id (submit "NIPCREST"))))))))))))))


(deftest ^{:doc "An independent job unlinks a named queue while another invocation is blocked, waking the receiver."} named-ipc-unlink-wakeup
  (with-open [namespace (esa390.c.NamedIpc.)]
    (let [marker (java.util.concurrent.CountDownLatch. 1)
          waiter (atom nil)
          driver (reify esa390.c.Streams$Device
                   (namedIpc [_] namespace)
                   (transfer [_ _ _ _] (byte-array 0))
                   (invoke [_ _ _ _] (into-array String ["0"]))
                   (assemble [_ _ _] (reset! waiter (Thread/currentThread)) (.countDown marker) (int-array [0])))
          run (fn [source device]
                (.run (esa390.c.GuestC. source) (esa390.c.Heap. 4096 1048576) device))
          waiter-source (str "int main(void){int q=mvs_mq_named_create(\"WAKE\",1,1);int r;char b;"
                             "if(q<0||asm_call(\"ready\",0,0,&r))return 1;"
                             "return mvs_mq_receive(q,&b,1,0)!=-43;}")
          result (future (run waiter-source driver))]
      (try
        (is (.await marker 5 java.util.concurrent.TimeUnit/SECONDS))
        (let [blocked (loop [left 1000]
                        (if (and @waiter (= java.lang.Thread$State/TIMED_WAITING (.getState ^Thread @waiter)))
                          true
                          (if (pos? left) (do (Thread/sleep 1) (recur (dec left))) false)))]
          (is blocked)
          (is (zero? (run "int main(void){return mvs_mq_unlink(\"wake\");}" (cd/device {:mvs true :named-ipc namespace :emit println}))))
          (is (= 0 (deref result 5000 :timeout))))
        (finally (future-cancel result))))))


(deftest ^{:doc "Check foreground C command status, data and routing."} guest-command-c
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/cross"))
           pw (char-array "temporary-passphrase")]
       (with-open [host (cp/open! home)]
         (doseq [id ["MAIN" "VSE" "MVSG"]]
           (when-not (= id "MAIN") (cp/admin! host (str "CREATE USER " id " 1M")))
           (cp/password! host id pw))
         (cp/admin! host "INSTALL VSE VSE 150 VSE001 8 MAIN")
         (cp/admin! host "INSTALL MVS MVSG 250 MVS001 4 MAIN")
         (let [token (cp/logon! host "MAIN" pw)
               cms #(cp/command! host token %)
               vse-id (cp/logon! host "VSE" pw)
               vse #(cp/command! host vse-id %)
               owner (cp/logon! host "MVSG" pw)
               mvs #(cp/command! host owner %)
               m (atom {:cp host :phase :running})
               tso #(es/issue! m % (fn [f] (f pw)))]
           (cms "WRITE CCMD C A int main(void){char *v[8];int rc;int n;
rc=guest_command(\"CMS\",\"USERID\",v,8);
n=return_count();printf(\"%d %d %s\\n\",rc,n,v[0]);
rc=guest_command(\"CP\",\"QUERY USERID\",v,8);
printf(\"%d %s\\n\",rc,v[0]);
rc=system(\"CMS USERID\");printf(\"%d\\n\",rc);
rc=guest_command(\"CMS\",\"BADVERB\",v,8);
printf(\"%d\\n\",rc);return 0;}")
           ;; Run the distributed samples from a clean guest disk.
           (doseq [id ["RXPAIR" "ARGCMD" "IOQUERY" "RXSUM"]]
             (cms (str "WRITE " id " EXEC A " (slurp (str "CMS/" id ".EXEC")))))
           (doseq [id ["RXCALL" "ARGCMD" "ARGSHOW" "IOQUERY" "READCMD"]]
             (cms (str "WRITE " id " C A " (slurp (str "CMS/" id ".C"))))
             (cms (str "CC " id " A")))
           (is (= ["RC=0 COUNT=2" "0007" "New York"]
                  (:response (cms "CRUN RXCALL A 0007 \"New York\""))))
           (is (= ["1: MAIN"] (:response (cms "CRUN ARGCMD A -cp -n \"QUERY USERID\""))))
           (is (= ["MAIN"] (:output (cms "EXEC IOQUERY"))))
           (is (= ["12"] (:output (cms "EXEC RXSUM 7 5"))))
           (is (= ["0=[ARGSHOW]" "1=[New York]" "2=[]" "3=[0007]"]
                  (:response (cms "CRUN ARGSHOW A \"New York\" \"\" 0007"))))
           (binding [rx/*io* {:input (constantly "QUERY USERID")}]
             (is (= ["Enter one guest command:" "MAIN"]
                    (:response (cms "CRUN READCMD A -cp")))))
           (is (= 8 (:rc (cms "CRUN READCMD A -unknown"))))
           (is (= 8 (:rc (cms "CRUN RXCALL A one"))))
           (is (= ["0=[ARGSHOW]"] (:response (cms "CRUN ARGSHOW A"))))
           (is (= ["MAIN"] (:response (cms "CRUN IOQUERY A"))))
           (is (= ["MAIN"] (:output (cms "EXEC ARGCMD -cp QUERY USERID"))))
           (cms (str "WRITE DEMO C A " (slurp "CMS/CMDDEMO.C")))
           (cms "CC DEMO A")
           (is (= ["CMS RC=0 lines=1" "MAIN" "CP RC=0 lines=1" "MAIN"] (:response (cms "CRUN DEMO A"))))
           (cms "CC CCMD A")
           (is (= ["0 1 MAIN" "0 MAIN" "0" "-3"] (:response (cms "CRUN CCMD A"))))
           (mvs "IPL 250")
           (cp/tso! host "MVSG" :init owner "ADMIN" pw)
           (tso "TSO MVSG ADMIN")
           (tso "ALLOC ARGS.C")
           (tso "WRITE ARGS.C int main(int n,char **v){printf(\"ARG=%s\\n\",v[1]);return 0;}")
           (tso "CC ARGS.C ARGS.ASM")
           (is (s/includes? (tso "CRUN ARGS.ASM Hello") "ARG=Hello"))
           (tso "ALLOC CCMD.C")
           (tso "WRITE CCMD.C int main(void){char *v[4];int rc;")
           (tso "APPEND CCMD.C rc=guest_command(\"MVS\",\"USERID\",v,4);")
           (tso "APPEND CCMD.C printf(\"M=%d %s\\n\",rc,v[0]);")
           (tso "APPEND CCMD.C rc=guest_command(\"CP\",\"QUERY USERID\",v,4);")
           (tso "APPEND CCMD.C printf(\"C=%d %s\\n\",rc,v[0]);")
           (tso "APPEND CCMD.C rc=guest_command(\"CP\",\"MSG MAIN TEST\",v,4);")
           (tso "APPEND CCMD.C printf(\"DENY=%d\\n\",rc);return 0;}")
           (tso "CC CCMD.C CCMD.ASM")
           (let [result (tso "CRUN CCMD.ASM")]
             (doseq [expected ["M=0 ADMIN" "C=0 MVSG" "DENY=8"]]
               (is (s/includes? result expected) result)))))))))
