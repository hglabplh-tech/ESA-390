;; diag.clj — CMS REXX/VM diagnostic functions. Fields and boundaries see DIAG.md.
(ns esa390.rexx.diag
  (:require [clojure.string :as s] [esa390.rexx.parse :refer [check]])
  (:import [java.time ZonedDateTime] [java.time.format DateTimeFormatter]))


(defn- ^{:static true :edit "2026-12-20"} binary
  "Transfers binary fields through the Cp037 character space of the REXX runtime without loss."
  [n width]
  (String. (byte-array (for [i (reverse (range width))]
                         (unchecked-byte (unsigned-bit-shift-right (long n) (* 8 i))))) "Cp037"))


(defn- ^{:static true :edit "2026-12-20"} render
  "Formats multi-line responses with the EBCDIC X'15' line separator."
  [x]
  (cond (or (nil? x) (= x :ok)) ""
        (keyword? x) (s/upper-case (name x))
        (sequential? x) (s/join (binary 21 1) (map render x))
        (map? x) (cond (:error x) (:error x)
                       (contains? x :result) (render (:result x))
                       (contains? x :rc) (render (not-empty (dissoc x :rc)))
                       :else (pr-str x))
        :else (str x)))


(defn- ^{:static true :edit "2026-12-20"} console
  "Exactly executes one CP command under the calling identity, and a zero buffer prevents any call."
  [cp [cmd size :as args]]
  (check (and (<= 1 (count args) 2) (seq cmd) (<= (count cmd) 240)
              (not (re-find #"[\r\n\x00]" cmd)) (or (nil? size) (re-matches #"[0-9]+" size)))
         "Incorrect call to DIAG 08")
  (let [n (Long/parseLong (or size "4096"))]
    (if (zero? n) [0 0 ""]
      (try
        (let [[verb tail] (s/split (s/trim cmd) #"\s+" 2)
              _ (check (#{"QUERY" "Q" "MSG" "SMSG" "SET" "Z" "SPOOL" "HOLD" "FREE" "PURGE"
                          "DRAIN" "START" "FORCE" "DEFINE" "LINK" "DETACH" "LOGOFF" "TRANSFER"} verb)
                       "Unknown CP command")
              command (if (= verb "Q") (str "QUERY " tail) cmd)
              _ (when (#{"Q" "QUERY"} verb)
                  (check (and tail (= tail (s/upper-case tail))) "Unknown QUERY operand"))
              result (cp command)
              data (render result)]
          [(get result :rc 0) (if (> (count data) n) 1 0) (subs data 0 (min n (count data)))])
        (catch Exception e
          (let [msg (str (.getMessage e))]
            (if (s/starts-with? msg "Unknown") [1 0 ""]
              [8 (if (> (count msg) n) 1 0) (subs msg 0 (min n (count msg)))])))))))


(defn- ^{:static true :edit "2026-12-20"} timer
  "Forms the two time formats with the local counters of the virtual machine."
  [extended? ticks]
  (let [now (ZonedDateTime/now)
        fmt #(.format now (DateTimeFormatter/ofPattern % java.util.Locale/ROOT))]
    (str (fmt "MM/dd/yyHH:mm:ss") (binary ticks 8) (binary ticks 8)
         (when extended? (str (fmt "MM/dd/yyyy") (binary 0 6) (fmt "yyyy-MM-dd")
                              (binary 1 1) (binary 0 5))))))


(defn- ^{:static true :edit "2026-12-20"} reader
  "Selects your own free reader files and reads 4096 characters each without deleting the original."
  [{:keys [uid diag-reader]} spool [op addr number :as args]]
  (let [select? (#{"SF" "SFPRNSB"} op)
        _ (check (and (#{"SF" "SFPRNSB" "RNSB" "RSF" "BS"} op)
                      (re-matches #"(?i)0*C" (or addr ""))
                      (= (count args) (if select? 3 2))
                      (or (not select?) (re-matches #"[0-9]{1,4}" (or number "")))) "Invalid DIAG 14 operands")
        eligible (into (sorted-map) (filter (fn [[_ f]] (and (= uid (:owner f)) (= :reader (:queue f))
                                                             (not (:held? f)))) spool))
        reply (fn [cc id data] [0 cc (str cc " " (binary (or id 0) 4) "  " data)])]
    (locking diag-reader
      (let [[old offset] @diag-reader
            id (if select? (Long/parseLong number) (or old (ffirst eligible)))
            file (when id (eligible id))
            start (cond (or select? (= op "RSF")) 0 (= op "BS") (max 0 (- offset 8192)) :else offset)]
        (cond
          (nil? file) (reply 3 0 "")
          (= op "SF") (do (reset! diag-reader [id 0]) (reply 0 id ""))
          :else (let [data (apply str (map #(format "%-80.80s" %) (:lines file)))]
                  (if (>= start (count data)) (reply 1 id "")
                    (do (reset! diag-reader [id (+ start 4096)])
                        (reply 0 id (format "%-4096.4096s" (subs data start)))))))))))


(defn- ^{:static true :edit "2026-12-20"} device
  "Returns a local virtual device profile without physical assignment."
  [code me disks addr]
  (check (or (and (= code 36) (= addr "-1")) (re-matches #"(?i)[a-f0-9]{1,4}" (or addr "")))
         "Invalid device address")
  (let [a (if (= addr "-1") 9 (Integer/parseInt addr 16))
        kind (cond (contains? disks (format "%03X" a)) 0x04
                   (and (= a 0x181) (:tape me)) 0x08
                   (= 9 a) 0x40
                   (#{12 13 14} a) 0x10)
        cc (if kind 2 3)]
    [0 cc (str (binary (or kind 0) 1) (binary 0 3) (binary 0 4)
               (binary (if (or (= code 528) (= addr "-1")) a 0) 4) (binary cc 1))]))


(defn ^{:static true :edit "2026-12-20"} invoke
  "Validates the hexadecimal function code and adds the 16-digit prefix for DIAGRC."
  [{:keys [me cp spool emsg language disks]} f [raw & args]]
  (let [[_ digits] (re-matches #"(?i)0*([0-9a-f]{1,3})" (or raw ""))
        _ (check digits "Incorrect DIAG code")
        code (Integer/parseInt digits 16)
        [a b] args
        n (count args)
        _ (when (#{0 12 96 140 536 624} code) (check (zero? n) "Unexpected DIAG operands"))
        [rc cc data]
        (case code
          0 [0 0 (str "VM/ESA  " (binary 0 8) (format "%-8s" (:uid me)) (binary 0 8)
                      (binary 0 4) (binary 0 4))]
          8 (console cp args)
          (12 624) [0 0 (timer (= 624 code) (get-in me [:cpu :steps] 0))]
          20 (reader me spool args)
          (36 528) (do (check (= n 1) "Expected one device") (device code me disks a))
          92 (let [k (Long/parseLong (or b "10"))]
               (check (and (<= 1 n 2) (<= 0 k (count a))) "Bad EMSG header")
               [0 0 (case @emsg "OFF" "" "CODE" (subs a 0 k) "TEXT" (subs a k) a)])
          96 [0 0 (binary (count (get-in me [:cpu :memory])) 4)]
          140 [0 0 (str (binary 192 1) (binary 1 1) (binary 80 2) (binary 24 2))]
          200 (do (check (and (= n 1) (re-matches #"[A-Z0-9]{5}" (or a ""))) "Bad language ID")
                  [0 0 (reset! language a)])
          248 (do (check (and (= n 1) (re-matches #"[0-9]{4}" (or a ""))) "Expected four-digit spool ID")
                  (let [id (Long/parseLong a) file (get spool id)]
                    (if (= (:uid me) (:owner file))
                      [0 1 (str (binary 0 2) (binary id 2) "ESA390  " (format "%-8s" (:from file)))]
                      [8 3 ""])))
          536 [0 0 (binary (get-in me [:cpu :cpu-serial] 0) 8)]
          (throw (ex-info "DMSREX475E Incorrect call to routine" {:code raw :rc 20040})))]
    (str (when (= f "DIAGRC") (format "%9d %d     " rc cc)) data)))
