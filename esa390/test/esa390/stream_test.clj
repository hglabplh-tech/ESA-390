;; stream_test.clj — Regression tests for stream.
;; MAINTENANCE.md
(ns esa390.stream-test
  (:require [clojure.test :refer :all] [clojure.string :as s]
            [esa390.cp :as cp] [esa390.lab :as lab] [esa390.panel-stream :as ps]
            [esa390.cp-test :refer [sandbox]] [esa390.subsystem3270 :as t]
            [esa390.rexx.runtime :as rx]))


(deftest ^{:doc "Round-trip panel source through the 3270 stream codec."} reversibility
  (doseq [text [(slurp "CMS/CLIENT.PANEL")
                "FIELD PIN 1 1 5 HIDDEN,CURSOR\nOUTPUT MSG 24 33 15 - OK\nKEY PA3 BACK\nKEY PF24 EDIT FILE"
                "OUTPUT MESSAGE 10 5 12 -   status  \nTEXT 24 76 Hello\nFIELD VALUE 1 5 4 NUMERIC 1234"]]
    (let [stream (ps/encode (ps/parse-source text)) de (ps/decode stream)
          hex (apply str (map second (re-seq #"DATA ([A-F0-9]+)" stream)))]
      (is (= stream (ps/encode (ps/parse-source (ps/source de)))))
      (is (= (:stream (ps/build (:fields de))) (:stream (ps/build (:fields (ps/decode hex))))))
      (is (thrown? Exception (ps/decode (subs hex 0 (- (count hex) 2)))))))
  (doseq [text ["TEXT 1 1 hello\nTEXT 1 4 hi" "FIELD N 2 3 5 NUMERIC abc"
                "TEXT 1 1 OK\nKEY PF25 EXIT" "OUTPUT MSG 2 3 5 CURSOR" "FIELD A 1 1 2 -\nFIELD A 2 1 2 -"]]
    (is (thrown? Exception (ps/parse-source text)))))


(deftest ^{:doc "Exercise the panel interface across guest languages."} cross-language
  (sandbox
   (fn [root]
     (let [dir (lab/create! (str root "/lab"))]
       (with-open [host (cp/open! dir)]
         (cp/password! host "MAIN" (char-array "TempUser1234"))
         (let [tok (cp/logon! host "MAIN" (char-array "TempUser1234"))
               cmd #(cp/command! host tok %)]
           (is (= "CLIENT STREAM A" (cmd "PANELC CLIENT A")))
           (is (thrown? Exception (cmd "PANELD CLIENT A")))
           (is (= "CLONE PANEL A" (cmd "PANELD CLIENT A AS CLONE A")))
           (cmd "PANELC CLONE")
           (is (= (cmd "TYPE CLIENT STREAM A") (cmd "TYPE CLONE STREAM A")))
           (doseq [[key expected] [[:enter "SEARCH"] [:pa1 "CANCEL"] [:pf5 "REFRESH"]]]
             (binding [rx/*io* {:panel-driver (fn [screen term _]
                                                (is (s/includes? ((t/display (screen)) 9) "Enter customer details"))
                                                (term :text "456") (term :tab) (term :text "Glab") (term :press key))}]
               (let [r (cmd "EXEC CLIENT")]
                 (is (= 0 (:rc r)))
                 (is (= expected (get-in r [:variables "PANEL.COMMAND"])))
                 (when (= key :enter) (is (= "Input: 456 Glab" (second (:output r))))))))
           (cmd "WRITE CHECK EXEC A /* REXX */\naddress panel\n'compile CLIENT A AS TEST A'\n'decode TEST A'\n'display TEST A'\nexit rc")
           (binding [rx/*io* {:panel-driver (fn [_ term _] (term :press :pf3))}]
             (is (= "EXIT" (get-in (cmd "EXEC CHECK") [:variables "PANEL.COMMAND"]))))
           (is (= (cmd "TYPE TEST PANEL A") (cmd "TYPE CLONE PANEL A")))
           (let [job (cp/launch! host tok (cmd "TYPE CLIENT ASSEMBLE A"))]
             (loop [i 100]
               (when (and (pos? i) (not (.isDone job)) (not (s/includes? ((t/display (cp/screen host tok)) 1) "Customer directory")))
                 (Thread/sleep 10) (recur (dec i))))
             (is (s/includes? ((t/display (cp/screen host tok)) 1) "Customer directory"))
             (cp/terminal! host tok :press :pf3)
             (let [result (.get job 3 java.util.concurrent.TimeUnit/SECONDS)]
               (is (= 3 (get-in result [:gpr 5])))
               (is (= 4 (get-in result [:gpr 0])))
               (is (= 0 (get-in result [:gpr 15])))))))))))


(deftest ^{:doc "Decode extended 3270 field attributes."} extended-attributes
  (let [model (ps/parse-source (slurp "CMS/COLORS.PANEL"))
        stream (ps/encode model)
        screen (t/write-stream (t/blank) (:stream (ps/build (:fields model))))
        p (:cursor screen)]
    (is (= stream (ps/encode (ps/decode stream))))
    (is (= 244 (get (t/style screen p) 65)))
    (is (= 255 (get (t/style screen p) 66)))
    (is (thrown? Exception (t/press screen :enter)))
    (is (:reply (t/press screen :pf3)))
    (is (= "ABC" (get-in (t/panel-result (ps/build (:fields model))
                           (:reply (t/press (t/type-text screen "abc") :enter))) [:values "NAME"]))))
  (doseq [idx (range 256)]
    (let [source (str "OUTPUT SAMPLE 4 2 10 COLOR(" idx "),BGCOLOR(" (- 255 idx) ") Text")
          stream (ps/encode (ps/parse-source source))]
      (is (= stream (ps/encode (ps/parse-source (ps/source (ps/decode stream))))))))
  (doseq [flag ["COLOR(256)" "BGCOLOR(-1)" "HILITE(BLINK),REVERSE" "COLOR(1),COLOR(RED)"]]
    (is (thrown? Exception (ps/parse-source (str "FIELD X 1 1 8 " flag)))))
  (let [a (t/write-stream (t/blank) [245 195 41 2 192 64 66 242 40 65 241 193 40 0 0 194])
        b (t/write-stream a [241 194 17 64 64 44 1 66 244])]
    (is (= {66 242 65 241} (t/style a 1)))
    (is (= {66 244} (t/style b 2)))))


(deftest ^{:doc "Map named colors to their terminal attribute values."} color-names
  (doseq [[name k v] [["Blue" 66 241] ["YELLOW" 66 246] ["Pink" 66 243]
                      ["Ext-Olive" 225 100] ["EXT-PINK" 225 218]]]
    (let [field (ps/field "OUTPUT" (str "F 4 5 10 COLOR(" name ") BGCOLOR(ext-olive) OK"))]
      (is (= {k v 226 100} (:xa field)))))
  (is (thrown? Exception (ps/field "FIELD" "A 1 1 4 COLOR(OLIVE)")))
  (is (thrown? Exception (ps/field "FIELD" "A 1 1 4 COLOR(EXT-UNKNOWN)"))))
