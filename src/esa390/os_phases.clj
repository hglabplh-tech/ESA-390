;; OS-829.md — link private phase groups and enter a bounded guest address space.
(ns esa390.os-phases
  (:require [esa390.cms.module :as module] [esa390.cms.decode :as decode]
            [esa390.os-monitor :as monitor] [esa390.interpreter :as vm]
            [esa390.cc :as cc] [esa390.cdevices :as cd] [esa390.mvs.storage :as storage]))


(defn ^{:static true :edit "2026-12-29"} link
  "Link each group privately, keeping aliases and explicit exports visible to LINK."
  [groups capacity]
  (reduce (fn [{:keys [bytes symbols entry]} {:keys [name decks exports]}]
            (let [n (count bytes)
                  image (module/link decks capacity n)
                  public (reduce (fn [m k] (assoc m k (module/check (get (:symbols image) k)
                                                                     (str "Missing phase export " k))))
                                 {name (:entry image)} exports)]
              (doseq [k (keys public)] (module/check (not (contains? symbols k)) (str "Duplicate phase " k)))
              {:entry (or entry (:entry image)) :symbols (merge symbols public)
               :bytes (into bytes (subvec (:bytes image) n)) :binary? true}))
          {:bytes (vec (repeat 256 0)) :symbols {}} groups))


(defn ^{:static true :edit "2026-12-29"} run
  "Start a linked phase set with a save area, null parameter pointer and job-local DD records."
  [image capacity dd emit]
  (let [n (count (:bytes image)) save (* 8 (quot (+ n 7) 8)) top (+ save 88)
        _ (module/check (< top capacity) "No room for caller save area")
        cpu (-> (vm/initial-state)
                (assoc :memory (storage/load-image capacity (:bytes image))
                       :trace-os (:trace-os image) :program-locations [top] :strict-svc? true
                       :svc-table {3 (fn [c _] (assoc c :halted? true))
                                   4 cd/storage-service 5 cd/storage-service})
                (cc/put-r 13 save) (cc/put-r 1 0)
                (monitor/install emit dd (:symbols image)))]
    (decode/execute cpu image)))
