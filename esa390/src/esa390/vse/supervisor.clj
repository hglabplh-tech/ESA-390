;; supervisor.clj — VSE services and phase translation.
;; MAINTENANCE.md
(ns esa390.vse.supervisor
  "The numeric ABI is specific to this emulator."
  (:require [esa390.cdevices :as cd] [esa390.mvs.storage :as space] [esa390.c90 :as c90] [esa390.cms.module :as module] [esa390.host-io :as hio] [esa390.vse :as base] [esa390.vsam :as vs] [esa390.dasd :as d]
            [esa390.cms :as cms] [esa390.assembly :as asm] [clojure.java.io :as io]
            [clojure.string :as s]))


(def ^{:static true :edit "2026-12-20"} services
  "Uses the local SVC numbers of the VSE partition. See VSE/README.md."
   {0 :excp 14 :eoj 240 :get 241 :put 242 :print 247 :vsam})


(defn ^{:static true :edit "2026-12-20"} check
  "Raise the supplied error when a precondition fails."
  [v m] (when-not v (throw (ex-info m {}))) v)


(defn- ^{:static true :edit "2026-12-20"} rc
  "Sets the return code in R15."
  [cpu n] (assoc-in cpu [:gpr 15] n))


(defn- ^{:static true :edit "2026-12-20"} record-io
  "Checks DD binding and buffer length before set transfer."
  [bindings op cpu]
  (let [id (cms/reg cpu 4) dd (bindings id) file (get-in cpu [:devices dd])]
    (if (and (:volume file) (not (:vsam file))
             (not-any? #(= (:name file) (:name %)) (vs/listcat (:volume file))))
      (let [n (:lrecl (d/info (:volume file) (:name file)))]
        (if (< (cms/reg cpu 2) n) (rc cpu 16)
          ((base/record-service op dd) cpu nil)))
      (rc cpu 12))))


(defn- ^{:static true :edit "2026-12-20"} printer
  "Decodes a print line from the guest buffer."
  [cpu _]
  (let [n (cms/reg cpu 2)]
    (if (and (<= 1 n 132) (< (count (:output cpu)) 4000))
      (let [data (cms/storage cpu (cms/reg cpu 1) n)]
        (-> cpu (update :output conj (s/trimr (String. (byte-array (map unchecked-byte data)) (esa390.CodePage/name))))
            (rc 0)))
      (rc cpu 16))))


(defn ^{:static true :edit "2026-12-20"} object-deck
  "Translates a VSE source into an unbound deck for the current job."
  [member source]
  (let [image (asm/assemble source {:copies {"VSE" (hio/read-text (io/resource "esa390/vse/VSE.mac"))
                                            "VSAM" (hio/read-text (io/resource "esa390/VSAM.mac"))}})]
    (module/object-file member image)))


(defn ^{:static true :edit "2026-12-20"} link-edit
  "Ties the collected decks and checks the entry before cataloguing."
  [decks storage]
  (check (seq decks) "LNKEDT requires object decks")
  (module/validate (module/link decks storage) storage))


(defn ^{:static true :edit "2026-12-20"} assemble
  "Also binds the deck before execution when direct source call."
  [source storage]
  (link-edit [(object-deck "VSEPGM" source)] storage))


(defn ^{:static true :edit "2026-12-20"} phase
  "Prepare the guest call phase."
  [source storage & [scripts]]
  (let [{:keys [instructions bytes locations entry mnemonics] :as image}
        (if (map? source) source (assemble source storage))
        instructions (mapv (fn [ir m] (if m (with-meta ir {:mnemonic m}) ir)) instructions mnemonics)]
    (check (<= (count bytes) storage) "Installed phase requires more storage")
    (fn [{:keys [files]}]
      (let [bindings (zipmap (iterate inc 1) (sort (keys (dissoc files "SYSIN"))))
            handles (atom {}) messages (atom [])]
        (try
          (doseq [[idx dd] bindings :let [{:keys [volume name vsam]} (files dd)] :when vsam]
            (swap! handles assoc idx (vs/open volume name)))
          (let [handlers {4 cd/storage-service 5 cd/storage-service 120 cd/storage-service
                          254 (cd/service (cd/batch files #(swap! messages conj %) false scripts))
                          0 (fn [c _] (case (cms/reg c 3)
                                         1 (record-io bindings :read c)
                                         2 (record-io bindings :append c)
                                         (rc c 16)))
                          203 (c90/rexx-service
                               (fn [id] (check (get scripts id) "REXX member not linked"))
                               (fn [line] (when (< (count @messages) 4000) (swap! messages conj line))))
                          240 (fn [c _] (record-io bindings :read c))
                          241 (fn [c _] (record-io bindings :append c))
                          242 printer
                          247 (fn [c ir] (vs/service @handles c ir))}
                cpu (base/run (if (:binary? image) image instructions) files
                       {:max-steps 100000 :services handlers
                        :cpu {:output [] :pc (if (:binary? image) entry (.indexOf locations entry))
                              :memory (space/load-image storage bytes)
                              :program-locations (conj locations (count bytes))}})]
            (check (= :eoj (:termination cpu)) "Phase ended without EOJ")
            {:rc (bit-and 4095 (get-in cpu [:gpr 15])) :spool (into (:output cpu) @messages) :instructions (:steps cpu)})
          (finally (doseq [h (vals @handles)] (.close ^java.lang.AutoCloseable h))))))))
