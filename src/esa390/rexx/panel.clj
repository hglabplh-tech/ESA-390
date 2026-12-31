;; panel.clj — REXX Panel Dialogue.
;; MAINTENANCE.md
(ns esa390.rexx.panel
  "REXX host environment using the same 3270 field builder and AID decoder as guest panels."
  (:require [esa390.panel-stream :as ps] [esa390.subsystem3270 :as t] [esa390.rexx.parse :as p] [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-21"} filled
  "Order nonblank visible inputs by row, reversing columns only for REXX."
  [fields values rtl?]
  (vec (for [{:keys [id text input hidden]} (sort-by (juxt :row #(if rtl? (- (:col %)) (:col %))) fields)
             :let [v (get values id text)] :when (and input (not hidden) (not (s/blank? v)))] v)))


(defn ^{:static true :edit "2026-12-20"} issue
  "Executes the ADDRESS-PANEL command."
  [{:keys [panel-styles panel-fields panel-keys panel-return vars panel-io read-file write-file]} line]
  (let [[op arg] (s/split (s/triml line) #"\s+" 2)
        target (second (re-matches #"(?i)SET\s+RETURN\s+DATA\s+(\S+)\s*" line))
        cmd (if target "RETURN-DATA" (s/upper-case op))
        load! (fn [spec]
                (let [id (ps/file-spec spec "STREAM")
                      panel (ps/decode (p/check (read-file id) (str "Missing " id)))]
                  (reset! panel-fields (:fields panel)) (reset! panel-keys (:bindings panel))))]
    (case cmd
      "RETURN-DATA" (reset! panel-return
                            (when-not (= "OFF" (s/upper-case target))
                              (let [stem (p/stem-name target)]
                                (p/check (not (#{"PANEL." "FIELD." "MODIFIED."} stem)) "Reserved panel stem")
                                stem)))
      ("CLEAR" "RESET") (do (reset! panel-styles {}) (reset! panel-fields []) (reset! panel-keys {}))
      ("COMPILE" "DECODE") (ps/convert! read-file write-file cmd arg)
      ("LOAD" "STREAM") (load! arg)
      "SAVE" (write-file (ps/file-spec arg "STREAM") (ps/encode {:fields @panel-fields :bindings @panel-keys}))
      "KEY" (swap! panel-keys ps/bind-key arg)
      "SET" (let [[name value] (s/split arg #"\s" 2)
                  id (s/upper-case name)
                  fs (mapv #(if (= id (:id %)) (assoc % :text (ps/printable (or value ""))) %) @panel-fields)]
              (p/check (some #(and (= id (:id %)) (not (:input %))) fs) "Unknown OUTPUT")
              (ps/build fs) (reset! panel-fields fs))
      ("CLOCK" "ACTDATE" "OPT" ")OPT")
      (let [setting (ps/clock-option cmd arg)
            current (filterv #(not= ps/clock-field %) @panel-fields)
            fields (case setting "ON" (conj current ps/clock-field) "OFF" current
                         (throw (ex-info "Use CLOCK ON or CLOCK OFF" {})))]
        (ps/build fields)
        (reset! panel-fields fields))
      "ATTR" (swap! panel-styles ps/define-style arg)
      ("FIELD" "TEXT" "TITLE" "OUTPUT")
      (let [v (conj @panel-fields (ps/styled @panel-styles cmd arg))]
        (ps/build v)
        (reset! panel-fields v))
      ("SHOW" "DISPLAY")
      (let [_ (when-let [stem (some-> panel-return deref)] (p/collect! vars stem [] false))
            _ (when (seq arg) (load! arg))
            fields @panel-fields
            _ (p/check (and panel-io (seq fields)) "Panel unavailable or empty")
            panel (t/build-panel fields)
            {:keys [key cursor values]} (t/panel-result panel (panel-io panel fields))
            keyname (s/upper-case (name key))]
        (doseq [stem ["PANEL." "FIELD." "MODIFIED."]] (p/assign vars stem nil))
        (doseq [[k v] {"AID" keyname "PANEL.KEY" keyname "PANEL.COMMAND" (get @panel-keys keyname "")
                       "PANEL.ROW" (if cursor (inc (quot cursor 80)) 0)
                       "PANEL.COL" (if cursor (inc (mod cursor 80)) 0)}]
          (p/assign vars k v))
        (doseq [{:keys [id text input]} fields :when input]
          ;; Panel IDs are literal keys even when a REXX variable has the same name.
          (swap! vars assoc (str "FIELD." id) (str (get values id text))
                            (str "MODIFIED." id) (if (contains? values id) "1" "0")))
        (when-let [stem (some-> panel-return deref)]
          (p/collect! vars stem (filled fields values true) false)))
      (throw (ex-info "Unknown panel operation" {})))
    {:rc 0}))


(defn ^{:static true :edit "2026-12-20"} text-dialog
  "Simulates field input and AID key in text operation."
  [screen terminal fields]
  (doseq [row (t/display (screen))] (println row))
  (doseq [{:keys [input id row col width hidden]} fields :when input]
    (print (str id "> ")) (flush)
    (let [v (if hidden
              (let [c (p/check (System/console) "Hidden fields require a real console")
                    chars (.readPassword c "" (object-array 0))]
                (when chars (try (String. chars) (finally (java.util.Arrays/fill ^chars chars (char 0))))))
              (read-line))]
      (p/check (and v (<= (count v) width)) "End of input or field too long")
      (when (seq v)
        (terminal :move (- (+ (* 80 (dec row)) (dec col)) (:cursor (screen))))
        (terminal :text v))))
  (print "AID [ENTER]> ") (flush)
  (let [v (read-line)]
    (terminal :press (if (s/blank? v) :enter (keyword (s/lower-case v))))))
