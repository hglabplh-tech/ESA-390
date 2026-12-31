;; SCHEME48-AUTO.md
;; Preserve a binding across an idle period longer than the old five-minute limit.
(with-open [worker (esa390.c.SchemeSession. "MAIN")]
  (.evaluate worker "(define SavedValue 42)")
  (println "Waiting 305 seconds with no input")
  (Thread/sleep 305000)
  (assert (= "42" (.evaluate worker "SavedValue")))
  (println "PASS after 305 seconds"))
