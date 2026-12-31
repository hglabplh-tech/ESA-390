;; subsystem3270.clj — 3270 screen buffers, fields and AID keys.
;; MAINTENANCE.md
(ns esa390.subsystem3270
  "3278 model 2 presentation space with boot-time EBCDIC selection."
  (:require [esa390.keyboard :as kb] [esa390.attributes3270 :as xa] [esa390.cms :as cms] [esa390.svc :as svc] [clojure.string :as s]))


(def ^{:static true :edit "2026-12-20"} size
  "Alias for 1920."
   1920)


(defn ^{:static true :edit "2026-12-20"} blank
  "Creates an empty 3270 buffer."
  [] {:cells (vec (repeat size 0)) :fields (sorted-map) :cursor 0 :locked? true})


(def ^{:static true :edit "2026-12-20"} codes
  "Defines codes for 3270 screen buffers, fields and AID keys."
   (vec (concat [64] (range 193 202) (range 74 81) (range 209 218)
                        (range 90 98) (range 226 234) (range 106 112) (range 240 250) (range 122 128))))


(defn ^{:static true :edit "2026-12-20"} address
  "Coded the buffer address."
  [p] [(codes (quot p 64)) (codes (mod p 64))])


(defn- ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [ok] (when-not ok (throw (ex-info "Invalid 3270 address, order or field" {}))))


(defn- ^{:static true :edit "2026-12-20"} pos2
  "Determines the position from the two address bytes."
  [x y]
  (let [p (if (< x 64) (+ (* x 256) y) (+ (* 64 (bit-and x 63)) (bit-and y 63)))]
    (check (< p size)) p))


(defn- ^{:static true :edit "2026-12-20"} wrap
  "Cyclically returns a position to the buffer."
  [i] (mod i size))


(defn- ^{:static true :edit "2026-12-20"} owner
  "Seek the relevant field attribute."
  [m i] (or (first (rsubseq m <= i)) (first (rseq m))))


(defn ^{:static true :edit "2026-12-20"} attribute
  "Determines the attributes of the field."
  [t i] (or (second (owner (:fields t) i)) 0))


(defn ^{:static true :edit "2026-12-20"} style
  "Connects field and character attributes, with SA taking precedence over the character in question."
  [t p]
  (when-not (contains? (:fields t) p)
    (merge (get (:extended t) (first (owner (:fields t) p))) (get (:characters t) p))))


(defn- ^{:static true :edit "2026-12-20"} editable?
  "Checks the input permission at the position."
  [t p] (and (not (contains? (:fields t) p)) (not (bit-test (attribute t p) 5))))


(defn- ^{:static true :edit "2026-12-20"} put-byte
  "Sets a character in the screen buffer."
  [t p b] (cond-> (-> t (assoc-in [:cells p] b) (update :fields dissoc p))
              (:extended t) (update :extended dissoc p)
              (:characters t) (update :characters dissoc p)
              (seq (:sa t)) (assoc-in [:characters p] (:sa t))))


(defn- ^{:static true :edit "2026-12-20"} distance
  "Calculates the cyclic distance."
  [a b] (let [v (wrap (- b a))] (if (zero? v) size v)))


(defn ^{:static true :edit "2026-12-20"} tab
  "Jumps to the next input field."
  [t]
  (let [i (:cursor t) m (:fields t)
        p (first (filter #(editable? t (wrap (inc %))) (concat (keys (into (sorted-map) (subseq m >= i))) (keys m))))]
    (assoc t :cursor (if p (wrap (inc p)) 0))))


(defn ^{:static true :edit "2026-12-20"} write-stream
  "Processes the 3270 order of the data stream."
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
            40 (do (check (and x y))
                   (recur (cond (zero? x) (dissoc t :sa)
                                (zero? y) (update t :sa dissoc x)
                                :else (assoc-in t [:sa x] y)) p (drop 3 xs)))
            (41 44)
            (let [modify? (= b 44) data (take (* 2 x) (drop 2 xs))
                  pairs (into {} (map vec (partition 2 data)))
                  _ (check (and (= x (count pairs)) (or (not modify?) (contains? (:fields t) p))))
                  attr (bit-and 63 (get pairs 192 (if modify? (get-in t [:fields p]) 0)))
                  extra (merge (when modify? (get-in t [:extended p])) (dissoc pairs 192))]
              (recur (-> t (assoc-in [:fields p] attr) (assoc-in [:cells p] 0)
                         (assoc-in [:extended p] extra) (update :characters dissoc p))
                     nextp (drop (+ 2 (* 2 x)) xs)))
            29 (do (check x) (recur (-> t (assoc-in [:fields p] (bit-and x 63)) (assoc-in [:cells p] 0)
                                        (update :extended dissoc p) (update :characters dissoc p))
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
        (dissoc t :sa)))))


(defn ^{:static true :edit "2026-12-24"} layout-text?
  "Respect the OS layout. Some JVMs deliver AltGr as Ctrl+Alt or Option as Alt.
   Match the completed character, never the number printed on the physical key."
  [^java.awt.event.KeyEvent e]
  (and (= java.awt.event.KeyEvent/KEY_TYPED (.getID e))
       (or (.isAltGraphDown e)
           (and (.isAltDown e)
                (or (contains? (set "[]{}|@~\\€") (.getKeyChar e))
                    (and (s/starts-with? (System/getProperty "os.name" "") "Mac")
                         (>= (int (.getKeyChar e)) 128)))))))


(defn ^{:static true :edit "2026-12-24"} shortcut-alt?
  "Keep Alt shortcuts separate from printable AltGr and macOS Option input."
  [^java.awt.event.KeyEvent e]
  (and (.isAltDown e) (not (.isAltGraphDown e))
       (not (layout-text? e))))


(def ^:dynamic *stream-page*
  "Override only while decoding a stored panel. Live fields use the active page."
  nil)


(defn ^{:static true :edit "2026-12-24"} encoding
  "Resolve the current field encoding without changing the terminal's cell width."
  ^String [] (or *stream-page* (esa390.CodePage/name)))


(defn ^{:static true :edit "2026-12-20"} ebcdic
  "Converts characters with the active code page to signless EBCDIC bytes."
  [s] (mapv #(bit-and % 255) (.getBytes ^String s (encoding))))


(defn ^{:static true :edit "2026-12-24"} check-input
  "Reject unsupported input before inserting it into a command or an editor draft."
  [^String s]
  (when-not (.canEncode (.newEncoder (java.nio.charset.Charset/forName (encoding))) s)
    (throw (ex-info (str "Input outside " (encoding)) {})))
  s)


(defn ^{:static true :edit "2026-12-20"} type-text
  "Takes over keyboard text while observing field protection."
  [t s]
  (check (not (:locked? t)))
  (check-input s)
  (reduce (fn [t b]
            (let [p (:cursor t) [field attr] (owner (:fields t) p)
                  b (if (#{1 2} (get (style t p) 227))
                      (first (ebcdic (s/upper-case (String. (byte-array [(unchecked-byte b)]) (encoding))))) b)]
              (check (and (editable? t p) (or (not (bit-test (or attr 0) 4)) (<= 240 b 249))))
              (let [result (cond-> (-> t (assoc-in [:cells p] b) (assoc :cursor (wrap (inc p))))
                             field (assoc-in [:fields field] (bit-set attr 0)))]
                (if (contains? (:fields t) (:cursor result)) (tab result) result))))
          t (ebcdic s)))


(defn ^{:static true :edit "2026-12-22"} masked-byte
  "Mask occupied hidden cells with EBCDIC asterisks without changing host input."
  [t i b]
  (if (= 12 (bit-and 12 (attribute t i))) (if (zero? b) 0 0x5c) b))


(def ^:private clock-format
  (java.time.format.DateTimeFormatter/ofPattern "uuuu-MM-dd HH:mm:ss" java.util.Locale/ROOT))

(defn host-clock
  "Resolve the reserved protected template on a copy. The VM host supplies local civil time."
  ([screen] (host-clock screen (java.time.Clock/systemDefaultZone)))
  ([screen clock]
   (cond
     (and (= 32 (get-in screen [:fields 58]))
            (contains? (:fields screen) 78)
            (= 242 (get (style screen 59) 65))
            (= (subvec (:cells screen) 59 78) (ebcdic "YYYY-MM-DD HH:MM:SS")))
     (let [value (.format clock-format (java.time.LocalDateTime/now ^java.time.Clock clock))]
       (update screen :cells #(reduce-kv (fn [cells i b] (assoc cells (+ 59 i) b)) % (vec (ebcdic value)))))
     (true? (:status-clock screen))
     (assoc screen :status-clock (.format clock-format (java.time.LocalDateTime/now ^java.time.Clock clock)))
     :else screen)))

(defn ^{:static true :edit "2026-12-20"} display
  "Creates the visible screen lines."
  [t]
  (let [a (byte-array (map-indexed (fn [i b]
                                    (unchecked-byte (if (< b 64) 64 (masked-byte t i b))))
                                   (:cells t)))]
    (mapv #(String. a (* % 80) 80 ^String (or (:display-page t) (encoding))) (range 24))))


(def ^{:static true :edit "2026-12-20"} aids
  "Defines aids for 3270 screen buffers, fields and AID keys."
   (merge {:enter 125 :clear 109 :pa1 108 :pa2 110 :pa3 107}
                 (zipmap (map #(keyword (str "pf" %)) (range 1 25))
                         (concat (range 241 250) [122 123 124] (range 193 202) [74 75 76]))))


(defn ^{:static true :edit "2026-12-20"} press
  "Process the AID button."
  [t key]
  (let [key (get kb/aid-names key key) aid (aids key) m (:fields t)]
    (check (and aid (not (:locked? t))))
    (when (= key :enter)
      (doseq [[p attrs] (:extended t) :let [v (get attrs 193 0) a (m p)]
              :when (and (pos? v) (not (bit-test a 5)))]
        (when (bit-test v 1) (check (odd? a)))
        (when (and (bit-test v 2) (odd? a))
          (let [end (or (ffirst (subseq m > p)) (ffirst m))]
            (check (every? #(pos? ((:cells t) (wrap (+ p %)))) (range 1 (distance p end))))))))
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
  "Creates the screen mask."
  [user]
  (write-stream (blank)
    (concat [245 195 29 240] (ebcdic (str "VM/ESA    " user "     3278-2"))
            [17] (address 161) (ebcdic "COMMAND ===>") [29 64 19]
            [17] (address 239) [29 240]
            [17] (address 1841) (ebcdic "ENTER  Submit     PF3  Exit"))))


(defn ^{:static true :edit "2026-12-20"} move
  "Move the cursor."
  [t n] (check (not (:locked? t))) (update t :cursor #(wrap (+ % n))))


(defn ^{:static true :edit "2026-12-20"} backspace
  "Delete the previous input character."
  [t]
  (let [t (move t -1) p (:cursor t) field (first (owner (:fields t) p))]
    (check (editable? t p))
    (cond-> (assoc-in t [:cells p] 0) field (update-in [:fields field] bit-set 0))))


(defn ^{:static true :edit "2026-12-20"} read-buffer
  "Read the terminal buffer."
  [t]
  (vec (concat [(or (first (:reply t)) 96)] (address (:cursor t))
               (mapcat (fn [i] (if-let [a (get (:fields t) i)]
                                 (xa/field-order (codes a) (get-in t [:extended i]))
                                 (let [current (get-in t [:characters i]) previous (get-in t [:characters (dec i)])]
                                   (concat (when (not= current previous)
                                             (concat [40 0 0] (mapcat (fn [[k v]] [40 k v]) (sort current))))
                                           [((:cells t) i)])))) (range size)))))


(defn ^{:static true :edit "2026-12-20"} parse-reply
  "Breaks down the response into AID, cursor, and field content."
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
  "Check the available buffer size."
  [v msg] (when-not v (throw (ex-info msg {}))))


(defn- ^{:static true :edit "2026-12-20"} display-service
  "Transfers the display to the terminal."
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
  "Wait for a terminal response."
  [cp screen terminal! state ir]
  (locking cp
    (loop []
      (if (:reply (screen))
        (display-service cp screen terminal! state ir)
        (do (.wait cp) (recur))))))


(defn ^{:static true :edit "2026-12-20"} install
  "Install terminal services in the CPU dispatch table."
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
            (fn [{:keys [id row col width text input hidden numeric bright cursor xa mdt skip selectable] :or {text ""}}]
              (let [p (+ (* (dec row) 80) (dec col)) start (wrap (dec p)) end (wrap (+ p width))
                    cells (map wrap (range (dec p) (inc (+ p width))))
                    text (if (#{1 3} (get xa 227)) (s/upper-case text) text)
                    a (+ (if input 0 32) (if (or numeric skip) 16 0) (if mdt 1 0)
                         (cond hidden 12 bright 8 selectable 4 :else 0))]
                (check (and (<= 1 row 24) (<= 1 col 80) (<= 1 width (- 81 col))
                            (<= (count text) width) (not-any? @used cells)
                            (or (not cursor) input) (or (not input) (and id (not (@ids id))))))
                (swap! used into cells)
                (when input (swap! ids assoc id p))
                (concat [17] (address start) (xa/field-order (codes a) xa) (when cursor [19]) (ebcdic text)
                        [17] (address end) [29 240]))) fields))
     :inputs @ids}))


(defn ^{:static true :edit "2026-12-20"} panel-result
  "Assigns the returned values to the panel fields."
  [panel bytes]
  (let [{:keys [key cursor fields]} (parse-reply bytes)]
    {:key key :cursor cursor
     :values (into {} (for [[id p] (:inputs panel) :when (contains? fields p)]
                        [id (String. (byte-array (map unchecked-byte (fields p))) (encoding))]))}))
