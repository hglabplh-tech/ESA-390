;; list_test.clj — Regression tests for list.
;; MAINTENANCE.md
(ns esa390.list-test
 (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
           [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]))


(deftest ^{:doc "Check file listing and selection behavior."} listing
 (sandbox
  (fn [root]
   (with-open [h (cp/open! (lab/create! (str root "/new")))]
    (cp/password! h "MAIN" (char-array "File list test"))
    (let [a (cp/logon! h "MAIN" (char-array "File list test"))
          c #(cp/command! h a %) x #(cp/xedit! h a % nil)
          prefix (fn [cmd] (cp/terminal! h a :move (- 161 (:cursor (cp/screen h a))))
                    (cp/terminal! h a :text cmd) (cp/editor-key! h a :enter))]
      (c "WRITE FIRST DATA B alpha")
      (is (= 0 (:rc (c "FILE LIST B"))))
      (is (.contains (first (t/display (cp/screen h a))) "FILE LIST B"))
      (is (= 0 (:rc (prefix "COPY * (NEW DATA A)"))))
      (is (= "alpha" (c "TYPE NEW DATA A")))
      (is (pos? (:rc (x "PFX 1 COPY * (NEW DATA A)"))))
      (is (= 0 (:rc (x "PFX 1 X *"))))
      (is (= "FIRST DATA B" (get-in @(:live h) [a :editor :id])))
      (c "WRITE CMD EXEC A /* REXX */\naddress CP 'QUERY USERID'\naddress COMMAND 'CMS QUERY SYSTEM'\naddress COMMAND 'XEDIT REPLACE beta'\nexit rc")
      (is (= 0 (:rc (c "EXEC CMD"))))
      (x "FILE")
      (is (= "beta" (c "TYPE FIRST DATA B")))
      (is (= 0 (:rc (prefix "ERASE *"))))
      (is (= [] (c "FILELIST B")))
      (x "QUIT") (is (not (cp/editing? h a))))))))


(deftest ^{:doc "Verify listing access without operator authority."} non-operator-lists
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (cp/password! h "MAIN" (char-array "File list test"))
       (let [main (cp/logon! h "MAIN" (char-array "File list test"))]
         (cp/command! h main "MSG OPERATOR CREATE USER DEV 1M")
         (cp/command! h main "MSG OPERATOR INSTALL CMS DEV ABC")
         (cp/password! h "DEV" (char-array "File list test"))
         (let [tok (cp/logon! h "DEV" (char-array "File list test"))
               c #(cp/command! h tok %)]
           (doseq [m ["A" "B" "C"]] (c (str "WRITE DEMO DATA " m " hello")))
           (doseq [m ["A" "B" "C" "P"]]
             (let [rows (c (str "FILELIST " m))]
               (is (seq rows))
               (doseq [op ["list file" "list files" "listfile" "listfiles" "filelist"]]
                 (is (= rows (c (str op " " m "1")))))
               (is (= 0 (:rc (c (str "FILE LIST " m "1")))))
               (cp/xedit! h tok "QUIT" nil)))
           (is (= ["DEMO DATA A" "DEMO DATA B" "DEMO DATA C"] (c "LISTFILE D%M* DATA *")))
           (is (= (c "LIST FILES") (c "FILELIST * * *")))
           (is (= 0 (:rc (c "FILE LIST"))))
           (is (= (c "LIST FILES") (get-in @(:live h) [tok :editor :lines])))
           (cp/xedit! h tok "QUIT" nil)
           (is (thrown? Exception (c "ERASE FILELIST EXEC P")))
           (cp/interactive! h tok "FILELIST FILELIST EXEC P")
           (is (zero? (:rc (cp/editor-key! h tok 7))))
           (is (= ["FILELIST EXEC P"] (get-in @(:live h) [tok :editor :lines])))
           (cp/editor-key! h tok 3)
           (is (thrown? Exception (c "WRITE BAD DATA P no")))
           (c "RELEASE B")
           (is (thrown? Exception (c "LIST FILES B1")))
           (is (not-any? #(.endsWith % " B") (c "LIST FILES")))))))))


(deftest ^{:doc "Interactively scroll a full directory, run row commands and return from XEDIT with the same selection."} fullscreen-filelist
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/new")))]
       (let [pw (char-array "File list test")
             _ (cp/password! h "MAIN" pw)
             tok (cp/logon! h "MAIN" pw)
             c #(cp/command! h tok %)
             view #(cp/interactive! h tok %)
             b #(get-in @(:live h) [tok :editor])
             screen #(cp/screen h tok)
             key #(cp/editor-key! h tok %)
             stroke #(cp/terminal! h tok :stroke % nil false)
             text #(cp/terminal! h tok :text %)
             command (fn [line] (stroke 36) (text line) (key :enter))]
         (doseq [i (range 1 43)] (c (format "WRITE R%03d DATA B data-%d" i i)))
         (is (= 42 (count (c "FILELIST R* DATA B"))))
         (is (not (cp/editing? h tok)))
         (is (clojure.string/includes? (view "FILELIST R* DATA B") "FILE LIST R* DATA B"))
         (is (= 1 (:pos (b))))
         (is (= 19 (count (filter #(clojure.string/includes? % " DATA") (subvec (t/display (screen)) 2 21)))))
         (is (clojure.string/includes? (last (t/display (screen))) "7=BACKWARD"))
         ;; Type a prefix then scroll without executing it or losing it.
         (text "TYPE")
         (dotimes [_ 24] (stroke 40))
         (is (= 25 (:pos (b))))
         (is (= "R025 DATA B" (get (:lines (b)) (dec (:pos (b))))))
         (is (> (:top (b)) 1))
         (is (= "TYPE" (get-in (b) [:prefixes "R001 DATA B"])))
         (is (= 42 (count (c "FILELIST R* DATA B"))))
         (is (= 0 (:rc (key 5))))
         (is (= "R025 DATA B" (:id (b))))
         (cp/xedit! h tok "REPLACE updated" nil)
         (is (= 0 (:rc (cp/xedit! h tok "FILE" nil))))
         (is (= "R* DATA B" (:directory (b))))
         (is (= 25 (:pos (b))))
         (is (= "updated" (c "TYPE R025 DATA B")))
         (is (= 0 (:rc (key 7))))
         (is (= 6 (:pos (b))))
         (is (= 0 (:rc (key 8))))
         (is (= 25 (:pos (b))))
         (is (= 0 (:rc (key 6))))
         (is (= "updated" (c "TYPE R025 DATA B")))
         (is (= "R025 DATA B" (:erase-target (b))))
         (is (= 0 (:rc (command "HELP"))))
         (is (nil? (:erase-target (b))))
         (is (= "updated" (c "TYPE R025 DATA B")))
         (let [row (- 25 (:top (b))) target (+ 161 (* 80 row))]
           (cp/terminal! h tok :move (- target (:cursor (screen)))))
         (is (= 0 (:rc (key 6))))
         (is (= 0 (:rc (command "YES"))))
         (is (= 41 (count (c "FILELIST R* DATA B"))))
         (is (empty? (c "FILELIST R025 DATA B")))
         (is (= "data-26" (c "TYPE R026 DATA B")))
         (is (= "R026 DATA B" (get (:lines (b)) (dec (:pos (b))))))
         (is (= 0 (:rc (command "SET 'PF7' TYPE"))))
         (is (clojure.string/includes? (last (t/display (screen))) "7=TYPE"))
         ;; PF7 on command line must not run a row command.
         (is (= 0 (:rc (key 7))))
         (is (clojure.string/includes? (:message (b)) "Place cursor"))
         (stroke 38)
         (let [id (get (:lines (b)) (dec (:pos (b))))]
           (is (= 0 (:rc (key 7))))
           (is (= 41 (count (c "FILELIST R* DATA B"))))
           (is (= [(c (str "TYPE " id))] (:last-output (b)))))
         (is (= 0 (:rc (command "SET PF 7 ERASE"))))
         (is (= "BACKWARD" (get-in (b) [:settings :pf 7])))
         (stroke 33) (is (= 41 (count (c "FILELIST R* DATA B"))))
         (stroke 34) (is (= 41 (count (c "FILELIST R* DATA B"))))
         (command "TOP")
         ;; Move from command area directly to first file prefix, invoke draft.
         (cp/terminal! h tok :move (- 161 (:cursor (screen))))
         (is (= 0 (:rc (key :enter))))
         (is (= ["data-1"] (:last-output (b))))
         (text "COPY NEW DATA A")
         (is (= 0 (:rc (key :enter))))
         (is (= "data-1" (c "TYPE NEW DATA A")))
         (is (= 0 (:rc (key 3))))
         (is (not (cp/editing? h tok)))
         ;; Same filename on two disks: execute exact selected mode, not the first search hit.
         (c "WRITE RUNME EXEC A /* REXX */\nsay 'A';exit 9")
         (c "WRITE RUNME EXEC B /* REXX */\nparse arg v;say 'B' v;exit 4")
         (view "FILELIST RUNME EXEC B")
         (text "EXEC hello")
         (let [r (key :enter)]
           (is (= 4 (:rc r)))
           (is (= ["B hello"] (:output r))))
         (is (= "RUNME EXEC B" (first (:lines (b)))))
         ;; A blank row must not erase the still-selected file.
         (cp/terminal! h tok :move (- 321 (:cursor (screen))))
         (is (= 0 (:rc (key 6))))
         (is (= ["RUNME EXEC B"] (:lines (b))))
         (is (clojure.string/includes? (:message (b)) "Place cursor"))
         (is (= 0 (:rc (key 3))))
         (is (not (cp/editing? h tok))))))))


(deftest ^{:doc "Directory and online-user aliases share existing privileges; FORCE invalidates only the victim token."} cp-user-lists
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (let [pw (char-array "user-list-test")
             _ (doseq [id ["MAIN" "OPERATOR"]] (cp/password! h id pw))
             main (cp/logon! h "MAIN" pw)
             cmd #(cp/command! h main %)]
         (doseq [id ["U1" "U2" "OFFLINE"]]
           (cmd (str "CREATE USER " id " 1M"))
           (cp/password! h id pw))
         (let [u1 (cp/logon! h "U1" pw) u2 (cp/logon! h "U2" pw)
               operator (cp/logon! h "OPERATOR" pw)
               ordinary #(cp/command! h u1 %)
               op #(cp/command! h operator %)]
           (is (= (cmd "QUERY USERS") (cmd "CP LIST USERS") (cmd "LIST USERS")))
           (is (some #{"OFFLINE"} (cmd "LIST USERS")))
           (is (= ["MAIN     - 2000" "OPERATOR - 2003" "U1       - 2001" "U2       - 2002"] (cmd "Q NAMES") (cmd "QUERY ONLINE")
                  (cmd "CP QUERY LOGGED ON") (cmd "LIST LOGGEDON USERS")))
           (is (= "OFFLINE NOT LOGGED ON" (cmd "QUERY USER OFFLINE")))
           (is (= "ABSENT NOT LOGGED ON" (cmd "QUERY USER ABSENT")))
           (is (= "U1       - 2001" (cmd "QUERY USER U1") (cmd "CP Q USERS U1")))
           (is (some #{"OFFLINE NOT LOGGED ON"} (cmd "QUERY DIRECTORY")))
           (is (re-find #"ESA390 VM EXTENSION" (first (cmd "Q DIRECTORY U1"))))
           (is (thrown? Exception (ordinary "QUERY DIRECTORY")))
           (cmd "GRANT U1 QUERY DIRECTORY OFFLINE")
           (is (some #{"OFFLINE NOT LOGGED ON"} (ordinary "QUERY DIRECTORY OFFLINE")))
           (is (thrown? Exception (ordinary "QUERY DIRECTORY")))
           (is (thrown? Exception (ordinary "QUERY DIRECTORY MAIN")))
           (is (thrown? Exception (cmd "QUERY DIRECTORY U1 U2")))
           (doseq [request ["CP LIST USERS" "LIST USERS" "QUERY ONLINE" "CP FORCE USER U2"]]
             (is (thrown-with-msg? Exception #"CP authorization" (ordinary request))))
           (cmd "GRANT U1 QUERY NAMES")
           (is (= (cmd "Q NAMES") (ordinary "QUERY LOGGEDON")))
           (is (= {:forced "U1"} (op "CP FORCE USER U1")))
           (is (thrown? Exception (ordinary "QUERY USERID")))
           (is (= "U2" (cp/command! h u2 "QUERY USERID")))
           (is (= ["MAIN     - 2000" "OPERATOR - 2003" "U2       - 2002"] (cmd "QUERY ONLINE")))
           (is (some #{"U1"} (cmd "LIST USERS")))
           (is (= {:forced "U2"} (cmd "FORCE USER U2")))
           (is (= ["MAIN     - 2000" "OPERATOR - 2003"] (cmd "CP QUERY NAMES")))
           (is (thrown? Exception (cmd "CP FORCE USER U2")))))))))


(deftest ^{:doc "Check historical FILELIST profiles and keep a non-destructive custom key."} paging-profile
  (let [repair esa390.xedit.filelist/safe-profile
        old {1 "HELP" 3 "QUIT" 4 "CMDLINE" 5 "REFRESH" 7 "ERASE" 8 "FORWARD"}]
    (is (= ["XEDIT" "ERASE" "BACKWARD" "FORWARD"] (mapv (repair old) [5 6 7 8])))
    (is (= (repair old) (repair (repair old))))
    (is (= "TYPE" (get (repair {7 "TYPE"}) 7)))
    (is (= "FORWARD" (get (repair {8 "CMS ERASE"}) 8)))))
