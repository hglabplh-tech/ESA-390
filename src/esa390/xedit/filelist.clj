;; filelist.clj — XEDIT-Dateiliste und Präfixaktionen.
;; MAINTENANCE.md
(ns esa390.xedit.filelist
  (:require [clojure.string :as s] [esa390.subsystem3270 :as t]
            [esa390.xedit.core :as x] [esa390.xedit.panel :as p]))


(defn ^{:static true :edit "2026-12-20"} view
  "Erzeugt die Verzeichnisansicht für die gewählte Platte."
  [old mode ids]
  (let [e (x/init (str "FILE LIST " mode) (s/join "\n" ids))]
    (assoc e :directory mode :lines ids :ring (if old (conj (:ring old []) (dissoc old :ring)) []))))


(defn ^{:static true :edit "2026-12-20"} render
  "Zeichnet Dateinamen und beschreibbare Präfixfelder."
  [e]
  (let [start (x/first-row e)]
    (t/write-stream (t/blank)
      (concat [245 194]
              (p/field 0 0 40 79 (str (:id e) "    CMS   /   " (x/size e) " files     PF3 Quit   PF5 Refresh   PF7/8 Scroll"))
              (p/field 1 0 32 79 "Prefix command                           Filename  Filetype  Mode")
              (mapcat (fn [r]
                        (if-let [id (get (:lines e) (+ (dec start) (- r 2)))]
                          (concat (p/field r 0 0 40 "")
                                  (p/field r 41 40 38 (apply format "%-9s %-9s %s" (s/split id #" "))))
                          (p/field r 0 32 79 ""))) (range 2 21))
              (p/field 21 0 40 79 (:message e))
              (p/field 22 0 32 4 "===>") (p/field 22 5 0 74 "") [19]
              (p/field 23 0 32 79 "X *   TYPE *   COPY * (NEWNAME NEWTYPE B)   ERASE *    PFX n command")))))


(defn ^{:static true :edit "2026-12-20"} actions
  "Ermittelt die eingegebenen Dateiaktionen."
  [e screen]
  (let [rows (t/display screen)]
    (vec (for [r (range 2 21) :when (odd? (get (:fields screen) (* 80 r) 0))
               :let [text (s/trim (subs (rows r) 1 41))] :when (seq text)]
           (str "PFX " (+ (x/first-row e) (- r 2)) " " text)))))


(defn ^{:static true :edit "2026-12-20"} issue!
  "Bindet die Präfixaktion an den Dateinamen der ausgewählten Verzeichniszeile."
  [{:keys [putbuf getbuf macro list-files copy-file erase-file readfile]} line]
  (let [e (getbuf) mode (:directory e)
        [op arg] (s/split (s/upper-case (s/trim line)) #"\s+" 2)
        refresh (fn [msg] (let [ids (list-files mode)]
                            (putbuf (-> e (assoc :lines ids :original (s/join "\n" ids) :message msg)
                                        (x/position (min (:pos e) (count ids)))))))
        member (fn [id] (x/check (some #{id} (:lines e)) "Not a listed file") id)]
    (case op
      "REFRESH" (refresh "Refreshed")
      "PFX" (let [[n cmd] (s/split arg #"\s+" 2)
                  id (get (:lines e) (dec (x/number n)))]
              (x/check (and id cmd (re-matches #"(?:COPY\s+\*\s+\([A-Z0-9@$#]{1,8}\s+[A-Z0-9@$#]{1,8}\s+[A-Z]\)?|(?:X|XEDIT|E|ERASE|TYPE)(?:\s+\*)?)" cmd))
                       "Use PFX n COPY * (NAME TYPE B), ERASE *, X * or TYPE *")
              (macro "FLACT" (str id " " cmd) false))
      "FLCOPY" (let [[_ src dst] (re-matches #"(.+?)\s+\*\s+\(([^)]+)\)?" arg)]
                 (copy-file (member src) dst) (refresh (str "Copied to " dst)))
      "FLERASE" (do (erase-file (member arg)) (refresh (str "Erased " arg)))
      "FLTYPE" (putbuf (assoc e :message (or (first (s/split-lines (readfile (member arg)))) "")))
      (x/fail 5 "Directory view is protected. Use prefix commands."))))
