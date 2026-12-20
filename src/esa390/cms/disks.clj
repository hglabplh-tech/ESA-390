;; disks.clj — private Minidisks und schreibgeschützte Programmlinks.
;; MAINTENANCE.md
(ns esa390.cms.disks
  (:require [esa390.classic :as disk] [esa390.cmsfs :as fs]
            [esa390.assets :as assets] [clojure.java.io :as io] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn- ^{:static true :edit "2026-12-20"} allocate
  "Verwendet eine eigene FBA-Platte erneut oder formatiert ein neues Abbild."
  [db root uid addr]
  (let [m (get-in db [:users uid :disks addr])]
    (if m
      (do (check (and (= [uid addr] (:source m)) (= "RW" (:mode m))
                      (= :fba (get-in db [:volumes (:volume m) :kind]))) "Existing address is not a private FBA disk")
          (fs/operate (merge (get-in db [:volumes (:volume m)]) m) :list nil nil) db)
      (let [id (first (remove (:volumes db) (map #(format "D%05d" %) (range 1 100000))))
            path (str (io/file root (str uid "-" addr "-" id ".fba")))
            vol {:kind :fba :path path :units 2048}
            m {:source [uid addr] :mode "RW" :volume id :start 2 :length 2046}]
        (disk/format! path :fba id 2048)
        (fs/operate (merge vol m) :init nil nil)
        (-> db (assoc-in [:volumes id] vol) (assoc-in [:users uid :disks addr] m))))))


(defn- ^{:static true :edit "2026-12-20"} link-programs
  "Verknüpft MAIN 193 als schreibgeschütztes Programmvolume 195."
  [db uid]
  (let [m (get-in db [:users "MAIN" :disks "193"]) current (get-in db [:users uid :disks "195"])]
    (if (or (= uid "SYSLOG") (= uid "MAIN") (= :vse (get-in db [:users uid :system]))) db
      (do (check (or (nil? current) (= ["MAIN" "193"] (:source current))) (str uid " has another 195 disk"))
          (assoc-in db [:users uid :disks "195"] (assoc m :mode "R"))))))


(defn ^{:static true :edit "2026-12-20"} install
  "Richtet die angeforderten CMS-Platten und Programmlinks ein."
  [db root uid layout]
  (check (and (get-in db [:users uid]) (not= :vse (get-in db [:users uid :system]))
              (#{"AB" "ABC"} layout)) "INSTALL CMS user AB or ABC")
  (let [db (allocate db root "MAIN" "193")
        db (reduce #(allocate %1 root uid %2) db
                   (if (or (= uid "SYSLOG") (= uid "MAIN") (= layout "ABC")) ["191" "192" "193"] ["191" "192"]))
        m (get-in db [:users "MAIN" :disks "193"])
        disk (merge (get-in db [:volumes (:volume m)]) m)
        existing (set (fs/operate disk :list nil nil))
        linked (reduce link-programs db (keys (:users db)))]
    (doseq [member ["FILELIST.EXEC" "FLINIT.XEDIT" "FLACT.XEDIT" "XEDIT.EXEC" "PROFILE.XEDIT" "STAMP.XEDIT" "HELLO.EXEC" "RXPANEL.EXEC"]
            :let [id (s/replace member "." " ")] :when (not (existing id))]
      (fs/operate disk :write id (assets/text (str "CMS/" member))))
    (when (= uid "EPROP")
      (let [a (get-in db [:users uid :disks "191"])
            own (merge (get-in db [:volumes (:volume a)]) a)
            present (set (fs/operate own :list nil nil))]
        (doseq [member ["ONLINE" "OFFUSER"] :let [id (str member " EXEC")] :when (not (present id))]
          (fs/operate own :write id (assets/text (str "CMS/" member ".EXEC"))))))
    (-> linked (assoc-in [:users uid :system] :cms) (assoc-in [:users uid :protected] true))))
