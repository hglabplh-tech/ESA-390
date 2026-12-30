;; See REXX-LISTS.md for the model, keyboard contract and examples.
(ns esa390.rexx.lists
  "One 24 by 80 list per running EXEC. All indexes are one-based."
  (:require [esa390.attributes3270 :as xa] [esa390.panel-stream :as ps] [clojure.string :as s] [esa390.rexx.parse :as p] [esa390.rexx.panel :as panel]))


(defn- ^{:static true :edit "2026-12-27"} number-in
  "Reject malformed dimensions before building any terminal fields."
  [x lo hi]
  (let [n (parse-long (str x))]
    (p/check (and n (<= lo n hi)) (str "List value outside " lo ".." hi))
    n))


(defn- ^{:static true :edit "2026-12-27"} fit
  "Keep each value on one screen line and clip it to its column."
  [value width]
  (let [v (s/replace (str value) #"[\p{Cntrl}]" " ")]
    (subs v 0 (min width (count v)))))


(defn- ^{:static true :edit "2026-12-27"} positioned
  "Find the page containing a record, clamping after a change in stem size."
  [{:keys [size total] :as state} index]
  (let [n (max 1 (min total index))]
    (assoc state :focus n :top (inc (* size (quot (dec n) size))))))


(defn- ^{:static true :edit "2026-12-27"} move-page
  "Place the cursor on the first new row and leave boundary pages unchanged."
  [{:keys [top size total] :as state} direction]
  (let [n (+ top (* direction size))]
    (if (<= 1 n total) (positioned state n) state)))


(defn- ^{:static true :edit "2026-12-27"} set-style!
  "Accept presentation attributes only. A style must never change field protection."
  [state target spec]
  (let [key (s/upper-case (s/trim target))
        [kind label] (s/split key #" " 2)
        flags (s/split (s/upper-case (s/trim spec)) #"\s*,\s*" -1)]
    (p/check (and (#{"HEADER" "DATA" "SELECT"} kind)
                  (or (nil? label) (and (not= kind "SELECT")
                                       (some #(= label (first %)) (:columns @state)))))
             "Expected SELECT, HEADER or DATA with an optional defined column")
    (if (= flags ["DEFAULT"])
      (swap! state update :styles dissoc key)
      (do (p/check (and (= (count flags) (count (set flags)))
                        (every? #(re-matches #"(?:BG)?COLOR\([A-Z0-9-]+\)|USCORE|UNDERSCORE|HILITE\(USCORE\)" %) flags))
                   "Invalid list style")
          (swap! state assoc-in [:styles key] (xa/parse (set flags)))))))


(defn- ^{:static true :edit "2026-12-27"} draw
  "Split styled columns where attribute bytes fit. Keep densely packed layouts intact."
  [{:keys [title start size columns top focus total styles headings prefix-width operands]} data stem]
  (let [width (or prefix-width 1)
        origin (+ width 4)
        span (- 80 origin)
        cols (if (seq columns) (sort-by second columns) [["Record" origin span]])
        _ (p/check (<= origin (second (first cols))) "Prefix overlaps list columns")
        _ (p/check (every? (set (map first columns)) operands) "Unknown prefix column")
        spaced? (every? (fn [[[_ c w] [_ next-col]]] (<= (+ c w 2) next-col))
                        (partition 2 1 cols))
        _ (p/check (or spaced? (not-any? #(s/includes? % " ") (keys styles)))
                   "Column-specific styles require two free cells between columns")
        line (fn [row prefix]
               (let [kind (if prefix "DATA" "HEADER")
                     cells (for [[label col width] cols]
                             {:row row :col col :width width
                              :xa (get styles (str kind " " label) (get styles kind))
                              :text (fit (cond (nil? prefix) (get headings label label)
                                               (empty? columns) (get data prefix "")
                                               :else (get data (str prefix "." label) "")) width)})]
                 (if (and spaced? (some :xa cells))
                   cells
                   (let [buf (StringBuilder. (apply str (repeat span " ")))]
                     (doseq [{:keys [col text]} cells]
                       (.replace buf (- col origin) (+ (- col origin) (count text)) text))
                     [{:row row :col origin :width span :xa (get styles kind) :text (str buf)}]))))
        end (min total (+ top size -1))]
    (concat (line (dec start) nil)
            (mapcat (fn [i]
                      (let [row (+ start (- i top))]
                        (cons {:row row :col 2 :width width :input true :bright true :text ""
                               :xa (get styles "SELECT") :id (str "SEL" row) :cursor (= i focus)}
                              (line row (str stem i)))))
                    (range top (inc end))))))


(defn- ^{:static true :edit "2026-12-27"} frame-fields
  "Refresh a template's optional LISTPAGE output each time the page changes."
  [frame {:keys [title top size total status]}]
  (let [first-id (if (zero? total) 0 top) end (min total (+ top size -1))]
    (if frame
      (mapv (fn [field]
              (cond-> (dissoc field :cursor)
                (and (some? status) (= "LISTSTATUS" (:id field)) (not (:input field)))
                (assoc :text (fit status (:width field)))
                (and (= "LISTPAGE" (:id field)) (not (:input field)))
                (assoc :text (fit (str "Rows " first-id " to " end " of " total) (:width field)))))
            (:fields frame))
      [{:row 1 :col 2 :width 78 :bright true
        :text (str (fit title 42) "   " first-id "-" end " / " total)}
       {:row 23 :col 2 :width 78 :bright true
        :text "Enter Select    PF7 Up    PF8 Down    PF3 Exit"}])))


(defn- ^{:static true :edit "2026-12-27"} display!
  "Use the normal panel decoder with private fields, preserving the caller's panel."
  [{:keys [vars rexx-list] :as ctx} source mode template]
  (let [stem (p/stem-name source)
        data @vars
        total (number-in (get data (str stem "0")) 0 Integer/MAX_VALUE)
        auto (= "AUTO" (s/upper-case (or mode "MANUAL")))]
    (p/check (or auto (= "MANUAL" (s/upper-case (or mode "MANUAL")))) "Expected AUTO or MANUAL")
    (p/check (not (#{"PANEL." "FIELD." "MODIFIED." "LISTSEL." "LISTACT." "LISTCMD." "LISTARGS." "LISTPARM." "LISTVERB."} stem)) "Reserved list stem")
    (swap! rexx-list #(positioned (assoc % :total total) (:focus %)))
    (loop [frame (cond
                   (map? template) template
                   (= template "*") {:fields @(:panel-fields ctx) :bindings @(:panel-keys ctx)}
                   template
                   (let [id (ps/file-spec template "PANEL")]
                     (p/check (:read-file ctx) "CMS file access required")
                     (ps/parse-source (p/check ((:read-file ctx) id) (str "Missing " id)))))]
      (let [{:keys [start top size operands prefix-width] :as state} @rexx-list
            fields (into (frame-fields frame (assoc state :status (get data "LISTSTATUS"))) (draw state data stem))]
        (panel/issue (assoc ctx :panel-fields (atom fields) :panel-return nil
                            :panel-keys (atom (merge (:bindings frame) {"PF7" "UP" "PF8" "DOWN" "PF3" "EXIT" "ENTER" "SELECT"}))) "DISPLAY")
        (let [v @vars aid (v "AID") row (parse-long (p/value vars "PANEL.ROW"))
              last-row (+ start (min size (inc (- total top))))
              cursor (when (<= start row (dec last-row)) (+ top (- row start)))
              marks (for [r (range start last-row)
                          :let [a (s/trim (get v (str "FIELD.SEL" r) ""))]
                          :when (seq a)] [(+ top (- r start)) (if prefix-width a (s/upper-case a))])
              chosen (when (= aid "ENTER") (or (seq marks) (when cursor [[cursor "S"]])))]
          (p/collect! vars "LISTSEL." (mapv (comp str first) chosen) false)
          (p/collect! vars "LISTACT." (mapv second chosen) false)
          ;; Compose data only. The caller decides which verbs and operands to allow.
          (let [rows (mapv (fn [[idx raw]]
                             (let [[word tail] (s/split raw #"\s+" 2)
                                   verb (s/upper-case word)
                                   values (mapv #(get data (str stem idx "." %) "") operands)
                                   params (s/join " " values)]
                               {"LISTVERB." verb "LISTARGS." (or tail "") "LISTPARM." params
                                "LISTCMD." (s/join " " (remove s/blank? [verb params tail]))}))
                           chosen)]
            (doseq [id ["LISTVERB." "LISTARGS." "LISTPARM." "LISTCMD."]]
              (p/collect! vars id (mapv #(get % id) rows) false)))
          (p/assign vars "LISTTOP" top)
          (p/assign vars "LISTPOS" (or cursor 0))
          (swap! rexx-list assoc :selected (or (ffirst chosen) 0) :focus (or (ffirst chosen) cursor top))
          (when (and auto (#{"PF7" "PF8"} aid))
            (swap! rexx-list move-page (if (= aid "PF7") -1 1))
            (recur (when frame
                     (update frame :fields
                             (fn [fs]
                               (mapv #(if (:input %) (assoc % :text (v (str "FIELD." (:id %)))) %) fs)))))))))))


(declare invoke)


(defn- ^{:static true :edit "2026-12-27"} control!
  "Only an explicit LISTCONTROL may execute a trusted CMS panel's REXX handlers."
  [{:keys [read-file internal clauses vars] :as ctx} file]
  (p/check read-file "LISTCONTROL requires CMS file access")
  (let [id (ps/file-spec file "PANEL")
        source (p/check (read-file id) (str "Missing " id))
        [body spec] (s/split source #"(?im)^\)CONTROL\s+LIST[ \t]+" 2)
        _ (p/check spec "Expected )CONTROL LIST stem first last")
        [header & lines] (s/split-lines spec)
        [stem start end extra] (s/split (s/trim header) #"\s+")
        _ (p/check (and end (nil? extra)) "Expected stem first last")
        frame (ps/parse-source body)
        sections (reduce (fn [{:keys [part] :as m} raw]
                           (let [line (s/trim raw) tag (s/upper-case line)]
                             (cond
                               (empty? line) m
                               (= part :end) (throw (ex-info "Unexpected text after )ENDCONTROL" {}))
                               (= tag ")ENDCONTROL") (assoc m :part :end)
                               (#{")REXX INIT" ")REXX SUBMIT"} tag)
                               (let [k (if (= tag ")REXX INIT") :init :submit)]
                                 (p/check (not (contains? m k)) "Duplicate control handler")
                                 (assoc m :part k k []))
                               (s/starts-with? line ")") (throw (ex-info "Unknown control section" {:tag tag}))
                               :else (update m part conj line))))
                         {:part :layout :layout []} lines)
        hook (fn [phase]
               (when-let [code (get sections phase)]
                 (let [program (conj (clauses (s/join "\n" code)) "RETURN")]
                   (internal (assoc-in ctx [:labels "@LISTHOOK"] program) "@LISTHOOK" [] :call))))]
    (p/check (= :end (:part sections)) "Missing )ENDCONTROL")
    (invoke ctx "LISTINIT" [id start end])
    (doseq [line (:layout sections)]
      (let [[op a b c caption] (s/split line #"\s+" 5)]
        (case (s/upper-case op)
          ("COLUMN" "ROWHEADER")
          (do (p/check c "Expected column name, position and width")
              (invoke ctx "LISTCOLUMN" [a b c])
              (when caption (invoke ctx "LISTHEADING" [a caption]))
              (when (= "ROWHEADER" (s/upper-case op))
                (invoke ctx "LISTSTYLE" [(str "DATA " a) "COLOR(PALEGREEN)"])))
          "STYLE" (let [[_ target flags] (re-matches #"(?i)STYLE\s+(.+?)\s*=\s*(.+)" line)]
                    (p/check flags "Expected STYLE target = attributes")
                    (invoke ctx "LISTSTYLE" [(s/trim target) flags]))
          "PREFIX" (do
                     (p/check (and a (nil? (:prefix-width @(:rexx-list ctx)))) "Expected one PREFIX width [columns]")
                     (invoke ctx "LISTPREFIX" [a (s/join " " (drop 2 (s/split line #"\s+")))]))
          "CURSOR" (do (p/check (and a (nil? b)) "Expected CURSOR index")
                       (invoke ctx "LISTCURSOR" [a]))
          (throw (ex-info "Unknown LIST directive" {:line line})))))
    (swap! (:rexx-list ctx) assoc :stem (p/stem-name stem))
    ;; A guest may intentionally open an empty list without a REXX filler.
    (when (:list-sink ctx) (swap! vars update (str (p/stem-name stem) "0") #(or % "0")))
    ;; Validate guest keys before executing the filler. Overlay values as data, never as clauses.
    (let [cells (:list-input ctx) labels (set (map first (:columns @(:rexx-list ctx))))]
      (p/check (every? #(labels (second %)) (keys cells)) "LSTPUT column not declared")
      (hook :init)
      (doseq [[[row col] value] cells]
        (invoke ctx "LISTITEM" [row col value])))
    (display! ctx stem "AUTO" frame)
    ;; Export only declared cells and public dialogue metadata, never arbitrary variables.
    (when-let [sink (:list-sink ctx)]
      (let [{:keys [total columns headings selected]} @(:rexx-list ctx)
            v @vars names (set (map first columns)) prefix (p/stem-name stem)]
        (reset! sink
                (fn [key]
                  (case key
                    "COUNT" (str total)
                    "STEM" prefix
                    "COLCOUNT" (str (count columns))
                    "SELECTED" (str selected)
                    "AID" (get v "AID" "")
                    "STATUS" (get v "LISTSTATUS" "")
                    (let [key (if (s/starts-with? key "SELECTED.") (if (pos? selected) (str selected (subs key 8)) "") key)
                          [_ idx col] (re-matches #"(\d{1,10})\.([A-Z][A-Z0-9_]*)" key)]
                      (cond
                        (re-matches #"COLUMN\.[1-9]\d{0,3}" key)
                        (or (first (get columns (dec (parse-long (subs key 7))))) "")
                        (re-matches #"LIST(SEL|ACT|VERB|ARGS|CMD|PARM)\.\d+" key) (get v key "")
                        (and idx (names col) (= idx "0")) (get headings col col)
                        (and idx (names col) (<= 1 (parse-long idx) total)) (get v (str prefix key) "")
                        :else "")))))))
    (when (= "ENTER" (get @vars "AID")) (hook :submit))))


(defn ^{:static true :edit "2026-12-27"} invoke
  "Implement both CALL and expression forms. Movement takes effect on redisplay."
  [{:keys [rexx-list vars] :as ctx} f [x y z]]
  (when-not (#{"LISTINIT" "LISTCONTROL"} f) (p/check @rexx-list "Call LISTINIT first"))
  (case f
    "LISTCONTROL" (control! ctx x)
    "LISTITEM" (let [{:keys [columns stem]} @rexx-list
                     col (s/upper-case y) idx (number-in x 1 1000000)]
                 (p/check (and stem (some #(= col (first %)) columns)) "Unknown list item column")
                 (swap! vars assoc (str stem idx "." col) z)
                 (swap! vars update (str stem "0") #(str (max idx (or (parse-long (str %)) 0)))))
    "LISTHEADING" (let [label (s/upper-case x)]
                    (p/check (some #(= label (first %)) (:columns @rexx-list)) "Undefined column")
                    (swap! rexx-list assoc-in [:headings label] y))
    "LISTINIT" (let [start (number-in y 3 22) end (number-in z start 22)]
                 (reset! rexx-list {:title x :start start :size (inc (- end start))
                                    :columns [] :focus 1 :top 1 :selected 0})
                 (doseq [id ["LISTSEL." "LISTACT." "LISTCMD." "LISTARGS." "LISTPARM." "LISTVERB."]] (p/collect! vars id [] false))
                 (p/assign vars "LISTPOS" 0) (p/assign vars "LISTTOP" 1))
    "LISTPREFIX" (let [names (remove s/blank? (s/split (s/upper-case (or y "")) #"[ ,]+"))]
                   (swap! rexx-list assoc :prefix-width (number-in x 1 75) :operands (vec names)))
    "LISTSTYLE" (set-style! rexx-list x y)
    "LISTCOLUMN" (let [label (s/upper-case x) col (number-in y 5 79) width (number-in z 1 (- 80 col))]
                   (p/check (and (re-matches #"[A-Z][A-Z0-9_]*" label)
                                 (every? (fn [[k c w]] (and (not= label k) (or (<= (+ c w) col) (<= (+ col width) c))))
                                         (:columns @rexx-list))) "Invalid or overlapping list column")
                   (swap! rexx-list update :columns conj [label col width]))
    "LISTDISPLAY" (display! ctx x y z)
    "LISTCURSOR" (swap! rexx-list assoc :focus (number-in x 1 Integer/MAX_VALUE))
    ("LISTUP" "LISTDOWN") (do (p/check (:total @rexx-list) "Call LISTDISPLAY first")
                              (swap! rexx-list move-page (if (= f "LISTUP") -1 1)))
    "LISTSELECT" nil)
  (str (if (= f "LISTSELECT") (:selected @rexx-list) 0)))
