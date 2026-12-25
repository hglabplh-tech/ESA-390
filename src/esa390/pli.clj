;; pli.clj — PL/I guest compiler and SVC 254 payload.
;; PLI.md
(ns esa390.pli
  (:require [clojure.string :as s] [esa390.assembly :as asm]))


(defn ^{:static true :edit "2026-12-25"} compile-source
  "Check a PL/I unit and wrap its portable source in a target-specific loader."
  [source target]
  (esa390.pli.Pli. source)
  (let [data (.getBytes (str "PLI1\u0000" source) "UTF-8")
        _ (when (> (alength data) 65536) (throw (ex-info "PL/I payload limit" {})))
        hex (.formatHex (java.util.HexFormat/of) data)
        listing (s/join "\n"
                  (concat ["PLMAIN CSECT" "         USING PLMAIN,12" "         AMODE 31"
                           "         RMODE 24" "         LA 1,PLSOURCE" "         SVC 254"
                           (str "         SVC " ({:cms 246 :mvs 3 :vse 14} target))
                           (str "PLSOURCE DC F'" (alength data) "'")]
                          (for [part (partition-all 52 hex)] (str "         DC X'" (apply str part) "'"))
                          ["         END PLMAIN"]))]
    (asm/assemble listing)
    listing))


(defn ^{:static true :edit "2026-12-25"} object-unit
  "Validate a unit while deferring declared external references until PLILINK."
  [source]
  (esa390.pli.Pli. source true)
  (str "ESAPLIO1\n" source))


(defn ^{:static true :edit "2026-12-25"} link-units
  "Bind portable source objects in order, first entry first, before publishing a deck."
  [objects]
  (when-not (and (seq objects) (every? #(s/starts-with? % "ESAPLIO1\n") objects))
    (throw (ex-info "PLILINK requires PLIOBJ members" {})))
  (compile-source (s/join "\n" (map #(subs % 9) objects)) :cms))


(defn ^{:static true :edit "2026-12-25"} callable
  "Build an inline assembler routine. R0 counts values and R1 initially addresses the PLIST."
  [source]
  (let [listing (compile-source source :cms)]
    (s/join "\n" (concat ["PLSTUB   LR 2,1" "         LA 1,PLSOURCE" "         SVC 254"
                           "         BR 14" "         DS 0F"]
                          (map #(s/replace % "PLSOURCE DC F'" "PLSOURCE DC F'-")
                               (butlast (drop 7 (s/split-lines listing))))))))
