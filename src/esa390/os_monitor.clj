;; Per-job OS monitor for the teaching assembler. See OS-829.md.
(ns esa390.os-monitor
  (:require [clojure.string :as s] [esa390.cc :as cc] [esa390.cdevices :as cd]
            [esa390.directives :refer [check]]))


(defn- ^{:static true :edit "2026-12-29"} number-at
  "Read an unsigned big-endian field within the guest."
  [c a n] (cc/number-of (cc/read-b c a n)))


(defn- ^{:static true :edit "2026-12-29"} text-at
  "Decode an EBCDIC DD or module name."
  [c a] (s/trim (String. (byte-array (map unchecked-byte (cc/read-b c a 8))) (esa390.CodePage/name))))


(defn- ^{:static true :edit "2026-12-29"} branch
  "Validate a guest transfer against the loaded instruction boundaries."
  [c a]
  (let [i (get (:address-index c) a)]
    (check (some? i) "Invalid OS transfer address" a)
    (assoc c :next-pc i)))


(defn- ^{:static true :edit "2026-12-29"} flush-buffer
  "Commit a pending locate-mode PUT before another operation or CLOSE."
  [c d]
  (if-let [[a n] (get-in c [:os-pending d])]
    (let [dd (text-at c (+ d 40)) data (cc/read-b c a n)]
      (swap! (:os-dd c) update dd (fnil conj []) data)
      (update c :os-pending dissoc d))
    c))


(defn- ^{:static true :edit "2026-12-29"} pool
  "Allocate a locate-mode buffer from the same heap used for GETMAIN."
  [c d n]
  (if-let [a (get-in c [:os-pool d])]
    (do (check (<= n (get-in c [:os-size d])) "Buffer too small" n) (cc/put-r c 1 a))
    (let [state (cd/storage-service (cc/put-r c 0 n) [nil nil nil 4])]
      (check (zero? (cc/reg state 15)) "No buffer space" n)
      (-> state (assoc-in [:os-pool d] (cc/reg state 1)) (assoc-in [:os-size d] n)))))


(defn- ^{:static true :edit "2026-12-29"} transfer
  "Move a record or return a locate-mode buffer. BSAM completion is synchronous."
  [c op d area size]
  (let [c (flush-buffer c d) dd (text-at c (+ d 40)) mode (get-in c [:os-open d])
        read? (#{"GET" "READ"} op) pos (get-in c [:os-pos d] 0)
        n (or size (number-at c (+ d (if (#{"READ" "WRITE"} op) 62 82)) 2))
        records (get @(:os-dd c) dd [])]
    (check (and mode (<= 1 n 65535)) "Closed DCB or invalid length" d)
    (check (if read? (not= mode "OUTPUT") (not= mode "INPUT")) "Incorrect open mode" mode)
    (if read?
      (if-let [r (get records pos)]
        (let [c (if area c (pool c d n)) a (or area (cc/reg c 1))]
          (-> c (cc/write-b a (if (= op "READ") (vec (take n r)) (vec (take n (concat r (repeat 64))))))
              (assoc-in [:os-pos d] (inc pos))))
        (let [eod (number-at c d 4)]
          (if (pos? eod) (branch c eod) (cc/put-r c 15 4))))
      (if area
        (let [data (cc/read-b c area n)]
          (check (<= pos (count records)) "Invalid output position" pos)
          (swap! (:os-dd c) assoc dd (assoc records pos data))
          (assoc-in c [:os-pos d] (inc pos)))
        (let [c (pool c d n)] (assoc-in c [:os-pending d] [(cc/reg c 1) n]))))))


(defn- ^{:static true :edit "2026-12-29"} interrupt
  "Route a recognized arithmetic or program interruption through the installed exit once."
  [c error]
  (let [code (cond (instance? ArithmeticException error) 9
                   (= :program (:interrupt (ex-data error))) 6)
        target (:os-trap c)]
    (when-not (and code (pos? (or target 0))) (throw error))
    (let [state (cd/storage-service (cc/put-r c 0 72) [nil nil nil 4])
          p (cc/reg state 1)]
      (check (zero? (cc/reg state 15)) "PIE storage exhausted" code)
      (-> state (assoc :gpr (:gpr c) :os-trap 0)
          (cc/write-b p (vec (mapcat cc/octets (concat [(nth (:locations c) (:pc c)) code] (:gpr c)))))
          (cc/put-r 1 p) (cc/put-r 15 target) (branch target)))))


(defn- ^{:static true :edit "2026-12-29"} call
  "Interpret one bounded inline request. Symbol addresses come from relocated A constants."
  [cpu _]
  (let [pc (nth (:locations cpu) (:pc cpu)) len (number-at cpu (+ pc 2) 2)
        _ (check (<= 1 len 4095) "Invalid OS request" len)
        data (String. (byte-array (map unchecked-byte (cc/read-b cpu (+ pc 4) len))) "UTF-8")
        [op & args] (s/split data #"\|" -1)
        end (+ pc 4 len (mod (- len) 4))
        base (+ end (mod (- end) 4))
        addr (fn [x] (cond (s/blank? x) nil
                           (re-matches #"#\d+" x) (number-at cpu (+ base (* 4 (parse-long (subs x 1)))) 4)
                           (re-matches #"\(R?\d+\)" x) (cc/reg cpu (parse-long (re-find #"\d+" x)))
                           :else (parse-long x)))
        refs (count (filter #(re-matches #"#\d+" %) (when-not (= op "WTO") args)))
        next (if (zero? refs) end (+ base (* 4 refs)))
        [x y z w] args
        c (cond-> (cc/put-r cpu 15 0) (:next-pc cpu) (assoc :next-pc next))]
    (when-let [f (:trace-os c)] (f pc data (:gpr cpu)))
    (case op
      "WTO" (do ((:wto c) (subs data 4)) c)
      "TIME" (let [now (java.time.LocalDateTime/now (esa390.GuestClock/clock))
                   fmt #(Long/parseLong (.format now (java.time.format.DateTimeFormatter/ofPattern %)) 16)]
               (-> c (cc/put-r 0 (if (= "DEC" x) (fmt "HHmmssSS") (quot (.toNanoOfDay (.toLocalTime now)) 10000000)))
                   (cc/put-r 1 (bit-or 15 (bit-shift-left (fmt "yyDDD") 4)))))
      "SPIE" (let [list? (= x "LIST") p (if list? (addr y) base)
                   a (if (zero? p) 0 (number-at c p 4))]
               (-> c (cc/put-r 1 (:os-pica c 0)) (assoc :os-trap a :os-pica p)))
      ("LOAD" "DELETE" "LINK" "XCTL")
      (let [name (if (= x "EP") y (text-at c (addr y)))
            a (get (:os-entries c) name)]
        (case op
          "DELETE" (if (contains? (:os-loaded c) name) (update c :os-loaded disj name) (cc/put-r c 15 8))
          "LOAD" (if a (-> c (cc/put-r 0 a) (update :os-loaded (fnil conj #{}) name)) (cc/put-r c 15 4))
          (do (check a "Phase unavailable" name)
              (cond-> (-> c (branch a) (cc/put-r 15 a))
                (= op "LINK") (cc/put-r 14 (if (:next-pc cpu) next (nth (:locations c) (inc (:pc c)))))))))
      ("OPEN" "CLOSE" "TCLOSE")
      (reduce (fn [state [p m]]
                (let [d (addr p) dd (text-at state (+ d 40)) mode (if (s/blank? m) "INPUT" m)]
                  (cond (= op "TCLOSE") (cond-> (flush-buffer state d) (= m "REREAD") (assoc-in [:os-pos d] 0))
                    (= op "OPEN")
                    (do (check (#{"INPUT" "OUTPUT" "OUTIN" "INOUT"} mode) "Invalid open mode" mode)
                        (when (#{"OUTPUT" "OUTIN"} mode) (swap! (:os-dd c) assoc dd []))
                        (-> state (assoc-in [:os-open d] mode) (assoc-in [:os-pos d] 0)
                            (cc/write-b (+ d 48) [16])))
                    :else (-> state (flush-buffer d) (update :os-open dissoc d)
                        (cc/write-b (+ d 48) [0]))))) c (partition-all 2 args))
      ("GET" "PUT") (transfer c op (addr x) (addr y) nil)
      ("READ" "WRITE") (let [state (transfer c op (addr y) (addr z) (addr w))]
                         (cc/write-b state (addr x) (cc/octets (+ 0x40000000 (cc/reg state 15)))))
      "CHECK" (let [status (number-at c (addr x) 4)]
                (cc/put-r c 15 (if (bit-test status 30) (bit-and status 255) 8)))
      "NOTE" (cc/put-r c 1 (get-in c [:os-pos (addr x)] 0))
      "POINT" (assoc-in c [:os-pos (addr x)] (number-at c (addr y) 4))
      "FREEPOOL" (if-let [a (get-in c [:os-pool (addr x)])]
                   (-> (flush-buffer c (addr x)) (cc/put-r 1 a) (cd/storage-service [nil nil nil 5])
                       (update :os-pool dissoc (addr x))) c)
      (throw (ex-info "Unknown OS request" {:op op})))))


(defn ^{:static true :edit "2026-12-29"} install
  "Bind the private monitor to this job and its explicit DD and entry maps."
  [c output dd entries]
  (-> c (assoc :os-interrupt interrupt :wto output :os-dd (or dd (atom {})) :os-entries entries)
      (assoc-in [:svc-table 238] call)))
