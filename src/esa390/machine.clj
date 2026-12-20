;; machine.clj — externe Ausführung über Maschinenadapter.
;; MAINTENANCE.md
(ns esa390.machine
  "Optional isolated Hercules 3.13 transfer for straight-line instructions."
  (:require [esa390.host-io :as hio] [esa390.PSW :as psw] [esa390.object-deck :as deck]
            [clojure.java.io :as io] [clojure.string :as str])
  (:import [java.nio.file Files]))


(defn- ^{:static true :edit "2026-12-20"} hex
  "Formatiert Bytes als zweistellige Hexwerte."
  [val] (Long/parseLong val 16))


(defn- ^{:static true :edit "2026-12-20"} transfer
  "Überträgt die Daten an den Maschinenadapter."
  [cpu ir image-range]
  (let [p (psw/snapshot cpu)
        code (when ir (deck/encode ir))
        n (count (:memory cpu))
        start (or (first image-range) (max 65536 (* 4096 (quot (+ n 4095) 4096))))
        end (or (second image-range) (+ start (count code)))
        {:keys [command modules] :or {command "hercules"}} (:hercules cpu)]
    (when (or (>= n 0xffffff) (>= end 0xffffff) (pos? (:dat p))
              (#{:DIDBR :DIEBR :TBDR :TBEDR :TCDB :TCEB :TCXB :THDER :THDR} (first ir)))
      (throw (ex-info "Requires a resident machine with full state" {:ir ir})))
    (let [dir (.toFile (Files/createTempDirectory "esa-step" (make-array java.nio.file.attribute.FileAttribute 0)))
          file #(io/file dir %) log (file "result") out (file "output")]
      (try
        (hio/call! (fn [] (Files/write (.toPath (file "input")) (deck/raw (concat (:memory cpu) (repeat (- start n) 0) code))
                     (make-array java.nio.file.OpenOption 0))))
        (hio/write-text! (file "cpu.cnf") "ARCHMODE ESA/390\nMAINSIZE 16\nNUMCPU 1\n000C 3505 dummy eof\n")
        (hio/write-text! (file "hercules.rc")
              (str "loadcore input 0\n"
                   (apply str (map-indexed #(format "gpr %d=%08X\n" %1 (bit-and %2 0xffffffff)) (:gpr cpu)))
                   (format "psw am=%d ia=%X cmwp=%d cc=%d\nb %X\nstart\npause 1\npsw\ngpr\nsavecore output 0 %X\nquit\n"
                           (if (zero? (:amode31 p)) 24 31) start (+ 8 (:problem p)) (:cc p) end (max 1 (dec n)))))
        (let [args (concat [command "-d"] (when modules ["-p" modules]) ["-f" "cpu.cnf"])
              proc (-> (ProcessBuilder. ^java.util.List (vec args)) (.directory dir)
                       (.redirectErrorStream true) (.redirectOutput log) (.start))]
          (.close (.getOutputStream proc))
          (try
            (dotimes [_ 100]
              (when (and (.isAlive proc) (not (and (.exists out) (= (.length out) (max 2 n)))))
                (Thread/sleep 50)))
            (finally (when (.isAlive proc) (.destroyForcibly proc)) (.waitFor proc)))
          (let [txt (hio/read-text log)
                after (second (str/split txt #"Resuming SCRIPT file processing" 2))
                [_ hi lo] (re-find #"PSW=([0-9A-Fa-f]{8}) ([0-9A-Fa-f]{8})" (or after ""))
                regs (mapv #(unchecked-int (hex (second %))) (take 16 (re-seq #"GR\d\d=([0-9A-Fa-f]{8})" (or after ""))))]
            (when-not (and lo (= end (bit-and 0x7fffffff (hex lo))) (= 16 (count regs))
                           (= (.length out) (max 2 n)) (not (re-find #"(?i)program interrupt|invalid format|invalid operand" (first (str/split txt #"savecore output")))))
              (throw (ex-info "Hercules step failed or facility unavailable" {:ir ir :log (subs txt (max 0 (- (count txt) 2400)))})))
            (-> cpu (assoc :gpr regs :memory (mapv #(bit-and 255 %) (take n (hio/call! (fn [] (Files/readAllBytes (.toPath out)))))))
                (psw/set-cc! (bit-and 3 (bit-shift-right (hex hi) 12))))))
        (finally (doseq [f (.listFiles dir)] (.delete f)) (.delete dir))))))


(defn ^{:static true :edit "2026-12-20"} run-image
  "Run a complete memory image on a fresh CPU up to a byte-address breakpoint."
  [cpu start end]
  (when-not (and (every? #(and (integer? %) (even? %) (<= 0 % (count (:memory cpu)))) [start end])
                 (not= start end))
    (throw (ex-info "Invalid image entry or breakpoint" {})))
  (transfer cpu nil [start end]))


(defn ^{:static true :edit "2026-12-20"} hercules
  "Führt den vorbereiteten Maschinenzustand über Hercules aus."
  [cpu ir] (transfer cpu ir nil))


(defn ^{:static true :edit "2026-12-20"} step
  "Delegiert die Instruktion an den konfigurierten Maschinenadapter und meldet fehlende Unterstützung als Unterbrechung."
  [cpu ir]
  (if-let [handler (or (:machine-handler cpu) (when (:hercules cpu) hercules))]
    (or (handler cpu ir) (throw (ex-info "Machine returned no state" {:ir ir})))
    (throw (ex-info "Instruction requires :machine-handler or :hercules" {:ir ir :interrupt :operation}))))
