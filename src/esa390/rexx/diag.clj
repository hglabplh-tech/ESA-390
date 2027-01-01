;; diag.clj — CMS REXX/VM diagnostic functions. Fields and boundaries see DIAG.md.
(ns esa390.rexx.diag
  (:require [clojure.string :as s] [esa390.rexx.parse :refer [check]] [esa390.commands :as cmd])
  (:import [java.time ZonedDateTime] [java.time.format DateTimeFormatter]))


(defn- ^{:static true :edit "2026-12-20"} binary
  "Transfers binary fields through the active EBCDIC character space of the REXX runtime without loss."
  [n width]
  (String. (byte-array (for [i (reverse (range width))]
                         (unchecked-byte (unsigned-bit-shift-right (long n) (* 8 i))))) (esa390.CodePage/name)))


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
              _ (check (and (= verb (s/upper-case verb)) (cmd/cp-line? cmd)
                          (not (cmd/password-request cmd)))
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
  (let [now (ZonedDateTime/now (esa390.GuestClock/clock))
        fmt #(.format now (DateTimeFormatter/ofPattern % java.util.Locale/ROOT))]
    (str (fmt "MM/dd/yyHH:mm:ss") (binary ticks 8) (binary ticks 8)
         (when extended? (str (fmt "MM/dd/yyyy") (binary 0 6) (fmt "yyyy-MM-dd")
                              (binary 1 1) (binary 0 5))))))


(defn- ^{:static true :edit "2026-12-22"} number!
  "Parse a bounded decimal operand, rejecting signs and overflow."
  [v lo hi]
  (let [n (when (re-matches #"[0-9]{1,10}" (or v "")) (parse-long v))]
    (check (and n (<= lo n hi)) "Invalid DIAG numeric operand") n))


(defn- ^{:static true :edit "2026-12-22"} spool-reply
  "Return the common DIAG 14/BC eight-character header plus optional data."
  [cc id data]
  [0 cc (str cc " " (binary (or id 0) 4) "  " data)])


(defn- ^{:static true :edit "2026-12-22"} spool-block
  "Build a documented local spool descriptor; never return host paths or another user's records."
  [file width]
  (let [data (str (binary (:id file) 4) (binary (:records file) 4)
                  (binary (:copies file) 2) (if (:held? file) "H" " ")
                  (format "%-8s%-8s%-1s%-8s" (:owner file) (:from file) (:class file) (s/upper-case (name (:queue file)))))]
    (format (str "%-" width "." width "s") data)))


(defn- ^{:static true :edit "2026-12-22"} reader
  "Implement reader selection, buffer navigation, copy counts and descriptor enumeration."
  [{:keys [me spool copies!]} [op addr number extra :as args]]
  (let [{:keys [uid diag-reader diag-descriptors]} me
        owned (into (sorted-map) (filter (fn [[_ f]] (and (= uid (:owner f)) (= :reader (:queue f)))) spool))
        eligible (into (sorted-map) (remove (comp :held? val) owned))
        descriptors? (#{"RSFD" "RSFDNPR"} op)
        special? (#{"RNPRSFB" "RNPUSFB"} op)
        select? (#{"SF" "SFPRNSB"} op)
        width (fn [n] (* 8 (min 63 (number! (or n "13") 1 999999))))]
    (if descriptors?
      (let [_ (check (and (<= 2 (count args) 4) (or (nil? extra) (= extra "3800"))) "Invalid descriptor operands")
            start (number! addr 0 (if (= op "RSFDNPR") 1 4294967295))
            n (width number)
            _ (when (and (= op "RSFDNPR") (= start 1)) (reset! diag-descriptors #{}))
            f (if (= op "RSFD") (some (fn [[id f]] (when (> id start) f)) owned)
                   (some (fn [[id f]] (when-not (@diag-descriptors id) f)) owned))]
        (if-not f (spool-reply 1 0 "")
          (do (when (= op "RSFDNPR") (swap! diag-descriptors conj (:id f)))
              (spool-reply 0 (:id f) (str (spool-block f n)
                                           (when (or number extra) (apply str (repeat 40 (binary 0 1))))
                                           (apply str (repeat 12 " ")) (apply str (repeat 136 " ")))))))
      (let [_ (check (and (or select? special? (#{"RNSB" "RPF" "RSF" "BS" "RLSFB"} op))
                          (re-matches #"(?i)0*C" (or addr ""))
                          (if special? (<= 2 (count args) 3)
                            (= (count args) (if (or select? (= op "RPF")) 3 2)))) "Invalid DIAG 14 operands")
            [old offset] @diag-reader
            id (if select? (number! number 1 4294967295) (or old (ffirst eligible)))
            file (eligible id)]
        (cond
          (and (= op "RLSFB") (not (eligible old))) (spool-reply 2 0 "")
          (nil? file) (spool-reply 3 0 "")
          (= op "SF") (do (reset! diag-reader [id 0]) (spool-reply 0 id ""))
          (= op "RPF") (do (copies! id (min 255 (number! number 1 4294967295)))
                            (reset! diag-reader [id offset]) (spool-reply 0 id ""))
          special? (let [n (width number)
                         record (quot offset 80)
                         row (get (:lines file) record)]
                     (if (nil? row) (spool-reply 1 id "")
                       (do (reset! diag-reader [id (+ (* record 80) 80)])
                           (spool-reply 0 id (format (str "%-" n "." n "s") row)))))
          :else (let [data (apply str (map #(format "%-80.80s" %) (:lines file)))
                      start (cond (or select? (= op "RSF")) 0
                                  (= op "BS") (max 0 (- offset 8192))
                                  (= op "RLSFB") (* 4096 (quot (max 0 (dec (count data))) 4096))
                                  :else offset)]
                  (if (>= start (count data)) (spool-reply 1 id "")
                    (do (reset! diag-reader [id (+ start 4096)])
                        (spool-reply 0 id (format "%-4096.4096s" (subs data start)))))))))))


(defn- ^{:static true :edit "2026-12-22"} spool-characteristics
  "Query the first eligible owned file on a virtual spool device, selecting the reader if appropriate."
  [{:keys [me spool]} [mode addr :as args]]
  (check (and (= 2 (count args)) (#{"CHAR" "BIN"} mode)
              (re-matches #"(?i)0*[CDE]" (or addr ""))) "DIAG BC CHAR|BIN 00C|00D|00E")
  (let [q (case (s/upper-case (subs addr (dec (count addr)))) "C" :reader "D" :punch "E" :printer)
        selected (when (= q :reader) (first @(:diag-reader me)))
        eligible (fn [f] (and (= (:uid me) (:owner f)) (= q (:queue f)) (not (:held? f))))
        f (or (when-let [f (get spool selected)] (when (eligible f) f))
              (first (sort-by :id (filter eligible (vals spool)))))]
    (if-not f (spool-reply 2 0 "")
      (do (when (= q :reader)
            (when (not= selected (:id f)) (reset! (:diag-reader me) [(:id f) 0])))
          (spool-reply 0 (:id f)
                       (if (= mode "BIN") (spool-block f 104)
                         (format "%-104.104s" (format "%s %s %s %s %d %d %d" (name q) (:owner f) (:from f)
                                                    (:class f) (:id f) (:records f) (:copies f)))))))))


(defn- ^{:static true :edit "2026-12-22"} segment
  "Marshal DIAG 64 register results and the extended local query area."
  [segment! [op name sub :as args]]
  (check (and (#{"F" "L" "O" "P" "S" "X"} op) (re-matches #"[A-Z0-9@$#]{1,8}" (or name ""))
              (if (= op "X") (and (= 3 (count args)) (#{"FINDSPACE" "FINDSKEL" "FINDSEGA"} sub))
                (= 2 (count args)))) "Invalid DIAG 64 operands")
  (let [[cc start end] (segment! op name sub)
        head (str (binary start 4) (binary end 4) (binary cc 1))]
    [0 cc (if (= op "X")
            (str head (binary 0 7) (format "%-8s%-10s" name sub) (apply str (repeat 1030 (binary 0 1))))
            head)]))


(defn- ^{:static true :edit "2026-12-22"} esm
  "Report the actual absence of an external security manager; local CP authorization remains enforced."
  []
  (let [desc "Local ESA390 CP authorization; no external security manager"]
    (str (format "%-8s%-4s" "" "") (binary 0 1) (format "%-8s" "ESA390")
         (binary (count desc) 1) (format "%-255s" desc))))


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
  [{:keys [me cp spool emsg language disks segment! save-language!] :as ctx} f [raw & args]]
  (if (= "CODES" (s/upper-case (or raw "")))
    (do (check (empty? args) "DIAG CODES has no operands")
        (str (when (= f "DIAGRC") (format "%9d %d     " 0 0))
             "00 08 0C 14 24 5C 60 64 8C A0 BC C8 CC F8 210 218 270"))
    (let [[_ digits] (re-matches #"(?i)0*([0-9a-f]{1,3})" (or raw ""))
        _ (check digits "Incorrect DIAG code")
        code (Integer/parseInt digits 16)
        [a b] args
        n (count args)
        _ (when (#{0 12 96 140 160 536 624} code) (check (zero? n) "Unexpected DIAG operands"))
        [rc cc data]
        (case code
          0 [0 0 (str "VM/ESA  " (binary 0 8) (format "%-8s" (:uid me)) (binary 0 8)
                      (binary 0 4) (binary 0 4))]
          8 (console cp args)
          (12 624) [0 0 (timer (= 624 code) (get-in me [:cpu :steps] 0))]
          20 (reader ctx args)
          (36 528) (do (check (= n 1) "Expected one device") (device code me disks a))
          92 (let [k (Long/parseLong (or b "10"))]
               (check (and (<= 1 n 2) (<= 0 k (count a))) "Bad EMSG header")
               [0 0 (case @emsg "OFF" "" "CODE" (subs a 0 k) "TEXT" (subs a k) a)])
          96 [0 0 (binary (count (get-in me [:cpu :memory])) 4)]
          100 (segment segment! args)
          140 [0 0 (str (binary 192 1) (binary 1 1) (binary 80 2) (binary 24 2))]
          160 [0 0 (esm)]
          188 (spool-characteristics ctx args)
          204 (do (check (and (= n 2) (re-matches #"[A-Z0-9]{5}" (or a ""))
                             (re-matches #"(?i)[0-9a-f]{1,8}" (or b ""))) "DIAG CC language page-address")
                  (save-language! a (Long/parseLong b 16)) [0 0 ""])
          200 (do (check (and (= n 1) (re-matches #"[A-Z0-9]{5}" (or a ""))) "Bad language ID")
                  [0 0 (reset! language a)])
          248 (do (check (and (= n 1) (re-matches #"[0-9]{4}" (or a ""))) "Expected four-digit spool ID")
                  (let [id (Long/parseLong a) file (get spool id)]
                    (if (= (:uid me) (:owner file))
                      [0 1 (str (binary 0 2) (binary id 2) "ESA390  " (format "%-8s" (:from file)))]
                      [8 3 ""])))
          536 [0 0 (binary (get-in me [:cpu :cpu-serial] 0) 8)]
          (throw (ex-info "DMSREX475E Incorrect call to routine" {:code raw :rc 20040})))]
    (str (when (= f "DIAGRC") (format "%9d %d     " rc cc)) data))))
