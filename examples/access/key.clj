(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]])
(sandbox (fn [root]
  (with-open [h (cp/open! root)]
    (cp/admin! h "INSTALL CMS MAIN AB")
    (cp/admin! h "INSTALL VSAM MAIN 291 LAB291 4 LAB.CAT")
    (assert (try (cp/admin! h "INSTALL VSAM MAIN 191 BAD191 4 BAD.CAT") false (catch Exception _ true)))
    (let [t (a/login h "MAIN") c #(cp/command! h t %)]
      (doseq [[file cmds want]
              [["ACCESSV.EXEC" ["ACCESSV"] "A102AAOTHER"]
               ["KEYP.PLI" ["FILEDEF F VSAM 291 LAB.KEY" "PLI KEYP A (BOTH" "RUN KEYP"] "A103BBNEXT"]
               ["KEYB.COBOL" ["COBOL KEYB A" "RUN KEYB"] "A103BBNEXT"]
               ["KEYF.FORTRAN" ["FORTVS KEYF A" "RUN KEYF"] "A103BBNEXT"]
               ["KEYC.C" ["CC KEYC A" "CRUN KEYC A"] "A103BBNEXT"]]]
        (cp/write-member! h t (str (clojure.string/replace file "." " ") " A") (slurp (str "CMS/" file)))
        (let [r (last (mapv c cmds)) rows (or (:output r) (:response r))]
          (println file (:rc r) rows)
          (assert (and (zero? (:rc r)) (clojure.string/includes? (str rows) want)))))))))
