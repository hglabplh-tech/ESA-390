;; See DOCUMENTATION.md in the project root.
(require '[esa390.login :as l] '[esa390.es9000 :as es] '[esa390.cms.grid :as grid]
         '[esa390.cp :as cp] '[esa390.accounts :as acc] '[esa390.cp-test :as fixture]
         '[esa390.subsystem3270 :as t] '[esa390.rexx.runtime :as rx])
(fixture/sandbox
 (fn [root]
  (with-open [host (cp/open! root)]
    (let [base (atom {:cp host :phase :running :dir root}) main (acc/login host "MAIN")
          users (mapv #(str "TEST" %) (range 1 6))
          pw (char-array "Temporary12345")]
      (doseq [uid users]
        (cp/command! host main (str "MSG OPERATOR CREATE USER " uid " 1M"))
        (cp/password! host uid pw))
      (let [all (mapv (fn [id]
                        (let [m (es/guest-machine base) p (es/edt! #(es/console-panel m nil))
                              v (es/edt! #(grid/terminal m (:output p) (:submit p) (:busy p)))
                              driver (fn [screen send _] ((:panel v) screen send))
                              login (fn [auth] (let [r (l/ask! driver (l/panel nil) nil)]
                                                 (auth (:user r) (.toCharArray (:pass r)))))
                              result (.submit (:worker @m) ^java.util.concurrent.Callable
                                              (fn [] (binding [rx/*io* {:login login}] (es/issue! m "LOGIN" nil))))]
                           [id m v result])) users)]
         (try
           (loop [n 300]
             (when (and (pos? n) (not-every? #(deref (:request (nth % 2))) all))
               (Thread/sleep 10) (recur (dec n))))
           (assert (every? #(deref (:request (nth % 2))) all))
           (doseq [[uid m v _] (reverse all)]
             (es/edt! (fn [] (let [k (:handle v)] (k :text uid false false) (k 9 nil false false)
                               (k :text (String. pw) false false)
                               (assert (not (.contains (str (t/display ((:model v)))) (String. pw))))
                               (k 10 nil false false)))))
           (doseq [[uid m v f] all]
             (assert (= (str uid "  CMS READY") (.get f 20 java.util.concurrent.TimeUnit/SECONDS))))
           (println "Five concurrent 3270 logons completed in reverse order")
           (finally (doseq [[_ m v _] all] (es/edt! (:close v)) (es/disconnect! m)))))))))
