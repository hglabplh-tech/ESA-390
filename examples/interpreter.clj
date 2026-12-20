;; interpreter.clj — Beispiel für Befehlszyklus des IR-Interpreters.
;; MAINTENANCE.md
(require '[esa390.parser :as p] '[esa390.interpreter :as vm] '[esa390.PSW :as psw])


;; Byte offsets 0, 4, 8, 12, 16. BNE skips the second LHI.
(def ^{:static true :edit "2026-12-20"} program
  "Datenbindung program für Beispiel für Befehlszyklus des IR-Interpreters."
   (p/parse-source "LHI 1,5\nCHI 1,7\nBNE 16\nLHI 1,99\nLR 2,1"))


(def ^{:static true :edit "2026-12-20"} result
  "Datenbindung result für Beispiel für Befehlszyklus des IR-Interpreters."
   (vm/run program {:trace (fn [before ir after]
                                     (println (:pc before) (vm/mnemonic ir)
                                              (psw/cc before) "->" (psw/cc after)))}))
(assert (= 5 (get-in result [:gpr 2])))
(println @(:psw result))
