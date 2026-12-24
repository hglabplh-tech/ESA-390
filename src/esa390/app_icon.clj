;; See BUILD.md for examples and guest conventions.
(ns esa390.app-icon
  "Share one packaged image across the application and all Swing frames."
  (:require [clojure.java.io :as io])
  (:import [java.awt Frame Taskbar Taskbar$Feature GraphicsEnvironment]
           [javax.imageio ImageIO]))


(defn ^{:static true :edit "2026-12-24"} load-image
  "Decode the classpath PNG without accessing the desktop or working directory."
  []
  (or (some-> (io/resource "icons/es9000.png") ImageIO/read)
      (throw (ex-info "Missing or invalid icons/es9000.png" {}))))


(def ^:private image
  "Decode once, on first graphical use."
  (delay (load-image)))


(def ^:private taskbar-icon
  "Use the Java desktop API only where the platform supports application icons."
  (delay
    (when (Taskbar/isTaskbarSupported)
      (let [bar (Taskbar/getTaskbar)]
        (when (.isSupported bar Taskbar$Feature/ICON_IMAGE)
          (.setIconImage bar @image))))))


(defn ^{:static true :edit "2026-12-24"} install!
  "Set each window icon before display and request the application icon once."
  [^Frame frame]
  (when-not (GraphicsEnvironment/isHeadless)
    (try
      (.setIconImage frame @image)
      (force taskbar-icon)
      (catch Exception e
        (binding [*out* *err*] (println "Application icon unavailable:" (.getMessage e))))))
  frame)
