;; windows_test.clj — Gleichzeitige Benutzer mit gemeinsamem CP und unabhängigen Swing-Modellen.
(ns esa390.windows-test
  (:require [clojure.test :refer :all] [esa390.es9000 :as es] [esa390.cp :as cp]
            [esa390.cp-test :refer [sandbox]] [esa390.lab :as lab]))


(deftest parallel-guests
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           issue (fn [session line] (es/issue! session line (fn [f] (f (char-array "temporary-passphrase")))))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN" "PASSWORD OPERATOR"]] (issue m line))
         (let [a (es/guest-machine m) b (es/guest-machine m)
               send-job (fn [g line] (.submit (:worker @g) ^java.util.concurrent.Callable
                                             (fn [] [(Thread/currentThread) (issue g line)])))]
           (try
             (let [x (send-job a "LOGON MAIN") y (send-job b "LOGIN OPERATOR")]
               (is (not= (first (.get x)) (first (.get y))))
               (is (nil? (:tok @m)))
               (is (= 2 (count @(:live (:cp @m)))))
               (is (thrown? Exception (issue a "POWER OFF")))
               (is (identical? (:cp @a) (:cp @b)))
               (is (not= (:tok @a) (:tok @b)))
               (let [p (es/edt! #(es/console-panel a nil))]
                 (es/edt! #((:submit p) "QUERY USERID"))
                 (.get (send-job a "STATUS"))
                 (is (.contains (es/edt! #(.getText (:output p))) "MAIN")))
               (issue b "MSG MAIN Test")
               (is (= "Test" (:text (first (issue a "RECEIVE MSG")))))
               (es/disconnect! b)
               (is (= "MAIN" (issue a "QUERY USERID")))
               (is (= :running (:phase @m))))
             (finally (es/disconnect! a) (es/disconnect! b))))
         (finally (es/stop! m)))))))


(deftest login-dialog-dispatch
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/data")))
           secret (fn [f] (f (char-array "temporary-passphrase")))]
       (try
         (doseq [line ["POWER ON" "IPL 249" "PASSWORD MAIN"]] (es/issue! m line secret))
         (let [g (es/guest-machine m)]
           (try
             (binding [esa390.rexx.runtime/*io* {:login (fn [auth] (auth "MAIN" (char-array "temporary-passphrase")))}]
               (is (= "MAIN  CMS READY" (es/issue! g "LOGON" secret))))
             (is (= "MAIN" (:uid @g)))
             (is (nil? (:tok @m)))
             (es/issue! m "SYSTEM RESET" secret)
             (is (thrown? Exception (es/issue! g "QUERY USERID" secret)))
             (finally (es/disconnect! g))))
         (finally (es/stop! m)))))))
