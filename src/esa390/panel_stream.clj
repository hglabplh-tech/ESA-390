;; panel_stream.clj — Panelquelltext und binäre Bildschirmdaten.
;; MAINTENANCE.md
(ns esa390.panel-stream
  "CMS PANEL compiler and reversible STREAM format for 3278-2."
  (:require [esa390.subsystem3270 :as t] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [v msg] (when-not v (throw (ex-info msg {}))) v)


(defn ^{:static true :edit "2026-12-20"} decode-text
  "Dekodiert die Zeichen des Panel-Streams."
  [bs] (String. (byte-array (map unchecked-byte bs)) "Cp037"))


(defn ^{:static true :edit "2026-12-20"} printable
  "Prüft die Darstellbarkeit der Zeichen."
  [v]
  (let [bs (t/ebcdic v)]
    (check (and (= v (decode-text bs)) (every? #(>= % 64) bs)) "Invalid CP037 text") v))


(defn ^{:static true :edit "2026-12-20"} field
  "Verarbeitet die Definition eines Bildschirmfeldes."
  [cmd arg]
  (let [named (#{"FIELD" "OUTPUT"} cmd)
        [id spec] (if named (s/split arg #"\s+" 2) [nil arg])
        [row col tail] (rest (re-matches #"(\d+)\s+(\d+)\s(.*)" spec))
        [width opts value] (if named (rest (re-matches #"(\d+)(?:\s+(\S+)(?:\s(.*))?)?" (or tail ""))) [(str (count tail)) "-" tail])
        flags (set (s/split (s/upper-case (or opts "-")) #","))
        f {:row (parse-long row) :col (parse-long col) :width (parse-long width)
           :text (printable (or value "")) :input (= cmd "FIELD") :id (some-> id s/upper-case)
           :bright (or (= cmd "TITLE") (flags "BRIGHT"))
           :numeric (flags "NUMERIC") :hidden (flags "HIDDEN") :cursor (flags "CURSOR")}]
    (check (and (#{"FIELD" "OUTPUT" "TEXT" "TITLE"} cmd)
                (or (not named) (re-matches #"[A-Z][A-Z0-9_]{0,30}" (:id f)))
                (every? #{"-" "BRIGHT" "NUMERIC" "HIDDEN" "CURSOR"} flags)
                (or (:input f) (not (or (:numeric f) (:hidden f) (:cursor f))))
                (not (and (:hidden f) (or (:bright f) (seq (:text f)))))
                (or (not (:numeric f)) (re-matches #"[0-9]*" (:text f)))
                (every? integer? [(:row f) (:col f) (:width f)])
                (<= 1 (:width f) 80)) "Invalid field, flags or text")
    f))


(defn ^{:static true :edit "2026-12-20"} build
  "Erzeugt das Panelmodell."
  [fields]
  (let [ids (keep :id fields)]
    (check (= (count ids) (count (set ids))) "Duplicate field name")
    (t/build-panel fields)))


(defn ^{:static true :edit "2026-12-20"} bind-key
  "Ordnet der Funktionstaste einen Befehl zu."
  [bindings arg]
  (let [[k action] (s/split arg #"\s+" 2) key (s/upper-case k)]
    (check (and (contains? t/aids (keyword (s/lower-case key))) (not (s/blank? action))
                (<= (count action) 255)) "Invalid AID or command")
    (assoc bindings key (printable action))))


(defn ^{:static true :edit "2026-12-20"} parse-source
  "Liest die textuelle PANEL-Definition."
  [text]
  (let [result (reduce
                (fn [m [i raw]]
                  (let [line (s/triml raw) [cmd arg] (s/split line #"\s+" 2) op (s/upper-case cmd)]
                    (try
                      (cond (or (empty? line) (s/starts-with? line "*")) m
                            (= op "KEY") (update m :bindings bind-key arg)
                            :else (let [fs (conj (:fields m) (field op arg))]
                                    (build fs) (assoc m :fields fs)))
                      (catch Exception e (throw (ex-info (str "PANEL line " (inc i) " " (.getMessage e)) {} e))))))
                {:fields [] :bindings (sorted-map)} (map-indexed vector (s/split-lines text)))]
    (check (seq (:fields result)) "Empty panel") result))


(defn ^{:static true :edit "2026-12-20"} keys-text
  "Formatiert die Tastenbelegung als Quelltext."
  [bindings] (for [[k v] (sort bindings)] (str "KEY " k " " v)))


(defn ^{:static true :edit "2026-12-20"} encode
  "Serialisiert Felder und Tastenbelegungen als STREAM."
  [{:keys [fields bindings]}]
  (check (seq fields) "Empty panel")
  (s/join "\n" (concat ["ESA3270 1"]
                       (for [bs (partition-all 32 (:stream (build fields)))]
                         (str "DATA " (apply str (map #(format "%02X" %) bs))))
                       (keep-indexed (fn [i f] (when (:id f) (str "ID " i " " (:id f)))) fields)
                       (keys-text bindings))))


(defn ^{:static true :edit "2026-12-20"} addr
  "Bestimmt die Bildschirmadresse."
  [v i]
  (check (= 17 (v i)) "Expected SBA")
  (let [a (.indexOf t/codes (v (inc i))) b (.indexOf t/codes (v (+ i 2)))]
    (check (and (<= 0 a 29) (<= 0 b)) "Invalid address") (+ (* 64 a) b)))


(defn ^{:static true :edit "2026-12-20"} decode-bytes
  "Zerlegt die gespeicherte Bytefolge in Paneldaten."
  [v ids]
  (check (and (<= 3 (count v) 16384) (= [245 195] (subvec v 0 2))) "Expected F5 C3")
  (loop [i 2 fields []]
    (if (= i (count v))
      (do (check (every? #(< % (count fields)) (keys ids)) "Unknown ID index")
          (check (= v (:stream (build fields))) "Noncanonical or unsupported stream")
          fields)
      (let [p (mod (inc (addr v i)) t/size)
            a (.indexOf t/codes (v (+ i 4)))
            cursor (= 19 (v (+ i 5))) start (+ i (if cursor 6 5))
            end (loop [j start] (if (>= (v j) 64) (recur (inc j)) j))
            w (mod (- (addr v end) p) t/size)
            input (not (bit-test a 5)) id (ids (count fields))
            f {:id (or id (when (or input (not= w (- end start))) (str "F" (inc (count fields)))))
               :row (inc (quot p 80)) :col (inc (mod p 80)) :width w
               :input input :numeric (bit-test a 4) :cursor cursor
               :bright (= 8 (bit-and a 12)) :hidden (= 12 (bit-and a 12))
               :text (decode-text (subvec v start end))}]
        (check (and (<= 1 w 80) (not (neg? a))) "Invalid field width or attribute")
        (recur (+ end 5) (conj fields f))))))


(defn ^{:static true :edit "2026-12-20"} source
  "Erzeugt die lesbare PANEL-Quelle."
  [{:keys [fields bindings]}]
  (s/join "\n"
    (concat
      (for [{:keys [id input row col width text bright hidden numeric cursor]} fields
            :let [flags (s/join "," (remove nil? [(when numeric "NUMERIC") (when bright "BRIGHT")
                                                  (when hidden "HIDDEN") (when cursor "CURSOR")]))]]
        (if id
          (str (if input "FIELD " "OUTPUT ") id " " row " " col " " width " "
               (or (not-empty flags) "-") (when (seq text) (str " " text)))
          (str (if bright "TITLE " "TEXT ") row " " col " " text)))
      (keys-text bindings))))


(defn ^{:static true :edit "2026-12-20"} decode
  "Rekonstruiert das Modell aus dem Stream."
  [text]
  (try
    (let [lines (s/split-lines text)
          raw? (not= "ESA3270 1" (first lines))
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
          panel {:fields (decode-bytes bytes ids) :bindings bindings}
          checked (parse-source (source panel))]
      (check (= bytes (:stream (build (:fields checked)))) "Cannot reconstruct fields")
      checked)
    (catch Exception e (throw (ex-info (str "Invalid STREAM " (.getMessage e)) {} e)))))


(defn ^{:static true :edit "2026-12-20"} file-spec
  "Löst die CMS-Dateiangabe für die Konvertierung auf."
  [arg type]
  (let [[name a b c] (s/split (s/upper-case (s/trim arg)) #"\s+")
        [mode extra] (if (= a type) [b c] [a b])
        name (s/replace name (re-pattern (str "\\." type "$")) "")]
    (check (and (not extra) (re-matches #"[A-Z0-9@$#]{1,8}" name)
                (re-matches #"[A-Z]" (or mode "A"))) "Expected name [mode]")
    (str name " " type " " (or mode "A"))))


(defn ^{:static true :edit "2026-12-20"} convert!
  "Schreibt die angeforderte Gegenform von PANEL oder STREAM."
  [read-file write-file op arg]
  (let [[spec target] (s/split (s/upper-case arg) #"\s+AS\s+" 2)
        compile? (= op "COMPILE") in (if compile? "PANEL" "STREAM") out (if compile? "STREAM" "PANEL")
        src (file-spec spec in) dest (if target (file-spec target out) (s/replace src #" \w+ " (str " " out " ")))
        value (check (read-file src) (str "Missing " src))
        data (if compile? (encode (parse-source value)) (source (decode value)))]
    (when-not compile? (check (nil? (read-file dest)) "PANEL exists. Use AS newname [mode]"))
    (write-file dest data) dest))
