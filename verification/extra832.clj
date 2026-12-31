;; ALGOL-832.md
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.lab :as lab]
         '[esa390.cp-test :refer [sandbox]] '[clojure.string :as s])
(sandbox
 (fn [root]
  (with-open [h (cp/open! (lab/create! (str root "/state")))]
    (let [t (a/login h "MAIN") cmd #(cp/command! h t %)
          write #(do (assert (empty? (cmd (str "FILELIST " %1))))
                     (#'cp/cms-command h t (str "WRITE " %1) %2))]
      (doseq [f ["ALGOL.MODULE" "IHIFSAIN.TEXT"]]
        (write (str (s/replace f "." " ") " C") (slurp (or (when (= f "IHIFSAIN.TEXT") (System/getenv "L210_LIB")) (str "guest/algol/" f)))))
      (write "NUMBER DATA A" " 123; 21;")
      (doseq [[name expected] [["TWO" "+144"] ["REC" "+120"] ["REALIO" "+1.230000'+02"]]]
        (write (str name " ALGOL A") (slurp (str "guest/algol/" name ".ALGOL")))
        (assert (zero? (:rc (cmd (str "ALGOL " name)))))
        (cmd "FILEDEF SYSIN DISK NUMBER DATA A")
        (cmd (str "FILEDEF ALGLDD01 DISK " name " DATA A"))
        (let [r (cmd (str "RUN " name)) data (s/trim (cmd (str "TYPE " name " DATA A")))]
          (println name (:rc r) data)
          (assert (= 0 (:rc r)))
          (assert (= expected data)))
        (cmd "FINIS SYSIN")
        (cmd "FINIS ALGLDD01"))))))
(shutdown-agents)
