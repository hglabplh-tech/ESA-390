;; terminal.clj — Kompatibilität zum 3270-Subsystem.
;; MAINTENANCE.md
(ns esa390.terminal
  "Compatibility names for the original API."
  (:require [esa390.subsystem3270 :as sub]))


(def ^{:static true :edit "2026-12-20"} size
  "Verweist auf sub/size."
   sub/size)


(def ^{:static true :edit "2026-12-20"} blank
  "Verweist auf sub/blank."
   sub/blank)


(def ^{:static true :edit "2026-12-20"} codes
  "Verweist auf sub/codes."
   sub/codes)


(def ^{:static true :edit "2026-12-20"} address
  "Verweist auf sub/address."
   sub/address)


(def ^{:static true :edit "2026-12-20"} attribute
  "Verweist auf sub/attribute."
   sub/attribute)


(def ^{:static true :edit "2026-12-20"} tab
  "Verweist auf sub/tab."
   sub/tab)


(def ^{:static true :edit "2026-12-20"} write-stream
  "Verweist auf sub/write-stream."
   sub/write-stream)


(def ^{:static true :edit "2026-12-20"} ebcdic
  "Verweist auf sub/ebcdic."
   sub/ebcdic)


(def ^{:static true :edit "2026-12-20"} type-text
  "Verweist auf sub/type-text."
   sub/type-text)


(def ^{:static true :edit "2026-12-20"} display
  "Verweist auf sub/display."
   sub/display)


(def ^{:static true :edit "2026-12-20"} aids
  "Verweist auf sub/aids."
   sub/aids)


(def ^{:static true :edit "2026-12-20"} press
  "Verweist auf sub/press."
   sub/press)


(def ^{:static true :edit "2026-12-20"} panel
  "Verweist auf sub/panel."
   sub/panel)


(def ^{:static true :edit "2026-12-20"} move
  "Verweist auf sub/move."
   sub/move)


(def ^{:static true :edit "2026-12-20"} backspace
  "Verweist auf sub/backspace."
   sub/backspace)


(def ^{:static true :edit "2026-12-20"} read-buffer
  "Verweist auf sub/read-buffer."
   sub/read-buffer)


(def ^{:static true :edit "2026-12-20"} parse-reply
  "Verweist auf sub/parse-reply."
   sub/parse-reply)
