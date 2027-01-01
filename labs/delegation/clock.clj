(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.subsystem3270 :as term] '[clojure.string :as s])
(defn rejected [f] (assert (try (f) false (catch Exception _ true))))
(let [host (java.time.ZoneId/systemDefault)]
 (sandbox
  (fn [root]
    (with-open [h (cp/open! root)]
      (cp/admin! h "INSTALL CMS MAIN ABC")
      (cp/admin! h "CREATE USER DEV 1M")
      (let [m (a/login h "MAIN") d (a/login h "DEV")
            run #(let [v (cp/command! h m %)] (println % v) v)]
        (rejected #(cp/command! h d "CP SET CLOCK UTC"))
        (assert (s/includes? (run "CP Q CLOCK LIST Europe/Ber") "Europe/Berlin"))
        (assert (s/starts-with? (run "CP SET ZONE Asia/Tokyo") "CLOCK Asia/Tokyo "))
        (assert (s/starts-with? (run "CP QUERY ZONE") "CLOCK Asia/Tokyo "))
        (assert (s/includes? (run "CP QUERY ZONE LIST Australia/Syd") "Australia/Sydney"))
        (assert (s/starts-with? (run "CP SET CLOCK MEZ") "CLOCK MEZ "))
        (assert (s/ends-with? (run "CP QUERY TIME") "+01:00"))
        (assert (s/ends-with? (run "CP SET TIMEZONE MESZ") "+02:00"))
        (assert (s/ends-with? (run "CP SET CLOCK +05:30") "+05:30"))
        (assert (s/ends-with? (run "CP SET CLOCK UTC") "Z"))
        (assert (s/ends-with? (run "TIME") "Z"))
        (assert (s/starts-with? (:status-clock (term/host-clock {:status-clock true}))
                                (str (java.time.LocalDate/now java.time.ZoneOffset/UTC))))
        (run "CP SET CLOCK EUROPE/BERLIN")
        (doseq [[month hour] [["01" 1] ["07" 2]]]
          (assert (= hour (.getHour (.atZone (java.time.Instant/parse (str "2026-" month "-15T00:00:00Z"))
                                              (.getZone (esa390.GuestClock/clock)))))))
        (rejected #(run "CP SET CLOCK Bogus/City"))
        (assert (= host (java.time.ZoneId/systemDefault)))))
    (with-open [h (cp/open! root)]
      (let [m (a/login h "MAIN")]
        (assert (s/starts-with? (cp/command! h m "CP QUERY TIMEZONE") "CLOCK Europe/Berlin "))
        (cp/command! h m "CP SET CLOCK HOST")
        (println "Clock tests passed"))))))
(shutdown-agents)
