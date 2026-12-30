;; Offline copy-on-write installation. See CMS-BUILD.md.
(require '[clojure.edn :as edn] '[esa390.cp :as cp] '[esa390.cmsfs :as fs] '[esa390.classic :as disk]
         '[clojure.java.io :as io] '[clojure.string :as s])
(let [[root & dirs] *command-line-args*
      edn (io/file root "cp.edn")
      _ (when-not (and (.isFile edn) (seq dirs)) (throw (ex-info "Existing state required" {})))
      sources (for [dir dirs f (file-seq (io/file dir))
                    :when (and (.isFile f) (re-matches #"[A-Z0-9]{1,8}\.(ASSEMBLE|MACRO|BIND|EXEC)" (.getName f)))]
                [(s/replace (.getName f) "." " ") (slurp f :encoding "UTF-8")])
      inputs (into {} sources)]
  (when-not (and (seq inputs) (= (count inputs) (count sources))) (throw (ex-info "Missing or duplicate input" {})))
  (with-open [host (cp/open! root)]
    (let [db @(:state host)
          old (get-in db [:users "MAIN" :disks "193"])
          owner ["MAIN" "193"]
          volume (get-in db [:volumes (:volume old)])
          _ (when-not (and (= owner (:source old)) (= "RW" (:mode old)) (= :fba (:kind volume)))
              (throw (ex-info "Expected owned MAIN 193 FBA" {})))
          files (fs/operate (merge volume old) :snapshot nil nil)
          previous (if (= "yes" (System/getProperty "esa390.upgrade831"))
                     (edn/read-string (slurp "guest/upgrade831.edn")) {})
          replacements (set (for [[id expected] previous
                                  :when (and (contains? inputs id) (contains? files id))
                                  :let [text (fs/member-text (files id))
                                        md (java.security.MessageDigest/getInstance "SHA-256")]
                                  :when (= expected (.formatHex (java.util.HexFormat/of)
                                                    (.digest md (.getBytes ^String text "UTF-8"))))]
                              id))
          conflicts (filter #(and (not (replacements %)) (contains? files %) (not= (inputs %) (fs/member-text (files %)))) (keys inputs))
          _ (when (seq conflicts) (throw (ex-info "Existing source differs. No overwrite." {:members (vec conflicts)})))
          additions (apply dissoc inputs (remove replacements (keys files)))
          now (System/currentTimeMillis)
          merged (vary-meta (into files additions) update :dates merge
                            (into {} (for [k (keys additions)] [k [(or (first (get-in (meta files) [:dates k])) now) now]])))
          id (first (remove (:volumes db) (map #(format "B%05d" %) (range 1 100000))))
          stamp (str (java.util.UUID/randomUUID))
          path (str (io/file root (str "MAIN-193-" stamp ".fba")))
          backup (io/file root (str "cp-" stamp ".edn.backup"))
          units (max 16388 (+ 2 (:length old)))
          vol {:path path :kind :fba :units units :vm-version (:vm-version volume)}
          move (fn [m] (if (= owner (:source m))
                         (assoc m :volume id :start 2 :length (- units 2)) m))
          updated (-> db (assoc-in [:volumes id] vol)
                      (update :users update-vals
                              (fn [user] (if (:disks user) (update user :disks update-vals move) user))))]
      (if (empty? additions)
        (println "Sources already installed")
        (do
          (doseq [[_ data] additions] (fs/guest-text data))
          (when-not id (throw (ex-info "No available volume ID" {})))
          (java.nio.file.Files/copy (.toPath edn) (.toPath backup) (make-array java.nio.file.CopyOption 0))
          (disk/format! path :fba id units)
          (with-open [v (disk/mount path :fba true)]
            (#'fs/save v 2 4194304 0 merged))
          (let [actual (fs/operate (merge vol (move old)) :snapshot nil nil)]
            (when-not (and (= actual merged) (= (meta actual) (meta merged)))
              (throw (ex-info "Disk verification failed" {}))))
          (#'cp/commit! host updated)
          (println "Installed" (count additions) "members in MAIN 193 on" id)
          (println "Preserved original" (:path volume) "and" (str backup)))))))
