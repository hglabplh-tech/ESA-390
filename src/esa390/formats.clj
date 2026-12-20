;; formats.clj — Operandenprüfung nach Befehlsformat.
;; MAINTENANCE.md
(ns esa390.formats)


(def ^{:static true :edit "2026-12-20"} formats
  "Datenbindung formats für Operandenprüfung nach Befehlsformat."
  {
   :A :RX
   :AD :RX
   :ADB :RXE
   :ADBR :RRE
   :ADR :RR
   :AE :RX
   :AEB :RXE
   :AEBR :RRE
   :AER :RR
   :AH :RX
   :AHI :RI
   :AL :RX
   :ALC :RXE
   :ALCR :RRE
   :ALR :RR
   :AP :SS2
   :AR :RR
   :AU :RX
   :AUR :RR
   :AW :RX
   :AWR :RR
   :AXBR :RRE
   :AXR :RR
   :BAKR :RRE
   :BAL :RX
   :BALR :RR
   :BAS :RX
   :BASR :RR
   :BASSM :RR
   :BC :RX-mask
   :BCR :RR-mask
   :BCT :RX
   :BCTR :RR
   :BRAS :RI-rel
   :BRASL :RIL
   :BRC :RI-branch
   :BRCL :RIL-branch
   :BRCT :RI-rel
   :BRXH :RSI
   :BRXLE :RSI
   :BSM :RR
   :BXH :RS
   :BXLE :RS
   :C :RX
   :CD :RX
   :CDB :RXE
   :CDBR :RRE
   :CDFBR :RRE
   :CDFR :RRE
   :CDR :RR
   :CDS :RS
   :CE :RX
   :CEB :RXE
   :CEBR :RRE
   :CEFBR :RRE
   :CEFR :RRE
   :CER :RR
   :CFC :S
   :CFDBR :RRF2
   :CFDR :RRF2
   :CFEBR :RRF2
   :CFER :RRF2
   :CFXBR :RRF2
   :CFXR :RRF2
   :CH :RX
   :CHI :RI
   :CHSC :S-none
   :CKSM :RRE
   :CL :RX
   :CLC :SS
   :CLCL :RR
   :CLCLE :RS
   :CLCLU :RSE
   :CLI :SI
   :CLM :RS2
   :CLR :RR
   :CLST :RRE
   :CMPSC :RRE
   :CP :SS2
   :CPYA :RRE
   :CR :RR
   :CS :RS
   :CSCH :S-none
   :CSP :RRE
   :CUSE :RRE
   :CUTFU :RRE
   :CUUTF :RRE
   :CVB :RX
   :CVD :RX
   :CXBR :RRE
   :CXFBR :RRE
   :CXFR :RRE
   :CXR :RRE
   :D :RX
   :DD :RX
   :DDB :RXE
   :DDBR :RRE
   :DDR :RR
   :DE :RX
   :DEB :RXE
   :DEBR :RRE
   :DER :RR
   :DIAG :RS
   :DIDBR :RRF3
   :DIEBR :RRF3
   :DL :RXE
   :DLR :RRE
   :DP :SS2
   :DR :RR
   :DXBR :RRE
   :DXR :RRE
   :EAR :RRE
   :ED :SS
   :EDMK :SS
   :EFPC :RRE-single
   :EPAR :RRE-single
   :EPSW :RRE
   :EREG :RRE
   :ESAR :RRE-single
   :ESTA :RRE
   :EX :RX
   :FIDBR :RRF2
   :FIDR :RRE
   :FIEBR :RRF2
   :FIER :RRE
   :FIXBR :RRF2
   :FIXR :RRE
   :HDR :RR
   :HER :RR
   :HSCH :S-none
   :IAC :RRE-single
   :IC :RX
   :ICM :RS2
   :IPK :S-none
   :IPM :RRE-single
   :IPTE :RRE
   :ISKE :RRE
   :IVSK :RRE
   :KDB :RXE
   :KDBR :RRE
   :KEB :RXE
   :KEBR :RRE
   :KIMD :RRE
   :KLMD :RRE
   :KM :RRE
   :KMAC :RRE
   :KMC :RRE
   :KXBR :RRE
   :L :RX
   :LA :RX
   :LAE :RX
   :LAM :RS
   :LARL :RIL
   :LASP :SSE
   :LCDBR :RRE
   :LCDR :RR
   :LCEBR :RRE
   :LCER :RR
   :LCR :RR
   :LCTL :RS
   :LCXBR :RRE
   :LCXR :RRE
   :LD :RX
   :LDE :RXE
   :LDEB :RXE
   :LDEBR :RRE
   :LDER :RRE
   :LDR :RR
   :LDXBR :RRE
   :LDXR :RR
   :LE :RX
   :LEDBR :RRE
   :LEDR :RR
   :LER :RR
   :LEXBR :RRE
   :LEXR :RRE
   :LFPC :S
   :LH :RX
   :LHI :RI
   :LM :RS
   :LNDBR :RRE
   :LNDR :RR
   :LNEBR :RRE
   :LNER :RR
   :LNR :RR
   :LNXBR :RRE
   :LNXR :RRE
   :LPDBR :RRE
   :LPDR :RR
   :LPEBR :RRE
   :LPER :RR
   :LPR :RR
   :LPSW :S
   :LPXBR :RRE
   :LPXR :RRE
   :LR :RR
   :LRA :RX
   :LRDR :RR
   :LRER :RR
   :LRV :RXE
   :LRVH :RXE
   :LRVR :RRE
   :LTDBR :RRE
   :LTDR :RR
   :LTEBR :RRE
   :LTER :RR
   :LTR :RR
   :LTXBR :RRE
   :LTXR :RRE
   :LURA :RRE
   :LXD :RXE
   :LXDB :RXE
   :LXDBR :RRE
   :LXDR :RRE
   :LXE :RXE
   :LXEB :RXE
   :LXEBR :RRE
   :LXER :RRE
   :LXR :RRE
   :LZDR :RRE-single
   :LZER :RRE-single
   :LZXR :RRE-single
   :M :RX
   :MAD :RXF
   :MADB :RXF
   :MADBR :RRF1
   :MADR :RRF1
   :MAE :RXF
   :MAEB :RXF
   :MAEBR :RRF1
   :MAER :RRF1
   :MC :SI
   :MD :RX
   :MDB :RXE
   :MDBR :RRE
   :MDE :RX
   :MDEB :RXE
   :MDEBR :RRE
   :MDER :RR
   :MDR :RR
   :ME :RX
   :MEE :RXE
   :MEEB :RXE
   :MEEBR :RRE
   :MEER :RRE
   :MER :RR
   :MH :RX
   :MHI :RI
   :ML :RXE
   :MLR :RRE
   :MP :SS2
   :MR :RR
   :MS :RX
   :MSCH :S
   :MSD :RXF
   :MSDB :RXF
   :MSDBR :RRF1
   :MSDR :RRF1
   :MSE :RXF
   :MSEB :RXF
   :MSEBR :RRF1
   :MSER :RRF1
   :MSR :RRE
   :MSTA :RRE-single
   :MVC :SS
   :MVCIN :SS
   :MVCK :SS4
   :MVCL :RR
   :MVCLE :RS
   :MVCLU :RSE
   :MVCP :SS4
   :MVCS :SS4
   :MVI :SI
   :MVN :SS
   :MVO :SS2
   :MVPG :RRE
   :MVST :RRE
   :MVZ :SS
   :MXBR :RRE
   :MXD :RX
   :MXDB :RXE
   :MXDBR :RRE
   :MXDR :RR
   :MXR :RR
   :N :RX
   :NC :SS
   :NI :SI
   :NR :RR
   :O :RX
   :OC :SS
   :OI :SI
   :OR :RR
   :PACK :SS2
   :PALB :S-none
   :PC :S
   :PGIN :RRE
   :PGOUT :RRE
   :PKA :SS-src
   :PKU :SS-src
   :PLO :SS5
   :PR :E
   :PT :RRE
   :PTLB :S-none
   :RCHP :S-none
   :RLL :RSE
   :RRBE :RRE
   :RSCH :S-none
   :S :RX
   :SAC :S
   :SACF :S
   :SAL :S-none
   :SAM24 :E
   :SAM31 :E
   :SAR :RRE
   :SCHM :S-none
   :SCK :S
   :SCKC :S
   :SD :RX
   :SDB :RXE
   :SDBR :RRE
   :SDR :RR
   :SE :RX
   :SEB :RXE
   :SEBR :RRE
   :SER :RR
   :SFPC :RRE-single
   :SH :RX
   :SIE :S
   :SIGP :RS
   :SL :RX
   :SLA :RS-shift
   :SLB :RXE
   :SLBR :RRE
   :SLDA :RS-shift
   :SLDL :RS-shift
   :SLL :RS-shift
   :SLR :RR
   :SP :SS2
   :SPKA :S
   :SPM :RR-single
   :SPT :S
   :SPX :S
   :SQD :RXE
   :SQDB :RXE
   :SQDBR :RRE
   :SQDR :RRE
   :SQE :RXE
   :SQEB :RXE
   :SQEBR :RRE
   :SQER :RRE
   :SQXBR :RRE
   :SQXR :RRE
   :SR :RR
   :SRA :RS-shift
   :SRDA :RS-shift
   :SRDL :RS-shift
   :SRL :RS-shift
   :SRNM :S
   :SRP :SS3
   :SRST :RRE
   :SSAR :RRE-single
   :SSCH :S
   :SSKE :RRE
   :SSM :S
   :ST :RX
   :STAM :RS
   :STAP :S
   :STC :RX
   :STCK :S
   :STCKC :S
   :STCKE :S
   :STCM :RS2
   :STCPS :S
   :STCRW :S
   :STCTL :RS
   :STD :RX
   :STE :RX
   :STFPC :S
   :STH :RX
   :STIDP :S
   :STM :RS
   :STNSM :SI
   :STOSM :SI
   :STPT :S
   :STPX :S
   :STRV :RXE
   :STRVH :RXE
   :STSCH :S
   :STURA :RRE
   :SU :RX
   :SUR :RR
   :SVC :I
   :SW :RX
   :SWR :RR
   :SXBR :RRE
   :SXR :RR
   :TAM :E
   :TAR :RRE
   :TB :RRE
   :TBDR :RRF2
   :TBEDR :RRF2
   :TCDB :RXE
   :TCEB :RXE
   :TCXB :RXE
   :THDER :RRE
   :THDR :RRE
   :TM :SI
   :TMH :RI-mask
   :TML :RI-mask
   :TP :RSL
   :TPI :S
   :TPROT :SSE
   :TR :SS
   :TRACE :RS
   :TRE :RRE
   :TROO :RRE
   :TROT :RRE
   :TRT :SS
   :TRTO :RRE
   :TRTT :RRE
   :TS :S
   :TSCH :S
   :UNPK :SS2
   :UNPKA :SS
   :UNPKU :SS
   :UPT :E
   :X :RX
   :XC :SS
   :XI :SI
   :XR :RR
   :XSCH :S-none
   :ZAP :SS2})


;; Spalten in Assemblerreihenfolge. Speicherfelder bleiben Untervektoren.
(def ^{:static true :edit "2026-12-20"} columns
  "Datenbindung columns für Operandenprüfung nach Befehlsformat."
  {:S-none [] :SS4 [:drb :db :r] :E [] :I [:u8]
   :RR [:r :r] :RR-mask [:m :r] :RR-single [:r]
   :RRE [:r :r] :RRE-single [:r]
   :RRF1 [:r :r :r] :RRF2 [:r :m :r] :RRF3 [:r :r :r :m]
   :RX [:r :dxb] :RX-mask [:m :dxb] :RXE [:r :dxb] :RXF [:r :r :dxb]
   :RS [:r :r :db] :RS2 [:r :m :db] :RS-shift [:r :db]
   :RSE [:r :r :db] :RSL [:dl4b] :RSI [:r :r :rel16]
   :RI [:r :s16] :RI-mask [:r :u16] :RI-rel [:r :rel16]
   :RI-branch [:m :rel16] :RIL [:r :rel32] :RIL-branch [:m :rel32]
   :SI [:db :u8] :S [:db] :SSE [:db :db]
   :SS [:dl8b :db] :SS-src [:db :dl8b] :SS2 [:dl4b :dl4b]
   :SS3 [:dl4b :db :m] :SS5 [:r :db :r :db]})


(def ^{:static true :edit "2026-12-20"} bounds
  "Datenbindung bounds für Operandenprüfung nach Befehlsformat."
  {:r [0 15] :m [0 15] :d [0 4095] :l4 [1 16] :l8 [1 256]
   :u8 [0 255] :s16 [-32768 32767] :u16 [0 65535]
   :rel16 [-32768 32767] :rel32 [-2147483648 2147483647]})


(def ^{:static true :edit "2026-12-20"} parts
  "Datenbindung parts für Operandenprüfung nach Befehlsformat."
   {:drb [:d :r :r] :db [:d :r] :dxb [:d :r :r]
            :dl4b [:d :l4 :r] :dl8b [:d :l8 :r]})


(defn ^{:static true :edit "2026-12-20"} check
  "Bricht bei verletzter Vorbedingung mit der angegebenen Diagnose ab."
  [kind value]
  (if-let [ks (parts kind)]
    (do (when-not (and (vector? value) (= (count ks) (count value)))
          (throw (ex-info "Adressfelder fehlen" {:kind kind :value value})))
        (mapv check ks value))
    (let [[lo hi] (bounds kind)]
      (when-not (and lo (integer? value) (<= lo value hi))
        (throw (ex-info "Feld außerhalb des Wertebereichs"
                        {:kind kind :value value :bounds [lo hi]})))
      value)))


(defn ^{:static true :edit "2026-12-20"} operands
  "Prüft Anzahl, Reihenfolge und Wertebereiche der Formatoperanden."
  [fmt xs]
  (let [ks (columns fmt)]
    (when-not (and ks (= (count ks) (count xs)))
      (throw (ex-info "Falsche Operandenzahl" {:format fmt :expected ks :got xs})))
    (mapv check ks xs)))
