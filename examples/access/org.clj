(require '[esa390.batch-languages-test :as jobs])
(let [r (jobs/vse (slurp "VSE/RXORG.JCL"))]
 (println (:lines r))
 (assert (and (zero? (:rc r)) (every? (set (:lines r)) ["BASE A101ZZFIRST 3" "ALT A102AAOTHER 2" "ESDS A102AAOTHER" "RRDS  0000000007 SEVENTH!"]))))
