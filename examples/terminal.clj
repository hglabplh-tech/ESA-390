;; terminal.clj — Beispiel für Kompatibilität zum 3270-Subsystem.
;; MAINTENANCE.md
(require '[esa390.cp :as cp] '[esa390.parser :as p] '[esa390.terminal :as t])


(def ^{:static true :edit "2026-12-20"} demo-pw
  "Datenbindung demo-pw für Beispiel für Kompatibilität zum 3270-Subsystem."
   (char-array (str (random-uuid))))


(defn ^{:static true :edit "2026-12-20"} demo-login
  "Meldet das Beispielkonto an."
  [h u]
  (when-not (get-in @(:state h) [:users u :credential]) (cp/password! h u demo-pw))
  (cp/logon! h u demo-pw))


(def ^{:static true :edit "2026-12-20"} root
  "Datenbindung root für Beispiel für Kompatibilität zum 3270-Subsystem."
   (str (java.nio.file.Files/createTempDirectory "term" (make-array java.nio.file.attribute.FileAttribute 0))))
(with-open [host (cp/open! root)]
  (cp/admin! host "CREATE USER HARRY 1M")
  (let [tok (demo-login host "HARRY")
        stream (concat [245 195 29 240] (t/ebcdic "NAME: ") [29 64 19 17] (t/address 40) [29 240])]
    (cp/load! host tok 256 stream)
    (cp/run! host tok (p/parse-source (str "LHI 0," (count stream) "\nLHI 1,256\nSVC 248")))
    (cp/terminal! host tok :text "HARRY")
    (cp/terminal! host tok :press :enter)
    (println (first (t/display (cp/screen host tok))))
    (let [end (cp/run! host tok (p/parse-source "LHI 0,128\nLHI 1,512\nSVC 249"))]
      (prn (cp/peek-memory host tok 512 (first (:gpr end)))))))
