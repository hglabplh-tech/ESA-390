;; handlers.clj — Zuordnung der Maschinenbefehle zu Ausführungsroutinen.
;; MAINTENANCE.md
(ns esa390.handlers (:require [esa390.execute :as ex] [esa390.machine :as machine] [esa390.svc :as svc] [esa390.cc :as cc]))

;; Jede Funktion empfängt den Zustand vor dem Schritt und das vollständige IR.
;; nil = unverändert weiter. Eine Map ersetzt den Zustand.


(defn ^{:static true :edit "2026-12-20"} op-a
  "A RX X'5A' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ad
  "AD RX X'6A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adb
  "ADB RXE X'ED1A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adbr
  "ADBR RRE X'B31A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-adr
  "ADR RR X'2A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ae
  "AE RX X'7A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aeb
  "AEB RXE X'ED0A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aebr
  "AEBR RRE X'B30A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aer
  "AER RR X'3A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ah
  "AH RX X'4A' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ahi
  "AHI RI X'A7A' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-al
  "AL RX X'5E' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alc
  "ALC RXE X'E398' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alcr
  "ALCR RRE X'B998' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-alr
  "ALR RR X'1E' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ap
  "AP SS2 X'FA' über cc/decimal-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ar
  "AR RR X'1A' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-au
  "AU RX X'7E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aur
  "AUR RR X'3E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-aw
  "AW RX X'6E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-awr
  "AWR RR X'2E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-axbr
  "AXBR RRE X'B34A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-axr
  "AXR RR X'36' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-b
  "B RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bakr
  "BAKR RRE X'B240' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bal
  "BAL RX X'45' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-balr
  "BALR RR X'05' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bas
  "BAS RX X'4D' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-basr
  "BASR RR X'0D' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bassm
  "BASSM RR X'0C' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bc
  "BC RX-mask X'47' über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bcr
  "BCR RR-mask X'07' über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bct
  "BCT RX X'46' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bctr
  "BCTR RR X'06' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-be
  "BE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ber
  "BER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bh
  "BH RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bhe
  "BHE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bher
  "BHER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bhr
  "BHR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bl
  "BL RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ble
  "BLE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bler
  "BLER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blh
  "BLH RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blhr
  "BLHR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-blr
  "BLR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bm
  "BM RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bmr
  "BMR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bne
  "BNE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bner
  "BNER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnh
  "BNH RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnhe
  "BNHE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnher
  "BNHER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnhr
  "BNHR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnl
  "BNL RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnle
  "BNLE RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnler
  "BNLER RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlh
  "BNLH RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlhr
  "BNLHR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnlr
  "BNLR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnm
  "BNM RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnmr
  "BNMR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bno
  "BNO RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnor
  "BNOR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnp
  "BNP RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnpr
  "BNPR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnz
  "BNZ RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bnzr
  "BNZR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bo
  "BO RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bor
  "BOR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bp
  "BP RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bpr
  "BPR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-br
  "BR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bras
  "BRAS RI-rel X'A75' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brasl
  "BRASL RIL X'C05' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brc
  "BRC RI-branch X'A74' über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brcl
  "BRCL RIL-branch X'C04' über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brct
  "BRCT RI-rel X'A76' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brxh
  "BRXH RSI X'84' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-brxle
  "BRXLE RSI X'85' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bsm
  "BSM RR X'0B' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bxh
  "BXH RS X'86' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bxle
  "BXLE RS X'87' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bz
  "BZ RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-bzr
  "BZR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-c
  "C RX X'59' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cd
  "CD RX X'69' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdb
  "CDB RXE X'ED19' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdbr
  "CDBR RRE X'B319' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdfbr
  "CDFBR RRE X'B395' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdfr
  "CDFR RRE X'B3B5' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cdr
  "CDR RR X'29' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cds
  "CDS RS X'BB' über cc/compare-swap. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/compare-swap cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ce
  "CE RX X'79' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ceb
  "CEB RXE X'ED09' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cebr
  "CEBR RRE X'B309' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cefbr
  "CEFBR RRE X'B394' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cefr
  "CEFR RRE X'B3B4' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cer
  "CER RR X'39' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfc
  "CFC S X'B21A' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfdbr
  "CFDBR RRF2 X'B399' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfdr
  "CFDR RRF2 X'B3B9' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfebr
  "CFEBR RRF2 X'B398' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfer
  "CFER RRF2 X'B3B8' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfxbr
  "CFXBR RRF2 X'B39A' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cfxr
  "CFXR RRF2 X'B3BA' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ch
  "CH RX X'49' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-chi
  "CHI RI X'A7E' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-chsc
  "CHSC S-none X'B25F' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cksm
  "CKSM RRE X'B241' über ex/checksum. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/checksum cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cl
  "CL RX X'55' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clc
  "CLC SS X'D5' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clcl
  "CLCL RR X'0F' über cc/compare-long. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/compare-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clcle
  "CLCLE RS X'A9' über cc/compare-long. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/compare-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clclu
  "CLCLU RSE X'EB8F' über ex/unicode-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/unicode-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cli
  "CLI SI X'95' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clm
  "CLM RS2 X'BD' über cc/masked. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/masked cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clr
  "CLR RR X'15' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-clst
  "CLST RRE X'B25D' über ex/strings. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cmpsc
  "CMPSC RRE X'B263' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cp
  "CP SS2 X'F9' über cc/decimal-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cpya
  "CPYA RRE X'B24D' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cr
  "CR RR X'19' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cs
  "CS RS X'BA' über cc/compare-swap. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/compare-swap cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-csch
  "CSCH S-none X'B230' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-csp
  "CSP RRE X'B250' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cuse
  "CUSE RRE X'B257' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cutfu
  "CUTFU RRE X'B2A7' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cuutf
  "CUUTF RRE X'B2A6' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cvb
  "CVB RX X'4F' über ex/conversion. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/conversion cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cvd
  "CVD RX X'4E' über ex/conversion. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/conversion cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxbr
  "CXBR RRE X'B349' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxfbr
  "CXFBR RRE X'B396' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxfr
  "CXFR RRE X'B3B6' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-cxr
  "CXR RRE X'B369' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-d
  "D RX X'5D' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dd
  "DD RX X'6D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddb
  "DDB RXE X'ED1D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddbr
  "DDBR RRE X'B31D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ddr
  "DDR RR X'2D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-de
  "DE RX X'7D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-deb
  "DEB RXE X'ED0D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-debr
  "DEBR RRE X'B30D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-der
  "DER RR X'3D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-diag
  "DIAG RS X'83' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-didbr
  "DIDBR RRF3 X'B35B' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-diebr
  "DIEBR RRF3 X'B353' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dl
  "DL RXE X'E397' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dlr
  "DLR RRE X'B997' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dp
  "DP SS2 X'FD' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dr
  "DR RR X'1D' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dxbr
  "DXBR RRE X'B34D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-dxr
  "DXR RRE X'B22D' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ear
  "EAR RRE X'B24F' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ed
  "ED SS X'DE' über ex/edit. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/edit cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-edmk
  "EDMK SS X'DF' über ex/edit. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/edit cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-efpc
  "EFPC RRE-single X'B38C' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-epar
  "EPAR RRE-single X'B226' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-epsw
  "EPSW RRE X'B98D' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ereg
  "EREG RRE X'B249' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-esar
  "ESAR RRE-single X'B227' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-esta
  "ESTA RRE X'B24A' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ex
  "EX RX X'44' über ex/execute-target. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/execute-target cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fidbr
  "FIDBR RRF2 X'B35F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fidr
  "FIDR RRE X'B37F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fiebr
  "FIEBR RRF2 X'B357' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fier
  "FIER RRE X'B377' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fixbr
  "FIXBR RRF2 X'B347' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-fixr
  "FIXR RRE X'B367' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-hdr
  "HDR RR X'24' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-her
  "HER RR X'34' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-hsch
  "HSCH S-none X'B231' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-iac
  "IAC RRE-single X'B224' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ic
  "IC RX X'43' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-icm
  "ICM RS2 X'BF' über cc/masked. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/masked cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipk
  "IPK S-none X'B20B' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipm
  "IPM RRE-single X'B222' über cc/program-mask. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/program-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ipte
  "IPTE RRE X'B221' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-iske
  "ISKE RRE X'B229' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ivsk
  "IVSK RRE X'B223' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-j
  "J RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jas
  "JAS RI-rel X'A75' -> BRAS über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jc
  "JC RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jct
  "JCT RI-rel X'A76' -> BRCT über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-je
  "JE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jh
  "JH RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jhe
  "JHE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jl
  "JL RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jle
  "JLE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jlh
  "JLH RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jm
  "JM RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jne
  "JNE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnh
  "JNH RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnhe
  "JNHE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnl
  "JNL RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnle
  "JNLE RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnlh
  "JNLH RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnm
  "JNM RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jno
  "JNO RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnop
  "JNOP RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnp
  "JNP RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jnz
  "JNZ RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jo
  "JO RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jp
  "JP RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jxh
  "JXH RSI X'84' -> BRXH über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jxle
  "JXLE RSI X'85' -> BRXLE über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-jz
  "JZ RI-branch X'A74' -> BRC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kdb
  "KDB RXE X'ED18' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kdbr
  "KDBR RRE X'B318' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-keb
  "KEB RXE X'ED08' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kebr
  "KEBR RRE X'B308' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kimd
  "KIMD RRE X'B93E' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-klmd
  "KLMD RRE X'B93F' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-km
  "KM RRE X'B92E' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kmac
  "KMAC RRE X'B91E' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kmc
  "KMC RRE X'B92F' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-kxbr
  "KXBR RRE X'B348' über cc/fp-compare. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-compare cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-l
  "L RX X'58' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-la
  "LA RX X'41' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lae
  "LAE RX X'51' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lam
  "LAM RS X'9A' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-larl
  "LARL RIL X'C00' über ex/control. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/control cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lasp
  "LASP SSE X'E500' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcdbr
  "LCDBR RRE X'B313' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcdr
  "LCDR RR X'23' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcebr
  "LCEBR RRE X'B303' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcer
  "LCER RR X'33' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcr
  "LCR RR X'13' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lctl
  "LCTL RS X'B7' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcxbr
  "LCXBR RRE X'B343' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lcxr
  "LCXR RRE X'B363' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ld
  "LD RX X'68' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lde
  "LDE RXE X'ED24' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldeb
  "LDEB RXE X'ED04' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldebr
  "LDEBR RRE X'B304' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lder
  "LDER RRE X'B324' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldr
  "LDR RR X'28' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldxbr
  "LDXBR RRE X'B345' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ldxr
  "LDXR RR X'25' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-le
  "LE RX X'78' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ledbr
  "LEDBR RRE X'B344' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ledr
  "LEDR RR X'35' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ler
  "LER RR X'38' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lexbr
  "LEXBR RRE X'B346' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lexr
  "LEXR RRE X'B366' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lfpc
  "LFPC S X'B29D' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lh
  "LH RX X'48' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lhi
  "LHI RI X'A78' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lm
  "LM RS X'98' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lndbr
  "LNDBR RRE X'B311' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lndr
  "LNDR RR X'21' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnebr
  "LNEBR RRE X'B301' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lner
  "LNER RR X'31' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnr
  "LNR RR X'11' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnxbr
  "LNXBR RRE X'B341' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lnxr
  "LNXR RRE X'B361' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpdbr
  "LPDBR RRE X'B310' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpdr
  "LPDR RR X'20' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpebr
  "LPEBR RRE X'B300' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lper
  "LPER RR X'30' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpr
  "LPR RR X'10' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpsw
  "LPSW S X'8200' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpxbr
  "LPXBR RRE X'B340' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lpxr
  "LPXR RRE X'B360' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lr
  "LR RR X'18' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lra
  "LRA RX X'B1' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrdr
  "LRDR RR X'25' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrer
  "LRER RR X'35' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrv
  "LRV RXE X'E31E' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrvh
  "LRVH RXE X'E31F' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lrvr
  "LRVR RRE X'B91F' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltdbr
  "LTDBR RRE X'B312' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltdr
  "LTDR RR X'22' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltebr
  "LTEBR RRE X'B302' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lter
  "LTER RR X'32' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltr
  "LTR RR X'12' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltxbr
  "LTXBR RRE X'B342' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ltxr
  "LTXR RRE X'B362' über cc/fp-sign. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/fp-sign cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lura
  "LURA RRE X'B24B' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxd
  "LXD RXE X'ED25' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdb
  "LXDB RXE X'ED05' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdbr
  "LXDBR RRE X'B305' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxdr
  "LXDR RRE X'B325' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxe
  "LXE RXE X'ED26' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxeb
  "LXEB RXE X'ED06' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxebr
  "LXEBR RRE X'B306' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxer
  "LXER RRE X'B326' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lxr
  "LXR RRE X'B365' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzdr
  "LZDR RRE-single X'B375' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzer
  "LZER RRE-single X'B374' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-lzxr
  "LZXR RRE-single X'B376' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-m
  "M RX X'5C' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mad
  "MAD RXF X'ED3E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madb
  "MADB RXF X'ED1E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madbr
  "MADBR RRF1 X'B31E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-madr
  "MADR RRF1 X'B33E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mae
  "MAE RXF X'ED2E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maeb
  "MAEB RXF X'ED0E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maebr
  "MAEBR RRF1 X'B30E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-maer
  "MAER RRF1 X'B32E' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mc
  "MC SI X'AF' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-md
  "MD RX X'6C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdb
  "MDB RXE X'ED1C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdbr
  "MDBR RRE X'B31C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mde
  "MDE RX X'7C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdeb
  "MDEB RXE X'ED0C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdebr
  "MDEBR RRE X'B30C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mder
  "MDER RR X'3C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mdr
  "MDR RR X'2C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-me
  "ME RX X'7C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mee
  "MEE RXE X'ED37' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meeb
  "MEEB RXE X'ED17' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meebr
  "MEEBR RRE X'B317' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-meer
  "MEER RRE X'B337' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mer
  "MER RR X'3C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mh
  "MH RX X'4C' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mhi
  "MHI RI X'A7C' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ml
  "ML RXE X'E396' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mlr
  "MLR RRE X'B996' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mp
  "MP SS2 X'FC' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mr
  "MR RR X'1C' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ms
  "MS RX X'71' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msch
  "MSCH S X'B232' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msd
  "MSD RXF X'ED3F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdb
  "MSDB RXF X'ED1F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdbr
  "MSDBR RRF1 X'B31F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msdr
  "MSDR RRF1 X'B33F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mse
  "MSE RXF X'ED2F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mseb
  "MSEB RXF X'ED0F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msebr
  "MSEBR RRF1 X'B30F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mser
  "MSER RRF1 X'B32F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msr
  "MSR RRE X'B252' über ex/arithmetic. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/arithmetic cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-msta
  "MSTA RRE-single X'B247' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvc
  "MVC SS X'D2' über ex/string-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcin
  "MVCIN SS X'E8' über ex/string-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvck
  "MVCK SS4 X'D9' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcl
  "MVCL RR X'0E' über ex/move-long. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcle
  "MVCLE RS X'A8' über ex/move-long. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvclu
  "MVCLU RSE X'EB8E' über ex/move-long. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/move-long cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcp
  "MVCP SS4 X'DA' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvcs
  "MVCS SS4 X'DB' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvi
  "MVI SI X'92' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvn
  "MVN SS X'D1' über ex/string-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvo
  "MVO SS2 X'F1' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvpg
  "MVPG RRE X'B254' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvst
  "MVST RRE X'B255' über ex/strings. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mvz
  "MVZ SS X'D3' über ex/string-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxbr
  "MXBR RRE X'B34C' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxd
  "MXD RX X'67' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdb
  "MXDB RXE X'ED07' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdbr
  "MXDBR RRE X'B307' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxdr
  "MXDR RR X'27' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-mxr
  "MXR RR X'26' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-n
  "N RX X'54' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nc
  "NC SS X'D4' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ni
  "NI SI X'94' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nop
  "NOP RX-mask X'47' -> BC über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nopr
  "NOPR RR-mask X'07' -> BCR über cc/branch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/branch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-nr
  "NR RR X'14' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-o
  "O RX X'56' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-oc
  "OC SS X'D6' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-oi
  "OI SI X'96' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-or
  "OR RR X'16' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pack
  "PACK SS2 X'F2' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-palb
  "PALB S-none X'B248' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pc
  "PC S X'B218' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pgin
  "PGIN RRE X'B22E' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pgout
  "PGOUT RRE X'B22F' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pka
  "PKA SS-src X'E9' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pku
  "PKU SS-src X'E1' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-plo
  "PLO SS5 X'EE' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pr
  "PR E X'0101' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-pt
  "PT RRE X'B228' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ptlb
  "PTLB S-none X'B20D' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rchp
  "RCHP S-none X'B23B' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rll
  "RLL RSE X'EB1D' über ex/shift. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rrbe
  "RRBE RRE X'B22A' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-rsch
  "RSCH S-none X'B238' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-s
  "S RX X'5B' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sac
  "SAC S X'B219' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sacf
  "SACF S X'B279' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sal
  "SAL S-none X'B237' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sam24
  "SAM24 E X'010C' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sam31
  "SAM31 E X'010D' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sar
  "SAR RRE X'B24E' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-schm
  "SCHM S-none X'B23C' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sck
  "SCK S X'B204' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sckc
  "SCKC S X'B206' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sd
  "SD RX X'6B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdb
  "SDB RXE X'ED1B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdbr
  "SDBR RRE X'B31B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sdr
  "SDR RR X'2B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-se
  "SE RX X'7B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-seb
  "SEB RXE X'ED0B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sebr
  "SEBR RRE X'B30B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ser
  "SER RR X'3B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sfpc
  "SFPC RRE-single X'B384' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sh
  "SH RX X'4B' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sie
  "SIE S X'B214' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sigp
  "SIGP RS X'AE' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sl
  "SL RX X'5F' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sla
  "SLA RS-shift X'8B' über cc/shifts. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slb
  "SLB RXE X'E399' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slbr
  "SLBR RRE X'B999' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slda
  "SLDA RS-shift X'8F' über cc/shifts. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sldl
  "SLDL RS-shift X'8D' über ex/shift. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sll
  "SLL RS-shift X'89' über ex/shift. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-slr
  "SLR RR X'1F' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sp
  "SP SS2 X'FB' über cc/decimal-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/decimal-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spka
  "SPKA S X'B20A' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spm
  "SPM RR-single X'04' über cc/program-mask. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/program-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spt
  "SPT S X'B208' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-spx
  "SPX S X'B210' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqd
  "SQD RXE X'ED35' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdb
  "SQDB RXE X'ED15' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdbr
  "SQDBR RRE X'B315' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqdr
  "SQDR RRE X'B244' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqe
  "SQE RXE X'ED34' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqeb
  "SQEB RXE X'ED14' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqebr
  "SQEBR RRE X'B314' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqer
  "SQER RRE X'B245' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqxbr
  "SQXBR RRE X'B316' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sqxr
  "SQXR RRE X'B336' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sr
  "SR RR X'1B' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sra
  "SRA RS-shift X'8A' über cc/shifts. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srda
  "SRDA RS-shift X'8E' über cc/shifts. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/shifts cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srdl
  "SRDL RS-shift X'8C' über ex/shift. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srl
  "SRL RS-shift X'88' über ex/shift. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/shift cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srnm
  "SRNM S X'B299' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srp
  "SRP SS3 X'F0' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-srst
  "SRST RRE X'B25E' über ex/strings. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/strings cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssar
  "SSAR RRE-single X'B225' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssch
  "SSCH S X'B233' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sske
  "SSKE RRE X'B22B' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ssm
  "SSM S X'8000' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-st
  "ST RX X'50' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stam
  "STAM RS X'9B' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stap
  "STAP S X'B212' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stc
  "STC RX X'42' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stck
  "STCK S X'B205' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stckc
  "STCKC S X'B207' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcke
  "STCKE S X'B278' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcm
  "STCM RS2 X'BE' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcps
  "STCPS S X'B23A' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stcrw
  "STCRW S X'B239' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stctl
  "STCTL RS X'B6' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-std
  "STD RX X'60' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ste
  "STE RX X'70' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stfpc
  "STFPC S X'B29C' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sth
  "STH RX X'40' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stidp
  "STIDP S X'B202' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stm
  "STM RS X'90' über ex/multiple. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/multiple cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stnsm
  "STNSM SI X'AC' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stosm
  "STOSM SI X'AD' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stpt
  "STPT S X'B209' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stpx
  "STPX S X'B211' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-strv
  "STRV RXE X'E33E' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-strvh
  "STRVH RXE X'E33F' über ex/load-store. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/load-store cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stsch
  "STSCH S X'B234' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-stura
  "STURA RRE X'B246' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-su
  "SU RX X'7F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sur
  "SUR RR X'3F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-svc
  "SVC I X'0A' über svc/dispatch. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (svc/dispatch cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sw
  "SW RX X'6F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-swr
  "SWR RR X'2F' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sxbr
  "SXBR RRE X'B34B' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-sxr
  "SXR RR X'37' über ex/floating. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/floating cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tam
  "TAM E X'010B' über ex/system. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/system cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tar
  "TAR RRE X'B24C' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tb
  "TB RRE X'B22C' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tbdr
  "TBDR RRF2 X'B351' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tbedr
  "TBEDR RRF2 X'B350' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tcdb
  "TCDB RXE X'ED11' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tceb
  "TCEB RXE X'ED10' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tcxb
  "TCXB RXE X'ED12' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-thder
  "THDER RRE X'B358' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-thdr
  "THDR RRE X'B359' über ex/float-extra. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/float-extra cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tm
  "TM SI X'91' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tmh
  "TMH RI-mask X'A70' über cc/test-mask. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/test-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tml
  "TML RI-mask X'A71' über cc/test-mask. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/test-mask cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tp
  "TP RSL X'EBC0' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tpi
  "TPI S X'B236' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tprot
  "TPROT SSE X'E501' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tr
  "TR SS X'DC' über ex/string-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/string-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trace
  "TRACE RS X'99' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tre
  "TRE RRE X'B2A5' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-troo
  "TROO RRE X'B993' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trot
  "TROT RRE X'B992' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trt
  "TRT SS X'DD' über cc/translate-test. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/translate-test cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trto
  "TRTO RRE X'B991' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-trtt
  "TRTT RRE X'B990' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-ts
  "TS S X'9300' über cc/test-set. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/test-set cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-tsch
  "TSCH S X'B235' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpk
  "UNPK SS2 X'F3' über ex/decimal. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (ex/decimal cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpka
  "UNPKA SS X'EA' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-unpku
  "UNPKU SS X'E2' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-upt
  "UPT E X'0102' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-x
  "X RX X'57' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xc
  "XC SS X'D7' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xi
  "XI SI X'97' über cc/storage. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/storage cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xr
  "XR RR X'17' über cc/integer-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/integer-op cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-xsch
  "XSCH S-none X'B276' über machine/step. Benötigt einen Maschinenadapter oder Hercules."
  [cpu ir]
  (machine/step cpu ir))


(defn ^{:static true :edit "2026-12-20"} op-zap
  "ZAP SS2 X'F8' über cc/decimal-op. Übergibt CPU und vollständige IR-Zeile und liefert den Folgezustand."
  [cpu ir]
  (cc/decimal-op cpu ir))
