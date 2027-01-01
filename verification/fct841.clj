;; Exercise catalog-backed files that are already allocated before enabling
;; the corresponding FCT entries. Use only a temporary image.
(require '[esa390.cp :as cp] '[esa390.cp-test :refer [sandbox]]
         '[esa390.dasd :as d] '[esa390.vsam :as vs] '[cics.region :as r]
         '[clojure.string :as s])
(sandbox
 (fn [root]
   (with-open [host (cp/open! root)]
     (let [p (str root "/LAB.img") entries [["REL" "LAB.REL" 0 8] ["VAR" "LAB.VAR" 0 8]
                                           ["ALT" "LAB.PATH" 2 32] ["IX" "LAB.AIX" 2 32]]
           declarations (apply str (for [[file ds k n] entries]
                                     (str " DC CL8'" file "',CL44'" ds "',F'" k "," n ",1'\n")))
           grants (apply str (for [[file] entries op ["READ" "WRITE"]]
                               (str " DC CL8'MANAGER',CL8'FILE',CL8'" file "',CL8'" op "'\n")))]
       (r/disk-region host p :vse)
       (with-open [v (d/mount p)]
         (vs/define! v {:org :RRDS :name "LAB.REL" :max 8})
         (vs/define! v {:org :VRRDS :name "LAB.VAR" :max 8 :average 4})
         (vs/define! v {:org :NONUNIQUE :name "LAB.AIX" :catalog "DEMO.CLIENTS" :keys [2 4] :max 32})
         (vs/define! v {:org :PATH :name "LAB.PATH" :catalog "LAB.AIX"}))
       (spit (str p ".tables.asm")
             (-> (slurp "CICS/tables.asm")
                 (s/replace "RCTBASE  DC F'16'" "RCTBASE  DC F'24'")
                 (s/replace "FCTBASE  DC F'1'" (str grants "FCTBASE  DC F'5'"))
                 (s/replace "TSTBASE  DC" (str declarations "TSTBASE  DC"))))
       (let [region (r/disk-region host p :vse)
             v (atom {}) call (fn [op file args]
                               (let [reply (r/vsam-request region "MAIN" (atom {}) v
                                             (merge {:op op "FILENAME" file "STEM" "S." "CLOSE" true} args))]
                                 (println op file reply)
                                 (assert (zero? (:rc reply)))))]
         (doseq [id ["REL" "VAR"]]
           (reset! v {"S.1" " 0000000009 ABCDEFGH"})
           (call "WRITE" id {})
           (call "READ" id {"STARTREC" "9"})
           (assert (= " 0000000009 ABCDEFGH" (@v "S.1"))))
         (reset! v {"S.1" "0001XXROW1" "S.2" "0002XXROW2"})
         (call "WRITE" "CUSTOMER" {"RECORDS" "2"})
         (doseq [id ["ALT" "IX"]]
           (call "READ" id {"STARTKEY" "XX" "RECORDS" "2"})
           (assert (= "0002XXROW2" (s/trim (@v "S.2")))))
         (println :fct-extended-pass))))))
