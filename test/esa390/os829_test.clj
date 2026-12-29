;; OS-829.md — exercise monitor services from assembled guest programs.
(ns esa390.os829-test
  (:require [clojure.test :refer :all] [esa390.assembly :as asm]
            [esa390.mvs.supervisor :as sup] [esa390.cms.module :as module]
            [esa390.os-phases :as phases] [esa390.cc :as cc]))


(defn- ^{:static true :edit "2026-12-29"} job
  "Run one MVS job in a small isolated address space."
  [source dd out]
  (sup/execute (str "MAIN CSECT\n" source "\n END") 65536 #(swap! out conj %) (constantly false) {:os-dd dd}))


(deftest ^{:doc "Check save areas, forward bases and storage ownership."} storage
  (let [output (atom [])]
    (is (= 0 (:rc (job " GETMAIN R,LV=120\n FREEMAIN R,A=(1),LV=120\n TIME DEC\n WTO 'ALIVE'\n SVC 3" nil output))))
    (is (= ["ALIVE"] @output))
    (is (= 7 (:rc (job " USING MAIN,12\n LA 13,AREA\n BAL 14,SUB\n SVC 3\nSUB SAVE (14,12)\n RETURN (14,12),RC=7\nAREA DS 18F" nil output))))
    (is (= [1 9 3 4 5] (:bytes (asm/assemble "A DC X'01020304'\n ORG A+1\n DC X'09'\n ORG\n DC X'05'"))))))


(deftest ^{:doc "Verify QSAM and BSAM transfers with independent DCBs and completion status."} records
  (let [dd (atom {"IN" [[193 194 195]]})
        control "\nINP DCB DDNAME=IN,LRECL=3\nOUTP DCB DDNAME=OUT,LRECL=3\nBUF DS CL3"
        source " OPEN (INP,INPUT,OUTP,OUTPUT)\n"]
    (doseq [text [" GET INP,BUF\n PUT OUTP,BUF" " READ Q,SF,INP,BUF\n CHECK Q\n WRITE W,SF,OUTP,BUF\n CHECK W"
                  " GET INP\n PUT OUTP,(1)\n FREEPOOL INP"]]
      (is (zero? (:rc (job (str source text "\n CLOSE (INP,,OUTP)\n SVC 3" control) dd (atom [])))))
      (is (= [[193 194 195]] (@dd "OUT"))))))


(deftest ^{:doc "Test real relocated binary phase entry, LINK return and XCTL."} phase-transfer
  (let [deck (fn [id body] {:name id :decks [(module/object-file id (asm/assemble (str id " CSECT\n" body "\n END")))]})
        out (atom [])
        image (phases/link [(deck "MAIN" " LOAD EP=SUB\n DELETE EP=SUB\n LINK EP=SUB\n XCTL EP=DONE")
                            (deck "SUB" " WTO 'SECOND'\n BR 14") (deck "DONE" " WTO 'FINAL'\n SVC 3")] 65536)
        state (phases/run image 65536 (atom {}) #(swap! out conj %))]
    (is (= ["SECOND" "FINAL"] @out))
    (is (empty? (:os-loaded state)))
    (is (zero? (cc/reg state 15)))))


(deftest ^{:doc "Check clock, SPIE registration and repositioning."} controls
  (let [dd (atom {"IN" [[193] [194]]}) output (atom [])]
    (is (zero? (:rc (job " SPIE HAND,((1,15))\n SPIE MF=(E,(1))\n TIME DEC\n SVC 3\nHAND LA 15,8\n SVC 3" nil output))))
    (is (zero? (:rc (job " USING MAIN,12\n OPEN (D,INPUT,O,OUTPUT)\n GET D,B\n NOTE D\n ST 1,P\n POINT D,P\n GET D,B\n PUT O,B\n CLOSE (D,,O)\n SVC 3\nP DS F\nB DS X\nD DCB DDNAME=IN,LRECL=1\nO DCB DDNAME=OUT,LRECL=1" dd output))))
    (is (= [[194]] (@dd "OUT")))))
