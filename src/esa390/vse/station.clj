;; station.clj — VSE installation and job transmission.
;; MAINTENANCE.md
(ns esa390.vse.station
  (:require [cics.loadlib :as lib] [esa390.vm-version :as ver] [cics.cguest :as cg] [esa390.vse.batch :as batch] [esa390.vse.supervisor :refer [check]]
            [esa390.spool :as spool] [esa390.dasd :as d] [esa390.vsam :as vs] [clojure.string :as s]
            [clojure.java.io :as io]))


(defn ^{:static true :edit "2026-12-20"} install
  "Install the VSE station on the selected volume."
  [db root [uid addr serial cyl sender :as args]]
  (let [u (get-in db [:users uid]) n (parse-long (or cyl ""))
        path (str (io/file root (str serial ".vse")))]
    (check (and (= 5 (count args)) u (not (:vse u)) (not= "OPERATOR" (:role u))
                (not= sender uid) (get-in db [:users sender])
                (re-matches #"[0-9A-F]{3}" addr) (not (get-in u [:disks addr]))
                (re-matches #"[A-Z0-9]{1,6}" serial) (not (get-in db [:volumes serial]))
                n (<= 1 n 1024)) "INSTALL VSE user addr serial cylinders sender requires a free disk and separate user")
    (d/format! path :vse serial n)
    (-> db (assoc-in [:volumes serial] {:kind :jcl :path path :vm-version ver/current :units 1})
        (assoc-in [:users uid :disks addr] {:volume serial :start 0 :length 1 :mode "RW" :source [uid addr]})
        (update-in [:users uid] assoc :system :vse :vse {:address addr :serial serial :senders #{sender}}))))


(defn ^{:static true :edit "2026-12-22"} install-vsam
  "Provision an additional private VSAM pack on an unused CMS or VSE device."
  [db root [uid addr serial cylinders catalog :as args]]
  (let [u (get-in db [:users uid]) n (parse-long (or cylinders ""))
        path (str (io/file root (str serial ".vsam")))]
    (check (and (= 5 (count args)) (or (= :cms (:system u)) (and (:vse u) (= :vse (:system u))))
                (re-matches #"[0-9A-F]{3}" (or addr "")) (not (get-in u [:disks addr]))
                (re-matches #"[A-Z0-9]{1,6}" (or serial "")) (not (get-in db [:volumes serial]))
                (< (count (if (= :cms (:system u)) (:cms-vsam u) (get-in u [:vse :vsam-volumes]))) 16)
                n (<= 1 n 1024)) "INSTALL VSAM userid address serial cylinders catalog")
    (vs/format-vse! path serial n catalog)
    (-> db (assoc-in [:volumes serial] {:kind :jcl :path path :vm-version ver/current :units 1 :vsam true})
        (assoc-in [:users uid :disks addr] {:volume serial :start 0 :length 1 :mode "RW" :source [uid addr]})
        (assoc-in (if (= :cms (:system u)) [:users uid :cms-vsam addr] [:users uid :vse :vsam-volumes addr]) serial))))


(defn- ^{:static true :edit "2026-12-22"} extra-volumes
  "Resolve only the configured and still owned, writable DOS VSAM devices."
  [db target]
  (let [u (get-in db [:users target])]
    (into (sorted-map)
          (for [[addr serial] (get-in u [:vse :vsam-volumes])
                :let [m (get-in u [:disks addr]) v (get-in db [:volumes serial])]]
            (do (check (and (= [target addr] (:source m)) (= serial (:volume m)) (= "RW" (:mode m)) (:vsam v))
                       "VSAM device mapping changed")
                [addr {:serial serial :path (:path v)}])))))


(defn ^{:static true :edit "2026-12-20"} attach
  "Connects an existing volume."
  [db uid address sender]
  (let [u (get-in db [:users uid]) disk (get-in u [:disks address])
        id (:volume disk) volume (get-in db [:volumes id])]
    (check (and (not= "OPERATOR" (:role u)) (not (:vse u)) (not= uid sender)
                (get-in db [:users sender]) (= :jcl (:kind volume))
                (= [uid address] (:source disk)) (= "RW" (:mode disk)))
           "Expected an owned RW JCL volume and a separate submitter")
    (with-open [v (d/mount (:path volume))]
      (let [{:keys [system serial]} (d/label v)]
        (check (= :vse system) "Expected a VSE volume")
        (update-in db [:users uid] assoc :system :vse
                   :vse {:address address :serial serial :volume id :senders #{sender}})))))


(defn ^{:static true :edit "2026-12-20"} directory
  "Determines the station directory."
  [db actor target kind]
  (let [{:keys [volume serial senders]} (get-in db [:users target :vse])]
    (check (and serial (or (= actor target) (contains? senders actor))) "No VSE directory access")
    (vec (mapcat (fn [{:keys [serial path]}]
                   (with-open [v (d/mount path false)]
                     (let [rows (case kind "VTOC" (d/directory v) "LISTCAT" (vs/listcat v))]
                       (map #(assoc % :volume serial) rows))))
                 (cons {:serial serial :path (get-in db [:volumes (or volume serial) :path])}
                       (vals (extra-volumes db target)))))))


(defn- ^{:static true :edit "2026-12-20"} cards
  "Creates the job cards from the CMS file."
  [rows]
  (vec (mapcat #(if (empty? %) [""] (map (partial apply str) (partition-all 80 %))) rows)))


(defn ^{:static true :edit "2026-12-20"} submit
  "Checks sender sharing and submits the job deck to the assigned partition."
  [db uid target text phase]
  (let [user (get-in db [:users target]) {:keys [serial address senders]} (:vse user)
        id-vol (or (get-in user [:vse :volume]) serial)
        disk (get-in user [:disks address])
        _ (check (and (or (= uid target) (contains? senders uid)) (= id-vol (:volume disk)) (= "RW" (:mode disk))
                      (= [target address] (:source disk))) "VSE service unavailable or submitter not authorized")
        _ (check (not (get-in user [:drained :reader])) "VSE reader drained")
        [staged in] (spool/add db uid target :reader (s/split-lines text) "J" false 1)
        id (:id in)
        result (with-open [scope (esa390.sql.Sql/enter uid)] (batch/execute (assoc user :submitter uid :vsam-mounts (extra-volumes db target)) (get-in db [:volumes id-vol :path])
                              (s/join "\n" (get-in staged [:spool id :lines])) phase))
        rows (vec (take 10001 (cards (:lines result))))
        overflow (> (count rows) 10000)
        [out meta] (spool/add (update staged :spool dissoc id) target uid :reader
                              (cond overflow ["VSE output exceeds 10000 cards. RC=16"] (empty? rows) [""] :else rows) "V" false 1)
        status (cond-> (assoc (select-keys result [:job :rc :target]) :job-id id :reader-id (:id meta) :vse target)
                 overflow (assoc :rc 16 :target nil))]
    [(cond-> (assoc-in out [:spool (:id meta) :vse-result] status)
       (:published result) (update-in [:users target :cics] lib/publish (:published result))
       (:c-library result) (assoc-in [:users target :c-library] (:c-library result))
       (:library result) (assoc-in [:users target :phases] (:library result))
       (and (:job result) (zero? (:rc result))) (assoc-in [:users target :decks (:job result)] text)
       (not overflow) (assoc-in [:spool (:id meta) :record-widths] (mapv count (:lines result)))) status]))


(defn ^{:static true :edit "2026-12-20"} receive
  "Assigns the reader output to the recipient and transmits the selected records."
  [db uid arg save!]
  (let [[selector & dest] (s/split (s/upper-case (or arg "")) #"\s+")
        id (when (re-matches #"\d+" selector) (parse-long selector))
        f (first (sort-by :id (filter #(and (= uid (:owner %)) (= :reader (:queue %))
                                            (:vse-result %) (not (:held? %))
                                            (or (nil? id) (= id (:id %)))) (vals (:spool db)))))
        args (if (or id (empty? selector) (= selector "NEXT")) dest (cons selector dest))
        target (when (seq args) (s/join " " args))
        text (if-let [widths (:record-widths f)]
               (let [v (apply str (:lines f))]
                 (s/join "\n" (map #(subs v %1 %2) (reductions + 0 widths) (rest (reductions + 0 widths)))))
               (s/join "\n" (:lines f)))]
    (check (not (get-in db [:users uid :drained :reader])) "Reader drained")
    (check f "No matching VSE result")
    (when target
      (check (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" target) "RECEIVE VSE [reader-id] [name type mode]")
      (save! target text))
    [(update db :spool dissoc (:id f)) (or target text)]))


(defn ^{:static true :edit "2026-12-21"} start-cics!
  "Dispatch an installed C transaction from a permitted CMS terminal without exposing the VSE owner token."
  [db uid target tx display]
  (let [user (get-in db [:users target])
        {:keys [serial address volume senders]} (:vse user)
        disk (get-in user [:disks address])
        {:keys [transactions programs disabled links maps]} (:cics user)
        mapset (get links tx)]
    (check (and (= :vse (:system user)) (contains? senders uid) (= (or volume serial) (:volume disk))
                (= [target address] (:source disk)) (= "RW" (:mode disk)))
           "DOS/VSE CICS unavailable or submitter not authorized")
    (check (and (get transactions tx) (not (contains? disabled tx))) "Transaction unknown or disabled")
    (let [text (check (get programs (get transactions tx)) "Use the signed-in CICS console for assembler phases")
          values (when mapset (display (check (get maps mapset) "Missing CICS mapset")))
          panel (fn [id] (check (and values (or (= id mapset) (= id "ENTRY"))) "Mapset unavailable") values)
          result (cg/execute text (:storage user) tx panel)]
      {:rc (:rc result) :output (:spool result) :vse target :transaction tx})))
