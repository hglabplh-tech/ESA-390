;; transfer.clj — Dateitransfer zwischen Hostrechner und CMS.
;; MAINTENANCE.md
(ns esa390.transfer
  "Trusted local consoles only. Guest code never receives a local pathname."
  (:require [esa390.host-io :as hio] [esa390.cmsfs :as fs] [clojure.string :as s] [clojure.java.io :as io] [esa390.cp :as cp]
            [esa390.cms.module :as module])
  (:import [java.nio.file Files StandardOpenOption LinkOption FileAlreadyExistsException]
           [java.nio.charset StandardCharsets CharacterCodingException]
           [java.nio ByteBuffer] [java.util Base64]
           [javax.swing JFileChooser JOptionPane JComboBox JTextField JLabel JPanel]
           [java.awt GridLayout]))


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn- ^{:static true :edit "2026-12-20"} file-id
  "Liest die Zieldateiangabe aus Name, Typ und Modus."
  [id]
  (let [v (s/upper-case (s/trim id)) [a b m extra] (s/split v #"\s+")
        id (str a " " b " " (or m "A"))]
    (check (and (nil? extra) (re-matches #"[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]" id))
           "Expected CMS name type mode, maximum eight characters for name and type")
    id))


(defn- ^{:static true :edit "2026-12-20"} local
  "Bestimmt den lokalen Dateipfad."
  [path]
  (check (not (s/blank? path)) "Missing local path")
  (.toPath (.getAbsoluteFile (io/file (if (s/starts-with? path "~/")
                                       (str (System/getProperty "user.home") (subs path 1)) path)))))


(defn- ^{:static true :edit "2026-12-20"} utf8
  "Dekodiert lokale Textbytes als UTF-8."
  [bs]
  (try (str (.decode (.newDecoder StandardCharsets/UTF_8) (ByteBuffer/wrap bs)))
       (catch CharacterCodingException _ nil)))


(defn- ^{:static true :edit "2026-12-20"} pack
  "Verpackt lokale Bytes je nach Transfermodus als CMS-Datei."
  [bs id mode]
  (let [text (when-not (= mode "BINARY") (utf8 bs))
        mode (if (= mode "AUTO")
               (cond (and (s/includes? id " TEXT ") (= 2 (first bs))) "DECK"
                     (and text (not (s/includes? text "\u0000"))) "TEXT"
                     :else "BINARY") mode)]
    [mode
     (case mode
       ("TEXT" "TEXT273" "ASCII" "ASCII273")
       (let [s (check text "Expected UTF-8. Choose BINARY for other encodings")
             cp (if (s/ends-with? mode "273") "Cp273" "Cp037")]
         (when (s/starts-with? mode "ASCII") (fs/transcode s "US-ASCII"))
         (fs/encoded-member s cp))
       "BINARY" (str "ESABIN1 " (.encodeToString (Base64/getEncoder) bs))
       "DECK" (do (check (s/includes? id " TEXT ") "DECK requires CMS file type TEXT")
                  (let [deck (module/text-file bs)] (module/cards deck) deck)))]))


(defn- ^{:static true :edit "2026-12-20"} unpack
  "Rekonstruiert aus den CMS-Sätzen den ausgewählten lokalen Bytestrom."
  [member mode]
  (let [data (fs/member-text member)
        kind (cond (map? member) "TEXT"
                   (s/starts-with? data "ESABIN1 ") "BINARY"
                   (s/starts-with? data "ESATEXT1 ") "DECK" :else "TEXT")
        mode (if (= mode "AUTO") kind mode)]
    [mode (case mode
            ("TEXT" "TEXT273") (fs/transcode data "UTF-8")
            ("ASCII" "ASCII273") (fs/transcode data "US-ASCII")
            "RAW" (do (check (map? member) "RAW requires EBCDIC storage") (fs/member-bytes member))
            (do (check (= kind mode) (str "Stored format is " kind ". Try AUTO"))
                (.decode (Base64/getDecoder) ^String (subs data (inc (.indexOf ^String data " "))))))]))


(defn- ^{:static true :edit "2026-12-20"} exists?
  "Prüft, ob die Zieldatei vorhanden ist."
  [host tok id]
  (some #{id} (cp/command! host tok (str "FILELIST " (last id)))))


(defn- ^{:static true :edit "2026-12-20"} publish!
  "Veröffentlicht die vorbereitete Datei."
  [path bs]
  ;; Write first, then move without REPLACE_EXISTING. A failed transfer leaves no partial destination.
  (hio/call! (fn [] (let [tmp (Files/createTempFile (.getParent path) ".cms-" ".part"
                                   (make-array java.nio.file.attribute.FileAttribute 0))]
    (try
      (Files/write tmp ^bytes bs (into-array java.nio.file.OpenOption [StandardOpenOption/WRITE]))
      (Files/move tmp path (make-array java.nio.file.CopyOption 0))
      (catch FileAlreadyExistsException _ (throw (ex-info "Local target exists. Choose a new filename" {})))
      (finally (Files/deleteIfExists tmp)))))))


(defn ^{:static true :edit "2026-12-20"} transfer!
  "Überträgt die Datei im ausgewählten Text- oder Binärmodus."
  [host tok op id path mode replace?]
  (check (and host tok) "LOGIN required")
  (check (#{"UPLOAD" "DOWNLOAD"} op) "Expected UPLOAD or DOWNLOAD")
  (check (#{"AUTO" "TEXT" "TEXT273" "ASCII" "ASCII273" "BINARY" "DECK" "RAW"} mode) "Invalid mode")
  (let [id (file-id id) file (local path) upload (= op "UPLOAD")
        _ (check (not (and upload (= mode "RAW"))) "RAW is download only")
        _ (when (and replace? (not upload)) (check false "REPLACE applies only to uploads"))
        [actual bs] (if upload
                      (do
                        (check (Files/isRegularFile file (make-array LinkOption 0)) "Select a regular local file")
                        (let [bs (hio/call! (fn [] (with-open [in (io/input-stream (.toFile file))] (.readNBytes in 4194305))))
                              _ (check (<= (alength bs) 4194304) "File exceeds CPFS 4 MiB limit")
                              [kind data] (pack bs id mode)]
                          (locking host
                            (check (or replace? (not (exists? host tok id))) "CMS target exists. Choose another name or specify REPLACE")
                            (cp/write-member! host tok id data))
                          [kind bs]))
                      (let [[kind bs] (unpack (cp/stored-member host tok id) mode)]
                        (publish! file bs)
                        [kind bs]))]
    (str op " OK   " id "   " actual "   " (alength ^bytes bs) " bytes   " file)))


(defn ^{:static true :edit "2026-12-20"} command!
  "Zerlegt das Transferkommando und startet die Übertragung."
  [host tok line]
  (let [[_ op id mode replace path] (re-matches #"(?i)^\s*(UPLOAD|DOWNLOAD)\s+(\S+\s+\S+\s+\S+)\s+(?:(AUTO|TEXT273|TEXT|ASCII273|ASCII|BINARY|DECK|RAW)\s+)?(?:(REPLACE)\s+)?(.+)$" line)]
    (check path "UPLOAD or DOWNLOAD name type mode [AUTO|TEXT273|TEXT|ASCII273|ASCII|BINARY|DECK|RAW] [REPLACE] path")
    (transfer! host tok (s/upper-case op) id
               (or (second (re-matches #"\"(.*)\"" path)) path)
               (s/upper-case (or mode "AUTO")) (boolean replace))))


(defn- ^{:static true :edit "2026-12-20"} suggest
  "Schlägt den lokalen Dateinamen vor."
  [f]
  (let [[_ base ext] (re-matches #"(.+?)(?:\.([^.]+))?" (.getName f))
        clean #(apply str (take 8 (s/replace (s/upper-case %) #"[^A-Z0-9@$#]" "")))]
    (str (or (not-empty (clean base)) "FILE") " "
         (or ({"ASM" "ASSEMBLE" "REXX" "EXEC"} (clean (or ext "")))
             (not-empty (clean (or ext ""))) "DATA") " A")))


(defn ^{:static true :edit "2026-12-20"} choose!
  "Ermittelt die Transferparameter im Dialog. Die Dateioperation folgt auf dem Gastworker."
  [parent host tok op]
  (check (and host tok) "LOGIN required")
  (let [up (= op "UPLOAD") chooser (JFileChooser. (System/getProperty "user.home"))
        modes (sort (keys (get-in @(:live host) [tok :modes])))
        _ (check (seq modes) "ACCESS a CMS disk first")
        ids (when-not up (vec (mapcat #(cp/command! host tok (str "FILELIST " %)) modes)))
        _ (check (or up (seq ids)) "No CMS files found")]
    (when (or (not up) (= JFileChooser/APPROVE_OPTION (.showOpenDialog chooser parent)))
      (let [member (if up (JTextField. (suggest (.getSelectedFile chooser)) 24)
                       (JComboBox. (into-array String ids)))
            kind (JComboBox. (into-array String (if up ["AUTO" "TEXT" "TEXT273" "ASCII" "ASCII273" "BINARY" "DECK"] ["AUTO" "TEXT" "ASCII" "BINARY" "DECK" "RAW"])))
            form (doto (JPanel. (GridLayout. 0 1 4 4))
                   (.add (JLabel. "CMS filename   filetype   mode")) (.add member)
                   (.add (JLabel. "Transfer format")) (.add kind))]
        (when (= JOptionPane/OK_OPTION (JOptionPane/showConfirmDialog parent form op JOptionPane/OK_CANCEL_OPTION))
          (let [id (file-id (if up (.getText member) (.getSelectedItem member)))
                [n t] (s/split id #" ")
                replace? (boolean (and up (exists? host tok id)))]
            (when-not up (.setSelectedFile chooser (io/file (.getCurrentDirectory chooser) (str n "." t))))
            (when (and (or up (= JFileChooser/APPROVE_OPTION (.showSaveDialog chooser parent)))
                       (or (not replace?) (= JOptionPane/YES_OPTION
                          (JOptionPane/showConfirmDialog parent (str "Replace " id "?") "CMS upload" JOptionPane/YES_NO_OPTION))))
              [host tok op id (.getAbsolutePath (.getSelectedFile chooser)) (.getSelectedItem kind) replace?])))))))

 
(defn ^{:static true :edit "2026-12-20"} dialog!
  "Erhält die synchrone Schnittstelle für bestehende Dialogaufrufer."
  [parent host tok op]
  (when-let [params (choose! parent host tok op)] (apply transfer! params)))
