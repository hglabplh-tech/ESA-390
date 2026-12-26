;; CODEPAGE.md documents the CP boot boundary.
(ns esa390.codepage-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.cdevices :as cd]
            [esa390.controller3270] [esa390.lab :as lab] [esa390.transfer :as transfer] [clojure.java.io :as io]
            [esa390.cp-test :refer [sandbox]] [esa390.cms.grid :as grid]
            [esa390.subsystem3270 :as t] [esa390.panel-stream :as panel]
            [esa390.rexx.parse :as rx] [esa390.cmsfs :as fs]))


(deftest ^{:doc "Check authorization, boot persistence and German keyboard bytes in real CP directories."} boot-page
  (sandbox
   (fn [root]
     (let [pw (char-array "temporary-passphrase")
           legacy (panel/encode (panel/parse-source "FIELD CITY 5 3 16 CURSOR Köln"))]
       (with-open [host (cp/open! root)]
         (cp/admin! host "CREATE USER DEV 1M")
         (doseq [user ["MAIN" "DEV"]] (cp/password! host user pw))
         (let [m (cp/logon! host "MAIN" pw) d (cp/logon! host "DEV" pw)
               issue #(cp/command! host m %)]
           (is (= "CODEPAGE CP037 ACTIVE" (cp/command! host d "CP QUERY CODEPAGE")))
           (is (thrown? Exception (cp/command! host d "CP SET CODEPAGE 273")))
           (is (= "CP037 CP273 CP1047 CP1141" (issue "CP QUERY CODEPAGE LIST")))
           (doseq [id ["037" "273" "1047" "1141"]]
             (is (= id (esa390.CodePage/validate (str "cp" id))))
             (is (= id (esa390.CodePage/validate id))))
           (doseq [arg ["CP1208" "CPCP037" "UTF-8" "500" "1141 EXTRA" ""]]
             (is (thrown? Exception (issue (str "CP SET CODEPAGE " arg)))))
           (is (= "CODEPAGE CP037 ACTIVE" (issue "CP Q CODEPAGE")))
           (is (= "CODEPAGE CP1141 SAVED - RESTART REQUIRED" (issue "CP SET CODEPAGE CP1141")))
           (is (= "CODEPAGE CP037 ACTIVE - NEXT START CP1141" (issue "CP QUERY CODEPAGE")))))
       (doseq [[page next-id bytes] [["1141" "273" [74 99]] ["273" "1047" [74 99]]
                                     ["1047" "037" [99 173]] ["037" "037" [99 186]]]]
         (with-open [host (cp/open! root)]
           (let [m (cp/logon! host "MAIN" pw) issue #(cp/command! host m %)
                 text (str "ÄÖÜäöüß[]{}|" (when (= page "1141") "€"))]
             (is (= (str "CODEPAGE CP" page " ACTIVE") (issue "CP QUERY CODEPAGE")))
             (is (= bytes (t/ebcdic "Ä[")))
             (is (= text (grid/enter-line text)))
             (is (= text (rx/decode-bytes (rx/encode-bytes text))))
             (is (= "Köln" (get-in (panel/decode legacy) [:fields 0 :text])))
             (is (= text (get-in (panel/decode (panel/encode (panel/parse-source
                      (str "FIELD CITY 5 3 32 CURSOR " text)))) [:fields 0 :text])))
             (is (= "Ä" (fs/member-text (fs/encoded-member "Ä" "Cp037"))))
             (is (thrown? Exception (grid/enter-line "漢")))
             (issue (str "CP SET CODEPAGE " next-id)))))))))


(deftest ^{:doc "Round-trip German host text and reject lossy replacement without touching the old member."} utf8-host
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/data")) pw (char-array "temporary-passphrase")
           src (str root "/in") dest (str root "/out") text "Grüße € []{}"
           write! (fn [data] (with-open [f (io/output-stream src)] (.write f ^bytes data)))]
       (with-open [h (cp/open! home)]
         (cp/password! h "MAIN" pw)
         (cp/command! h (cp/logon! h "MAIN" pw) "CP SET CODEPAGE CP1141"))
       (with-open [h (cp/open! home)]
         (let [m (cp/logon! h "MAIN" pw) issue #(cp/command! h m %)
               send! #(transfer/command! h m %)
               upload (str "UPLOAD EURO DATA A UTF8 REPLACE " src)]
           (write! (.getBytes text "UTF-8"))
           (send! upload)
           (is (= "UTF-8" (:cpfs-codepage (cp/stored-member h m "EURO DATA A"))))
           (is (= text (issue "TYPE EURO DATA A")))
           (is (= text (cd/text (cd/raw text))))
           (issue "WRITE DEFAULT DATA A Ä€")
           (is (= "Cp1141" (:cpfs-codepage (cp/stored-member h m "DEFAULT DATA A"))))
           (is (= [74 159] (mapv #(bit-and % 255) (fs/member-bytes (cp/stored-member h m "DEFAULT DATA A")))))
           (is (thrown? Exception (issue "WRITE DEFAULT DATA A 漢")))
           (is (= "Ä€" (issue "TYPE DEFAULT DATA A")))
           (is (= [159] (t/ebcdic "€")))
           (write! (byte-array [-61 40]))
           (is (thrown? Exception (send! upload)))
           (write! (.getBytes "漢" "UTF-8"))
           (is (thrown? Exception (send! upload)))
           (send! (str "DOWNLOAD EURO DATA A UTF-8 " dest))
           (is (= text (slurp dest :encoding "UTF-8")))
           (is (= (seq (.getBytes text "UTF-8")) (seq (fs/member-bytes (cp/stored-member h m "EURO DATA A")))))
           (issue "XEDIT EURO DATA A")
           (cp/xedit! h m "R Ä€" nil)
           (cp/xedit! h m "FILE" nil)
           (is (= [195 132 226 130 172] (mapv #(bit-and % 255) (fs/member-bytes (cp/stored-member h m "EURO DATA A")))))
           (issue "XEDIT NEWUTF DATA A (UTF8")
           (cp/xedit! h m "I Grüße" nil)
           (cp/xedit! h m "FILE" nil)
           (is (= "UTF-8" (:cpfs-codepage (cp/stored-member h m "NEWUTF DATA A"))))
           (is (= "Grüße" (issue "TYPE NEWUTF DATA A")))
           (issue "WRITE HEXCP EXEC A /* REXX */\nsay c2x('Ä€')\nexit 0")
           (is (= ["4A9F"] (:output (issue "EXEC HEXCP"))))
           (issue "WRITE ARGEU C A int main(int n,char **v){printf(\"%s\\n\",v[1]);return 0;}")
           (issue "CC ARGEU A")
           (is (= ["Grüße€"] (:response (issue "CRUN ARGEU A Grüße€"))))
           (issue "CP SET CODEPAGE 037")))
       (with-open [h (cp/open! home)]
         (let [m (cp/logon! h "MAIN" pw)]
           (cp/command! h m "WRITE USA DATA A Ä")
           (is (= "Cp037" (:cpfs-codepage (cp/stored-member h m "USA DATA A"))))
           (is (thrown? Exception (cp/command! h m "TYPE EURO DATA A")))
           (transfer/command! h m (str "DOWNLOAD EURO DATA A UTF8 " dest ".recovered"))
           (is (= "Ä€" (slurp (str dest ".recovered") :encoding "UTF-8")))))))))


(deftest ^{:doc "Deliver OS-generated Option and AltGr brackets through XEDIT, then save and reopen the CMS file."} keyboard
  (sandbox
   (fn [root]
     (let [home (lab/create! (str root "/keys")) pw (char-array "temporary-passphrase")
           component (javax.swing.JPanel.) text "{]}["
           alt java.awt.event.InputEvent/ALT_DOWN_MASK
           ctrl java.awt.event.InputEvent/CTRL_DOWN_MASK
           graph java.awt.event.InputEvent/ALT_GRAPH_DOWN_MASK]
       (doseq [[page next-id] [["037" "273"] ["273" "1141"] ["1141" "1047"] ["1047" "037"]]]
         (with-open [h (cp/open! home)]
           (when (= page "037") (cp/password! h "MAIN" pw))
           (let [m (cp/logon! h "MAIN" pw) issue #(cp/command! h m %)]
             (is (= page (esa390.CodePage/id)))
             (doseq [modifiers [alt graph (bit-or ctrl alt) (bit-or graph ctrl alt)]]
               (issue "WRITE BRACKET DATA A xxxx")
               (issue "XEDIT BRACKET DATA A (NOPROF")
               (cp/xedit! h m "SET INSERT OFF" nil)
               (cp/terminal! h m :move (- 167 (:cursor (cp/screen h m))))
               (doseq [c text]
                 (let [event (java.awt.event.KeyEvent. component java.awt.event.KeyEvent/KEY_TYPED
                                                       0 modifiers java.awt.event.KeyEvent/VK_UNDEFINED c)
                       packet (esa390.controller3270/terminal-key event)]
                   (is (not (t/shortcut-alt? event)))
                   (is (= [0 c false false] packet))
                   (when packet (cp/terminal! h m :stroke :text (str (second packet)) false))))
               (cp/editor-key! h m :enter)
               (is (= text (subs (nth (t/display (cp/screen h m)) 2) 7 11)))
               (cp/xedit! h m "FILE" nil)
               (is (= text (issue "TYPE BRACKET DATA A"))))
             (issue (str "CP SET CODEPAGE " next-id)))))))))


(deftest ^{:doc "Check explicit ICONV names, record boundaries, byte conversion and failed writes."} iconv-files
  (sandbox
   (fn [root]
     (with-open [h (cp/open! (lab/create! (str root "/data")))]
       (let [pw (char-array "temporary-passphrase")
             _ (cp/password! h "MAIN" pw)
             m (cp/logon! h "MAIN" pw)
             issue #(cp/command! h m %)
             read-file #(cp/stored-member h m %)
             text "[Ä]{}\n\nLast\n"
             src (fs/encoded-member text "Cp037")]
         (cp/write-member! h m "IN DATA A" src)
         (issue "ICONV IN DATA A OUT DATA A (FROMCODE IBM-037 TOCODE IBM-1047")
         (let [out (read-file "OUT DATA A")]
           (is (= "V" (:recfm out)))
           (is (= 0xad (bit-and 255 (first (fs/member-bytes out)))))
           (is (= text (fs/member-text out)))
           (doseq [args ["= DATA A" "OUT = A" "OUT DATA =" "OUT DATA A" "IN DATA A"]]
             (is (thrown? Exception (issue (str "ICONV IN DATA A " args " (FROMCODE CP037 TOCODE CP273")))))
           (is (= out (read-file "OUT DATA A"))))
         (issue "CMS ICONV OUT DATA A UTF DATA A ( TOCODE UTF-8 FROMCODE CP1047 )")
         (is (= (seq (.getBytes text "UTF-8")) (seq (fs/member-bytes (read-file "UTF DATA A")))))
         (issue "ICONV UTF DATA A BACK DATA A (FROMCODE UTF8 TOCODE CP273 TOCODE CP037")
         (is (= (:payload src) (:payload (read-file "BACK DATA A"))))
         (doseq [args ["FROMCODE CP037" "TOCODE CP273" "FROMCODE CP273 TOCODE CP037"
                       "FROMCODE CP037 TOCODE BAD" "FROMCODE CP037 TOCODE CP273 EXTRA"]]
           (is (thrown? Exception (issue (str "ICONV IN DATA A BAD DATA A (" args)))))
         (cp/write-member! h m "EURO DATA A" (fs/encoded-member "€" "Cp1141"))
         (is (thrown? Exception (issue "ICONV EURO DATA A BAD DATA A (FROMCODE IBM-1141 TOCODE IBM-037")))
         (is (thrown? Exception (read-file "BAD DATA A")))
         (is (= src (read-file "IN DATA A"))))))))
