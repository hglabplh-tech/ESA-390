;; cp.clj — Beispiel für Benutzer, Sitzungen und virtuelle Geräte.
;; MAINTENANCE.md
(require '[esa390.cp :as cp] '[esa390.classic :as disk] '[esa390.parser :as p])


(def ^{:static true :edit "2026-12-20"} demo-pw
  "Datenbindung demo-pw für Beispiel für Benutzer, Sitzungen und virtuelle Geräte."
   (char-array (str (random-uuid))))


(defn ^{:static true :edit "2026-12-20"} demo-login
  "Meldet das Beispielkonto an."
  [h u]
  (when-not (get-in @(:state h) [:users u :credential]) (cp/password! h u demo-pw))
  (cp/logon! h u demo-pw))


(def ^{:static true :edit "2026-12-20"} root
  "Datenbindung root für Beispiel für Benutzer, Sitzungen und virtuelle Geräte."
   (str (java.nio.file.Files/createTempDirectory "cp-" (make-array java.nio.file.attribute.FileAttribute 0))))


(def ^{:static true :edit "2026-12-20"} img
  "Datenbindung img für Beispiel für Benutzer, Sitzungen und virtuelle Geräte."
   (str root "/pack.3390"))
(disk/format! img :eckd "PACK01" 4)
(with-open [host (cp/open! root)]
  (cp/register! host "PACK01" :eckd img)
  (doseq [line ["CREATE USER HARRY 1M 8M" "CREATE USER MARIA 1M 4M"
                "CHANGE USER MARIA STORAGE 2M" "ASSIGN DISK HARRY 191 PACK01 1 2 RW"
                "LINK DISK HARRY 191 MARIA 192 R"]]
    (cp/admin! host line))
  (let [a (demo-login host "HARRY") b (demo-login host "MARIA")]
    (cp/command! host b "SET SMSG ON")
    (cp/command! host a "MSG MARIA Guten Morgen!")
    (cp/command! host a "SMSG MARIA STATUS READY")
    (prn (cp/command! host b "RECEIVE MSG"))
    (prn (cp/command! host b "RECEIVE SMSG"))
    (cp/load! host a 128 [1 2 3 4])
    ;; decimal 401 = virtual address X'191'
    (cp/run! host a (p/parse-source "LHI 0,4\nLHI 1,128\nLHI 2,401\nLHI 3,0\nLHI 4,0\nLHI 5,1\nSVC 251"))
    (prn (cp/io! host b "192" :read 0 0 1))
    (cp/command! host b "LOGOFF")
    (cp/command! host a "NOTE MARIA Die Datei steht auf 192 bereit.")))
(with-open [host (cp/open! root)]
  (let [b (demo-login host "MARIA")]
    (prn (cp/command! host b "RECEIVE NOTE"))
    (prn (cp/command! host b "QUERY DISK"))))
(println root)
