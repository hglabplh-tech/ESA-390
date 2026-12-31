(require 'esa390.cms.grid)
;; SCHEME48-AUTO.md
(require '[esa390.transfer :as transfer] '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.classic :as d]
         '[esa390.cp-test :refer [sandbox]] '[esa390.rexx.runtime :as rx])
(sandbox
 (fn [root]
  (with-open [h (cp/open! root)]
    (let [disk (str root "/shared")]
      (d/format! disk :fba "SHARED" 4096)
      (cp/register! h "SCR" :fba disk)
      (cp/admin! h "ASSIGN DISK MAIN 193 SCR 2 4092 RW")
      (cp/admin! h "CREATE USER HGLABPLH 1M")
      (cp/admin! h "LINK DISK MAIN 193 HGLABPLH 195 R"))
    (let [m (a/login h "MAIN")
          _ (cp/command! h m "CMSFORMAT 193")
          _ (cp/command! h m "ACCESS 193 C")
          _ (println (transfer/command! h m (str "UPLOAD SCHEME48 EXEC C UTF8 " (.getAbsolutePath (java.io.File. "scheme48/deck/SCHEME48.EXEC")))))
          u (a/login h "HGLABPLH")
          _ (assert (= (cp/command! h m "TYPE SCHEME48 EXEC C") (cp/command! h u "TYPE SCHEME48 EXEC P")
                       (slurp "scheme48/deck/SCHEME48.EXEC")))
          _ (println (rx/summary (cp/command! h m "CP GRANT HGLABPLH HOST SCHEME48")))
          _ (doseq [[token line] [[u "Q DISK"] [u "CP Q DISK"] [u "Q GRANTS"] [m "CP QUERY RIGHTS HGLABPLH"]]]
              (println line (rx/summary (cp/command! h token line))))
          _ (cp/write-member! h m "QCHECK EXEC C" "/* REXX */\naddress CMS 'Q DISK' with output stem d.\nsay rc d.0 d.2\naddress CP 'Q GRANTS' with output stem g.\nsay rc g.0 g.2\naddress CMS 'QUERY DISK Z' with output stem z.\nsay rc z.1\nexit 0")
          _ (println :stems (:output (cp/command! h u "QCHECK")))
          gate (java.util.concurrent.CyclicBarrier. 2)
          done (promise)
          run (fn [token value]
                (let [out (atom []) i (atom 0)
                      input (fn []
                              (case (swap! i inc)
                                1 (esa390.cms.grid/enter-line (str "(define SharedName " value ")"))
                                2 (do (.await gate 30 java.util.concurrent.TimeUnit/SECONDS) "(+ SharedName 1)")
                                3 (if (= token m) ";quit" (do (assert (= :ok (deref done 30000 nil))) "(* SharedName 2)"))
                                4 ";quit"
                                (throw (Exception. "Unexpected prompt"))))
                      result (binding [rx/*io* {:input input :echo #(swap! out conj %)}]
                               (cp/command! h token "SCHEME48"))]
                  (println value @out (:rc result))
                  (assert (= 0 (:rc result)))
                  (assert ((set @out) (str (inc value))))
                  (if (= token m) (deliver done :ok) (assert ((set @out) "200")))))
          x (future (run m 40)) y (future (run u 100))]
      @x @y
      (let [lines (atom ["(+ 2" ";abort" "(+ 20 22)" "(define (add x)" "  (+ x 2))" "(car 1)" ",exit" "(add 40)" ";quit"])
            out (atom [])
            result (binding [rx/*io* {:input (fn [] (let [v (first @lines)] (assert v) (swap! lines rest) v))
                                      :echo #(swap! out conj %)}]
                     (cp/command! h m "SCHEME48"))]
        (println "Interactive recovery" @out (:rc result))
        (assert (and (empty? @lines) (= 0 (:rc result)) ((set @out) "42"))))
      (cp/write-member! h m "HELLO48 S48 C" (slurp "scheme48/deck/HELLO48.S48"))
      (cp/write-member! h m "BAD48 S48 C" "(car 1)")
      (cp/write-member! h m "EMPTY48 SCM C" "; no output")
      (let [batch (fn [token line expected]
                    (let [out (atom [])
                          result (binding [rx/*io* {:input (fn [] (throw (AssertionError. "Unexpected prompt")))
                                                    :echo #(swap! out conj %)}]
                                   (cp/command! h token line))]
                      (println line (:rc result) @out)
                      (assert (= expected (:rc result)))
                      (assert (not-any? #{"Scheme 48>"} @out))
                      @out))
            first-job (future (batch m "SCHEME48 HELLO48 S48 C" 0))
            second-job (future (batch u "SCHEME48 HELLO48 S48 P" 0))]
        (doseq [out [@first-job @second-job
                     (batch u "SCHEME48 HELLO48" 0)
                     (batch m "SCHEME48 HELLO48 S48" 0)]]
          (assert (every? (set out) ["CMS Scheme 48" "42"])))
        (batch u "SCHEME48 EMPTY48 SCM P" 0)
        (batch u "SCHEME48 HELLO48 S48 C" 8)
        (batch m "SCHEME48 MISSING" 8)
        (batch m "SCHEME48 BAD48" 8)
        (batch m "SCHEME48 X Y Z EXTRA" 8))
      (assert (try (esa390.c.SchemeSession. "OTHER") false (catch java.io.IOException e (= "Scheme 48 access denied" (.getMessage e)))))
      (println "PASS MAIN C and HGLABPLH P with independent interpreters and denied OTHER")))))
(shutdown-agents)
