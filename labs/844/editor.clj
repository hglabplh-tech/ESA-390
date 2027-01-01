(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.xedit.core :as x] '[esa390.xedit.panel :as p] '[esa390.mvs.ispf :as ispf]
         '[esa390.rexx.runtime :as rx] '[esa390.subsystem3270 :as term] '[clojure.string :as s])
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (cp/admin! h "CREATE USER EDIT1 1M")
     (cp/admin! h "INSTALL CMS EDIT1 AB")
     (let [t (a/login h "MAIN") c #(cp/command! h t %) u (a/login h "EDIT1")]
       (doseq [prefix ["Added" "Kept"]]
         (let [rows (c "XMACROS INSTALL C")]
           (assert (= 19 (count rows))) (assert (every? #(s/starts-with? % prefix) rows))))
       (doseq [name x/standard-macros]
         (assert (s/includes? (cp/command! h u (str "TYPE " name " XEDIT P")) "address XEDIT")))
       (cp/command! h u "WRITE SAMPLE DATA A first\nsecond\nthird")
       (cp/command! h u "XEDIT SAMPLE DATA A")
       (cp/xedit! h u "MACRO CAPPEND test" nil)
       (assert (= "firsttest" (get-in @(:live h) [u :editor :lines 0])))
       (cp/xedit! h u "ALL/second/" nil)
       (let [rows (term/display (cp/screen h u))]
         (assert (s/includes? (rows 2) "second")) (assert (not (s/includes? (rows 3) "third"))))
       (cp/xedit! h u "ALL" nil)
       (assert (= 3 (count (get-in @(:live h) [u :editor :lines]))))))))
(let [e (x/init "FILE" "A\nB\nC")]
  (assert (= [1 3] (:visible (p/prefix e [[2 "X"]]))))
  (assert (= ["C" "B" "A"] (:lines (x/command e "SORT" "* D" nil))))
  (binding [rx/*io* {:panel-driver (fn [screen send _] (assert (:ins? (screen))) (send :press :pf3))}]
    (assert (= :ok (ispf/edit-dialog! "FILE" ["ABC"] {:recfm "F" :lrecl 80} nil)))))
(println "XEDIT, shared P and ISPF insert passed")
(shutdown-agents)
