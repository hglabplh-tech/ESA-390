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
             (is (wait! #(s/includes? (str (t/display %)) "CMS READY")))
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
           (tso "ALLOC RETVAL.EXEC")
           (tso "WRITE RETVAL.EXEC /* REXX */ items.0=1; items.1='0007'; exit 4")
           (tso "ALLOC TEST.C")
           (tso "WRITE TEST.C int main(void){char *v[2];")
           (tso "APPEND TEST.C int rc=rexx_stem(\"RETVAL\",\"ITEMS.\",v,2);")
           (tso "APPEND TEST.C printf(\"%s\",v[0]);return rc;}")
           (tso "CC TEST.C TEST.ASM")
           (is (s/includes? (tso "CRUN TEST.ASM") "0007"))
           (doseq [member ["CICSMVS" "CLOCK" "POSIX" "NATIVE" "PROCESS"]]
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
           (is (= {:rc 0 :response ["A" "B" "C"]} (cms "CRUN SHOWPAIR A")))
           (is (= ["B" "A" "C"] (:output (cms "EXEC GETPAIR"))))
           (cms "CC STEMCALL A")
           (is (= {:rc 4 :response ["0007" "Berlin"]} (cms "CRUN STEMCALL A")))
           (is (= "1" (get-in (cms "EXEC CAPTURE") [:variables "WHO.0"])))))))))


(deftest ^{:doc "Execute MVS sample sources via the guest compiler and supervisor."} mvs-workers
  (doseq [id ["CLOCK" "POSIX" "NATIVE" "PROCESS"]]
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
