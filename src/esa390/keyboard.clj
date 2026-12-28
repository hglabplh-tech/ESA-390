;; See CMS-GRID.md for keyboard domains and compatibility.
(ns esa390.keyboard
  "Translate AWT codes, typed characters and EBCDIC bytes in separate namespaces of values."
  (:import [java.awt.event KeyEvent]))


(def controls
  {KeyEvent/VK_ENTER :ENTER KeyEvent/VK_ESCAPE :ESC KeyEvent/VK_TAB :TAB
   KeyEvent/VK_BACK_SPACE :BACKSPACE KeyEvent/VK_CAPS_LOCK :CAPS
   KeyEvent/VK_PAGE_UP :PAGE-UP KeyEvent/VK_PAGE_DOWN :PAGE-DOWN
   KeyEvent/VK_HOME :HOME KeyEvent/VK_END :END KeyEvent/VK_DELETE :DELETE
   KeyEvent/VK_INSERT :INSERT KeyEvent/VK_LEFT :LEFT KeyEvent/VK_RIGHT :RIGHT
   KeyEvent/VK_UP :UP KeyEvent/VK_DOWN :DOWN})


(def pf-keys (mapv #(keyword (str "PF" %)) (range 1 25)))


(def pf-index (zipmap pf-keys (range 1 25)))


(def arrows {:LEFT -1 :RIGHT 1 :UP -80 :DOWN 80})


(def editing (conj (set (vals controls)) :toggle-prefix))


(def shortcuts #{:1 :2 :3 :O :P :U})


(def actions {:HOME :home :END :erase :INSERT :insert :DELETE :delete})


(def letters (into {} (for [c (map char (concat (range 48 58) (range 65 91) (range 97 123)))]
                        [c (keyword (str c))])))


(def printable (into {} (map (fn [[c k]] [k (str c)]) letters)))


(def aid-names (merge {:ENTER :enter :ESC :clear :CLEAR :clear :PA1 :pa1 :PA2 :pa2 :PA3 :pa3}
                      (zipmap pf-keys (map #(keyword (str "pf" %)) (range 1 25)))))


(defn ^{:static true :edit "2026-12-28"} key-code
  "Map one AWT pressed key. Only the typed event knows the actual case and layout."
  ([code] (key-code code false))
  ([code shift]
   (cond
     (keyword? code) code
     (not (integer? code)) :UNKNOWN
     (<= KeyEvent/VK_F1 code KeyEvent/VK_F12)
     (pf-keys (+ (- code KeyEvent/VK_F1) (if shift 12 0)))
     (<= KeyEvent/VK_F13 code KeyEvent/VK_F24) (pf-keys (+ 12 (- code KeyEvent/VK_F13)))
     (<= KeyEvent/VK_NUMPAD0 code KeyEvent/VK_NUMPAD9)
     (letters (char (+ 48 (- code KeyEvent/VK_NUMPAD0))))
     (or (<= KeyEvent/VK_A code KeyEvent/VK_Z) (<= KeyEvent/VK_0 code KeyEvent/VK_9))
     (letters (char code))
     :else (get controls code :UNKNOWN))))


(defn ^{:static true :edit "2026-12-28"} character-key
  "Return a case-sensitive ASCII alphanumeric keyword or keep the literal character."
  [ch]
  (get letters ch ch))


(defn ^{:static true :edit "2026-12-28"} ebcdic-key
  "Decode a single guest data byte with an explicitly selected project code page."
  [page b]
  (when-not (and (#{"Cp037" "Cp273" "Cp1047" "Cp1141"} page) (integer? b) (<= -128 b 255))
    (throw (ex-info "Invalid EBCDIC page or byte" {})))
  (character-key (.charAt (String. (byte-array [(unchecked-byte b)]) ^String page) 0)))


(defn ^{:static true :edit "2026-12-28"} typed
  "Route a printable character through its keyword without changing punctuation or case."
  [ch]
  (let [k (character-key ch)] (or (printable k) (str ch))))


(defn ^{:static true :edit "2026-12-28"} event
  "Accept keyword input, legacy wire events and text batches. Ignore printable key-down duplicates."
  [code text shift alt editor?]
  (let [key (key-code code shift)
        text (cond (and (= code :text) (= 1 (count text))) (typed (first text))
                   (and (keyword? code) (printable key) (not alt)) (printable key)
                   :else text)]
    [(cond
       (and alt (#{:1 :2 :3} key)) ({:1 :PA1 :2 :PA2 :3 :PA3} key)
       (and editor? alt) (get {:O :INSERT :P :toggle-prefix :U :CAPS} key key)
       (and text (or (= code :text) (printable key))) :text
       :else key) text]))
