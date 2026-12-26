;; services_test.clj — IPL services, FIFO scheduling and directory metadata.
;; SERVICES.md
(ns esa390.services-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.accounts :as a]
            [esa390.cp-test :refer [sandbox]] [esa390.rxenv :as env] [esa390.lab :as lab]
            [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Drive a concurrent service with one blocked request and ordered callers."} fifo
  (let [system (atom {}) local (atom {}) started (promise) gate (promise) seen (atom [])
        ctl #(env/control :m local % (fn [_ _] "/* REXX */") nil system true)
        send! (fn [id] (future
                         (env/dispatch id local "TEST" (str id) nil system
                           (fn [_ _ {:keys [command]}]
                             (swap! seen conj command)
                             (when (= id 1) (deliver started true) (deref gate 10000 nil))
                             (if (= id 3) (throw (Exception. "test failure")) {:rc id :output [command]})))))
        enqueue (fn [id] (let [job (send! id)]
                           (loop [n 500]
                             (when (and (pos? n) (< (count @(:queue (@system "TEST"))) (dec id)))
                               (Thread/sleep 5) (recur (dec n))))
                           job))]
    (is (= 0 (ctl "REGISTER TEST REXX HANDLER SYSTEM")))
    (let [one (send! 1) _ (is (deref started 5000 nil)) jobs (mapv enqueue [2 3 4])]
      (is (= 12 (ctl "DROP TEST")))
      (deliver gate true)
      (is (= [1 2 24 4] (mapv #(:rc (deref % 10000 nil)) (cons one jobs))))
      (is (= ["1" "2" "3" "4"] @seen))
      (is (= 0 (ctl "DROP TEST"))))))


(deftest ^{:doc "Install SYSPROF via MAIN, restart CP, verify TSO and timestamps."} profile
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/state")) image (str dir "/cp249.ckd")
           profile (slurp "CMS/SYSPROF.EXEC") ]
       (with-open [h (cp/open! dir image)]
         (is (:absent (:sysprof h)))
         (let [m (a/login h "MAIN") c #(cp/command! h m %)]
           (doseq [line ["CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 4 MAIN"
                         "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN"]]
             (cp/admin! h line))
           (c (str "WRITE SYSPROF EXEC D " profile))
           (is (= ["SYSPROF EXEC D"] (c "LISTFILES * * D")))
           (let [list! #(first (c "LISTFILES * * D (ALLDATES")) row (list!)]
             (is (re-find #"LAST-CHANGED 20.*CREATED 20" row))
             (Thread/sleep 1100)
             (c (str "WRITE SYSPROF EXEC D " profile))
             (is (not= row (list!)))
             (is (= (last (clojure.string/split row #"CREATED ")) (last (clojure.string/split (list!) #"CREATED ")))))
           (c "EXEC FILELIST * * D (ALLDATES")
           (let [screen (t/display (cp/screen h m))]
             (is (re-find #"Created" (screen 1)))
             (is (re-find #"SYSPROF.*20\d\d-.*20\d\d-" (screen 2))))))
       (with-open [h (cp/open! dir)] (is (empty? @(:live h))))
       (with-open [h (cp/open! dir image)]
         (is (= 0 (:rc (:sysprof h))) (str (:sysprof h)))
         (is (some #{"VSE startup RC 0"} (:output (:sysprof h))))
         (is (= #{"MVSG" "VSE"} (set (map :uid (vals @(:live h))))))
         (is (every? :disconnected? (vals @(:live h))))
         (is (:ready @(:mvs-state (first (filter #(= "MVSG" (:uid %)) (vals @(:live h)))))))
         (is (= profile (cp/command! h (a/login h "OPERATOR") "TYPE SYSPROF EXEC A"))))))))


(deftest ^{:doc "Preserve existing operator files and unrelated MAIN devices during adoption."} conflicts
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/state")) image (str dir "/cp249.ckd")]
       (with-open [h (cp/open! dir)]
         (cp/admin! h "INSTALL CMS OPERATOR AB")
         (cp/admin! h "LINK DISK OPERATOR 192 MAIN 194 R")
         (cp/command! h (a/login h "OPERATOR") "WRITE PRIVATE DATA A Original"))
       (with-open [h (cp/open! dir image)]
         (let [m (a/login h "MAIN") op (a/login h "OPERATOR")
               c #(cp/command! h m %)]
           (is (= ["OPERATOR" "192"] (get-in @(:state h) [:users "MAIN" :disks "194" :source])))
           (is (= "Original" (cp/command! h op "TYPE PRIVATE DATA A")))
           (is (empty? (c "LISTFILES D")))
           (c "WRITE NOTE DATA D Hello")
           (is (= "Hello" (cp/command! h op "TYPE NOTE DATA D")))
           (let [before (first (c "LISTFILE NOTE DATA D (ALLDATES"))]
             (c "RENAME NOTE DATA D OTHER DATA D")
             (is (= (.replace ^String before "NOTE" "OTHER") (first (c "LISTFILE OTHER DATA D (ALLDATES")))))
           (c "WRITE SYSPROF EXEC D /* REXX */ exit 17")))
       (with-open [h (cp/open! dir image)]
         (is (= 17 (:rc (:sysprof h))))
         (is (= ["OTHER DATA D"] (cp/command! h (a/login h "MAIN") "LISTFILE OTHER DATA D"))))))))
