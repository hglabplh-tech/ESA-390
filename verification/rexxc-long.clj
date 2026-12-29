;; See REXXC.md. This smoke test uses only temporary CMS disks.
(require '[esa390.cp :as cp] '[esa390.cp-test :refer [sandbox]] '[esa390.accounts :as a])
(sandbox (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN AB")
    (let [t (a/login h "MAIN") c #(cp/command! h t %)
          src (str "/* REXX */\n" (apply str (repeat 120 "/* Longer source with 'quotes' and mixed Case */\n"))
                   "parse arg n\nsum = 0\ndo i = 1 to n\nsum = sum + i\nend\nsay 'Total' sum\naddress CMS 'LISTFILE ADD TEXT A'\nexit rc")]
      (c (str "WRITE ADDER EXEC A " src))
      (c "REXXC ADDER A ADD")
      (c "ASSEMBLE ADD")
      (c "ERASE ADDER EXEC A")
      (c "ERASE ADD ASSEMBLE A")
      (doseq [[args expected] [["10" "Total 55"] ["5" "Total 15"]]]
        (let [r (c (str "RUN ADD " args))]
          (prn (select-keys r [:response :rc]))
          (assert (some #{expected} (:response r)))
          (assert (= 0 (:rc r)))))))))
