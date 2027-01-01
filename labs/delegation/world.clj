(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.cp-test :refer [sandbox]]
         '[clojure.string :as s])
(def zones (sort (java.time.ZoneId/getAvailableZoneIds)))
(doseq [id zones]
  (assert (= id (esa390.GuestClock/validate (s/upper-case id))))
  (assert (some #{id} (s/split (esa390.GuestClock/list (first (s/split id #"/"))) #" "))))
(println (count zones) "Java time-zone IDs validated")
(sandbox
 (fn [root]
   (with-open [h (cp/open! root)]
     (cp/admin! h "INSTALL CMS MAIN ABC")
     (let [t (a/login h "MAIN")]
       (doseq [id ["Asia/Tokyo" "Asia/Kolkata" "Asia/Kathmandu" "Asia/Shanghai" "Asia/Singapore"
                   "Australia/Sydney" "Australia/Perth" "Australia/Adelaide" "Australia/Darwin"
                   "Europe/Dublin" "Europe/Berlin" "Europe/Moscow" "Europe/Kyiv" "Europe/Riga"
                   "Asia/Tbilisi" "Asia/Almaty" "Asia/Yekaterinburg" "Asia/Vladivostok" "Asia/Kamchatka"
                   "Africa/Cairo" "Africa/Nairobi" "Africa/Johannesburg" "Africa/Lagos" "Africa/Casablanca"
                   "Pacific/Auckland" "Pacific/Honolulu" "America/New_York" "America/Los_Angeles"
                   "America/Sao_Paulo" "Atlantic/Reykjavik" "Antarctica/McMurdo"]]
         (let [r (cp/command! h t (str "CP SET ZONE " id))]
           (assert (s/starts-with? r (str "CLOCK " id " ")))
           (println r)))))))
(when-let [dest (first *command-line-args*)]
  (spit dest (str "# Time-zone index for ESA/390\n\n"
                  (count zones) " identifiers from Java " (System/getProperty "java.version")
                  ". Some are aliases. Your JDK supplies the live list. Use CP QUERY ZONE LIST Asia/ to filter it.\n\n"
                  (apply str (for [[region ids] (sort-by key (group-by #(if (s/includes? % "/") (first (s/split % #"/")) "Other") zones))]
                               (str "## " region "\n\n" (apply str (map #(str "    CP SET ZONE " % "\n") ids)) "\n"))))))
(shutdown-agents)
