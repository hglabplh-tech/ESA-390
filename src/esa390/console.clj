;; console.clj — CP text console.
;; MAINTENANCE.md
(ns esa390.console
  "Trusted local operator console with explicit CP and guest modes."
  (:require [esa390.host-io :as hio] [esa390.commands :as commands] [esa390.transfer :as transfer] [esa390.rexx.runtime :as rx] [esa390.display :as display] [clojure.string :as s] [esa390.cp :as cp] [esa390.classic :as disk]))


(defn ^{:static true :edit "2026-12-20"} secret
  "Relays the hidden input to the test function."
  [f]
  (let [console (or (System/console) (throw (ex-info "A real terminal is required" {})))
        chars (.readPassword console "Password: " (object-array 0))]
    (when chars (try (f chars) (finally (java.util.Arrays/fill ^chars chars (char 0)))))))


(defn ^{:static true :edit "2026-12-28"} confirmed!
  "Prompt twice on a trusted text terminal. The reader clears the temporary arrays."
  [reader setter]
  (println "New password")
  (reader (fn [a]
            (println "Confirm password")
            (reader (fn [b]
                      (when-not (java.util.Arrays/equals ^chars a ^chars b)
                        (throw (ex-info "Passwords do not match" {})))
                      (setter a))))))


(defn ^{:static true :edit "2026-12-28"} login-user!
  "Require successful enrollment before the first local console login."
  [host uid]
  (if-let [ticket (cp/initial-login host uid)]
    (confirmed! secret (fn [chars] (cp/enroll! host uid ticket chars) (cp/logon! host uid chars)))
    (secret #(cp/logon! host uid %))))


(defn- ^{:static true :edit "2026-12-20"} run-console
  "Read and process CP commands until the end of the session."
  [& [dir]]
  (with-open [host (cp/open! (or dir "cp-home"))]
    (let [sessions (atom {}) current (atom nil)]
      (println "Local operator. FORMAT REGISTER LOGON SWITCH OPERATOR EXIT")
      (loop []
        (print (str (or @current "CP") "> ")) (flush)
        (when-let [line (read-line)]
          (when-not (= "EXIT" (s/upper-case (s/trim line)))
            (try
              (let [[op a b c path] (s/split (s/trim line) #"\s+" 5)
                    uid (s/upper-case (or a ""))
                    kind (keyword (s/lower-case (or b "")))
                    pwd (commands/password-request line)]
                (if pwd
                  (let [{:keys [userid route qualified]} pwd]
                    (when-not userid (throw (ex-info "Usage: PASSWORD userid (enter the password in the separate protected prompt)" {})))
                    (if-let [tok (@sessions @current)]
                      (confirmed! secret #(cp/set-password! host tok userid % route))
                      (do (when qualified (throw (ex-info "Use PASSWORD userid at the trusted operator console" {})))
                          (confirmed! secret #(cp/password! host userid %)))))
                  (case (s/upper-case op)
                  "" nil
                  ("LOGIN" "LOGON") (when-let [token (login-user! host uid)]
                            (swap! sessions assoc uid token) (reset! current uid))
                  ("UPLOAD" "DOWNLOAD") (println (transfer/command! host (@sessions @current) line))
                  "IMPORTTEXT" (when @current
                             (let [[_ name file] (s/split line #"\s+" 3)]
                               (prn (cp/import-text! host (@sessions @current) name
                                     (hio/call! (fn [] (java.nio.file.Files/readAllBytes (.toPath (clojure.java.io/file file)))))))))
                  ("IMPORTASM" "IMPORTEXEC" "IMPORTXEDIT") (when @current
                             (let [[_ name file] (s/split line #"\s+" 3)]
                               (when-not (re-matches #"(?i)[a-z0-9@$#]{1,8}" name)
                                 (throw (ex-info "Invalid CMS name" {})))
                               (prn (cp/command! host (@sessions @current)
                                                (str "WRITE " name (case (s/upper-case op) "IMPORTASM" " ASSEMBLE A " "IMPORTXEDIT" " XEDIT A " " EXEC A ") (hio/read-text file))))))
                  "RUNASM" (when @current
                             (let [tok (@sessions @current)]
                               (println (rx/summary (cp/execute! host tok (hio/read-text (second (s/split line #"\s+" 2))))))))
                  "PANEL" (when @current
                            (let [tok (@sessions @current)
                                  source (hio/read-text (or (second (s/split line #"\s+" 2)) "examples/panel.asm"))
                                  task (cp/launch! host tok source)]
                              (display/open! host tok :guest)
                              (future (try (println "Panel returned" (.get task))
                                           (catch Exception e (println "Panel stopped" (.getMessage e)))))))
                  "SCREEN" (when @current (display/open! host (@sessions @current) (if (= uid "GUEST") :guest :command)))
                  "OPERATOR" (reset! current nil)
                  "SWITCH" (if (@sessions uid) (reset! current uid) (println "Not online"))

                  (if-let [u @current]
                    (do (println (rx/summary (cp/interactive! host (@sessions u) line)))
                        (when (= "LOGOFF" (s/upper-case op))
                          (swap! sessions dissoc u) (reset! current nil)))
                    (case (s/upper-case op)
                      "FORMAT" (disk/format! path kind uid (Integer/parseInt c))
                      "REGISTER" (cp/register! host uid kind (last (s/split (s/trim line) #"\s+" 4)))
                      (prn (cp/admin! host line)))))))
              (catch Exception e (println "Error:" (.getMessage e))))
            (recur)))))))


(defn ^{:static true :edit "2026-12-24"} utf8-console
  "Bind host text streams for the command loop. Leave the protected password reader alone."
  [run]
  (binding [*in* (java.io.BufferedReader.
                    (java.io.InputStreamReader. System/in (.newDecoder java.nio.charset.StandardCharsets/UTF_8)))
            *out* (java.io.PrintWriter.
                    (java.io.OutputStreamWriter. System/out java.nio.charset.StandardCharsets/UTF_8) true)]
    (try (run) (finally (flush)))))


(defn ^{:static true :edit "2026-12-20"} -main
  "Start the text console with the command line arguments."
  [& args]
  (binding [rx/*io* {:echo rx/print-line}] (utf8-console #(apply run-console args))))
