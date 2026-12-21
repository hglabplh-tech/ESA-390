;; extensions_test.clj — Mixed workers, controller and graphics regression checks.
(ns esa390.extensions-test
  (:require [clojure.test :refer :all] [esa390.es9000 :as es] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]] [esa390.cp :as cp]
            [esa390.controller3270 :as ctl] [esa390.subsystem3270 :as t]
            [esa390.mvs.supervisor :as sup] [clojure.string :as s]))


(deftest mixed
  (doseq [n [1 2 4]]
    (let [r (sup/execute (slurp "MVS/PTHREAD.ASSEMBLE") 1048576 println (constantly false) {:cpus n})]
      (is (= [0 3 1] ((juxt :rc :tasks :pthreads) r))))))


(deftest loopback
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


(deftest guest-c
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


(deftest printer-svc
  (sandbox
   (fn [root]
     (with-open [host (cp/open! root)]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! host "MAIN" pw)
             tok (cp/logon! host "MAIN" pw)]
         (cp/execute! host tok "PRINTME CSECT\n USING PRINTME,12\n LHI 0,7\n LA 1,DATA\n SVC 253\n SVC 246\nDATA DC X'F5C2C8C5D3D3D6'\n END PRINTME")
         (is (= "HELLO" (first (:lines (cp/command! host tok "READ PRT"))))))))))


(deftest cross-guest-c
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
           (cms "CC CALLC A")
           (is (= ["REXX called from C"] (get-in (cms "CRUN CALLC A") [:response :output])))
           (is (= 0 (:rc (cms "SUBMIT CBUILD JCL A TO VSE"))))
           (is (s/includes? (cms "RECEIVE VSE") "REXX called from C"))
           (is (s/includes? (vse "CLIST CALLC") "SVC 14"))
           (is (s/includes? (vse "CC CALLC") "LNKEDT RC=0"))
           (vse "CSOURCE LOCAL int main(void) { return 5; }")
           (is (s/includes? (vse "CC LOCAL") "INSTALLED LOCAL"))
           (is (s/includes? (vse "RUN LOCAL") "RC=5"))
           (vse "CSOURCE LOCAL broken")
           (is (s/includes? (vse "CC LOCAL") "RC=16"))
           (is (s/includes? (vse "RUN LOCAL") "RC=5"))
           (mvs "IPL 250")
           (cp/tso! host "MVSG" :init owner "ADMIN" pw)
           (tso "TSO MVSG ADMIN")
           (tso "ALLOC CMSG.EXEC")
           (tso "WRITE CMSG.EXEC /* REXX */ say 'REXX called from C'; exit 0")
           (tso "ALLOC MAIN.C")
           (tso "WRITE MAIN.C int main(void) { return rexx(\"CMSG\"); }")
           (is (s/includes? (tso "CC MAIN.C MAIN.ASM") "RC=0"))
           (is (s/includes? (tso "BROWSE MAIN.ASM") "SVC 3"))
           (is (s/includes? (tso "CRUN MAIN.ASM") "REXX called from C"))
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
