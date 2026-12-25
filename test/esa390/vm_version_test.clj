;; vm_version_test.clj — Test the pre-IPL gate with real CKD files.
;; VM-VERSION.md
(ns esa390.vm-version-test
  (:require [clojure.test :refer :all] [clojure.java.io :as io] [clojure.edn :as edn]
            [esa390.cp-test :refer [sandbox]] [esa390.cp :as cp] [esa390.es9000 :as es]
            [esa390.ipl :as ipl] [esa390.vm-version :as ver]
            [esa390.classic :as disk]))


(deftest ^{:doc "Verify persistent identity and refusal before any IPL call or checkpoint."} gate
  (sandbox
   (fn [root]
     (let [m (es/machine root) cmd #(es/issue! m % nil)
           image (io/file root "cp249.ckd") conf (io/file root "cp.edn")
           state (io/file root "state.edn") read! #(edn/read-string (slurp %))]
       (cmd "POWER ON") (cmd "IPL 249")
       (try (is (= :running (:phase @m)))
            (finally (es/stop! m)))
       (let [db (read! conf) marker (read! state) stamp (:vm-version-utc db)]
         (is (= ver/current (:vm-version db) (:vm-version marker) (ver/image-version image)))
         (is (= stamp (:vm-version-utc marker)))
         (is (instance? java.time.Instant (java.time.Instant/parse stamp)))
         (cmd "POWER ON")
         (doseq [[file value] [[conf (assoc db :vm-version "future")]
                               [conf (dissoc db :vm-version)]
                               [conf (assoc db :version 2)]
                               [state (assoc marker :vm-version "future")]
                               [state (assoc marker :vm-version-utc "other")]]]
           (spit file (pr-str value))
           (let [before (mapv slurp [conf state])]
             (with-redefs [ipl/load! (fn [_] (throw (AssertionError. "early IPL")))]
               (is (thrown-with-msg? Exception #"migration required" (cmd "IPL 249"))))
             (is (= :ready (:phase @m)))
             (is (= before (mapv slurp [conf state]))))
           (spit conf (pr-str db)) (spit state (pr-str marker)))
         (with-open [d (disk/mount (str image) :ckd true)]
           (disk/record! d 0 0 3 [1] [2]))
         (is (thrown-with-msg? Exception #"migration required" (cmd "IPL 249")))
         (is (thrown? Exception (ipl/load! image)))
         (with-open [d (disk/mount (str image) :ckd true)] (ver/stamp-image! d))
         (cmd "IPL 249")
         (try (is (= stamp (:vm-version-utc @(:state (:cp @m)))))
              (finally (es/stop! m)))
         (is (> (:generation (read! state)) (:generation marker))))))))


(deftest ^{:doc "Check the read-only launch gate and the locked recheck."} config-gate
  (sandbox
   (fn [root]
     (with-open [h (cp/open! root)]
       (is (= ver/expected (:configuration-version @(:state h)))))
     (let [f (io/file root "cp.edn") db (edn/read-string (slurp f))]
       (is (nil? (ver/config-conflict root)))
       (spit f (pr-str (dissoc db :configuration-version)))
       (is (nil? (ver/config-conflict root)))
       (is (= db (edn/read-string (slurp f))))
       (doseq [old [(assoc db :configuration-version nil) (assoc db :configuration-version "future")]]
         (spit f (pr-str old))
         (is (string? (ver/config-conflict root)))
         (is (thrown? Exception (cp/open! root)))
         (is (= old (edn/read-string (slurp f)))))))))
