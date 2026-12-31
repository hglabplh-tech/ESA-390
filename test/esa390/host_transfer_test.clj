;; host_transfer_test.clj — Exercise real REXX commands, directory adoption and grants.
;; HOST.md
(ns esa390.host-transfer-test
  (:require [clojure.test :refer :all] [clojure.java.io :as io] [clojure.edn :as edn]
            [esa390.cp :as cp] [esa390.host-transfer] [esa390.lab :as lab] [esa390.accounts :as accounts]
            [esa390.cp-test :refer [sandbox]])
  (:import [java.nio.file Files]))


(defn- ^{:static true :edit "2026-12-26"} execute
  "Run a CMS EXEC in the selected session and return the final REXX result."
  [h t body]
  (cp/command! h t (str "WRITE HTEST EXEC A /* REXX */\n" body "\nexit rc"))
  (cp/command! h t "EXEC HTEST"))


(deftest ^{:doc "Check ADMIN round trips and isolate a delegated user."} live
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           up (io/file home "host-upload") down (io/file home "host-download")
           inbox (io/file up "DEV")]
       (.mkdirs inbox) (.mkdirs down)
       (spit (io/file up "A.PLI") "first")
       (spit (io/file up "Z.PLI") "last")
       (spit (io/file inbox "A.PLI") "private")
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER DEV 1M")
         (cp/admin! h "INSTALL CMS DEV AB")
         (cp/admin! h "INSTALL CMS OPERATOR AB")
         (let [m (accounts/login h "MAIN") d (accounts/login h "DEV")
               o (accounts/login h "OPERATOR")
               call (fn [t s] (:rc (execute h t (str "address HOST '" s "'"))))
               upload "UPLOAD FILE PLI A TEXT A.PLI"]
           (is (= ["2 A.PLI Z.PLI"] (:output (execute h m "address HOST\n'DIR *.PLI (STEM F.'\nsay f.0 f.1 f.2"))))
           (is (= 0 (call o "EXISTS A.PLI")))
           (is (= ["2 Z.PLI"] (:output (execute h m "address HOST 'DIR *.PLI' with output stem items.\nsay items.0 items.2"))))
           (is (= ["0"] (:output (execute h m "address HOST\n'DIR *.PLI (STEM F.'\n'DIR *.ABC (STEM F.'\nsay f.0"))))
           (is (= 8 (call m "UPLOAD LOST DATA A TEXT nonexistent")))
           (is (= 8 (call m "DOWNLOAD LOST DATA A TEXT nonexistent")))
           (is (= 16 (call m "UPLOAD FILE")))
           (spit (io/file up "Test Name.txt") "MiXeD")
           (is (= 0 (call m "UPLOAD MIX DATA A TEXT \"Test Name.txt\"")))
           (is (= "MiXeD" (cp/command! h m "TYPE MIX DATA A")))
           (spit (io/file up "encoding") "☃")
           (is (= 20 (call m "UPLOAD ENCODE DATA A TEXT encoding")))
           (is (= 0 (call m "UPLOAD UTF DATA A BINARY encoding")))
           (is (= 0 (call m "DOWNLOAD UTF DATA A BINARY raw")))
           (is (= "☃" (slurp (io/file down "raw"))))
           (is (= 8 (call m "EXISTS missing")))
           (is (= 0 (call m upload)))
           (is (= 4 (call m upload)))
           (is (= 0 (call m "DOWNLOAD FILE PLI A TEXT copy.pli")))
           (is (= 0 (call m "EXISTS DOWNLOAD copy.pli")))
           (is (= "first" (slurp (io/file down "copy.pli"))))
           (is (= 4 (call m "DOWNLOAD FILE PLI A TEXT copy.pli")))
           (is (= 12 (call m "UPLOAD FILE PLI A TEXT REPLACE Z.PLI")))
           (is (= 12 (call m "EXISTS ../cp.edn")))
           (is (= 12 (call m "DOWNLOAD FILE PLI A TEXT ../cp.edn")))
           (is (= 16 (call m "SHELL ls")))
           (is (= 12 (call d upload)))
           (is (= 0 (:rc (cp/command! h m "CP MSG OPERATOR GRANT DEV HOST UPLOAD"))))
           (is (= 0 (call d upload)))
           (cp/command! h d "ACCESS 192 B (RR")
           (is (= 12 (call d "UPLOAD OTHER PLI B TEXT A.PLI")))
           (is (thrown? Exception (cp/admin! h "GRANT DEV HOST DOWNLOAD UNKNOWN")))
           (is (= "private" (cp/command! h d "TYPE FILE PLI A")))
           (is (= 8 (call d "UPLOAD OTHER PLI A TEXT Z.PLI")))
           (doseq [line ["DIR *" "EXISTS A.PLI" "DOWNLOAD FILE PLI A TEXT leak"
                         "UPLOAD NEW PLI P TEXT A.PLI" "UPLOAD FILE PLI A TEXT REPLACE A.PLI"
                         "UPLOAD X PLI A TEXT ../Z.PLI"]]
             (is (= 12 (call d line)) line))
           (cp/admin! h "REVOKE DEV HOST UPLOAD")
           (is (= 12 (call d upload)))
           (cp/command! h m (str "WRITE HOSTPLI EXEC A " (slurp "CMS/HOSTPLI.EXEC")))
           (is (= 0 (:rc (cp/command! h m "EXEC HOSTPLI"))))
           (is (= "last" (cp/command! h m "TYPE Z PLI A")))
           (when-not (.startsWith (System/getProperty "os.name") "Windows")
             (Files/createSymbolicLink (.toPath (io/file up "alias")) (.toPath (io/file home "cp.edn"))
                                       (make-array java.nio.file.attribute.FileAttribute 0))
             (is (= 12 (call m "UPLOAD X PLI A TEXT alias"))))))))))


(deftest ^{:doc "Upgrade a versioned state once and preserve administrator settings."} adoption
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state")) file (io/file home "cp.edn")
           old (dissoc (edn/read-string (slurp file)) :host-transfer)]
       (spit file (pr-str old))
       (with-open [h (cp/open! home)]
         (is (= #{"MAIN" "OPERATOR"} (get-in @(:state h) [:host-transfer :users]))))
       (let [db (edn/read-string (slurp file)) custom {:enabled false :upload-root "other"}]
         (is (= old (dissoc db :host-transfer)))
         (spit file (pr-str (assoc db :host-transfer custom)))
         (with-open [h (cp/open! home)]
           (is (= (merge {:upload-dirs {} :download-dirs {}} custom) (:host-transfer @(:state h))))
           (is (= 12 (:rc (execute h (accounts/login h "MAIN") "address HOST 'DIR *'"))))))))))


(deftest ^{:doc "Check custom roots, durable upload grants and principal-specific replacement."} restart
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           file (io/file home "cp.edn")
           in (.getCanonicalFile (io/file root "incoming files"))
           out (.getCanonicalFile (io/file root "outgoing files"))
           policy {:enabled true :users #{"MAIN"} :upload-root (str in)
                   :download-root (str out) :allow-replace true}]
       (.mkdirs (io/file in "DEV")) (.mkdirs out)
       (spit (io/file in "DEV" "local") "user")
       (spit (io/file in "local") "administrator")
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER DEV 1M")
         (cp/admin! h "INSTALL CMS DEV AB")
         (cp/admin! h "GRANT DEV HOST UPLOAD"))
       (spit file (pr-str (assoc (edn/read-string (slurp file)) :host-transfer policy)))
       (with-open [h (cp/open! home)]
         (let [m (accounts/login h "MAIN") d (accounts/login h "DEV")
               call (fn [t s] (:rc (execute h t (str "address HOST '" s "'"))))]
           (is (= (merge {:upload-dirs {} :download-dirs {}} policy) (:host-transfer @(:state h))))
           (is (= 0 (call d "UPLOAD ITEM DATA A TEXT local")))
           (is (= "user" (cp/command! h d "TYPE ITEM DATA A")))
           (is (= 12 (call d "UPLOAD ITEM DATA A TEXT REPLACE local")))
           (is (= 12 (call d (str "UPLOAD ITEM2 DATA A TEXT " (io/file in "local")))))
           (cp/command! h m "WRITE ITEM DATA A old")
           (is (= 0 (call m "UPLOAD ITEM DATA A TEXT REPLACE local")))
           (is (= "administrator" (cp/command! h m "TYPE ITEM DATA A")))
           (is (= 0 (call m "DOWNLOAD ITEM DATA A TEXT saved")))
           (is (= "administrator" (slurp (io/file out "saved"))))
           (cp/admin! h "REVOKE DEV HOST UPLOAD")))
       (with-open [h (cp/open! home)]
         (is (= 12 (:rc (execute h (accounts/login h "DEV") "address HOST 'UPLOAD TEST DATA A local'")))))))))


(deftest ^{:doc "Check HOST date migration, explicit confirmation and writable disk privileges."} dates
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/state")))]
       (let [m (accounts/login h "MAIN")
             run #(execute h %1 (str "address HOST 'MIGRATE DATES " %2 "'"))]
         (is (= 0 (:rc (run m "A CHECK"))))
         (is (= 16 (:rc (run m "A"))))
         (is (= 16 (:rc (run m "* APPLY"))))
         (is (re-find #"UPDATED 0" (first (:output (run m "A APPLY")))))
         (cp/command! h m "ACCESS 192 B (RR")
         (is (= 12 (:rc (run m "B APPLY"))))
         (cp/admin! h "CREATE USER DEV 1M")
         (cp/admin! h "INSTALL CMS DEV AB")
         (cp/admin! h "GRANT DEV HOST UPLOAD")
         (is (= 12 (:rc (run (accounts/login h "DEV") "A APPLY")))))))))


(deftest ^{:doc "Check aliases, root selection lifetime, ACLs and isolated delegated uploads."} named-directories
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           file (io/file home "cp.edn")
           in (io/file home "source files") out (io/file root "exports")
           dev (io/file in "DEV")]
       (doseq [d [dev out (io/file home "host-upload") (io/file home "host-download")]] (.mkdirs d))
       (spit (io/file in "INPUT.TXT") "example")
       (spit (io/file dev "PRIVATE.TXT") "private")
       (spit file (pr-str (update (edn/read-string (slurp file)) :host-transfer assoc
                          :upload-dirs {"SRC" {:path "source files" :users #{"MAIN" "DEV"}}}
                          :download-dirs {"OUT" {:path (.getCanonicalPath out) :users #{"MAIN" "DEV"}}})))
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER DEV 1M")
         (cp/admin! h "INSTALL CMS DEV AB")
         (let [m (accounts/login h "MAIN") d (accounts/login h "DEV")
               run (fn [t lines] (execute h t (str "address HOST\n" lines)))]
           (is (= ["0" "0" "INPUT.TXT" "0" "0" "0" "12" "0" "0" "8"]
                  (:output (run m "'USE UPLOAD SRC'\nsay rc\n'USE DOWNLOAD OUT'\nsay rc\n'DIR *.TXT (STEM F.'\nsay f.1\n'UPLOAD DATA TXT A TEXT INPUT.TXT'\nsay rc\n'DOWNLOAD DATA TXT A TEXT SAVED.TXT'\nsay rc\n'EXISTS DOWNLOAD SAVED.TXT'\nsay rc\n'USE UPLOAD BAD'\nsay rc\n'EXISTS INPUT.TXT'\nsay rc\n'USE UPLOAD DEFAULT'\nsay rc\n'EXISTS INPUT.TXT'\nsay rc"))))
           (is (= "example" (slurp (io/file out "SAVED.TXT"))))
           (is (= 8 (:rc (run m "'EXISTS DOWNLOAD SAVED.TXT'"))))
           (is (= 12 (:rc (run d "'USE UPLOAD SRC'"))))
           (cp/admin! h "GRANT DEV HOST UPLOAD")
           (is (= 0 (:rc (run d "'USE UPLOAD SRC'\n'UPLOAD P TXT A TEXT PRIVATE.TXT'"))))
           (is (= 12 (:rc (run d "'USE DOWNLOAD OUT'"))))
           (is (= 12 (:rc (run d "'USE UPLOAD SRC'\n'DIR *'"))))
           (is (= 16 (:rc (run m "'USE UPLOAD ../OTHER'"))))))))))


(deftest ^{:doc "Check live host aliases, case, permissions, defaults, restart and deletion without unlinking data."} administration
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           in (io/file home "My Sources") out (io/file home "My Exports")
           inbox (io/file in "DEV")]
       (.mkdirs inbox) (.mkdirs out)
       (spit (io/file in "IN.TXT") "source")
       (spit (io/file inbox "IN.TXT") "private")
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER DEV 1M")
         (cp/admin! h "INSTALL CMS DEV AB")
         (let [m (accounts/login h "MAIN") d (accounts/login h "DEV")
               c #(cp/command! h m %) run #(execute h %1 (str "address HOST\n" %2))]
           (doseq [line ["CP QUERY HOST" "CP DEFINE HOST UPLOAD BAD My Sources"
                         "CP SET HOST UPLOAD DEFAULT SRC" "CP GRANT DEV HOST UPLOAD SRC"
                         "CP DELETE HOST DOWNLOAD OUT"]]
             (is (thrown? Exception (cp/command! h d line))))
           (c "CP DEFINE HOST UPLOAD src \"My Sources\"")
           (c (str "DEFINE HOST DOWNLOAD out " (.getCanonicalPath out)))
           (is (thrown? Exception (c "CP DEFINE HOST UPLOAD SRC My Sources")))
           (is (thrown? Exception (c "CP DEFINE HOST UPLOAD LOST missing")))
           (c "SET HOST UPLOAD DEFAULT SRC")
           (c "CP SET HOST DOWNLOAD DEFAULT OUT")
           (is (re-find #"SRC \* My Sources" (c "QUERY HOST UPLOAD")))
           (is (thrown? Exception (c "CP DELETE HOST UPLOAD SRC")))
           (is (= 0 (:rc (run m "'UPLOAD DEMO TXT A TEXT IN.TXT'"))))
           (is (= 0 (:rc (run m "'DOWNLOAD DEMO TXT A TEXT OUT.TXT'"))))
           (is (= "source" (slurp (io/file out "OUT.TXT"))))
           (is (= 12 (:rc (run d "'USE UPLOAD SRC'"))))
           (c "GRANT DEV HOST UPLOAD SRC")
           (is (= 12 (:rc (run d "'UPLOAD DEV TXT A TEXT IN.TXT'"))))
           (is (= 0 (:rc (run d "'USE UPLOAD SRC'\n'UPLOAD DEV TXT A TEXT IN.TXT'"))))
           (is (= "private" (cp/command! h d "TYPE DEV TXT A")))
           (is (= 12 (:rc (run d "'USE DOWNLOAD OUT'"))))
           (is (= 12 (:rc (run d "'DIR *'"))))
           (is (= 12 (:rc (run d "'USE UPLOAD DEFAULT'"))))
           (is (= "SRC" (get-in (edn/read-string (slurp (io/file home "cp.edn"))) [:host-transfer :upload-default])))))
       (with-open [h (cp/open! home)]
         (let [o (accounts/login h "OPERATOR") d (accounts/login h "DEV")
               c #(cp/command! h o %)]
           (is (re-find #"SRC \* My Sources" (c "CP QUERY HOST")))
           (is (= 0 (:rc (execute h d "address HOST 'USE UPLOAD SRC'"))))
           (c "CP REVOKE DEV ALL")
           (c "CP GRANT DEV HOST UPLOAD")
           (is (= 12 (:rc (execute h d "address HOST 'USE UPLOAD SRC'"))))
           (c "CP REVOKE DEV HOST UPLOAD")
           (c "CP GRANT DEV HOST UPLOAD SRC")
           (c "CP REVOKE DEV HOST UPLOAD SRC")
           (is (= 12 (:rc (execute h d "address HOST 'USE UPLOAD SRC'"))))
           (c "CP SET HOST DOWNLOAD DEFAULT DEFAULT")
           (c "CP DELETE HOST DOWNLOAD OUT")
           (c "CP SET HOST UPLOAD DEFAULT DEFAULT")
           (c "CP DELETE HOST UPLOAD SRC")
           (is (= "source" (slurp (io/file out "OUT.TXT"))))
           (is (= "private" (slurp (io/file inbox "IN.TXT"))))))))))


(deftest ^{:doc "Check granted BULKXFR, independent directory rights, linked disks and live revocation."} delegated-bulk
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           uid "HGLABPLH" inbox (io/file home "Incoming" uid)
           out (io/file home "Outgoing" uid)]
       (doseq [f [inbox out (io/file home "Incoming" "OTHER") (io/file home "Second" uid)]]
         (.mkdirs f))
       (spit (io/file home "Incoming" "OTHER" "SECRET.TXT") "not mine")
       (spit (io/file home "Incoming" "TOP.TXT") "administrator")
       (doseq [f ["ONE.TXT" "TWO.TXT"]] (spit (io/file inbox f) f))
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER HGLABPLH 1M")
         (cp/admin! h "INSTALL CMS HGLABPLH AB")
         (cp/admin! h "LINK DISK MAIN 191 HGLABPLH 194 R")
         (let [main (accounts/login h "MAIN") t (accounts/login h uid)
               m #(cp/command! h main %) c #(cp/command! h t %)
               grant #(m (str "CP GRANT HGLABPLH HOST " %))
               run #(execute h t (str "address HOST\n" %))
               up #(run (str "'USE UPLOAD SRC'\n'" % "'"))
               down #(run (str "'USE DOWNLOAD OUT'\n'" % "'"))]
           (m "CP DEFINE HOST UPLOAD SRC Incoming")
           (m "CP DEFINE HOST UPLOAD OTHER Second")
           (m "CP DEFINE HOST DOWNLOAD OUT Outgoing")
           (m "WRITE PRIVATE TXT A private")
           (c "ACCESS 194 D")
           (c (str "WRITE BULKXFR EXEC A " (slurp "examples/host/BULKXFR.EXEC")))
           (is (thrown? Exception (c "CP GRANT HGLABPLH HOST DOWNLOAD OUT")))
           (is (= 12 (:rc (c "EXEC BULKXFR UP * TXT B TEXT SRC"))))
           (grant "DIR SRC")
           (is (= ["2 ONE.TXT TWO.TXT"] (:output (run "'USE UPLOAD SRC'\n'DIR *.TXT (STEM F.'\nsay f.0 f.1 f.2"))))
           (is (= 12 (:rc (up "UPLOAD ONE TXT B TEXT ONE.TXT"))))
           (is (= 12 (:rc (up "EXISTS ONE.TXT"))))
           (grant "UPLOAD SRC")
           (is (= 0 (:rc (c "EXEC BULKXFR UP * TXT B TEXT SRC"))))
           (is (= 12 (:rc (c "EXEC BULKXFR DOWN * TXT B TEXT OUT"))))
           (grant "DOWNLOAD OUT")
           (is (= 0 (:rc (c "EXEC BULKXFR DOWN * TXT B TEXT OUT"))))
           (doseq [f ["ONE.TXT" "TWO.TXT"]] (is (= f (slurp (io/file out f)))))
           (is (= 12 (:rc (down "DOWNLOAD PRIVATE TXT D TEXT LEAK.TXT"))))
           (is (not (.exists (io/file out "LEAK.TXT"))))
           (is (= 12 (:rc (down "EXISTS DOWNLOAD ONE.TXT"))))
           (grant "EXISTS SRC")
           (grant "EXISTS DOWNLOAD OUT")
           (is (= 0 (:rc (up "EXISTS UPLOAD ONE.TXT"))))
           (is (= 8 (:rc (up "EXISTS TOP.TXT"))))
           (is (= 12 (:rc (up "EXISTS ../OTHER/SECRET.TXT"))))
           (is (= 0 (:rc (down "EXISTS DOWNLOAD ONE.TXT"))))
           (is (= 12 (:rc (run "'USE UPLOAD OTHER'"))))
           (is (= 12 (:rc (run "'DIR *'"))))
           (spit (io/file out "ONE.TXT") "keep")
           (is (= 4 (:rc (down "DOWNLOAD ONE TXT B TEXT ONE.TXT"))))
           (is (= "keep" (slurp (io/file out "ONE.TXT"))))
           (is (= 12 (:rc (up "UPLOAD ONE TXT B TEXT REPLACE ONE.TXT"))))
           (m "CP REVOKE HGLABPLH HOST DIR SRC")
           (is (= 12 (:rc (up "DIR *"))))
           (is (= 0 (:rc (up "EXISTS ONE.TXT"))))))
       (with-open [h (cp/open! home)]
         (let [t (accounts/login h uid)
               selected (atom {}) issue #(esa390.host-transfer/issue h t % selected)]
           (is (= 0 (:rc (issue "USE DOWNLOAD OUT"))))
           (is (= 0 (:rc (issue "EXISTS DOWNLOAD ONE.TXT"))))
           (cp/admin! h "REVOKE HGLABPLH HOST DOWNLOAD OUT")
           (is (= 12 (:rc (issue "DOWNLOAD ONE TXT B TEXT NEW.TXT"))))
           (is (= 0 (:rc (issue "EXISTS DOWNLOAD ONE.TXT"))))
           (cp/admin! h "DELETE HOST DOWNLOAD OUT")
           (cp/admin! h "DEFINE HOST DOWNLOAD OUT Outgoing")
           (is (= 12 (:rc (issue "EXISTS DOWNLOAD ONE.TXT"))))))))))


(deftest ^{:doc "Check live changes, guest isolation and new volume publication."} private-query
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))]
       (.mkdir (io/file home "SecretPath"))
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER HGLABPLH 1M")
         (cp/admin! h "INSTALL CMS HGLABPLH AB")
         (let [main (accounts/login h "MAIN") t (accounts/login h "HGLABPLH")
               m #(cp/command! h main %) c #(cp/command! h t %)
               query #(c "CP QUERY HOST")
               live #(m (str "CP MSG OPERATOR CLI " %))]
           (m "CP DEFINE HOST UPLOAD SRC SecretPath")
           (m "CP DEFINE HOST DOWNLOAD OUT SecretPath")
           (m "CP DEFINE HOST DOWNLOAD HIDDEN SecretPath")
           (is (thrown? Exception (query)))
           (m "CP GRANT HGLABPLH QUERY HOST")
           (is (= "HOST ENABLED" (query)))
           (is (thrown? Exception (c "CP GRANT HGLABPLH QUERY HOST")))
           (is (thrown? Exception (c "CP DELETE HOST UPLOAD SRC")))
           (doseq [v ["UPLOAD SRC" "DIR SRC" "EXISTS UPLOAD SRC" "DOWNLOAD OUT" "EXISTS DOWNLOAD OUT"]]
             (m (str "CP GRANT HGLABPLH HOST " v)))
           (is (= "HOST ENABLED\nUPLOAD SRC READ DIR EXISTS\nDOWNLOAD OUT WRITE EXISTS" (query)))
           (is (= "HOST ENABLED\nDOWNLOAD OUT WRITE EXISTS" (c "CP QUERY HOST DOWNLOAD")))
           (m "CP REVOKE HGLABPLH HOST UPLOAD SRC")
           (is (= "HOST ENABLED\nUPLOAD SRC DIR EXISTS" (c "CP QUERY HOST UPLOAD")))
           (m "CP REVOKE HGLABPLH QUERY HOST")
           (is (thrown? Exception (query)))
           (is (= "0.83.8" (:result (live "RELEASE"))))
           (is (= 8 (:rc (live "RESTORE somewhere"))))
           (is (= 0 (:rc (live "NEWDISK HGLABPLH 194 HG0194 4"))))
           (is (= 8 (:rc (live "NEWDISK HGLABPLH 194 OTHER 4"))))
           (is (re-find #"HG0194" (:result (live "VOLUMES"))))
           (is (re-find #"194 HG0194 RW" (:result (live "DISKS HGLABPLH"))))
           (is (= :ok (c "ACCESS 194 E")))
           (c "WRITE TEST DATA E hello")
           (is (= "hello" (c "TYPE TEST DATA E")))))))))


(deftest ^{:doc "Reproduce 30 common files, switch modes and redirect without changing grants."} sharing
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/state"))
           uid "HGLABPLH" src (io/file home "Input") out (io/file home "Out")]
       (doseq [d [src out]] (.mkdirs (io/file d uid)))
       (dotimes [i 30] (spit (io/file src (str "F" i ".TXT")) "shared"))
       (with-open [h (cp/open! home)]
         (cp/admin! h "CREATE USER HGLABPLH 1M")
         (cp/admin! h "INSTALL CMS HGLABPLH AB")
         (let [main (accounts/login h "MAIN") t (accounts/login h uid)
               m #(cp/command! h main (str "CP " %))
               run #(execute h t (str "address HOST\n'USE UPLOAD SRC'\n'USE DOWNLOAD DST'\n" %))
               count-files #(first (:output (run "'DIR * (STEM F.'\nsay f.0")))]
           (m "DEFINE HOST UPLOAD SRC Input")
           (m "DEFINE HOST DOWNLOAD DST Out PRIVATE")
           (doseq [v ["UPLOAD SRC" "DIR SRC" "EXISTS UPLOAD SRC" "DOWNLOAD DST" "EXISTS DOWNLOAD DST"]]
             (m (str "GRANT HGLABPLH HOST " v)))
           (is (= "0" (count-files)))
           (is (= 0 (:rc (m "MSG OPERATOR SET HOST UPLOAD SRC SHARED"))))
           (is (= "30" (count-files)))
           (is (= 0 (:rc (run "'EXISTS UPLOAD F0.TXT'"))))
           (is (= 0 (:rc (run "'UPLOAD A TXT B TEXT F0.TXT'"))))
           (is (= 0 (:rc (run "'DOWNLOAD A TXT B TEXT PRIVATE.TXT'"))))
           (is (.isFile (io/file out uid "PRIVATE.TXT")))
           (m "SET HOST DOWNLOAD DST SHARED")
           (is (= 0 (:rc (run "'DOWNLOAD A TXT B TEXT PUBLIC.TXT'"))))
           (is (= 0 (:rc (run "'EXISTS DOWNLOAD PUBLIC.TXT'"))))
           (is (= 4 (:rc (run "'DOWNLOAD A TXT B TEXT PUBLIC.TXT'"))))
           (is (.isFile (io/file out "PUBLIC.TXT")))
           (is (thrown? Exception (m "DEFINE HOST UPLOAD SRC Missing SHARED")))
           (is (= "30" (count-files)))
           (m "DEFINE HOST UPLOAD SRC Out")
           (is (= "1" (count-files)))
           (m "DEFINE HOST DOWNLOAD DST Input PRIVATE")
           (is (= 0 (:rc (run "'DOWNLOAD A TXT B TEXT REDIR.TXT'"))))
           (is (.isFile (io/file src uid "REDIR.TXT")))
           (m "SET HOST UPLOAD SRC PRIVATE")
           (is (= 0 (:rc (run "'EXISTS PRIVATE.TXT'"))))
           (is (thrown? Exception (cp/command! h t "CP SET HOST UPLOAD SRC SHARED")))
           (m "REVOKE HGLABPLH HOST DIR SRC")
           (is (= 12 (:rc (run "'DIR * (STEM F.'"))))))))))
