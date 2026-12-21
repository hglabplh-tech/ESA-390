;; terminal.clj — Compatibility with the 3270 subsystem.
;; MAINTENANCE.md
(ns esa390.terminal
  "Compatibility names for the original API."
  (:require [esa390.subsystem3270 :as sub]))


(def ^{:static true :edit "2026-12-20"} size
  "Alias for sub/size."
   sub/size)


(def ^{:static true :edit "2026-12-20"} blank
  "Alias for sub/blank."
   sub/blank)


(def ^{:static true :edit "2026-12-20"} codes
  "Alias for sub/codes."
   sub/codes)


(def ^{:static true :edit "2026-12-20"} address
  "Alias for sub/address."
   sub/address)


(def ^{:static true :edit "2026-12-20"} attribute
  "Alias for sub/attribute."
   sub/attribute)


(def ^{:static true :edit "2026-12-20"} tab
  "Alias for sub/tab."
   sub/tab)


(def ^{:static true :edit "2026-12-20"} write-stream
  "Alias for sub/write-stream."
   sub/write-stream)


(def ^{:static true :edit "2026-12-20"} ebcdic
  "Alias for sub/ebcdic."
   sub/ebcdic)


(def ^{:static true :edit "2026-12-20"} type-text
  "Alias for sub/type-text."
   sub/type-text)


(def ^{:static true :edit "2026-12-20"} display
  "Alias for sub/display."
   sub/display)


(def ^{:static true :edit "2026-12-20"} aids
  "Alias for sub/aids."
   sub/aids)


(def ^{:static true :edit "2026-12-20"} press
  "Alias for sub/press."
   sub/press)


(def ^{:static true :edit "2026-12-20"} panel
  "Alias for sub/panel."
   sub/panel)


(def ^{:static true :edit "2026-12-20"} move
  "Alias for sub/move."
   sub/move)


(def ^{:static true :edit "2026-12-20"} backspace
  "Alias for sub/backspace."
   sub/backspace)


(def ^{:static true :edit "2026-12-20"} read-buffer
  "Alias for sub/read-buffer."
   sub/read-buffer)


(def ^{:static true :edit "2026-12-20"} parse-reply
  "Alias for sub/parse-reply."
   sub/parse-reply)
