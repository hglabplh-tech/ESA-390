;; desktop_test.clj — Repeatable headless swing and stream tests.
;; CMS-GRID.md
(ns esa390.desktop-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.login :as login]
            [esa390.accounts :as accounts] [esa390.cms.grid :as grid] [esa390.es9000 :as es]
            [esa390.subsystem3270 :as t] [esa390.cp-test :refer [sandbox]]))


(deftest ^{:doc "Drive the sign-on screen using simulated input."} signon
  (let [driver (fn [screen send _]
                 (send :text "Temporary12345")
                 (is (not (.contains (str (t/display (screen))) "Temporary")))
                 (send :press :enter))]
    (is (= {:user "MAIN" :pass "Temporary12345"} (login/ask! driver (login/panel nil) "MAIN")))
    (is (thrown? Exception (login/panel "FIELD USER 2 2 8 CURSOR\nFIELD PASS 4 2 54 -")))
    (is (= (apply str (repeat 90 "A")) (grid/enter-line (apply str (repeat 90 "A")))))))


(deftest ^{:doc "Check desktop session startup and lifecycle."} desktop
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [main (accounts/login h "MAIN") c #(cp/command! h main %)]
         (c "MSG OPERATOR INSTALL CMS MAIN ABC")
         (c "ACCESS 191 A")
         (c "LOGINPANEL NEW SITE A1")
         (cp/xedit! h main "QUIT" nil)
         (is (= 0 (:rc (c "MSG OPERATOR SET LOGIN SCREEN TO SITE PANEL A1"))))
         (is (= (login/template) (:login-screen @(:state h))))
         (c "MSG OPERATOR CREATE USER DEV 1M")
         (c "MSG OPERATOR INSTALL CMS DEV ABC")
         (let [tok (accounts/login h "DEV")
               run #(cp/command! h tok %) xe #(cp/xedit! h tok % nil)
               stroke #(cp/terminal! h tok :stroke %1 %2 false)
               press #(cp/editor-key! h tok %)]
           (is (thrown? Exception (run "MSG OPERATOR SET LOGIN SCREEN TO DEFAULT")))
           (run "CD B1")
           (run "WRITE DEMO DATA Hello there")
           (run "COPYFILE DEMO DATA B = = C1")
           (run "RENAME DEMO DATA C TEST = C")
           (is (= "Hello there" (run "TYPE TEST DATA C1")))
           (run "COPYFILE FILELIST EXEC P = = B")
           (is (thrown? Exception (run "RENAME FILELIST EXEC P1 BAD = P")))
           (run "WRITE C XEDIT A /* REXX */\nsay 'CUSTOM C'\nexit 0")
           (run "XEDIT NEW DATA")
           (is (= ["CUSTOM C"] (:output (xe "C"))))
           (is (= 167 (:cursor (cp/screen h tok))))
           (is (:ins? (cp/screen h tok)))
           (stroke :text "abc") (stroke 37 nil)
           (stroke 155 nil) (is (not (:ins? (cp/screen h tok))))
           (stroke 155 nil) (is (:ins? (cp/screen h tok)))
           (stroke :text "X")
           (stroke 40 nil) (stroke 40 nil) (stroke :text "end")
           (press 6)
           (is (= "abXc\n\n   end" (run "TYPE NEW DATA B1")))
           (press 4)
           (is (= 1766 (:cursor (cp/screen h tok))))
           (press 2)
           (is (= 167 (:cursor (cp/screen h tok))))
           (xe "PFX 1 CC 2 CC 3 I")
           (xe "FILE")
           (is (= "abXc\n\n   end\nabXc\n\n" (run "TYPE NEW DATA B1"))))))
     (with-open [h (cp/open! root)]
       (is (= (login/template) (:login-screen @(:state h))))))))
