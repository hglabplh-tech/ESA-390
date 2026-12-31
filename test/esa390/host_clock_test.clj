(ns esa390.host-clock-test
  (:require [clojure.test :refer :all] [esa390.login :as l]
            [esa390.panel-stream :as ps] [esa390.subsystem3270 :as t]
            [clojure.string :as s])
  (:import [java.time Clock Instant ZoneId Duration]))

(defn- screen [p] (t/write-stream (t/blank) (:stream p)))

(deftest clock-rollover
  (let [source (s/replace-first (l/template) "OPT ACTDATE" "")
        p (l/panel source)
        t0 (Clock/fixed (Instant/parse "2026-12-31T22:59:59Z") (ZoneId/of "Europe/Berlin"))
        typed (-> (screen p) (t/type-text "DEV") t/tab (t/type-text "Secret123456"))
        a (t/host-clock typed t0)
        b (t/host-clock typed (Clock/offset t0 (Duration/ofSeconds 1)))
        stamp #(subs (first (t/display %)) 59 78)]
    (is (= "2026-12-31 23:59:59" (stamp a)))
    (is (= "2027-01-01 00:00:00" (stamp b)))
    (is (= (:cursor typed) (:cursor a) (:cursor b)))
    (is (= (:fields typed) (:fields b)))
    (is (= (:reply (t/press typed :enter)) (:reply (t/press b :enter))))
    (is (not (s/includes? (str (t/display b)) "Secret")))
    (is (= "YYYY-MM-DD HH:MM:SS" (stamp typed)))
    (is (s/blank? (stamp (screen (l/panel (str "CLOCK OFF\n" source))))))
    (is (= "Busy" (s/trim (stamp (screen (l/panel (str "TEXT 1 61 Busy\n" source)))))))
    (is (thrown? Exception (ps/parse-source "CLOCK ON\nTEXT 1 65 Busy")))
    (is (thrown? Exception (ps/parse-source "CLOCK INVALID\nTEXT 2 5 Hello")))
    (let [fields (:fields (ps/decode (ps/encode (ps/parse-source "CLOCK ON\nTEXT 2 5 Test"))))]
      (is (= (stamp a) (stamp (t/host-clock (screen (ps/build fields)) t0)))))))

(require '[esa390.rexx.panel :as rp])
(deftest dynamic-clock
  (let [ctx {:panel-fields (atom [])}]
    (rp/issue ctx "OPT ACTDATE")
    (rp/issue ctx "CLOCK")
    (is (= [ps/clock-field] @(:panel-fields ctx)))
    (rp/issue ctx "CLOCK OFF")
    (is (empty? @(:panel-fields ctx)))))

(deftest actdate-source
  (doseq [tag ["OPT ACTDATE" ")OPT ACTDATE" "opt actdate(on)" "ACTDATE" "CLOCK ON"]]
    (let [src (str tag "\nTEXT 2 4 Example")
          panel (ps/parse-source src)
          decoded (ps/decode (ps/encode panel))]
      (is (= true (:clock panel)))
      (is (s/starts-with? (ps/source decoded) "OPT ACTDATE\n"))))
  (is (false? (:clock (ps/parse-source "OPT NOACTDATE\nTEXT 2 4 Example"))))
  (is (thrown? Exception (ps/parse-source "OPT ACTDATE\nCLOCK OFF"))))
