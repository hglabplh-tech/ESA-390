(require '[esa390.batch-languages-test :as jobs])
(require '[esa390.cp-test :refer [sandbox]] '[esa390.dasd :as d]
         '[esa390.vsam :as vs] '[esa390.mvs.station :as m])
(defn mvs-key "Preallocate only on a fresh scratch SYSRES. Keep IDCAMS protection intact." [text]
  (sandbox (fn [root]
    (let [path (str root "/scratch") lines (atom [])]
      (d/format! path :mvs "MVSTST" 3)
      (with-open [v (d/mount path)]
        (vs/define! v {:org :KSDS :name "LAB.KEY" :keys [3 1] :average 8 :max 40}))
      (assoc (#'m/run-job {:mvs {:path path :serial "MVSTST"} :storage 1048576 :config {}}
                           "JCL" text #(swap! lines conj %) (constantly false))
             :lines @lines)))))
(doseq [l ["P" "C" "B" "F"] [os driver] [["MVS" mvs-key] ["VSE" jobs/vse]]]
  (let [r (driver (slurp (str os "/KEY" l (first os) ".JCL")))]
    (println os l (:rc r) (:lines r))
    (assert (and (zero? (:rc r)) (clojure.string/includes? (str (:lines r)) "A103BBNEXT")))))
