;; services.clj — Beispiel für services.
;; MAINTENANCE.md
(require '[esa390.cp :as cp] '[esa390.classic :as d] '[esa390.parser :as p])


(def ^{:static true :edit "2026-12-20"} demo-pw
  "Datenbindung demo-pw für Beispiel für services."
   (char-array (str (random-uuid))))


(defn ^{:static true :edit "2026-12-20"} demo-login
  "Meldet das Beispielkonto an."
  [h u]
  (when-not (get-in @(:state h) [:users u :credential]) (cp/password! h u demo-pw))
  (cp/logon! h u demo-pw))
(let [root (str (java.nio.file.Files/createTempDirectory "services-" (make-array java.nio.file.attribute.FileAttribute 0)))
      path (str root "/data.3370")]
  (d/format! path :fba "DATA01" 2048)
  (with-open [h (cp/open! root)]
    (cp/register! h "DATA" :fba path)
    (doseq [line ["CREATE USER HARRY 1M" "CREATE USER MARIA 1M"
                  "ASSIGN DISK HARRY 191 DATA 2 2046 RW" "LINK DISK HARRY 191 MARIA 192 R"]]
      (cp/admin! h line))
    (let [a (demo-login h "HARRY") b (demo-login h "MARIA")]
      (doseq [line ["CMSFORMAT 191" "ACCESS 191 A" "WRITE TEST TEXT A Guten Morgen!"
                    "SPOOL PUNCH TO MARIA" "PUNCH Karte 1|Karte 2"]]
        (cp/command! h a line))
      (doseq [line ["ACCESS 192 B" "FILELIST B" "TYPE TEST TEXT B" "READ RDR" "RELEASE B"]]
        (prn line (cp/command! h b line)))
      (let [tasks (mapv #(cp/submit! h % (p/parse-source "LHI 1,42")) [a b])]
        (prn :R1 (mapv #(get-in (.get %) [:gpr 1]) tasks)))))
  (println root))
