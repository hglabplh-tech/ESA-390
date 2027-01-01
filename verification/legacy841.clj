;; Run first with the prior release JAR, then with the new JAR on the same
;; disposable directory. Never use a production state as the test directory.
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[cics.region :as r])
(let [[mode path] *command-line-args*
      image (str path "/LAB.img")]
  (assert (#{"create" "upgrade" "reopen"} mode))
  (assert (if (= mode "create") (not (.exists (java.io.File. path)))
              (.isFile (java.io.File. (str path "/.test841")))))
  (with-open [h (cp/open! path)]
    (let [t (a/login h "MAIN") region (r/disk-region h image :vse)]
      (case mode
        "create" (do (assert (= 0 (:rc (r/run! region t "T001" "SAVE"))))
                     (spit (str path "/.test841") "disposable"))
        "upgrade" (do (assert (contains? (:file (r/snapshot region)) "0001"))
                      (assert (= 0 (:rc (r/vsam-request region "MAIN" (atom {}) (atom {"S.1" "0002NEXT"})
                                        {:op "WRITE" "FILENAME" "CUSTOMER" "STEM" "S." "CLOSE" true})))))
        "reopen" (assert (= #{"0001" "0002"} (set (keys (:file (r/snapshot region)))))))
      (println mode (keys (:file (r/snapshot region)))))))
