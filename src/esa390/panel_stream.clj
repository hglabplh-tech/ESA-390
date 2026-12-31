;; panel_stream.clj — Panel source text and binary screen data.
;; MAINTENANCE.md
(ns esa390.panel-stream
  "CMS PANEL compiler and reversible STREAM format for 3278-2."
  (:require [esa390.attributes3270 :as xa] [esa390.subsystem3270 :as t] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} decode-text
  "Decodes the characters of the panel stream."
  [bs] (String. (byte-array (map unchecked-byte bs)) (t/encoding)))


(defn ^{:static true :edit "2026-12-20"} printable
  "Check the displayability of the signs."
  [v]
  (let [bs (t/ebcdic v)]
    (check (and (= v (decode-text bs)) (every? #(>= % 64) bs)) (str "Invalid text for " (t/encoding))) v))


(defn ^{:static true :edit "2026-12-20"} field
  "Processes the definition of a screen field."
  [cmd arg]
  (let [named (#{"FIELD" "OUTPUT"} cmd)
        [id spec] (if named (s/split arg #"\s+" 2) [nil arg])
        [row col tail] (rest (re-matches #"(\d+)\s+(\d+)\s(.*)" spec))
        [width opts value] (if named (rest (re-matches #"(\d+)(?:\s+(\S+)(?:\s(.*))?)?" (or tail ""))) [(str (count tail)) "-" tail])
        [opts value] (loop [o opts v value]
                       (if-let [[_ flag rest] (and named v (re-matches #"(?i)([A-Z]+\([A-Z0-9-]+\))(?:\s(.*))?" v))]
                         (recur (str o "," flag) rest) [o v]))
        flags (set (s/split (s/upper-case (or opts "-")) #","))
        f {:row (parse-long row) :col (parse-long col) :width (parse-long width)
            :text (printable (or value "")) :input (and (= cmd "FIELD") (not (some flags ["PROTECTED" "SKIP" "TYPE(OUTPUT)"])))
           :xa (xa/parse flags) :mdt (flags "MDT") :skip (flags "SKIP") :selectable (flags "SELECTABLE") :id (some-> id s/upper-case)
           :bright (or (= cmd "TITLE") (flags "BRIGHT") (flags "INTENS(HIGH)"))
           :numeric (flags "NUMERIC") :hidden (or (flags "HIDDEN") (flags "INTENS(NON)")) :cursor (flags "CURSOR")}]
    (check (and (#{"FIELD" "OUTPUT" "TEXT" "TITLE"} cmd)
                (or (not named) (re-matches #"[A-Z][A-Z0-9_]{0,30}" (:id f)))
                (<= (count (filter flags ["INTENS(LOW)" "INTENS(HIGH)" "INTENS(NON)"])) 1)
                (not (and (:selectable f) (or (:bright f) (:hidden f))))
                (or (:input f) (not (some flags ["UNPROT" "TYPE(INPUT)"])) )
                (or named (empty? (:xa f)))
                (or (:input f) (not (or (:numeric f) (:cursor f) (get (:xa f) 193))))
                (not (and (:hidden f) (or (:bright f) (seq (:text f)))))
                (or (not (:numeric f)) (re-matches #"[0-9]*" (:text f)))
                (every? integer? [(:row f) (:col f) (:width f)])
                (<= 1 (:width f) 80)) "Invalid field, flags or text")
    f))


(defn ^{:static true :edit "2026-12-20"} build
  "Creates the panel model."
  [fields]
  (let [ids (keep :id fields)]
    (check (= (count ids) (count (set ids))) "Duplicate field name")
    (t/build-panel fields)))


(defn ^{:static true :edit "2026-12-20"} bind-key
  "Assigns a command to the function key."
  [bindings arg]
  (let [[k action] (s/split arg #"\s+" 2) key (s/upper-case k)]
    (check (and (contains? t/aids (keyword (s/lower-case key))) (not (s/blank? action))
                (<= (count action) 255)) "Invalid AID or command")
    (assoc bindings key (printable action))))


(defn ^{:static true :edit "2026-12-20"} define-style
  "Puts a named, reusable attribute bundle in the local panel definition."
  [styles spec]
  (let [[k opts] (s/split (s/upper-case spec) #"\s+" 2)]
    (check (and opts (re-matches #"[A-Z][A-Z0-9_]*" k)) "Expected attribute name and options")
    (assoc styles k (s/replace opts #"\s+" ","))))


(defn ^{:static true :edit "2026-12-20"} styled
  "Solves a named attribute exclusively in the option field."
  [styles op arg]
  (let [[_ head key tail] (and (#{"FIELD" "OUTPUT"} op)
                               (re-matches #"(?i)(\S+\s+\d+\s+\d+\s+\d+\s+)ATTR\(([A-Z0-9_]+)\)(.*)" arg))]
    (field op (if key (str head (check (styles (s/upper-case key)) "Undefined attribute") tail) arg))))


(def clock-field
  "Reserve columns 59 through 79 including both field attributes."
  (field "OUTPUT" "HOSTCLOCK 1 60 19 COLOR(GREEN),HILITE(REVERSE) YYYY-MM-DD HH:MM:SS"))

(defn clock-option
  "Normalize the panel option and the original CLOCK command."
  [op arg]
  (let [option (s/upper-case (s/trim (or arg "")))]
    (if (#{"OPT" ")OPT"} op)
      (case option ("ACTDATE" "ACTDATE(ON)") "ON" ("NOACTDATE" "ACTDATE(OFF)") "OFF"
            (throw (ex-info "Expected OPT ACTDATE or OPT NOACTDATE" {})))
      (case option ("" "ON") "ON" "OFF" "OFF"
            (throw (ex-info "Expected ON or OFF" {}))))))

(defn ^{:static true :edit "2026-12-20"} parse-source
  "Read the textual PANEL definition."
  [text]
  (let [result (reduce
                (fn [m [i raw]]
                  (let [line (s/triml raw) [cmd arg] (s/split line #"\s+" 2) op (s/upper-case cmd)]
                    (try
                      (cond (or (empty? line) (s/starts-with? line "*")) m
                            (= op ")ATTR") (assoc m :definitions true)
                            (= op ")BODY") (assoc m :definitions false)
                            (= op ")END") m
                            (:definitions m) (update m :styles define-style line)
                            (= op "ATTR") (update m :styles define-style arg)
                            (#{"CLOCK" "ACTDATE" "OPT" ")OPT"} op)
                            (let [setting (clock-option op arg)]
                              (check (not (contains? m :clock)) "Specify ACTDATE or CLOCK only once")
                              (if (= setting "OFF") (assoc m :clock false)
                                (let [fs (conj (:fields m) clock-field)]
                                  (build fs) (assoc m :fields fs :clock true))))
                            (= op "KEY") (update m :bindings bind-key arg)
                            :else (let [fs (conj (:fields m) (styled (:styles m) op arg))]
                                    (build fs) (assoc m :fields fs)))
                      (catch Exception e (throw (ex-info (str "PANEL line " (inc i) " " (.getMessage e)) {} e))))))
                {:styles {} :fields [] :bindings (sorted-map)} (map-indexed vector (s/split-lines text)))]
    (check (seq (:fields result)) "Empty panel") (dissoc result :styles :definitions)))


(defn ^{:static true :edit "2026-12-20"} keys-text
  "Formats the key assignment as source text."
  [bindings] (for [[k v] (sort bindings)] (str "KEY " k " " v)))


(defn ^{:static true :edit "2026-12-20"} encode
  "Serializes fields and key assignments as STREAM."
  [{:keys [fields bindings]}]
  (check (seq fields) "Empty panel")
  (s/join "\n" (concat [(if (= "Cp037" (t/encoding)) "ESA3270 1" (str "ESA3270 2 " (t/encoding)))]
                       (for [bs (partition-all 32 (:stream (build fields)))]
                         (str "DATA " (apply str (map #(format "%02X" %) bs))))
                       (keep-indexed (fn [i f] (when (:id f) (str "ID " i " " (:id f)))) fields)
                       (keys-text bindings))))


(defn ^{:static true :edit "2026-12-20"} addr
  "Determines the screen address."
  [v i]
  (check (= 17 (v i)) "Expected SBA")
  (let [a (.indexOf t/codes (v (inc i))) b (.indexOf t/codes (v (+ i 2)))]
    (check (and (<= 0 a 29) (<= 0 b)) "Invalid address") (+ (* 64 a) b)))


(defn ^{:static true :edit "2026-12-20"} decode-bytes
  "Decomposes the stored byte sequence into panel data."
  [v ids]
  (check (and (<= 3 (count v) 16384) (= [245 195] (subvec v 0 2))) "Expected F5 C3")
  (loop [i 2 fields []]
    (if (= i (count v))
      (do (check (every? #(< % (count fields)) (keys ids)) "Unknown ID index")
          (check (= v (:stream (build fields))) "Noncanonical or unsupported stream")
          fields)
      (let [p (mod (inc (addr v i)) t/size)
            tag (v (+ i 3))
            _ (check (#{29 41} tag) "Expected SF/SFE")
            j (if (= tag 41) (+ i 5 (* 2 (v (+ i 4)))) (+ i 5))
            attrs (if (= tag 41) (into (sorted-map) (map vec (partition 2 (subvec v (+ i 5) j)))) {})
            a (.indexOf t/codes (if (= tag 41) (attrs 192) (v (+ i 4))))
            cursor (= 19 (v j)) start (if cursor (inc j) j)
            end (loop [j start] (if (>= (v j) 64) (recur (inc j)) j))
            w (mod (- (addr v end) p) t/size)
            input (not (bit-test a 5)) id (ids (count fields))
            f {:id (or id (when (or (seq attrs) (odd? a) (bit-test a 4) (= 4 (bit-and a 12)) input (not= w (- end start))) (str "F" (inc (count fields)))))
               :row (inc (quot p 80)) :col (inc (mod p 80)) :width w
               :xa (dissoc attrs 192) :mdt (odd? a) :selectable (= 4 (bit-and a 12))
               :skip (and (not input) (bit-test a 4)) :input input :numeric (and input (bit-test a 4)) :cursor cursor
               :bright (= 8 (bit-and a 12)) :hidden (= 12 (bit-and a 12))
               :text (decode-text (subvec v start end))}]
        (check (and (<= 1 w 80) (not (neg? a))) "Invalid field width or attribute")
        (recur (+ end 5) (conj fields f))))))


(defn ^{:static true :edit "2026-12-20"} source
  "Creates the readable PANEL source."
  [{:keys [fields bindings]}]
  (s/join "\n"
    (concat
      (for [{:keys [id input row col width text bright hidden numeric cursor xa mdt skip selectable]} fields
            :let [flags (s/join "," (concat (xa/options xa) (remove nil? [(when mdt "MDT") (when skip "SKIP") (when selectable "SELECTABLE") (when numeric "NUMERIC") (when bright "BRIGHT")
                                                  (when hidden "HIDDEN") (when cursor "CURSOR")])))] ]
        (cond
          (and (= id "HOSTCLOCK") (not input) (= [row col width text xa] ((juxt :row :col :width :text :xa) clock-field))
               (not (or bright hidden numeric cursor mdt skip selectable))) "OPT ACTDATE"
          id (str (if input "FIELD " "OUTPUT ") id " " row " " col " " width " "
               (or (not-empty flags) "-") (when (seq text) (str " " text)))
          :else (str (if bright "TITLE " "TEXT ") row " " col " " text)))
      (keys-text bindings))))


(defn ^{:static true :edit "2026-12-20"} decode
  "Reconstruct the model from the stream."
  [text]
  (try
    (let [lines (s/split-lines text)
          page (second (re-matches #"ESA3270 2 (Cp273|Cp1141|Cp1047)" (or (first lines) "")))
          raw? (and (nil? page) (not= "ESA3270 1" (first lines)))
          records (if raw? [(str "DATA " (s/replace text #"\s+" ""))] (next lines))
          {:keys [ids bindings bytes]}
          (reduce (fn [m line]
                    (let [[op a b] (s/split line #" " 3)]
                      (case op
                        "DATA" (do (check (and (nil? b) (re-matches #"(?:[a-fA-F0-9]{2})+" a)
                                               (<= (+ (count (:bytes m)) (/ (count a) 2)) 16384)) "Bad hex")
                                   (update m :bytes into (map #(Integer/parseInt % 16) (re-seq #".." a))))
                        "ID" (let [i (parse-long a)]
                               (check (and i (<= 0 i) (not (get-in m [:ids i]))
                                           (re-matches #"[A-Z][A-Z0-9_]{0,30}" b)) "Bad ID")
                               (assoc-in m [:ids i] b))
                        "KEY" (update m :bindings bind-key (str a " " b))
                        (throw (ex-info "Bad record" {})))))
                  {:bytes [] :bindings (sorted-map) :ids {}} records)
          stored (or page "Cp037")]
      (binding [t/*stream-page* stored]
        (let [panel {:fields (decode-bytes bytes ids) :bindings bindings}
          checked (parse-source (source panel))]
      (check (= bytes (:stream (build (:fields checked)))) "Cannot reconstruct fields")
      checked)))
    (catch Exception e (throw (ex-info (str "Invalid STREAM " (.getMessage e)) {} e)))))


(defn ^{:static true :edit "2026-12-20"} file-spec
  "Resolves the CMS file specification for conversion."
  [arg type]
  (let [[name a b c] (s/split (s/upper-case (s/trim arg)) #"\s+")
        [mode extra] (if (= a type) [b c] [a b])
        name (s/replace name (re-pattern (str "\\." type "$")) "")]
    (check (and (not extra) (re-matches #"[A-Z0-9@$#]{1,8}" name)
                (re-matches #"[A-Z]" (or mode "A"))) "Expected name [mode]")
    (str name " " type " " (or mode "A"))))


(defn ^{:static true :edit "2026-12-20"} convert!
  "Writes the requested counter form of PANEL or STREAM."
  [read-file write-file op arg]
  (let [[spec target] (s/split (s/upper-case arg) #"\s+AS\s+" 2)
        compile? (= op "COMPILE") in (if compile? "PANEL" "STREAM") out (if compile? "STREAM" "PANEL")
        src (file-spec spec in) dest (if target (file-spec target out) (s/replace src #" \w+ " (str " " out " ")))
        value (check (read-file src) (str "Missing " src))
        data (if compile? (encode (parse-source value)) (source (decode value)))]
    (when-not compile? (check (nil? (read-file dest)) "PANEL exists. Use AS newname [mode]"))
    (write-file dest data) dest))
