;; login.clj — Declarative sign-on panels. See CMS-GRID.md.
(ns esa390.login
  (:require [esa390.commands :as commands] [esa390.panel-stream :as ps] [esa390.subsystem3270 :as t]
            [clojure.string :as s] [esa390.assets :as assets]))


(defn ^{:static true :edit "2026-12-21"} template
  "Reads the editable teaching-system login definition packaged with the VM."
  [] (assets/text "CMS/panels/VMLOGIN.PANEL"))


(defn ^{:static true :edit "2026-12-21"} panel
  "Accepts only two input fields and rejects executable bindings or password transformations."
  [source]
  (let [{:keys [fields bindings clock]} (ps/parse-source (or source (template)))
        inputs (into {} (for [f fields :when (:input f)] [(:id f) f]))
        u (inputs "USER") p (inputs "PASS")]
    (ps/check (and (empty? bindings) (= #{"USER" "PASS"} (set (keys inputs)))
                   (= 8 (:width u)) (:cursor u) (not (:hidden u)) (:hidden p)
                   (<= 12 (:width p) 54) (not (get (:xa p) 227))
                   (every? #(and (empty? (:text %)) (not (:numeric %))) [u p]))
              "Require FIELD USER width 8 CURSOR and FIELD PASS width 12-54 HIDDEN")
    ;; Preserve older custom layouts that already use the clock area.
    (let [built (if (or (some? clock) (some #(= "HOSTCLOCK" (:id %)) fields))
                  (ps/build fields)
                  (try (ps/build (conj fields ps/clock-field))
                       (catch clojure.lang.ExceptionInfo _ (ps/build fields))))]
      (update (assoc built :vm-login true) :inputs #(hash-map :user (% "USER") :pass (% "PASS"))))))


(defn ^{:static true :edit "2026-12-24"} session-panel
  "Validate a saved logon definition on use. Preserve the snapshot and use the bundled screen if it is incompatible."
  [source]
  (if (nil? source)
    (panel nil)
    (try
      (panel source)
      (catch Exception e
        (binding [*out* *err*]
          (println "3270: saved login panel rejected. Using VMLOGIN.PANEL." (.getName (class e))))
        (panel nil)))))


(defn ^{:static true :edit "2026-12-21"} ask!
  "Exchanges a local 3270 stream and its AID response. Clear cancels without submitting."
  [driver panel preset]
  (let [state (atom (t/write-stream (t/blank) (:stream panel)))
        input (fn [action & args] (apply swap! state (case action :text t/type-text :move t/move
                                                       :backspace t/backspace :press t/press :tab t/tab) args))]
    (try
      (when preset (input :text preset) (when (< (count preset) 8) (input :tab)))
      (driver #(deref state) input nil)
      (when-let [reply (:reply @state)]
        (let [r (t/panel-result panel reply)]
          (when (= :enter (:key r)) (:values r))))
      (finally (reset! state nil)))))


(defn ^{:static true :edit "2026-12-21"} password!
  "Collects a non-display credential through a 3270 field, then clears the temporary array."
  [driver f]
  (let [panel (t/build-panel [{:row 8 :col 12 :width 40 :text "ES9000   /   Password"}
                              {:row 11 :col 12 :width 54 :id :pass :cursor true :input true :hidden true :xa {194 15}}
                              {:row 16 :col 12 :width 46 :text "ENTER Confirm    ESC Cancel"}])]
    (when-let [values (ask! driver panel nil)]
      (let [chars (.toCharArray (get values :pass ""))]
        (try (f chars) (finally (java.util.Arrays/fill chars (char 0))))))))


(defn ^{:static true :edit "2026-12-28"} new-password!
  "Ask for two hidden values. Never run the setter after cancellation or mismatch."
  [driver uid accept]
  (loop [message "Use 12 to 54 characters"]
    (let [panel (t/build-panel
                  [{:row 6 :col 12 :width 55 :text (str "ES9000   /   Password   " uid)}
                   {:row 8 :col 12 :width 55 :text "New password"}
                   {:row 9 :col 12 :width 54 :id :new :cursor true :input true :hidden true :xa {194 15}}
                   {:row 11 :col 12 :width 55 :text "Confirm password"}
                   {:row 12 :col 12 :width 54 :id :confirm :input true :hidden true :xa {194 15}}
                   {:row 15 :col 12 :width 55 :text message}
                   {:row 17 :col 12 :width 55 :text "TAB Next field    ENTER Save    ESC Cancel"}])]
      (when-let [v (ask! driver panel nil)]
        (let [a (get v :new "") b (get v :confirm "")]
          (cond
            (not= a b) (recur "Passwords do not match. Please try again.")
            (< (count a) 12) (recur "Password too short. Use 12 to 54 characters.")
            :else (let [chars (.toCharArray a)]
                    (try (accept chars)
                         (finally (java.util.Arrays/fill ^chars chars (char 0)))))))))))


(defn ^{:static true :edit "2026-12-21"} anonymous
  "Handle a single public CP query without creating a VM or calling a privileged dispatcher."
  [line]
  (let [cmd (s/replace (s/upper-case (s/trim line)) #"^CP\s+" "")]
    (case cmd
      ("" "LOGIN" "LOGON" "LOGOFF") nil
      "HELP" "QUERY SYSTEM   QUERY TIME   QUERY USERID   LOGON"
      ("Q SYSTEM" "QUERY SYSTEM") "ES9000 VM/CP"
      ("Q TIME" "QUERY TIME") (str (java.time.LocalTime/now (esa390.GuestClock/clock)))
      ("Q USERID" "QUERY USERID") "NOT LOGGED ON"
      (if (commands/cp-line? cmd) "RC 8 AUTHENTICATION REQUIRED" "RC -3 UNKNOWN CP COMMAND"))))


(defn ^{:static true :edit "2026-12-21"} credentials!
  "Enter the promptless CP screen only on a completely empty VM logon. LOGON restores the mask."
  [driver panel preset]
  (loop [message nil preset preset]
    (if message
      (let [screen (t/build-panel [{:row 2 :col 2 :width 76 :text message}
                                   {:row 23 :col 2 :width 76 :id :line :input true :cursor true}])
            v (ask! driver screen nil)]
        (recur (when v (anonymous (get v :line ""))) nil))
      (when-let [v (ask! driver panel preset)]
        (if (and (:vm-login panel) (s/blank? (:user v)) (empty? (:pass v)))
          (recur "" nil) v)))))
