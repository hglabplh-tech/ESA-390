;; FILELIST.md — Interactive CMS directory, selection, drafts and configurable keys.
(ns esa390.xedit.filelist
  (:require [esa390.keyboard :as kb] [clojure.string :as s] [esa390.subsystem3270 :as t]
            [esa390.xedit.core :as x] [esa390.xedit.panel :as p]))


(def page-size 19)


(def default-pf {1 "HELP" 3 "QUIT" 4 "CMDLINE" 5 "XEDIT" 6 "ERASE" 7 "BACKWARD" 8 "FORWARD"})


(defn ^{:static true :edit "2026-12-28"} safe-profile
  "Repair legacy destructive paging keys without changing other editor profiles."
  [bindings]
  (let [legacy? (fn [n] (re-matches #"(?i)\s*(?:(?:CMS|COMMAND)\s+)?(?:ER|ERASE|DELETE)(?:\s+.*)?\s*" (get bindings n "")))]
    (cond-> bindings
      (legacy? 7) (assoc 7 "BACKWARD")
      (legacy? 8) (assoc 8 "FORWARD")
      (and (legacy? 7) (not (contains? bindings 6))) (assoc 6 "ERASE")
      (and (legacy? 7) (= "REFRESH" (get bindings 5))) (assoc 5 "XEDIT"))))


(def local-commands
  #{"QUIT" "QQUIT" "EXIT" "HELP" "CMDLINE" "REFRESH" "TOP" "BOTTOM" "UP" "DOWN"
    "NEXT" "FORWARD" "BACKWARD" "SET" "QUERY" "MSG" "RESET" "OUTPUT"})


(defn ^{:static true :edit "2026-12-22"} select-row
  "Keep a real selection visible, moving the viewport only at its edge."
  [e n]
  (let [size (count (:lines e)) pos (if (zero? size) 0 (min size (max 1 n)))
        top (min (max 1 (- (inc size) page-size)) (max 1 (:top e 1)))]
    (assoc e :pos pos :top (cond (zero? pos) 1 (< pos top) pos (>= pos (+ top page-size)) (- (inc pos) page-size) :else top))))


(defn ^{:static true :edit "2026-12-22"} view
  "Create a full-screen directory, keeping the previous buffer in its ring."
  [old spec ids]
  (let [e (x/init (str "FILE LIST " spec) (s/join "\n" ids))]
    (-> e (assoc :directory spec :date-view (meta ids) :lines (vec ids) :top 1 :prefixes {} :command-draft ""
                 :ring (if old (conj (:ring old []) (dissoc old :ring)) []))
        (assoc-in [:settings :pf] default-pf)
        (select-row 1))))


(defn ^{:static true :edit "2026-12-22"} row-id
  "Return the file identity at a physical row, or nil on non-file rows."
  [e row]
  (when (<= 2 row 20) (get (:lines e) (+ (dec (:top e)) (- row 2)))))


(defn ^{:static true :edit "2026-12-22"} cursor-row
  "Map the screen cursor to a directory row, retaining the selection on the command line."
  [e screen]
  (let [r (quot (:cursor screen) 80)]
    (if (row-id e r) (+ (:top e) (- r 2)) (:pos e))))


(defn ^{:static true :edit "2026-12-22"} key-legend
  "Pack current PF assignments in the footer; QUERY PF shows complete commands."
  [e]
  (x/pf-legend e))


(defn- ^{:static true :edit "2026-12-27"} prefix-width
  "Keep input, cursor navigation and protected columns aligned on the 80-column screen."
  [e]
  (if-let [v (:date-view e)] (if (:all? v) 7 28) 40))


(defn ^{:static true :edit "2026-12-22"} render
  "Draw protected filenames, editable prefixes, status, command line and current PF legend."
  [e]
  (let [r (if (and (pos? (:pos e)) (not (:focus-command e))) (+ 2 (- (:pos e) (:top e))) 22)
        col (if (= r 22) 6 1)
        {:keys [dates all?]} (:date-view e)
        width (prefix-width e)]
    (assoc (t/write-stream (t/blank)
      (concat [245 194]
              (p/field 0 0 40 79 (format "%-40.40s %d files  Row %d/%d" (:id e) (x/size e) (:pos e) (x/size e)))
              (p/field 1 0 32 79 (if dates (str (format (str "%-" (inc width) "s") "Prefix") "Filename Filetype M RECFM LRECL Last changed (UTC) " (when all? "Created (UTC)"))
                                             "Prefix command                           Filename  Filetype  Mode"))
              (mapcat (fn [r]
                        (if-let [id (row-id e r)]
                          (concat (p/field r 0 0 width (get (:prefixes e) id ""))
                                  (p/field r (inc width) (if (= id (get (:lines e) (dec (:pos e)))) 40 32)
                                           (- 78 width) (if dates
                                             (let [[u c recfm lrecl] (dates id)]
                                               (str (apply format "%-8s %-8s %s " (s/split id #" "))
                                                    (format "%-9s " (str recfm " " lrecl))
                                                    (format "%-20s" u) (when all? (str " " c))))
                                             (apply format "%-9s %-9s %s" (s/split id #" ")))))
                          (p/field r 0 32 79 ""))) (range 2 21))
              (p/field 21 0 40 79 (:message e))
              (p/field 22 0 32 4 "===>") (p/field 22 5 0 74 (:command-draft e))
              [17] (t/address (+ (* r 80) col)) [19]
              (p/field 23 0 32 79 (key-legend e))))
      :filelist e :status-clock true)))


(defn ^{:static true :edit "2026-12-22"} capture
  "Save edited prefix and command fields by file ID, including across scrolling."
  [e screen]
  (let [rows (t/display screen)]
    (-> (reduce (fn [buf r]
                  (if-let [id (and (odd? (get (:fields screen) (* 80 r) 0)) (row-id e r))]
                    (let [v (s/trim (subs (rows r) 1 (inc (prefix-width e))))]
                      (if (seq v) (assoc-in buf [:prefixes id] v) (update buf :prefixes dissoc id)))
                    buf)) e (range 2 21))
        (assoc :command-draft (s/trim (subs (rows 22) 6)) :focus-command (= 22 (quot (:cursor screen) 80))
               :row-focused? (boolean (row-id e (quot (:cursor screen) 80))))
        (select-row (cursor-row e screen)))))


(defn ^{:static true :edit "2026-12-22"} navigate
  "Handle cursor travel and scrolling, preserving unsubmitted prefix drafts."
  [screen delta]
  (let [e (:filelist screen) r (quot (:cursor screen) 80) c (mod (:cursor screen) 80)
        e (capture e screen)
        page? (>= (abs delta) page-size)
        target (if (and (= r 22) (not page?))
                 (if (neg? delta) (min (x/size e) (+ (:top e) (dec page-size))) (:top e))
                 (+ (:pos e) delta))
        e (assoc (select-row (if page? (update e :top + delta) e) target) :focus-command false)
        v (render e)]
    (if (zero? (:pos e)) v
      (assoc v :cursor (+ (* 80 (+ 2 (- (:pos e) (:top e)))) (if (<= 1 c (prefix-width e)) c 1))))))


(defn ^{:static true :edit "2026-12-22"} stroke
  "Handle edit/navigation keys without allowing edits to the protected filename columns."
  [screen key text shift]
  (let [r (quot (:cursor screen) 80) c (mod (:cursor screen) 80)
        cmd? (= r 22) lo (if cmd? 6 1) hi (if cmd? 79 (prefix-width (:filelist screen)))
        input? (and (or cmd? (row-id (:filelist screen) r)) (<= lo c hi))
        at #(assoc screen :cursor (+ (* r 80) %))]
    (case (kb/key-code key)
      :UP (navigate screen -1)
      :DOWN (navigate screen 1)
      :PAGE-UP (navigate screen (- page-size))
      :PAGE-DOWN (navigate screen page-size)
      :HOME (assoc screen :cursor 1766)
      :END (if input? (at (min hi (+ lo (count (s/trimr (subs ((t/display screen) r) lo (inc hi))))))) screen)
      :LEFT (at (max lo (dec c)))
      :RIGHT (at (min hi (inc c)))
      :TAB (if shift
          (let [prev (if cmd? (min 20 (+ 1 (count (:lines (:filelist screen))) (- (dec (:top (:filelist screen))))))
                       (dec r))]
            (if (and (>= prev 2) (row-id (:filelist screen) prev))
              (assoc screen :cursor (+ (* 80 prev) 1)) (assoc screen :cursor 1766)))
          (t/tab screen))
      :BACKSPACE (if (and input? (> c lo)) (p/edit-key (at (dec c)) :delete) screen)
      :DELETE (if input? (p/edit-key screen :delete) screen)
      :text (if input? (t/type-text screen (subs text 0 (min (count text) (inc (- hi c))))) screen)
      screen)))


(defn ^{:static true :edit "2026-12-22"} refresh-buffer
  "Rescan files, keeping the selected ID where possible, and discard drafts for removed IDs."
  [e ids msg]
  (let [e (assoc e :date-view (meta ids)) ids (vec ids) selected (get (:lines e) (dec (:pos e))) index (.indexOf ids selected)]
    (-> e (assoc :lines ids :original (s/join "\n" ids) :message msg)
        (update :prefixes #(select-keys % ids))
        (select-row (if (neg? index) (:pos e) (inc index))))))


(defn ^{:static true :edit "2026-12-22"} pf-command
  "Return a local PF action or a row-relative command for the selected file."
  [e key]
  (let [cmd (get-in e [:settings :pf key] "") op (s/upper-case (first (s/split cmd #"\s+" 2)))]
    (cond (or (s/blank? cmd) (local-commands op) (re-find #"(?i)^(CP|CMS|COMMAND)\s+" cmd)) cmd
          (or (not (:row-focused? e)) (:focus-command e) (zero? (:pos e))) "MSG Place cursor on a file row"
          (#{"ERASE" "ER" "DELETE"} op) "ASKERASE"
          :else (str "PFX " (:pos e) " " cmd))))


(defn ^{:static true :edit "2026-12-22"} set-key
  "Accept SET PF 5, SET PF5, SET 'PF5', and SET F5 forms; OFF unbinds."
  [e arg]
  (update-in (x/set-pf e arg) [:settings :pf] safe-profile))


(defn ^{:static true :edit "2026-12-22"} prefix-command
  "Insert the full selected CMS file ID after the verb; accept legacy star and COPY parentheses."
  [id raw]
  (let [[verb tail] (s/split (s/trim raw) #"\s+" 2)
        op (s/upper-case verb)
        op (get {"X" "XEDIT" "E" "XEDIT" "ER" "ERASE"} op op)
        tail (s/trim (s/replace-first (or tail "") #"^\*(?:\s+|$)" ""))
        tail (if (and (#{"COPY" "COPYFILE" "RENAME" "REN"} op) (s/starts-with? tail "("))
               (s/replace (subs tail 1) #"\)\s*$" "") tail)]
    (x/check (seq op) "Empty prefix command")
    (str op " " (when (seq id) id) (when (seq tail) (str " " tail)))))


(defn ^{:static true :edit "2026-12-22"} result-text
  "Summarize command output for the status row; preserve complete output for OUTPUT."
  [result]
  (let [lines (cond (map? result) (or (seq (:output result)) (seq (get-in result [:response :output]))
                                     (when (:message result) [(:message result)]) [(str (select-keys result [:rc :id :name :message :result :error]))])
                    (string? result) (s/split-lines result)
                    (sequential? result) (map str result)
                    :else [(str result)])]
    (vec (take 500 (mapcat #(or (seq (re-seq #".{1,79}" (str %))) [""]) lines)))))


(defn ^{:static true :edit "2026-12-22"} issue!
  "Run a directory command, binding prefixes to exact file IDs and refreshing after completion."
  [{:keys [putbuf getbuf list-files command close open macro execute-file save-pf!]} line]
  (let [original (getbuf)
        pending (:erase-target original)
        e (dissoc original :erase-target)
        [raw arg] (s/split (s/trim line) #"\s+" 2) op (s/upper-case raw)
        arg (or arg "")
        store #(putbuf (assoc % :command-draft "" :focus-command (boolean (:focus-command %))))
        move #(store (select-row e %))
        page (fn [delta] (store (select-row (update e :top + delta) (+ (:pos e) delta))))
        count-arg #(x/amount (not-empty arg) 1)
        refresh (fn [buf msg] (store (refresh-buffer buf (list-files (:directory buf)) msg)))
        perform (fn [buf cmd selected]
                  (store buf)
                  (let [result (if (and selected (re-find #"(?i)^EXEC\s" cmd))
                                 (execute-file selected (s/trim (subs cmd (count (str "EXEC " selected)))))
                                 (command cmd))
                        current (getbuf)
                        output (result-text result)
                        rc (if (map? result) (or (:rc result) 0) 0)]
                    (if (and current (:directory current) (= (:directory current) (:directory buf)))
                      (do (refresh (assoc current :last-output output :output-index -1)
                                   (str "RC " rc (when (seq output) (str " " (first output)))))
                          {:rc rc :output output :message (:message (getbuf))})
                      result)))]
    (when pending (putbuf e))
    (case op
      "ASKERASE" (let [id (get (:lines e) (dec (:pos e)))]
                   (x/check (and id (:row-focused? e) (not (:focus-command e))) "Place cursor on a file row")
                   (store (assoc e :erase-target id :focus-command true
                                   :message (str "Erase " id "? Type YES and Enter. Any other command cancels."))))
      "YES" (do (x/check (and pending (= pending (get (:lines e) (dec (:pos e))))
                              (s/blank? arg) (some #{pending} (list-files (:directory e))))
                         "No matching erase request")
                (perform (update e :prefixes dissoc pending) (str "ERASE " pending) pending))
      "" (store e)
      ("QUIT" "QQUIT" "EXIT") (close e)
      "CMDLINE" (store (assoc e :focus-command true))
      "MSG" (store (assoc e :message arg))
      "HELP" (store (assoc e :message "PF5 XEDIT; PF6 ERASE (confirm); PF7 Up; PF8 Down; QUERY PF"))
      "SET" (let [next (set-key e arg)]
              (when save-pf! (save-pf! :filelist (get-in next [:settings :pf])))
              (store next))
      "QUERY" (if (re-matches #"(?i)PF(?:\s+[0-9]{1,2})?" arg)
                (let [lines (x/pf-query e arg)]
                  (store (assoc e :last-output lines :output-index 0 :message (str (first lines) "  (OUTPUT for more)"))))
                (perform e line nil))
      "OUTPUT" (let [lines (:last-output e) n (min (max 0 (dec (count lines))) (inc (:output-index e -1)))]
                 (store (assoc e :output-index n :message (or (get lines n) "No command output"))))
      "RESET" (store (assoc e :prefixes {} :message "Prefix drafts cleared"))
      "REFRESH" (refresh e "Refreshed")
      "TOP" (move 1)
      "BOTTOM" (move (x/size e))
      ("DOWN" "NEXT") (move (+ (:pos e) (count-arg)))
      "UP" (move (- (:pos e) (count-arg)))
      "FORWARD" (page (* page-size (count-arg)))
      "BACKWARD" (page (- (* page-size (count-arg))))
      "MACRO" (let [[name args] (s/split arg #"\s+" 2)] (macro (s/upper-case name) args false))
      "PFX" (let [[n prefix] (s/split arg #"\s+" 2)
                  id (get (:lines e) (dec (x/number n)))]
              (x/check (and id (seq prefix)) "Select a file row first")
              (x/check (some #{id} (list-files (:directory e))) "File no longer listed")
              (try (perform (-> e (select-row (x/number n)) (assoc :focus-command false) (update :prefixes dissoc id))
                            (prefix-command id prefix) id)
                   (catch Exception ex (store e) (throw ex))))
      ;; Old directory macros remain usable with their explicit file IDs.
      "FLERASE" (perform e (str "ERASE " arg) nil)
      "FLTYPE" (perform e (str "TYPE " arg) nil)
      "FLCOPY" (let [[_ src dst] (re-matches #"(.+?)\s+\*\s+\(([^)]+)\)?" arg)]
                 (x/check (and src dst (some #{src} (:lines e))) "Invalid copy")
                 (perform e (str "COPY " src " " dst) nil))
      ("X" "XEDIT") (open arg)
      ("CMS" "COMMAND") (perform e arg nil)
      (perform e line nil))))
