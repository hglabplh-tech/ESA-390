;; graphics.clj — Retained vector commands for REXX. See EXTENSIONS.md.
(ns esa390.graphics
  (:require [clojure.string :as s] [esa390.subsystem3270 :as t])
  (:import [java.awt Color]))


(def ^{:static true :edit "2026-12-21"} palette
  "Named display colors. RGB literals are accepted too."
  {"RED" 0xff5050 "GREEN" 0x40ff60 "BLUE" 0x508aff "YELLOW" 0xffff40
   "CYAN" 0x00ffff "WHITE" 0xffffff "PINK" 0xff80cf "BLACK" 0})


(defn ^{:static true :edit "2026-12-21"} paint
  "Draw ordered primitives inside the terminal surface, preserving the status line."
  [g shapes]
  (let [p (.create g 22 12 880 528)]
    (try
      (doseq [[op rgb x y a b] shapes]
        (.setColor p (Color. (int rgb)))
        (case op
          "LINE" (.drawLine p x y a b)
          "BOX" (.drawRect p x y a b)
          "FILL" (.fillRect p x y a b)
          "ELLIPSE" (.drawOval p x y a b)
          "TEXT" (.drawString p ^String a (int x) (int y))))
      (finally (.dispose p)))))


(defn ^{:static true :edit "2026-12-21"} issue
  "Keep drawings private to one EXEC and wait for an AID on SHOW. Return the key in GRAPHKEY."
  [{:keys [drawing panel-driver vars]} line]
  (let [[verb args] (s/split (s/trim line) #"\s+" 2)
        op (s/upper-case verb) arg (or args "") parts (s/split arg #"\s+" (if (= op "TEXT") 3 0))
        numbers (mapv parse-long (if (= op "TEXT") (take 2 parts) parts))
        color (s/upper-case arg)]
    (case op
      "CLEAR" (reset! drawing {:rgb 0x00ffff :shapes []})
      "COLOR" (swap! drawing assoc :rgb (or (palette color)
                                             (when (re-matches #"#[0-9A-F]{6}" color) (Integer/parseInt (subs color 1) 16))
                                             (throw (ex-info "Unknown color" {}))))
      "SHOW" (let [screen (atom (assoc (t/write-stream (t/blank) [245 194]) :graphics (:shapes @drawing)))]
               (when-not panel-driver (throw (ex-info "Attach a 3270 terminal" {})))
               (panel-driver #(deref screen)
                             (fn [action & [k]] (when (= :press action)
                                              (swap! screen assoc :reply k))) nil)
               (swap! vars assoc "GRAPHKEY" (s/upper-case (name (or (:reply @screen) :clear)))))
      ("LINE" "BOX" "FILL" "ELLIPSE" "TEXT")
      (do (when-not (and (= (count parts) (if (= op "TEXT") 3 4))
                         (every? #(and % (<= 0 % 4096)) numbers)
                         (< (count (:shapes @drawing)) 512) (< (count arg) 256))
            (throw (ex-info "Invalid coordinates or graphics capacity" {})))
          (swap! drawing update :shapes conj
                 (into [op (:rgb @drawing)] (cond-> numbers (= op "TEXT") (conj (last parts))))))
      (throw (ex-info "Use CLEAR COLOR LINE BOX FILL ELLIPSE TEXT SHOW" {})))
    {:rc 0}))
