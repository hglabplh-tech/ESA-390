(ns esa390.tdisk
  "Private VSAM scratch devices exist for the lifetime of a logged-on VM."
  (:require [esa390.vse.station :as station] [clojure.string :as s])
  (:import [java.nio.file Files] [java.nio.file.attribute FileAttribute]))

(defn- dispose! [{:keys [dir serial]}]
  ;; Delete only the file created by this allocation, never a configured pack.
  (try (Files/deleteIfExists (.resolve dir (str serial ".vsam")))
       (Files/deleteIfExists dir)
       (catch Exception e (binding [*out* *err*] (println "TDISK cleanup failed" (.getMessage e))))))

(defn watch! [live]
  (add-watch live ::cleanup
    (fn [_ _ before after]
      (doseq [[token vm] before [a disk] (:tdisks vm)
              :when (not= disk (get-in after [token :tdisks a]))]
        (dispose! disk)))))

(defn view [cp token]
  (let [{:keys [uid tdisks]} (get @(:live cp) token)]
    (reduce-kv
      (fn [db a {:keys [serial volume device]}]
        (when (or (get-in db [:volumes serial]) (get-in db [:users uid :disks a]))
          (throw (ex-info "TDISK collision, detach temporary device" {})))
        (-> db (assoc-in [:volumes serial] volume)
            (assoc-in [:users uid :cms-vsam a] serial)
            (assoc-in [:users uid :disks a] device)))
      @(:state cp) (or tdisks {}))))

(defn listing [vm]
  (mapv (fn [[a d]] (str "DASD " a " 3390 " (:serial d) " TEMP VSAM CYL " (:n d)))
        (sort-by key (:tdisks vm))))

(defn define! [cp token args]
  (let [{:keys [uid system tdisks console-address]} (get @(:live cp) token)
        [_ a size] (re-matches #"(?:AS )?([0-9A-F]{3}) (?:CYL )?([0-9]{1,2})" (s/upper-case (or args "")))
        serial (str "TMP" a)]
    (when-not (and (= system :cms) a (<= 1 (parse-long size) 16)
                   (< (count tdisks) 3) (not= a console-address)
                   (not (#{"000" "009" "00C" "00D" "00E" "190"} a)))
      (throw (ex-info "CMS DEFINE T3390 AS addr CYL 1..16 (maximum three)" {})))
    (let [db (view cp token)
          dir (Files/createTempDirectory "esa390-tdisk-" (make-array FileAttribute 0))
          disk {:serial serial :dir dir :n size}]
      (try
        (let [new (station/install-vsam db (.toFile dir) [uid a serial size "TEMP.CAT"])]
          (swap! (:live cp) assoc-in [token :tdisks a]
                 (assoc disk :volume (get-in new [:volumes serial])
                             :device (get-in new [:users uid :disks a])))
          (str "DASD " a " TEMP VSAM " serial))
        (catch Exception e (dispose! disk) (throw e))))))

(defn detach! [cp token a]
  (when-not (get-in @(:live cp) [token :tdisks a])
    (throw (ex-info "DETACH requires a temporary device" {})))
  (swap! (:live cp) update token
    (fn [vm]
      (-> vm (update :tdisks dissoc a)
          (update-in [:cms-options :dd]
            (fn [dd] (into {} (remove #(s/starts-with? (str (val %)) (str "VSAM:" a " ")) dd)))))))
  :ok)
