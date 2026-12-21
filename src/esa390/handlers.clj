;; handlers.clj — assigning the machine commands to execution routines.
;; MAINTENANCE.md
(ns esa390.handlers (:require [esa390.execute :as ex] [esa390.machine :as machine] [esa390.svc :as svc] [esa390.cc :as cc]))

;; Each function receives the state before the step and the full IR.
;; nil = Continue unchanged. A map replaces the state.


(defn ^{:static true :edit "2026-12-20"} op-a
  "A RX X'5A' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ad
  "AD RX X'6A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adb
  "ADB RXE X'ED1A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adbr
  "ADBR RRE X'B31A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adr
  "ADR RR X'2A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ae
  "AE RX X'7A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aeb
  "AEB RXE X'ED0A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aebr
  "AEBR RRE X'B30A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aer
  "AER RR X'3A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ah
  "AH RX X'4A' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ahi
  "AHI RI X'A7A' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-al
  "AL RX X'5E' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alc
  "ALC RXE X'E398' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alcr
  "ALCR RRE X'B998' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alr
  "ALR RR X'1E' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ap
  "AP SS2 X'FA' via cc/decimal-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ar
  "AR RR X'1A' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-au
  "AU RX X'7E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aur
  "AUR RR X'3E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aw
  "AW RX X'6E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-awr
  "AWR RR X'2E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-axbr
  "AXBR RRE X'B34A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-axr
  "AXR RR X'36' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-b
  "B RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bakr
  "BAKR RRE X'B240' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bal
  "BAL RX X'45' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-balr
  "BALR RR X'05' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bas
  "BAS RX X'4D' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-basr
  "BASR RR X'0D' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bassm
  "BASSM RR X'0C' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bc
  "BC RX-mask X'47' via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bcr
  "BCR RR-mask X'07' via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bct
  "BCT RX X'46' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bctr
  "BCTR RR X'06' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-be
  "BE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ber
  "BER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bh
  "BH RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bhe
  "BHE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bher
  "BHER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bhr
  "BHR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bl
  "BL RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ble
  "BLE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bler
  "BLER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blh
  "BLH RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blhr
  "BLHR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blr
  "BLR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bm
  "BM RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bmr
  "BMR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bne
  "BNE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bner
  "BNER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnh
  "BNH RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnhe
  "BNHE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnher
  "BNHER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnhr
  "BNHR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnl
  "BNL RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnle
  "BNLE RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnler
  "BNLER RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlh
  "BNLH RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlhr
  "BNLHR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlr
  "BNLR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnm
  "BNM RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnmr
  "BNMR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bno
  "BNO RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnor
  "BNOR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnp
  "BNP RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnpr
  "BNPR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnz
  "BNZ RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnzr
  "BNZR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bo
  "BO RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bor
  "BOR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bp
  "BP RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bpr
  "BPR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-br
  "BR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bras
  "BRAS RI-rel X'A75' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brasl
  "BRASL RIL X'C05' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brc
  "BRC RI-branch X'A74' via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brcl
  "BRCL RIL-branch X'C04' via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brct
  "BRCT RI-rel X'A76' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brxh
  "BRXH RSI X'84' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brxle
  "BRXLE RSI X'85' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bsm
  "BSM RR X'0B' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bxh
  "BXH RS X'86' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bxle
  "BXLE RS X'87' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bz
  "BZ RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bzr
  "BZR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-c
  "C RX X'59' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cd
  "CD RX X'69' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdb
  "CDB RXE X'ED19' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdbr
  "CDBR RRE X'B319' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdfbr
  "CDFBR RRE X'B395' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdfr
  "CDFR RRE X'B3B5' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdr
  "CDR RR X'29' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cds
  "CDS RS X'BB' via cc/compare-swap. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/compare-swap cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ce
  "CE RX X'79' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ceb
  "CEB RXE X'ED09' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cebr
  "CEBR RRE X'B309' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cefbr
  "CEFBR RRE X'B394' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cefr
  "CEFR RRE X'B3B4' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cer
  "CER RR X'39' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfc
  "CFC S X'B21A' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfdbr
  "CFDBR RRF2 X'B399' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfdr
  "CFDR RRF2 X'B3B9' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfebr
  "CFEBR RRF2 X'B398' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfer
  "CFER RRF2 X'B3B8' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfxbr
  "CFXBR RRF2 X'B39A' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfxr
  "CFXR RRF2 X'B3BA' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ch
  "CH RX X'49' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-chi
  "CHI RI X'A7E' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-chsc
  "CHSC S-none X'B25F' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cksm
  "CKSM RRE X'B241' via ex/checksum. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/checksum cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cl
  "CL RX X'55' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clc
  "CLC SS X'D5' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clcl
  "CLCL RR X'0F' via cc/compare-long. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/compare-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clcle
  "CLCLE RS X'A9' via cc/compare-long. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/compare-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clclu
  "CLCLU RSE X'EB8F' via ex/unicode-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/unicode-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cli
  "CLI SI X'95' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clm
  "CLM RS2 X'BD' via cc/masked. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/masked cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clr
  "CLR RR X'15' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clst
  "CLST RRE X'B25D' via ex/strings. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cmpsc
  "CMPSC RRE X'B263' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cp
  "CP SS2 X'F9' via cc/decimal-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cpya
  "CPYA RRE X'B24D' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cr
  "CR RR X'19' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cs
  "CS RS X'BA' via cc/compare-swap. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/compare-swap cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-csch
  "CSCH S-none X'B230' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-csp
  "CSP RRE X'B250' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cuse
  "CUSE RRE X'B257' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cutfu
  "CUTFU RRE X'B2A7' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cuutf
  "CUUTF RRE X'B2A6' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cvb
  "CVB RX X'4F' via ex/conversion. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/conversion cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cvd
  "CVD RX X'4E' via ex/conversion. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/conversion cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxbr
  "CXBR RRE X'B349' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxfbr
  "CXFBR RRE X'B396' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxfr
  "CXFR RRE X'B3B6' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxr
  "CXR RRE X'B369' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-d
  "D RX X'5D' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dd
  "DD RX X'6D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddb
  "DDB RXE X'ED1D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddbr
  "DDBR RRE X'B31D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddr
  "DDR RR X'2D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-de
  "DE RX X'7D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-deb
  "DEB RXE X'ED0D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-debr
  "DEBR RRE X'B30D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-der
  "DER RR X'3D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-diag
  "DIAG RS X'83' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-didbr
  "DIDBR RRF3 X'B35B' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-diebr
  "DIEBR RRF3 X'B353' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dl
  "DL RXE X'E397' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dlr
  "DLR RRE X'B997' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dp
  "DP SS2 X'FD' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dr
  "DR RR X'1D' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dxbr
  "DXBR RRE X'B34D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dxr
  "DXR RRE X'B22D' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ear
  "EAR RRE X'B24F' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ed
  "ED SS X'DE' via ex/edit. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/edit cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-edmk
  "EDMK SS X'DF' via ex/edit. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/edit cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-efpc
  "EFPC RRE-single X'B38C' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-epar
  "EPAR RRE-single X'B226' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-epsw
  "EPSW RRE X'B98D' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ereg
  "EREG RRE X'B249' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-esar
  "ESAR RRE-single X'B227' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-esta
  "ESTA RRE X'B24A' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ex
  "EX RX X'44' via ex/execute-target. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/execute-target cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fidbr
  "FIDBR RRF2 X'B35F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fidr
  "FIDR RRE X'B37F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fiebr
  "FIEBR RRF2 X'B357' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fier
  "FIER RRE X'B377' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fixbr
  "FIXBR RRF2 X'B347' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fixr
  "FIXR RRE X'B367' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-hdr
  "HDR RR X'24' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-her
  "HER RR X'34' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-hsch
  "HSCH S-none X'B231' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-iac
  "IAC RRE-single X'B224' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ic
  "IC RX X'43' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-icm
  "ICM RS2 X'BF' via cc/masked. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/masked cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipk
  "IPK S-none X'B20B' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipm
  "IPM RRE-single X'B222' via cc/program-mask. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/program-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipte
  "IPTE RRE X'B221' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-iske
  "ISKE RRE X'B229' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ivsk
  "IVSK RRE X'B223' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-j
  "J RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jas
  "JAS RI-rel X'A75' -> BRAS via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jc
  "JC RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jct
  "JCT RI-rel X'A76' -> BRCT via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-je
  "JE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jh
  "JH RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jhe
  "JHE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jl
  "JL RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jle
  "JLE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jlh
  "JLH RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jm
  "JM RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jne
  "JNE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnh
  "JNH RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnhe
  "JNHE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnl
  "JNL RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnle
  "JNLE RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnlh
  "JNLH RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnm
  "JNM RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jno
  "JNO RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnop
  "JNOP RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnp
  "JNP RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnz
  "JNZ RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jo
  "JO RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jp
  "JP RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jxh
  "JXH RSI X'84' -> BRXH via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jxle
  "JXLE RSI X'85' -> BRXLE via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jz
  "JZ RI-branch X'A74' -> BRC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kdb
  "KDB RXE X'ED18' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kdbr
  "KDBR RRE X'B318' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-keb
  "KEB RXE X'ED08' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kebr
  "KEBR RRE X'B308' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kimd
  "KIMD RRE X'B93E' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-klmd
  "KLMD RRE X'B93F' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-km
  "KM RRE X'B92E' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kmac
  "KMAC RRE X'B91E' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kmc
  "KMC RRE X'B92F' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kxbr
  "KXBR RRE X'B348' via cc/fp-compare. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-l
  "L RX X'58' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-la
  "LA RX X'41' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lae
  "LAE RX X'51' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lam
  "LAM RS X'9A' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-larl
  "LARL RIL X'C00' via ex/control. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lasp
  "LASP SSE X'E500' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcdbr
  "LCDBR RRE X'B313' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcdr
  "LCDR RR X'23' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcebr
  "LCEBR RRE X'B303' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcer
  "LCER RR X'33' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcr
  "LCR RR X'13' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lctl
  "LCTL RS X'B7' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcxbr
  "LCXBR RRE X'B343' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcxr
  "LCXR RRE X'B363' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ld
  "LD RX X'68' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lde
  "LDE RXE X'ED24' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldeb
  "LDEB RXE X'ED04' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldebr
  "LDEBR RRE X'B304' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lder
  "LDER RRE X'B324' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldr
  "LDR RR X'28' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldxbr
  "LDXBR RRE X'B345' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldxr
  "LDXR RR X'25' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-le
  "LE RX X'78' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ledbr
  "LEDBR RRE X'B344' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ledr
  "LEDR RR X'35' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ler
  "LER RR X'38' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lexbr
  "LEXBR RRE X'B346' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lexr
  "LEXR RRE X'B366' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lfpc
  "LFPC S X'B29D' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lh
  "LH RX X'48' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lhi
  "LHI RI X'A78' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lm
  "LM RS X'98' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lndbr
  "LNDBR RRE X'B311' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lndr
  "LNDR RR X'21' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnebr
  "LNEBR RRE X'B301' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lner
  "LNER RR X'31' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnr
  "LNR RR X'11' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnxbr
  "LNXBR RRE X'B341' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnxr
  "LNXR RRE X'B361' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpdbr
  "LPDBR RRE X'B310' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpdr
  "LPDR RR X'20' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpebr
  "LPEBR RRE X'B300' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lper
  "LPER RR X'30' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpr
  "LPR RR X'10' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpsw
  "LPSW S X'8200' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpxbr
  "LPXBR RRE X'B340' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpxr
  "LPXR RRE X'B360' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lr
  "LR RR X'18' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lra
  "LRA RX X'B1' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrdr
  "LRDR RR X'25' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrer
  "LRER RR X'35' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrv
  "LRV RXE X'E31E' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrvh
  "LRVH RXE X'E31F' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrvr
  "LRVR RRE X'B91F' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltdbr
  "LTDBR RRE X'B312' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltdr
  "LTDR RR X'22' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltebr
  "LTEBR RRE X'B302' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lter
  "LTER RR X'32' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltr
  "LTR RR X'12' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltxbr
  "LTXBR RRE X'B342' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltxr
  "LTXR RRE X'B362' via cc/fp-sign. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lura
  "LURA RRE X'B24B' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxd
  "LXD RXE X'ED25' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdb
  "LXDB RXE X'ED05' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdbr
  "LXDBR RRE X'B305' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdr
  "LXDR RRE X'B325' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxe
  "LXE RXE X'ED26' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxeb
  "LXEB RXE X'ED06' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxebr
  "LXEBR RRE X'B306' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxer
  "LXER RRE X'B326' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxr
  "LXR RRE X'B365' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzdr
  "LZDR RRE-single X'B375' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzer
  "LZER RRE-single X'B374' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzxr
  "LZXR RRE-single X'B376' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-m
  "M RX X'5C' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mad
  "MAD RXF X'ED3E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madb
  "MADB RXF X'ED1E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madbr
  "MADBR RRF1 X'B31E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madr
  "MADR RRF1 X'B33E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mae
  "MAE RXF X'ED2E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maeb
  "MAEB RXF X'ED0E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maebr
  "MAEBR RRF1 X'B30E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maer
  "MAER RRF1 X'B32E' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mc
  "MC SI X'AF' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-md
  "MD RX X'6C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdb
  "MDB RXE X'ED1C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdbr
  "MDBR RRE X'B31C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mde
  "MDE RX X'7C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdeb
  "MDEB RXE X'ED0C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdebr
  "MDEBR RRE X'B30C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mder
  "MDER RR X'3C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdr
  "MDR RR X'2C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-me
  "ME RX X'7C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mee
  "MEE RXE X'ED37' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meeb
  "MEEB RXE X'ED17' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meebr
  "MEEBR RRE X'B317' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meer
  "MEER RRE X'B337' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mer
  "MER RR X'3C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mh
  "MH RX X'4C' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mhi
  "MHI RI X'A7C' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ml
  "ML RXE X'E396' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mlr
  "MLR RRE X'B996' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mp
  "MP SS2 X'FC' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mr
  "MR RR X'1C' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ms
  "MS RX X'71' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msch
  "MSCH S X'B232' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msd
  "MSD RXF X'ED3F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdb
  "MSDB RXF X'ED1F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdbr
  "MSDBR RRF1 X'B31F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdr
  "MSDR RRF1 X'B33F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mse
  "MSE RXF X'ED2F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mseb
  "MSEB RXF X'ED0F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msebr
  "MSEBR RRF1 X'B30F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mser
  "MSER RRF1 X'B32F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msr
  "MSR RRE X'B252' via ex/arithmetic. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msta
  "MSTA RRE-single X'B247' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvc
  "MVC SS X'D2' via ex/string-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcin
  "MVCIN SS X'E8' via ex/string-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvck
  "MVCK SS4 X'D9' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcl
  "MVCL RR X'0E' via ex/move-long. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcle
  "MVCLE RS X'A8' via ex/move-long. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvclu
  "MVCLU RSE X'EB8E' via ex/move-long. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcp
  "MVCP SS4 X'DA' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcs
  "MVCS SS4 X'DB' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvi
  "MVI SI X'92' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvn
  "MVN SS X'D1' via ex/string-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvo
  "MVO SS2 X'F1' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvpg
  "MVPG RRE X'B254' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvst
  "MVST RRE X'B255' via ex/strings. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvz
  "MVZ SS X'D3' via ex/string-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxbr
  "MXBR RRE X'B34C' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxd
  "MXD RX X'67' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdb
  "MXDB RXE X'ED07' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdbr
  "MXDBR RRE X'B307' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdr
  "MXDR RR X'27' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxr
  "MXR RR X'26' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-n
  "N RX X'54' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nc
  "NC SS X'D4' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ni
  "NI SI X'94' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nop
  "NOP RX-mask X'47' -> BC via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nopr
  "NOPR RR-mask X'07' -> BCR via cc/branch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nr
  "NR RR X'14' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-o
  "O RX X'56' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-oc
  "OC SS X'D6' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-oi
  "OI SI X'96' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-or
  "OR RR X'16' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pack
  "PACK SS2 X'F2' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-palb
  "PALB S-none X'B248' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pc
  "PC S X'B218' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pgin
  "PGIN RRE X'B22E' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pgout
  "PGOUT RRE X'B22F' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pka
  "PKA SS-src X'E9' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pku
  "PKU SS-src X'E1' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-plo
  "PLO SS5 X'EE' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pr
  "PR E X'0101' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pt
  "PT RRE X'B228' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ptlb
  "PTLB S-none X'B20D' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rchp
  "RCHP S-none X'B23B' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rll
  "RLL RSE X'EB1D' via ex/shift. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rrbe
  "RRBE RRE X'B22A' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rsch
  "RSCH S-none X'B238' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-s
  "S RX X'5B' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sac
  "SAC S X'B219' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sacf
  "SACF S X'B279' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sal
  "SAL S-none X'B237' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sam24
  "SAM24 E X'010C' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sam31
  "SAM31 E X'010D' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sar
  "SAR RRE X'B24E' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-schm
  "SCHM S-none X'B23C' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sck
  "SCK S X'B204' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sckc
  "SCKC S X'B206' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sd
  "SD RX X'6B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdb
  "SDB RXE X'ED1B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdbr
  "SDBR RRE X'B31B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdr
  "SDR RR X'2B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-se
  "SE RX X'7B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-seb
  "SEB RXE X'ED0B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sebr
  "SEBR RRE X'B30B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ser
  "SER RR X'3B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sfpc
  "SFPC RRE-single X'B384' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sh
  "SH RX X'4B' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sie
  "SIE S X'B214' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sigp
  "SIGP RS X'AE' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sl
  "SL RX X'5F' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sla
  "SLA RS-shift X'8B' via cc/shifts. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slb
  "SLB RXE X'E399' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slbr
  "SLBR RRE X'B999' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slda
  "SLDA RS-shift X'8F' via cc/shifts. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sldl
  "SLDL RS-shift X'8D' via ex/shift. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sll
  "SLL RS-shift X'89' via ex/shift. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slr
  "SLR RR X'1F' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sp
  "SP SS2 X'FB' via cc/decimal-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spka
  "SPKA S X'B20A' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spm
  "SPM RR-single X'04' via cc/program-mask. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/program-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spt
  "SPT S X'B208' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spx
  "SPX S X'B210' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqd
  "SQD RXE X'ED35' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdb
  "SQDB RXE X'ED15' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdbr
  "SQDBR RRE X'B315' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdr
  "SQDR RRE X'B244' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqe
  "SQE RXE X'ED34' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqeb
  "SQEB RXE X'ED14' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqebr
  "SQEBR RRE X'B314' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqer
  "SQER RRE X'B245' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqxbr
  "SQXBR RRE X'B316' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqxr
  "SQXR RRE X'B336' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sr
  "SR RR X'1B' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sra
  "SRA RS-shift X'8A' via cc/shifts. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srda
  "SRDA RS-shift X'8E' via cc/shifts. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srdl
  "SRDL RS-shift X'8C' via ex/shift. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srl
  "SRL RS-shift X'88' via ex/shift. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srnm
  "SRNM S X'B299' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srp
  "SRP SS3 X'F0' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srst
  "SRST RRE X'B25E' via ex/strings. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssar
  "SSAR RRE-single X'B225' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssch
  "SSCH S X'B233' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sske
  "SSKE RRE X'B22B' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssm
  "SSM S X'8000' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-st
  "ST RX X'50' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stam
  "STAM RS X'9B' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stap
  "STAP S X'B212' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stc
  "STC RX X'42' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stck
  "STCK S X'B205' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stckc
  "STCKC S X'B207' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcke
  "STCKE S X'B278' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcm
  "STCM RS2 X'BE' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcps
  "STCPS S X'B23A' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcrw
  "STCRW S X'B239' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stctl
  "STCTL RS X'B6' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-std
  "STD RX X'60' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ste
  "STE RX X'70' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stfpc
  "STFPC S X'B29C' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sth
  "STH RX X'40' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stidp
  "STIDP S X'B202' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stm
  "STM RS X'90' via ex/multiple. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stnsm
  "STNSM SI X'AC' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stosm
  "STOSM SI X'AD' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stpt
  "STPT S X'B209' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stpx
  "STPX S X'B211' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-strv
  "STRV RXE X'E33E' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-strvh
  "STRVH RXE X'E33F' via ex/load-store. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stsch
  "STSCH S X'B234' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stura
  "STURA RRE X'B246' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-su
  "SU RX X'7F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sur
  "SUR RR X'3F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-svc
  "SVC I X'0A' via svc/dispatch. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (svc/dispatch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sw
  "SW RX X'6F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-swr
  "SWR RR X'2F' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sxbr
  "SXBR RRE X'B34B' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sxr
  "SXR RR X'37' via ex/floating. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tam
  "TAM E X'010B' via ex/system. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tar
  "TAR RRE X'B24C' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tb
  "TB RRE X'B22C' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tbdr
  "TBDR RRF2 X'B351' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tbedr
  "TBEDR RRF2 X'B350' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tcdb
  "TCDB RXE X'ED11' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tceb
  "TCEB RXE X'ED10' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tcxb
  "TCXB RXE X'ED12' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-thder
  "THDER RRE X'B358' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-thdr
  "THDR RRE X'B359' via ex/float-extra. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tm
  "TM SI X'91' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tmh
  "TMH RI-mask X'A70' via cc/test-mask. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/test-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tml
  "TML RI-mask X'A71' via cc/test-mask. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/test-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tp
  "TP RSL X'EBC0' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tpi
  "TPI S X'B236' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tprot
  "TPROT SSE X'E501' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tr
  "TR SS X'DC' via ex/string-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trace
  "TRACE RS X'99' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tre
  "TRE RRE X'B2A5' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-troo
  "TROO RRE X'B993' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trot
  "TROT RRE X'B992' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trt
  "TRT SS X'DD' via cc/translate-test. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/translate-test cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trto
  "TRTO RRE X'B991' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trtt
  "TRTT RRE X'B990' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ts
  "TS S X'9300' via cc/test-set. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/test-set cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tsch
  "TSCH S X'B235' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpk
  "UNPK SS2 X'F3' via ex/decimal. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpka
  "UNPKA SS X'EA' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpku
  "UNPKU SS X'E2' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-upt
  "UPT E X'0102' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-x
  "X RX X'57' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xc
  "XC SS X'D7' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xi
  "XI SI X'97' via cc/storage. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xr
  "XR RR X'17' via cc/integer-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xsch
  "XSCH S-none X'B276' via machine/step. Requires a machine adapter or Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-zap
  "ZAP SS2 X'F8' via cc/decimal-op. Pass the CPU and IR to the handler and return the updated state."
  [cpu ir]
  (cc/decimal-op cpu ir))
