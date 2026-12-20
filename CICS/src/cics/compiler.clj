;; compiler.clj — CICS-Übersetzung und Bindung installierter Phasen.
;; CICS/COMMANDS.md
(ns cics.compiler
  (:require [esa390.assets :as assets] [cics.tables :as t :refer [check]]
            [clojure.string :as str] [cics.translate :as tr] [esa390.assembly :as asm]
            [esa390.panel-stream :as ps] [esa390.cc :as cc] [esa390.subsystem3270 :as term]))


(defn ^{:static true :edit "2026-12-20"} build
  "Übersetzt PPT-Mitglieder und verknüpft Kernel, Dispatch und Tabellen im 8-KiB-Codefenster. Siehe CICS/COMMANDS.md."
  ([] (build {}))
  ([overrides] (build overrides (assets/text "CICS/tables.asm")))
  ([overrides source]
   (let [tables (t/load-tables source)
         members (mapv :member (:PPT tables))
         _ (check (and (every? #(seq (tables %)) t/static)
                       (= [1 1 1 1] (mapv #(count (tables %)) [:SIT :FCT :TST :DCT]))
                       (= [4 32] ((juxt :keylen :reclen) (first (:FCT tables))))
                       (every? #(= [15 32] ((juxt :maxitem :maxlen) %)) (concat (:TST tables) (:DCT tables)))
                       (every? #(<= 0 (:twasize %) 256) (:PCT tables))
                       (<= 1 (:maxtask (first (:SIT tables))) 8)) "Unsupported region geometry")
         programs (mapv (fn [i m]
                          (check (re-matches #"[a-z0-9]+" m) "Invalid member")
                          (tr/translate (or (overrides m) (assets/text (str "CICS/programs/" m ".asm"))) (str "Z" i "C")))
                        (range) members)
         dispatch (concat ["DISPATCH LR 7,7"]
                   (mapcat (fn [i m] [(str " CLC MEMBER(8),ZMEM" i) (str " BE " (second (re-find #"^([A-Za-z0-9]+) " (programs i))))]) (range) members)
                   [" B ABORT"] (map-indexed #(str "ZMEM" %1 " DC CL8'" %2 "'") members))
         linked (str/join "\n" (concat ["REGION CSECT" " USING REGION,12,10" " COPY PANEL" " COPY CICS"]
                         (map #(assets/text (str "CICS/kernel/" % ".asm")) ["start" "sync" "resources"])
                         dispatch programs (drop-last (rest (str/split-lines source))) [" END BOOT"]))
         image (asm/assemble linked {:copies {"CICS" (assets/text "CICS/copy/CICS.mac") "PANEL" (assets/text "src/esa390/PANEL.mac")}})]
     (check (< (count (:bytes image)) 8192) "Code exceeds two base registers")
     (assoc image :tables tables :source linked))))


(defn ^{:static true :edit "2026-12-20"} application
  "Verknüpft ein Assemblerfragment mit dem Kernel und bettet referenzierte Panel-Streams in die Phase ein. Siehe CICS/COMMANDS.md."
  [uid phase source read-member]
  (let [member (->> (str/split-lines source) (remove #(or (str/blank? %) (str/starts-with? % "*"))) (str/join "\n"))
        _ (check (re-find #"(?i)^[A-Z][A-Z0-9]*\s+" member) "CICS member needs entry label")
        _ (check (re-find #"(?i)EXEC\s+CICS\s+(RETURN|ABEND)" member) "Missing transaction end")
        panel-ids (map second (re-seq #"PANEL\('([A-Z0-9@$#]{1,8})'\)" (str/upper-case member)))
        panels (into {} (for [id (distinct panel-ids)]
                          [id (ps/encode (ps/decode (read-member id "STREAM")))]))
        tables (-> (assets/text "CICS/tables.asm")
                   (str/replace #"(?s)PCTBASE.*?TCTBASE"
                     (fn [_] (str "PCTBASE DC F'1'\n DC CL4'ZZZZ',CL8'" phase "',F'5,64,1'\n"
                                  "PPTBASE DC F'1'\n DC CL8'" phase "',CL8'app',F'1,1'\nTCTBASE")))
                   (str/replace #"(?s)SNTBASE.*?RCTBASE"
                     (fn [_] (str "SNTBASE DC F'1'\n DC CL8'" uid "',CL8'MANAGER',F'1'\nRCTBASE")))
                   (str/replace "CL8'TRANS',CL8'AREA'" "CL8'TRANS',CL8'ZZZZ'"))
        image (build {"app" member} tables)
        ir (:instructions image)]
    {:kind :cics
     :image (-> (select-keys image [:symbols :entry :locations :bytes :tables])
                (assoc :instructions (mapv vec ir) :mnemonics (mapv #(-> % meta :mnemonic) ir)
                       :panels panels))}))


(defn ^{:static true :edit "2026-12-20"} bind-transaction
  "Setzt die Transaktionskennung in PCT und RCT ein und stellt IR-Metadaten wieder her. Siehe CICS/COMMANDS.md."
  [image tx]
  (let [symbols (:symbols image)
        ir (mapv (fn [v op] (if op (with-meta v {:mnemonic op}) v)) (:instructions image) (:mnemonics image))
        tag (term/ebcdic tx)
        mem (-> {:memory (:bytes image)}
                (cc/write-b (+ (:PCTBASE symbols) 4) tag)
                (cc/write-b (+ (:RCTBASE symbols) 20) tag))]
    (-> image (assoc :bytes (:memory mem) :instructions ir)
        (assoc-in [:tables :PCT 0 :trans] tx) (assoc-in [:tables :RCT 0 :resource] tx))))
