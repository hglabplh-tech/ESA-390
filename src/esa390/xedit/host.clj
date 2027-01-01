;; host.clj — CMS file access of the editor.
;; MAINTENANCE.md
(ns esa390.xedit.host
  (:require [esa390.xedit.filelist :as fl] [esa390.xedit.core :as x] [esa390.xedit.panel :as panel] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-20"} file-id
  "Determines name, type and disk."
  [arg & [default]]
  (let [[a b c d] (s/split (s/upper-case (s/trim arg)) #"[ ,]+")
        id (str a " " (or b "DATA") " " (s/replace (or c default "A") #"^([A-Z])1$" "$1"))]
    (x/check (and (nil? d) (re-matches #"[A-Z0-9$#@]{1,8} [A-Z0-9$#@]{1,8} [A-Z]" id))
             "XEDIT filename filetype mode") id))


(defn ^{:static true :edit "2026-12-20"} reply
  "Formats the editor’s feedback."
  [e rc] {:rc rc :message (or (:message e) "CMS Ready")})


(def ^:dynamic *loading-profile* false)


(defn ^{:static true :edit "2026-12-22"} load-pf
  "Overlay the account profile after PROFILE.XEDIT and when returning to an older buffer."
  [host e]
  (if-let [bindings (and e (:pf-profile host) ((:pf-profile host) (if (:directory e) :filelist :xedit)))]
    (assoc-in e [:settings :pf] (if (:directory e) (fl/safe-profile bindings) bindings)) e))


(defn ^{:static true :edit "2026-12-22"} creation-options
  "Parse new CMS record attributes and the profile switch before changing the editor ring."
  [options]
  (let [text (-> (or options "") s/upper-case s/trim
                 (s/replace #"\)$" "") (s/replace #"\s*=\s*" "=") s/trim)
        put (fn [m k v]
              (x/check (not (contains? m k)) (str "Duplicate " (s/upper-case (name k))))
              (assoc m k v))
        length-option (fn [m digits]
                        (let [n (parse-long digits)]
                          (x/check (and n (<= 1 n 65535)) "LRECL 1..65535")
                          (put m :lrecl n)))]
    (loop [left text result {}]
      (if (empty? left) result
        (let [[token & more] (s/split left #"\s+" 2)
              [_ key value] (re-matches #"(RECFM|LRECL|W|WI|WID|WIDT|WIDTH)=(.+)" token)
              pair? (#{"RECFM" "LRECL" "W" "WI" "WID" "WIDT" "WIDTH"} token)
              [value rest] (if pair? (s/split (or (first more) "") #"\s+" 2)
                               [value (first more)])
              next-options
              (cond
                (#{"UTF8" "UTF-8"} token) (assoc result :storage-encoding "UTF-8")
                (#{"NOPROF" "NOPROFILE"} token) (assoc result :noprof true)
                (#{"W" "WI" "WID" "WIDT" "WIDTH"} (or key token))
                (let [n (when (re-matches #"[0-9]+" (or value "")) (parse-long value))]
                  (x/check (and n (<= 1 n 65535)) "WIDTH 1..65535")
                  (put result :width n))
                (= "RECFM" (or key token))
                (let [[_ fmt digits] (re-matches #"([FV])([0-9]+)?" (or value ""))]
                  (x/check fmt "Use RECFM F or V, optionally followed by a length")
                  (cond-> (put result :recfm fmt) digits (length-option digits)))
                (= "LRECL" (or key token))
                (do (x/check (re-matches #"[0-9]+" (or value "")) "LRECL 1..65535")
                    (length-option result value))
                :else (x/fail 5 (str "Unknown XEDIT option " token)))]
          (recur (or rest "") next-options))))))


(defn ^{:static true :edit "2026-12-20"} open!
  "Loads or creates the file buffer and initializes macros."
  [{:keys [getbuf putbuf readfile macro] :as host} arg]
  (let [[spec options] (s/split arg #"\s+\(" 2) id (file-id spec (:default-mode host)) old (getbuf)
        opts (creation-options options) attrs (dissoc opts :noprof :width)
        ring (if old (conj (:ring old []) (dissoc old :ring)) [])]
    (x/check (not-any? #(= id (:id %)) ring) "Already open. Use NEXTFILE")
    (let [content (readfile id)
          _ (x/check (or (nil? content) (empty? attrs)) "UTF8, RECFM and LRECL creation options require a new file.")
          e (merge (x/init id content) attrs (select-keys opts [:width]) (when (some? content) (when-let [f (:attributes host)] (f id))) {:ring ring})]
      (when (:width e)
        (x/check (every? #(<= (count %) (:width e)) (:lines e)) "WIDTH too small for existing records"))
      ((:reload host))
      (putbuf e)
      (when-not (:noprof opts) (binding [*loading-profile* true] (macro "PROFILE" nil true)))
      (putbuf (load-pf host (getbuf)))
      (reply (getbuf) 0))))


(defn ^{:static true :edit "2026-12-20"} close!
  "Close the active buffer."
  [{:keys [putbuf list-files] :as host} e]
  (let [ring (:ring e) prev (when (seq ring) (assoc (peek ring) :ring (pop ring)))
        prev (if (:directory prev)
               (try (fl/refresh-buffer prev (list-files (:directory prev)) "Returned to FILELIST")
                    (catch Exception ex (fl/refresh-buffer prev [] (.getMessage ex))))
               prev)]
    (putbuf (load-pf host prev))))


(defn ^{:static true :edit "2026-12-20"} save!
  "Write the buffer on the CMS disk."
  [{:keys [putbuf readfile writefile] :as host} e arg quit]
  (let [id (if (empty? arg) (:id e) (file-id arg)) data (x/contents e)]
    (when (not= (readfile id) (when (= id (:id e)) (:original e)))
      (x/fail 12 "File changed on disk or target exists. Save under a new name."))
    (when-let [msg (x/overflow e)] (x/fail 12 msg))
    (if-let [f (:write-records host)] (f id data (select-keys e [:lrecl :recfm :storage-encoding])) (writefile id data))
    (when (s/ends-with? id " XEDIT A") ((:reload host)))
    (if quit (close! host e)
      (putbuf (assoc e :id id :original data :alter 0 :message (str id " saved"))))))


(defn ^{:static true :edit "2026-12-20"} split-command
  "Separate command word and operand."
  [line]
  (let [v (s/triml line) [cmd arg] (s/split v #"\s" 2)]
    (cond (re-find #"^[-+/:.\d]" v) ["LOCATE" v]
          (re-find #"(?i)^c(?:hange)?[/#!%]" v) ["CHANGE" (s/replace-first v #"(?i)^c(?:hange)?" "")]
          (re-find #"(?i)^(ALL|SCHANGE)/" v) (let [j (.indexOf v "/")] [(s/upper-case (subs v 0 j)) (subs v j)])
          :else [(s/upper-case cmd) (or arg "")])))


(defn ^{:static true :edit "2026-12-20"} issue!
  "Directs the command to the editor, macro, or file service."
  [{:keys [getbuf putbuf macro cms readfile] :as host} line vars]
  (try
    (let [e (assoc (or (getbuf) (x/fail -3 "XEDIT not active")) :message "")
          [op arg] (split-command line)
          store (fn [new]
                  (when (and (seq (:pending e)) (not (#{"PFX" "PREFIX"} op))
                             (not= (:lines e) (:lines new)))
                    (x/fail 5 "Resolve pending prefixes or RESET first"))
                  (putbuf (assoc new :last line)))
          update-lines #(store (x/edited e %))]
      (if (:directory e)
        (fl/issue! (assoc host :close #(close! host %) :open #(cms (str "XEDIT " %))) line)
        (case op
        "" (putbuf e)
        ("C" "CC") (if (seq arg) (update-lines (x/command e op arg vars))
                       (or (macro op nil true) (issue! host (str "PFX " (max 1 (:pos e)) " " op) vars)))
        "LOAD" (open! host arg)
        "CMDLINE" (putbuf e)
        "EDIT" (putbuf (assoc e :message "Edit text directly. Home returns to command line."))
        "=" (do (x/check (seq (:last e)) "No previous command") (issue! host (:last e) vars))
        ("X" "XEDIT") (open! host arg)
        ("NEXTFILE" "F2") (let [r (:ring e)] (x/check (seq r) "Only one file")
                           (putbuf (load-pf host (assoc (first r) :ring (conj (subvec r 1) (dissoc e :ring))))))
        ("SAVE" "S") (save! host e arg false)
        ("FILE" "FF") (save! host e arg true)
        "CANCEL" (issue! host (if (= "CONFIRM" (s/upper-case arg)) "QQUIT" "QUIT") vars)
        ("QUIT" "QQUIT") (do (when (and (= op "QUIT") (x/dirty? e))
                               (x/fail 12 "Unsaved changes. FILE saves. QQUIT discards."))
                             (close! host e))
        "SET" (let [next (x/settings e arg)]
                (when (and (x/pf-setting? arg) (:save-pf! host) (not *loading-profile*))
                  ((:save-pf! host) :xedit (get-in next [:settings :pf])))
                (store next))
        "OUTPUT" (let [lines (:last-output e) n (min (max 0 (dec (count lines))) (inc (:output-index e -1)))]
                   (store (assoc e :output-index n :message (or (get lines n) "No command output"))))
        ("Q" "QUERY") (if (re-matches #"(?i)PF(?:\s+[0-9]{1,2})?" arg)
                        (let [lines (x/pf-query e arg)]
                          (store (assoc e :last-output lines :output-index 0
                                         :message (str (first lines) (when (> (count lines) 1) "  (OUTPUT for more)")))))
                        (if (= "MACROS" (s/upper-case arg))
                        (putbuf (assoc e :message (str "191 A: " (s/join " " ((:macros host))))))
                        (if (empty? arg) (issue! host "QUIT" vars) (store (x/command e op arg vars)))))
        "RELOAD" (do ((:reload host)) (issue! host "QUERY MACROS" vars))
        "RESET" (putbuf (dissoc e :pending))
        ("PREFIX" "PFX") (let [pairs (s/split (s/trim arg) #"\s+")]
                           (x/check (even? (count pairs)) "PFX line code ...")
                           (update-lines (panel/prefix e (map (fn [[i c]] [(x/number i) c]) (partition 2 pairs)))))
        "GET" (update-lines (x/insert e (x/records (or (readfile (file-id arg)) (x/fail 28 "File missing")))))
        "MACRO" (let [[name args] (s/split arg #"\s+" 2)] (macro (s/upper-case name) args false))
        ("CMS" "COMMAND") (let [r ((if (= op "COMMAND") (:command host) cms) arg)] (when (getbuf) (putbuf (assoc (getbuf) :message (str r))))
                            {:rc (get r :rc 0)})
        (try (let [next (x/command e op arg vars)]
               (if (#{"UNDO" "REDO"} op) (store next) (update-lines next)))
             (catch Exception err
               (if (= 1 (:rc (ex-data err))) (macro op (not-empty arg) false) (throw err)))))))
    (catch Exception ex
      (when (getbuf) (putbuf (assoc (getbuf) :message (.getMessage ex))))
      {:rc (or (:rc (ex-data ex)) 8) :message (.getMessage ex)})))
