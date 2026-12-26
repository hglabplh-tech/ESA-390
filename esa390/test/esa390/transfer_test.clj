;; transfer_test.clj — Regression tests for transfer.
;; MAINTENANCE.md
(ns esa390.transfer-test
  (:require [clojure.test :refer :all] [esa390.cp :as cp] [esa390.lab :as lab]
            [esa390.cp-test :refer [sandbox]] [esa390.es9000 :as es]
            [clojure.java.io :as io] [clojure.string :as s])
  (:import [java.nio.file Files]))


(deftest ^{:doc "Check local file transfers and encoding conversion."} local-transfer
  (sandbox
   (fn [root]
     (let [m (es/machine (lab/create! (str root "/new")))
           issue #(es/issue! m % (fn [f] (f (char-array "TempUser1234"))))
           path (str root "/Ä ä Source File")
           bytes-at #(Files/readAllBytes (.toPath (io/file %)))
           write! #(with-open [out (io/output-stream path)] (.write out ^bytes %))]
       (try
         (issue "POWER ON") (issue "IPL 249")
         (is (thrown? Exception (issue (str "UPLOAD FILE DATA A " path))))
         (issue "PASSWORD MAIN") (issue "LOGIN MAIN")
         (doseq [[id mode bs] [["HELLO1 EXEC" "TEXT" (.getBytes "/* REXX */\r\nsay 'Grüße'\r\n" "UTF-8")]
                               ["RAW BIN" "BINARY" (byte-array (map unchecked-byte (range 256)))]
                               ["AUTO BIN" "AUTO" (byte-array [0 1 -1])]
                               ["EMPTY DATA" "TEXT" (byte-array 0)]
                               ["PTEST PANEL" "AUTO" (bytes-at "CMS/CLIENT.PANEL")]
                               ["DECK TEXT" "DECK" (bytes-at "examples/ANSWER.TEXT")]]]
           (write! bs)
           (let [dest (str root "/" id ".out") up (str "UPLOAD " id " A " mode " \"" path "\"")
                 down (str "DOWNLOAD " id " A " dest)]
             (is (s/starts-with? (issue up) "UPLOAD OK"))
             (is (thrown? Exception (issue up)))
             (is (s/starts-with? (issue down) "DOWNLOAD OK"))
             (is (thrown? Exception (issue down)))
             (is (= (seq bs) (seq (bytes-at dest))))))
         (is (= ["Grüße"] (:output (issue "EXEC HELLO1"))))
         (is (= "PTEST STREAM A" (issue "PANELC PTEST A")))
         (spit path "ABC 123")
         (issue (str "UPLOAD CODE DATA A ASCII " path))
         (issue (str "DOWNLOAD CODE DATA A RAW " root "/raw"))
         (is (= [193 194 195 64 241 242 243] (mapv #(bit-and % 255) (bytes-at (str root "/raw")))))
         (issue "XEDIT CODE DATA A")
         (issue "R XYZ")
         (issue "FILE")
         (issue (str "DOWNLOAD CODE DATA A RAW " root "/edited"))
         (is (= [231 232 233] (mapv #(bit-and % 255) (bytes-at (str root "/edited")))))
         (issue (str "DOWNLOAD CODE DATA A ASCII " root "/ascii"))
         (is (= "XYZ" (slurp (str root "/ascii"))))
         (spit path "ÖÄÜ äöü ß")
         (issue (str "UPLOAD GERMAN DATA A TEXT273 " path))
         (is (= "Cp273" (:cpfs-codepage (cp/stored-member (:cp @m) (:tok @m) "GERMAN DATA A"))))
         (issue (str "DOWNLOAD GERMAN DATA A AUTO " root "/de"))
         (is (= (seq (bytes-at path)) (seq (bytes-at (str root "/de")))))
         (is (thrown? Exception (issue (str "DOWNLOAD GERMAN DATA A ASCII " root "/loss"))))
         (is (not (.exists (io/file root "loss"))))
         (is (thrown? Exception (issue (str "UPLOAD BAD DATA A ASCII " path))))
         (spit path "🙂")
         (is (thrown? Exception (issue (str "UPLOAD BAD DATA A TEXT " path))))
         (is (map? (issue "LOAD DECK")))
         (write! (byte-array [-1]))
         (is (thrown? Exception (issue (str "UPLOAD BAD DATA A TEXT " path))))
         (is (thrown? Exception (issue (str "UPLOAD BAD DATA Z " path))))
         (spit path " replacement\n\n")
         (issue (str "UPLOAD EMPTY DATA A TEXT REPLACE " path))
         (is (= " replacement\n\n" (issue "TYPE EMPTY DATA A")))
         (write! (byte-array 400000))
         (is (thrown? Exception (issue (str "UPLOAD EMPTY DATA A BINARY REPLACE " path))))
         (is (= " replacement\n\n" (issue "TYPE EMPTY DATA A")))
         (is (thrown? Exception (cp/command! (:cp @m) (:tok @m) (str "UPLOAD X DATA A " path))))
         (finally (es/stop! m)))))))
