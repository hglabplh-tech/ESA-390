(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[esa390.es9000 :as es] '[clojure.string :as s])
(defn wait-job [c id]
  (loop [left 1500]
    (let [r (c (str "RECEIVE MVS MVSG " id))]
      (if (and (:active r) (pos? left)) (do (Thread/sleep 20) (recur (dec left))) r))))
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (doseq [cmd ["INSTALL CMS MAIN AB" "CREATE USER MVSG 1M" "INSTALL MVS MVSG 250 MVS001 4 MAIN"
                  "INSTALL CICS MVSG" "CREATE USER VSE 1M" "INSTALL VSE VSE 150 VSE001 8 MAIN" "INSTALL CICS VSE"]]
       (cp/admin! h cmd))
     (let [t (a/login h "MAIN") c #(cp/command! h t %) mv (a/login h "MVSG")
           put (fn [dir name ft] (cp/write-member! h t (str name " " ft " A") (slurp (str "labs/844/" dir "/" name "." ft))))]
       (cp/command! h mv "IPL 250")
       (doseq [[os g] [["MVS" "MVSG"] ["VSE" "VSE"]]]
         (let [tok (if (= os "MVS") mv (a/login h g))
               m (atom {:dir root :phase :running :cp h :tok tok :uid g :guest? true
                        :system (get-in @(:state h) [:users g :system]) :regions {}})
               run #(es/issue! m % nil)]
           (println (run "CICS"))
           (doseq [[l ext] [["C" "C"] ["B" "COBOL"] ["P" "PLI"] ["F" "FORTRAN"]]]
             (doseq [k ["LK" "XT" "BG" "DR"]]
               (let [n (str k l) j (str n (first os))]
                 (when (= os "VSE") (put "CMS" n ext))
                 (put os j "JCL")
                 (let [r (c (str "SUBMIT " j " JCL A TO " g))
                       result (if (= os "MVS") (wait-job c (:id r)) r)]
                   (println j (:rc result) (:error result))
                   (when (and (= os "VSE") (not= 0 (:rc result))) (println (c (str "RECEIVE VSE " (:reader-id r)))))
                   (assert (= 0 (:rc result))))
                 (run (str "CEDA DEFINE PROGRAM(" n ") GROUP(D" l ")"))
                 (when (#{"DR" "BG"} k)
                   (run (str "CEDA DEFINE TRANSACTION(" n "1) GROUP(D" l ") PROGRAM(" n ")")))))
             (run (str "CEDA INSTALL GROUP(D" l ")"))
             (let [frames (atom [])
                   driver (fn [screen send _]
                            (swap! frames conj (str (esa390.subsystem3270/display (screen))))
                            (send :press :enter))
                   link (str "LINK PROGRAM('LK" l "') COMMAREA('REQUEST1') LENGTH(8)")]
               (assert (= ["SYNTAX OK"] (:output (run "CECS START TRANSID('NONE')"))))
               (binding [esa390.rexx.runtime/*io* {:panel-driver driver}]
                 (assert (= "CEDF ON" (run "CEDF ON")))
                 (let [r (run (str "CECI " link))]
                   (println "CECI" r (count @frames))
                   (assert (= "REPLIED1" (:ceci r))))
                 (assert (= "CEDF OFF" (run "CEDF OFF"))))
               (doseq [phase ["BEFORE" "AFTER"]]
                 (assert (some #(s/includes? % phase) @frames))))
             (when (= l "C")
               (let [steps (atom [["TRANSACTION ENTRY" "CECS"] ["COMMAND INTERPRETER" "START TRANSID('NONE')"]
                                  ["SYNTAX OK" :pf3] ["TRANSACTION ENTRY" "CECI"]
                                  ["COMMAND INTERPRETER" "LINK PROGRAM('LKC') COMMAREA('REQUEST1') LENGTH(8)"]
                                  ["DATA=REPLIED1" :pf3] ["TRANSACTION ENTRY" "CEDF"] ["CEDF ON" "DRC1"]
                                  ["BEFORE" :pf3] ["REPLIED1" :pf3]])]
                 (binding [esa390.rexx.runtime/*io*
                           {:panel-driver (fn [screen send _]
                                            (let [[want input] (first @steps)
                                                  view (str (esa390.subsystem3270/display (screen)))]
                                              (assert (and want (s/includes? view want)) (str want " " view))
                                              (swap! steps next)
                                              (when (string? input) (send :text input))
                                              (send :press (if (keyword? input) input :enter))))}]
                   (run "FULL"))
                 (assert (empty? @steps))
                 (println g "CECS CECI CEDF FULL passed")))
             (let [res (run (str "DR" l "1")) rows (:output res)
                   _ (println g l res)
                   id (last (s/split (nth rows 2) #" "))
                   child (loop [i 1000]
                           (let [r (run (str "CEMT INQUIRE TASK(" id ")"))]
                             (if (and (pos? i) (not (:rc r))) (do (Thread/sleep 10) (recur (dec i))) r)))]
               (println child)
               (assert (= ["REQUEST1" "REPLIED1" "REPLIED1"] (mapv rows [0 1 3])))
               (assert (and (zero? (:rc child)) (= "REPLIED1" (first (:output child)))))))))))))
(shutdown-agents)
