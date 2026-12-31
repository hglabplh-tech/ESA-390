;; See RELEASE-0.51.md in the project root.
(ns esa390.release51-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp-test :refer [sandbox]] [esa390.cp :as cp]
            [esa390.controller3270 :as ctl] [esa390.es9000 :as es]
            [esa390.vsam :as vs] [esa390.dasd :as d] [esa390.lab :as lab] [esa390.subsystem3270 :as t]
            [esa390.xedit.core :as x] [esa390.xedit.panel :as p]
            [esa390.xedit.host :as host])
  (:import [java.io DataInputStream DataOutputStream]
           [java.net ServerSocket InetAddress]
           [esa390.dasd StorageImage StorageImage$Geometry]))


(deftest ^{:doc "Verify record length enforcement and overwrite mode."} records
  (let [row (str (apply str (repeat 79 "A")) "Z")
        e (x/init "A B A" row)
        v (-> (p/render e) (p/stroke :text "X" false))
        edit (first (p/receive e v))
        saved (atom nil)
        h {:readfile (constantly row) :writefile #(reset! saved %2) :putbuf identity}]
    (is (:ins? edit))
    (is (= (str "X" row) (first (:lines edit))))
    (is (s/includes? (first (t/display v)) "F 80 Col 2"))
    (is (s/includes? (second (t/display v)) "exceeds"))
    (is (thrown? Exception (host/save! h edit "" true)))
    (is (nil? @saved))
    (let [fixed (first (p/receive e (p/stroke v 8 nil false)))]
      (host/save! h fixed "" false)
      (is (= row @saved)))
    (is (= (str "B" (subs row 1)) (first (:lines (first (p/receive e (p/stroke (p/stroke (p/render e) 155 nil false) :text "B" false)))) ) ) "overwrite")))


(defn ^{:static true :edit "2026-12-21"} terminal
  "Return a socket driver that sends keystrokes and waits for login or CMS readiness."
  [sock]
  (let [in (DataInputStream. (.getInputStream sock))
        out (DataOutputStream. (.getOutputStream sock))
        screen (atom (t/blank))
        send! (fn [ev] (when-let [v (ctl/exchange in out ev)] (reset! screen v)))]
    (fn [event]
      (cond
        (= event :poll) (send! nil)
        (or (keyword? event) (vector? event))
        (loop [n 600]
          (send! nil)
          (cond (s/includes? (str (t/display @screen)) (if (= event :login) "UserID" (str (second event) "  CMS READY"))) true
                (zero? n) (throw (ex-info "Timeout" {:event event :first (first (t/display @screen))}))
                :else (do (Thread/sleep 25) (recur (dec n)))))
        (string? event) (doseq [ch event] (send! [0 ch false false]))
        :else (send! [event (char 0) false false])))))


(deftest ^{:doc "Check parallel session ports and reuse after logoff."} sessions
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           cmd #(es/issue! m % nil) ids (mapv #(format "U%02d" %) (range 30))
           sockets (atom [])]
       (try
         (cmd "POWER ON") (cmd "IPL 249")
         (doseq [id (conj ids "MAIN")]
           (when-not (= id "MAIN") (cp/admin! (:cp @m) (str "CREATE USER " id " 64K")))
           (cp/password! (:cp @m) id (char-array "temporary-passphrase")))
         (cmd "NET3270 START 0")
         (with-open [busy (ServerSocket. 5001 1 (InetAddress/getByName "127.0.0.1"))]
           (let [clients (mapv (fn [_] (let [sock (ctl/connect "127.0.0.1" (get-in @m [:listener :port]))]
                                         (swap! sockets conj sock) (terminal sock))) ids)
                 ports (set (map #(.getPort %) @sockets))
                 login (fn [client id]
                         (client :login) (client id) (client 9) (client "temporary-passphrase") (client 10)
                         (client [:cms id]))]
             (is (= 30 (count ports))) (is (every? #(<= 5002 % 5061) ports))
             ;; Active Swing clients poll even after their own authentication completes.
             ;; Preserve the controller idle timeout while slower peers finish.
             (let [waiting (java.util.concurrent.CountDownLatch. (count clients))
                   join (fn [client id]
                          (let [ok (try (login client id) (finally (.countDown waiting)))]
                            (while (not (.await waiting 500 java.util.concurrent.TimeUnit/MILLISECONDS))
                              (client :poll))
                            ok))]
               (is (every? true? (mapv deref (mapv #(future (join %1 %2)) clients ids)))))
             (is (= 30 (count @(:live (:cp @m)))))
             (let [c (first clients)]
               (c "LOGOFF") (c 10) (is (c :login))
               (is (= 29 (count @(:live (:cp @m)))))
               (is (login c (first ids))))))
         (finally (doseq [sock @sockets] (.close sock)) (es/stop! m)))
       (let [image (.toPath (java.io.File. (str root "/data/system.3390")))
             dest (.toPath (java.io.File. (str root "/restored")))]
         (is (= (StorageImage$Geometry. 1 false) (StorageImage/geometry image)))
         (StorageImage/restore image dest)
         (with-open [h (cp/open! (str dest))]
           (is (= "Alpha" (first (s/split-lines (cp/command! h (cp/logon! h "MAIN" (char-array "temporary-passphrase")) "TYPE DEMO DATA A")))))))))))


(deftest ^{:doc "Scroll across a record wider than the edit viewport."} viewport
  (let [e (assoc (x/init "A B A" "") :recfm "V")
        text (apply str (repeat 81 "X"))
        v (p/stroke (p/render e) :text text false)
        next (first (p/receive e v))]
    (is (= text (first (:lines next))))
    (is (x/overflow next))
    (is (s/includes? (first (t/display v)) "V 80 Col 82"))))


(deftest ^{:doc "Pack and restore logical media in a storage image."} media
  (sandbox
   (fn [root]
     (doseq [kind [:os :mvs :vse]]
       (let [path (str root "/" (name kind) ".dasd")]
         (d/format! path kind "VOL001" 1)
         (with-open [v (d/mount path)]
           (d/create! v "TEXT" {:recfm "V" :lrecl 8})
           (d/write-lines! v "TEXT" ["X  " "" "12345678"])
           (is (thrown? Exception (d/write-lines! v "TEXT" ["123456789"]))))
         (with-open [v (d/mount path)]
           (d/create! v "SHORT" {:recfm "V" :lrecl 132})
           (d/write-lines! v "SHORT" ["x"])
           (vs/define! v {:name "DEMO.KSDS" :org :KSDS :keys [4 0] :max 80})
           (is (= ["DEMO.KSDS"] (mapv :name (vs/listcat v))))
           (is (= "V" (:recfm (d/info v "TEXT"))))
           (is (= ["X  " "" "12345678"] (d/lines v "TEXT"))))))
     (let [archive (.toPath (java.io.File. (str root "/data.zip")))
           img (.resolveSibling archive "fixed.3390")]
       (with-open [z (java.util.zip.ZipOutputStream. (java.io.FileOutputStream. (.toFile archive)))]
         (.putNextEntry z (java.util.zip.ZipEntry. "demo.het"))
         (.write z (.getBytes "fixture" "UTF-8")))
       (try
         (System/setProperty "esa390.image.model" "2")
         (System/setProperty "esa390.image.mode" "fixed")
         (StorageImage/checkpoint img archive)
         (is (= (* 2226 15 56664) (.length (.toFile img))))
         (is (= "HET" (str (.medium (first (StorageImage/list img))))))
         (finally (System/clearProperty "esa390.image.model") (System/clearProperty "esa390.image.mode")))))))
