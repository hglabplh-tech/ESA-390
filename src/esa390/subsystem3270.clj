;; subsystem3270.clj — 3270-Bildschirmpuffer, Felder und AID-Tasten.
;; MAINTENANCE.md
(ns esa390.subsystem3270
  "3278 model 2 presentation space, CP037."
  (:require [esa390.cms :as cms] [esa390.svc :as svc] [clojure.string :as s]))


(def ^{:static true :edit "2026-12-20"} size
  "Verweist auf 1920."
   1920)


(defn ^{:static true :edit "2026-12-20"} blank
  "Erzeugt einen leeren 3270-Puffer."
  [] {:cells (vec (repeat size 0)) :fields (sorted-map) :cursor 0 :locked? true})


(def ^{:static true :edit "2026-12-20"} codes
  "Datenbindung codes für 3270-Bildschirmpuffer, Felder und AID-Tasten."
   (vec (concat [64] (range 193 202) (range 74 81) (range 209 218)
                        (range 90 98) (range 226 234) (range 106 112) (range 240 250) (range 122 128))))


(defn ^{:static true :edit "2026-12-20"} address
  "Codiert die Pufferadresse."
  [p] [(codes (quot p 64)) (codes (mod p 64))])


(defn- ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [ok] (when-not ok (throw (ex-info "Invalid 3270 address, order or field" {}))))


(defn- ^{:static true :edit "2026-12-20"} pos2
  "Ermittelt die Position aus den beiden Adressbytes."
  [x y]
  (let [p (if (< x 64) (+ (* x 256) y) (+ (* 64 (bit-and x 63)) (bit-and y 63)))]
    (check (< p size)) p))


(defn- ^{:static true :edit "2026-12-20"} wrap
  "Führt eine Position zyklisch in den Puffer zurück."
  [i] (mod i size))


(defn- ^{:static true :edit "2026-12-20"} owner
  "Sucht das zuständige Feldattribut."
  [m i] (or (first (rsubseq m <= i)) (first (rseq m))))


(defn ^{:static true :edit "2026-12-20"} attribute
  "Bestimmt die Attribute des Feldes."
  [t i] (or (second (owner (:fields t) i)) 0))


(defn- ^{:static true :edit "2026-12-20"} editable?
  "Prüft die Eingabeberechtigung an der Position."
  [t p] (and (not (contains? (:fields t) p)) (not (bit-test (attribute t p) 5))))


(defn- ^{:static true :edit "2026-12-20"} put-byte
  "Setzt ein Zeichen im Bildschirmpuffer."
  [t p b] (-> t (assoc-in [:cells p] b) (update :fields dissoc p)))


(defn- ^{:static true :edit "2026-12-20"} distance
  "Berechnet die zyklische Entfernung."
  [a b] (let [v (wrap (- b a))] (if (zero? v) size v)))


(defn ^{:static true :edit "2026-12-20"} tab
  "Springt zum nächsten Eingabefeld."
  [t]
  (let [i (:cursor t) m (:fields t)
        p (first (filter #(editable? t (wrap (inc %))) (concat (keys (into (sorted-map) (subseq m >= i))) (keys m))))]
    (assoc t :cursor (if p (wrap (inc p)) 0))))


(defn ^{:static true :edit "2026-12-20"} write-stream
  "Verarbeitet die 3270-Orders des Datenstroms."
  [old data]
  (let [[cmd wcc & orders] (map #(bit-and 255 %) data)]
    (check (and wcc (#{1 5 13 241 245 126} cmd)))
    (loop [t (cond-> (if (#{1 241} cmd) old (blank))
               (bit-test wcc 0) (update :fields #(into (sorted-map) (for [[k a] %] [k (bit-clear a 0)])))
               (bit-test wcc 1) (assoc :locked? false))
           p (if (#{1 241} cmd) (:cursor old) 0) xs orders]
      (if-let [b (first xs)]
        (let [[_ x y z] xs nextp (wrap (inc p))]
          (case b
            17 (recur t (pos2 x y) (drop 3 xs))
            29 (do (check x) (recur (-> t (assoc-in [:fields p] (bit-and x 63)) (assoc-in [:cells p] 0))
                                     nextp (drop 2 xs)))
            19 (recur (assoc t :cursor p) p (next xs))
            5 (recur t (:cursor (tab (assoc t :cursor p))) (next xs))
            (60 18) (let [end (pos2 x y) fill? (= b 60)]
                      (check (or (not fill?) z))
                      (recur (reduce (fn [t n] (let [a (wrap (+ p n))]
                                                 (if (or fill? (editable? t a)) (put-byte t a (if fill? z 0)) t)))
                                     t (range (distance p end))) end (drop (if fill? 4 3) xs)))
            (do (check (or (zero? b) (>= b 64)))
                (recur (put-byte t p b) nextp (next xs)))))
        t))))


(defn ^{:static true :edit "2026-12-20"} ebcdic
  "Wandelt Zeichen mit Cp037 in vorzeichenlose EBCDIC-Bytes um."
  [s] (mapv #(bit-and % 255) (.getBytes ^String s "Cp037")))


(defn ^{:static true :edit "2026-12-20"} type-text
  "Übernimmt Tastaturtext unter Beachtung des Feldschutzes."
  [t s]
  (check (not (:locked? t)))
  (reduce (fn [t b]
            (let [p (:cursor t) [field attr] (owner (:fields t) p)]
              (check (and (editable? t p) (or (not (bit-test (or attr 0) 4)) (<= 240 b 249))))
              (let [result (cond-> (-> t (assoc-in [:cells p] b) (assoc :cursor (wrap (inc p))))
                             field (assoc-in [:fields field] (bit-set attr 0)))]
                (if (contains? (:fields t) (:cursor result)) (tab result) result))))
          t (ebcdic s)))


(defn ^{:static true :edit "2026-12-20"} display
  "Erzeugt die sichtbaren Bildschirmzeilen."
  [t]
  (let [a (byte-array (map-indexed (fn [i b]
                                    (unchecked-byte (if (or (< b 64) (= 12 (bit-and 12 (attribute t i)))) 64 b)))
                                   (:cells t)))]
    (mapv #(String. a (* % 80) 80 "Cp037") (range 24))))


(def ^{:static true :edit "2026-12-20"} aids
  "Datenbindung aids für 3270-Bildschirmpuffer, Felder und AID-Tasten."
   (merge {:enter 125 :clear 109 :pa1 108 :pa2 110 :pa3 107}
                 (zipmap (map #(keyword (str "pf" %)) (range 1 25))
                         (concat (range 241 250) [122 123 124] (range 193 202) [74 75 76]))))


(defn ^{:static true :edit "2026-12-20"} press
  "Verarbeitet die AID-Taste."
  [t key]
  (let [aid (aids key) m (:fields t)]
    (check (and aid (not (:locked? t))))
    (let [reply (if (#{:clear :pa1 :pa2 :pa3} key) [aid]
                  (vec (concat [aid] (address (:cursor t))
                         (if (empty? m) (remove zero? (:cells t))
                           (mapcat (fn [[p a]]
                                     (when (odd? a)
                                       (let [start (wrap (inc p))
                                             end (or (ffirst (subseq m > p)) (ffirst m))]
                                         (concat [17] (address start)
                                           (remove zero? (for [i (range 1 (distance p end))]
                                                           ((:cells t) (wrap (+ p i)))))))))
                                   m)))))]
      (assoc (if (= key :clear) (blank) t) :reply reply :locked? true))))


(defn ^{:static true :edit "2026-12-20"} panel
  "Erzeugt die Bildschirmmaske."
  [user]
  (write-stream (blank)
    (concat [245 195 29 240] (ebcdic (str "VM/ESA    " user "     3278-2"))
            [17] (address 161) (ebcdic "COMMAND ===>") [29 64 19]
            [17] (address 239) [29 240]
            [17] (address 1841) (ebcdic "ENTER  Submit     PF3  Exit"))))


(defn ^{:static true :edit "2026-12-20"} move
  "Verschiebt den Cursor."
  [t n] (check (not (:locked? t))) (update t :cursor #(wrap (+ % n))))


(defn ^{:static true :edit "2026-12-20"} backspace
  "Löscht das vorhergehende Eingabezeichen."
  [t]
  (let [t (move t -1) p (:cursor t) field (first (owner (:fields t) p))]
    (check (editable? t p))
    (cond-> (assoc-in t [:cells p] 0) field (update-in [:fields field] bit-set 0))))


(defn ^{:static true :edit "2026-12-20"} read-buffer
  "Liest den Terminalpuffer."
  [t]
  (vec (concat [(or (first (:reply t)) 96)] (address (:cursor t))
               (mapcat (fn [i] (if-let [a (get (:fields t) i)]
                                 [29 (codes a)] [((:cells t) i)])) (range size)))))


(defn ^{:static true :edit "2026-12-20"} parse-reply
  "Zerlegt die Antwort in AID, Cursor und Feldinhalte."
  [[aid x y & xs]]
  (let [key (some (fn [[k v]] (when (= aid v) k)) aids)]
    (check key)
    (if (nil? x) {:key key}
      (loop [data xs fields (sorted-map)]
        (cond (empty? data) {:key key :cursor (pos2 x y) :fields fields}
              (not= 17 (first data)) {:key key :cursor (pos2 x y) :unformatted (vec data)}
              :else (let [[_ a b & more] data [v tail] (split-with #(not= 17 %) more)]
                      (recur tail (assoc fields (pos2 a b) (vec v)))))))))


(defn- ^{:static true :edit "2026-12-20"} require-buffer!
  "Prüft die verfügbare Puffergröße."
  [v msg] (when-not v (throw (ex-info msg {}))))


(defn- ^{:static true :edit "2026-12-20"} display-service
  "Überträgt die Anzeige zum Terminal."
  [cp screen terminal! state ir]
  (let [p (bit-and (cms/reg state 1) (if (= 1 (:amode31 @(:psw state))) 0x7fffffff 0xffffff))
        n (cms/reg state 0)]
    (if (= (nth ir 3) 248)
      (do (terminal! :write (cms/storage state p n)) (assoc-in state [:gpr 15] 0))
      (locking cp
        (if-let [reply (if (= 244 (nth ir 3)) (read-buffer (screen)) (:reply (screen)))]
          (let [mem (:memory state)]
            (require-buffer! (and (<= (count reply) n) (<= (+ p (count reply)) (count mem))) "Short terminal buffer")
            (let [b (if (bytes? mem) (aclone ^bytes mem) (byte-array (map unchecked-byte mem)))]
              (System/arraycopy (byte-array (map unchecked-byte reply)) 0 b (int p) (count reply))
              (when-not (= 244 (nth ir 3)) (terminal! :read))
              (-> state (assoc :memory (if (vector? mem) (mapv #(bit-and 255 %) b) b)) (assoc-in [:gpr 0] (count reply)) (assoc-in [:gpr 15] 0))))
          (assoc-in state [:gpr 15] 4))))))


(defn- ^{:static true :edit "2026-12-20"} wait-input
  "Wartet auf eine Terminalantwort."
  [cp screen terminal! state ir]
  (locking cp
    (loop []
      (if (:reply (screen))
        (display-service cp screen terminal! state ir)
        (do (.wait cp) (recur))))))


(defn ^{:static true :edit "2026-12-20"} install
  "Installiert die Terminaldienste in der CPU."
  [cpu host screen terminal!]
  (-> cpu
      (svc/install 244 (fn [s i] (display-service host screen terminal! s i)))
      (svc/install 245 (fn [s i] (wait-input host screen terminal! s i)))
      (svc/install 248 (fn [s i] (display-service host screen terminal! s i)))
      (svc/install 249 (fn [s i] (display-service host screen terminal! s i)))))


(defn ^{:static true :edit "2026-12-20"} build-panel
  "One-based row/column for first character. Each field owns an attribute before and after."
  [fields]
  (let [used (atom #{}) ids (atom {})]
    (check (<= (count (filter :cursor fields)) 1))
    {:stream
     (into [245 195]
           (mapcat
            (fn [{:keys [id row col width text input hidden numeric bright cursor] :or {text ""}}]
              (let [p (+ (* (dec row) 80) (dec col)) start (wrap (dec p)) end (wrap (+ p width))
                    cells (map wrap (range (dec p) (inc (+ p width))))
                    a (+ (if input 0 32) (if numeric 16 0) (cond hidden 12 bright 8 :else 0))]
                (check (and (<= 1 row 24) (<= 1 col 80) (<= 1 width (- 81 col))
                            (<= (count text) width) (not-any? @used cells)
                            (or (not cursor) input) (or (not input) (and id (not (@ids id))))))
                (swap! used into cells)
                (when input (swap! ids assoc id p))
                (concat [17] (address start) [29 (codes a)] (when cursor [19]) (ebcdic text)
                        [17] (address end) [29 240]))) fields))
     :inputs @ids}))


(defn ^{:static true :edit "2026-12-20"} panel-result
  "Ordnet die zurückgegebenen Werte den Panel-Feldern zu."
  [panel bytes]
  (let [{:keys [key cursor fields]} (parse-reply bytes)]
    {:key key :cursor cursor
     :values (into {} (for [[id p] (:inputs panel) :when (contains? fields p)]
                        [id (String. (byte-array (map unchecked-byte (fields p))) "Cp037")]))}))
