;; See LIST-GUEST.md for the CMS list API and supported languages.
(ns esa390.list-guest-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.lab :as lab] [esa390.classic :as d] [esa390.accounts :as a]
            [esa390.cp-test :refer [sandbox]] [esa390.rexx.runtime :as rx]
            [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Compile all four callers and use a real transient REXX environment on disk A."} guest-lists
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 1024)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 1020 RW")
         (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
               play (fn [steps execute]
                      (let [pending (atom steps)]
                        (binding [rx/*io* {:panel-driver
                                           (fn [screen term _]
                                             (let [key (first @pending)]
                                               (assert key)
                                               (is (s/includes? (nth (t/display (screen)) 19) "35 records"))
                                               (swap! pending next)
                                               (term :press key)))}]
                          (let [result (execute)]
                            (is (empty? @pending))
                            result))))]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (doseq [[name ft] [["LSTGUEST" "PANEL"] ["LSTFILL" "EXEC"] ["LSTC" "C"]
                              ["LSTPLI" "PLI"] ["LSTF77" "FORTRAN"] ["LSTCOB" "COBOL"]]]
             (cmd (str "WRITE " name " " ft " A " (slurp (str "CMS/" name "." ft)))))
           (doseq [[compile-line run-line] [["CC LSTC A" "CRUN LSTC A"]
                                            ["PLI LSTPLI A (BOTH" "RUN LSTPLI"]
                                            ["FORTVS LSTF77 A" "RUN LSTF77"]
                                            ["COBOL LSTCOB A" "RUN LSTCOB"]]]
             (cmd compile-line)
             (let [r (play [:pf8 :enter] #(cmd run-line))]
               (is (= 0 (:rc r)) run-line)
               (is (= ["ENTER" "Customer 16"] (mapv s/trim (:response r))) run-line)))
           (let [api (#'cp/list-service h token) read-key #(api "lstget" %)]
             (is (= "0" (play [:enter] #(api "lstopen" "LSTGUEST"))))
             (is (= ["35" "ITEM." "2" "ID" "Customer name" "C35" "1" "S" ""]
                    (mapv read-key ["COUNT" "STEM" "COLCOUNT" "COLUMN.1" "0.CUSTOMER"
                                    "35.ID" "SELECTED" "LISTACT.1" "1.SECRET"])))
             (is (= "0" (play [:pf3] #(api "lstopen" "LSTGUEST"))))
             (is (= ["PF3" "0" ""] (mapv read-key ["AID" "SELECTED" "SELECTED.ID"])))
             (is (= "8" (api "lstopen" "../FILE")))
             (is (= "" (read-key "COUNT"))))))))))


(deftest ^{:doc "Check direct cells, overlay precedence, failed opens and per-run isolation."} direct-items
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [disk (str root "/data")]
         (d/format! disk :fba "SCR001" 1024)
         (cp/register! h "SCR" :fba disk)
         (cp/admin! h "ASSIGN DISK MAIN 191 SCR 2 1020 RW")
         (let [token (a/login h "MAIN") cmd #(cp/command! h token %)
               api (#'cp/list-service h token)
               put-cell #(api "lstput" (str %1 (char 0) %2))
               get-cell #(api "lstget" %)]
           (cmd "CMSFORMAT 191")
           (cmd "ACCESS 191 A")
           (cmd "WRITE LSTTEST EXEC A /* custom */")
           (lab/install-list-examples! h token)
           (is (= "/* custom */" (cmd "TYPE LSTTEST EXEC A")))
           (is (s/starts-with? (lab/install-list-examples! h token) "Installed 0 "))
           (doseq [[compile-line run-line] [["CC PUTC90 A" "CRUN PUTC90 A"]
                                            ["PLI PUTPLI A (BOTH" "RUN PUTPLI"]
                                            ["FORTVS PUTF77 A" "RUN PUTF77"]
                                            ["COBOL PUTCOB A" "RUN PUTCOB"]]]
             (cmd compile-line)
             (binding [rx/*io* {:panel-driver
                                (fn [screen term _]
                                  (let [rows (t/display (screen))]
                                    (is (s/includes? (rows 4) "Ada Lovelace") run-line)
                                    (is (s/includes? (rows 5) "Grace Hopper") run-line))
                                  (term :tab) (term :press :enter))}]
               (let [reply (cmd run-line)]
                 (is (= 0 (:rc reply)) run-line)
                 (is (= ["ENTER" "Grace Hopper"] (mapv s/trim (:response reply))) run-line))))
           (binding [rx/*io* {:panel-driver (fn [_ term _] (term :press :enter))}]
             (is (= "16" (put-cell "0.ID" "bad")))
             (is (= "28" (put-cell "1.ID" (apply str (repeat 1025 "x")))))
             (is (= "0" (put-cell "1.UNKNOWN" "bad")))
             (is (not= "0" (api "lstopen" "PUTLIST")))
             (is (= "0" (put-cell "1.customer" "first")))
             (is (= "0" (put-cell "1.CUSTOMER" "Mixed = 'value'")))
             (is (= "0" (api "lstopen" "LSTGUEST")))
             (is (= "Mixed = 'value'" (get-cell "1.CUSTOMER")))
             (is (= "C1" (get-cell "1.ID")))
             (is (= "0" (api "lstopen" "PUTLIST")))
             (is (= "0" (get-cell "COUNT")))
             (is (= "CLIENTS." (get-cell "STEM")))
             (is (= "" (get-cell "1.CUSTOMER"))))))))))
