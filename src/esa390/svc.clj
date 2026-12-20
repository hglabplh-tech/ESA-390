;; svc.clj — SVC-Katalog und austauschbare Supervisor-Routinen.
;; MAINTENANCE.md
(ns esa390.svc)


;; IBM z/OS V1R13 MVS Diagnosis: Reference, chapter 4, tables 4-1 and 4-2.


;; Numeric keys are the unsigned immediate byte, not the instruction opcode.
(def ^{:static true :edit "2026-12-20"} catalog
  "Datenbindung catalog für SVC-Katalog und austauschbare Supervisor-Routinen."
  {
     0 {:code 0 :hex "00" :status :service :names [:EXCP :XDAP]} ; Kanalprogramm anstoßen
     1 {:code 1 :hex "01" :status :service :names [:WAIT :WAITR :PRTOV]} ; Auf Ereignisse warten oder Druckerüberlauf behandeln
     2 {:code 2 :hex "02" :status :service :names [:POST]} ; Ereignis als eingetreten melden
     3 {:code 3 :hex "03" :status :service :names [:EXIT]} ; Kontrolle an das System zurückgeben
     4 {:code 4 :hex "04" :status :service :names [:GETMAIN]} ; Speicher unter 16 MiB anfordern (R)
     5 {:code 5 :hex "05" :status :service :names [:FREEMAIN]} ; Speicher zurückgeben
     6 {:code 6 :hex "06" :status :service :names [:LINK :LINKX]} ; Modul mit Rückkehr aufrufen
     7 {:code 7 :hex "07" :status :service :names [:XCTL :XCTLX]} ; Kontrolle an anderes Modul übertragen
     8 {:code 8 :hex "08" :status :service :names [:LOAD]} ; Modul laden
     9 {:code 9 :hex "09" :status :service :names [:DELETE]} ; Modulreferenz freigeben
    10 {:code 10 :hex "0A" :status :service :names [:GETMAIN :FREEMAIN]} ; Speicher unter 16 MiB verwalten
    11 {:code 11 :hex "0B" :status :service :names [:TIME]} ; Uhrzeit und Datum abfragen
    12 {:code 12 :hex "0C" :status :service :names [:SYNCH :SYNCHX]} ; Synchronen Routinenaufruf veranlassen
    13 {:code 13 :hex "0D" :status :service :names [:ABEND]} ; Abnormales Ende melden
    14 {:code 14 :hex "0E" :status :service :names [:SPIE]} ; Behandlung von Programmunterbrechungen einrichten
    15 {:code 15 :hex "0F" :status :service :names [:ERREXCP]} ; E/A-Fehler bearbeiten
    16 {:code 16 :hex "10" :status :service :names [:PURGE]} ; E/A-Aufträge aus Warteschlange nehmen
    17 {:code 17 :hex "11" :status :service :names [:RESTORE]} ; E/A-Aufträge wiederherstellen
    18 {:code 18 :hex "12" :status :service :names [:BLDL :FIND]} ; Verzeichniseinträge suchen (Typ D)
    19 {:code 19 :hex "13" :status :service :names [:OPEN]} ; Datenbestände öffnen
    20 {:code 20 :hex "14" :status :service :names [:CLOSE]} ; Datenbestände schließen
    21 {:code 21 :hex "15" :status :service :names [:STOW]} ; PDS-Verzeichnis ändern
    22 {:code 22 :hex "16" :status :service :names [:OPEN]} ; Öffnen mit TYPE=J
    23 {:code 23 :hex "17" :status :service :names [:CLOSE]} ; Temporär schließen mit TYPE=T
    24 {:code 24 :hex "18" :status :service :names [:DEVTYPE]} ; Gerätetyp abfragen
    25 {:code 25 :hex "19" :status :service :names [:TRKBAL]} ; Restplatz einer Spur berechnen
    26 {:code 26 :hex "1A" :status :service :names [:CATALOG :INDEX :LOCATE]} ; Katalogeinträge bearbeiten oder suchen
    27 {:code 27 :hex "1B" :status :service :names [:OBTAIN]} ; DSCB aus dem VTOC lesen
    28 {:code 28 :hex "1C" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    29 {:code 29 :hex "1D" :status :service :names [:SCRATCH]} ; Datenbestand löschen
    30 {:code 30 :hex "1E" :status :service :names [:RENAME]} ; Datenbestand umbenennen
    31 {:code 31 :hex "1F" :status :service :names [:FEOV]} ; Datenträgerwechsel erzwingen
    32 {:code 32 :hex "20" :status :service :names [:REALLOC]} ; Zuweisung ändern
    33 {:code 33 :hex "21" :status :service :names [:IOHALT]} ; E/A anhalten
    34 {:code 34 :hex "22" :status :service :names [:MGCR :MGCRE :QEDIT]} ; Systemkommando oder Warteschlangenänderung anfordern
    35 {:code 35 :hex "23" :status :service :names [:WTO :WTOR]} ; Operatornachricht mit optionaler Antwort ausgeben
    36 {:code 36 :hex "24" :status :service :names [:WTL]} ; Protokollnachricht schreiben
    37 {:code 37 :hex "25" :status :service :names [:SEGLD :SEGWT]} ; Overlay-Segment laden oder darauf warten
    38 {:code 38 :hex "26" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    39 {:code 39 :hex "27" :status :service :names [:LABEL]} ; Datenträgerkennzeichnung bearbeiten
    40 {:code 40 :hex "28" :status :service :names [:EXTRACT]} ; Systeminformationen extrahieren
    41 {:code 41 :hex "29" :status :service :names [:IDENTIFY]} ; Zusätzlichen Programmeinstieg bekannt machen
    42 {:code 42 :hex "2A" :status :service :names [:ATTACH :ATTACHX]} ; Untertask starten
    43 {:code 43 :hex "2B" :status :service :names [:CIRB]} ; Unterbrechungsanforderungsblock erstellen
    44 {:code 44 :hex "2C" :status :service :names [:CHAP]} ; Taskpriorität ändern
    45 {:code 45 :hex "2D" :status :service :names [:OVLYBRCH]} ; Overlay-Verzweigung bearbeiten
    46 {:code 46 :hex "2E" :status :service :names [:STIMERM :TTIMER]} ; Timer prüfen oder abbrechen
    47 {:code 47 :hex "2F" :status :service :names [:STIMER :STIMERM]} ; Timer setzen
    48 {:code 48 :hex "30" :status :service :names [:DEQ]} ; Ressourcensperre freigeben
    49 {:code 49 :hex "31" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    50 {:code 50 :hex "32" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    51 {:code 51 :hex "33" :status :service :names [:SDUMP :SDUMPX :SNAP :SNAPX]} ; Speicherabbild anfordern
    52 {:code 52 :hex "34" :status :service :names [:RESTART]} ; Wiederanlauf anfordern
    53 {:code 53 :hex "35" :status :service :names [:RELEX]} ; Exklusive Kontrolle aufgeben
    54 {:code 54 :hex "36" :status :service :names [:DISABLE]} ; Unterbrechungen sperren
    55 {:code 55 :hex "37" :status :service :names [:EOV]} ; Datenträgerende verarbeiten
    56 {:code 56 :hex "38" :status :service :names [:ENQ :RESERVE]} ; Ressourcenzugriff koordinieren
    57 {:code 57 :hex "39" :status :service :names [:FREEDBUF]} ; Datenpuffer freigeben
    58 {:code 58 :hex "3A" :status :service :names [:RELBUF :REQBUF]} ; Puffer freigeben oder anfordern
    59 {:code 59 :hex "3B" :status :service :names [:OLTEP]} ; Online-Gerätetest unterstützen
    60 {:code 60 :hex "3C" :status :service :names [:ESTAE :STAE]} ; Fehlerbehandlungsroutine registrieren
    61 {:code 61 :hex "3D" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
    62 {:code 62 :hex "3E" :status :service :names [:DETACH]} ; Untertask abtrennen
    63 {:code 63 :hex "3F" :status :service :names [:CHKPT]} ; Wiederanlaufpunkt erstellen
    64 {:code 64 :hex "40" :status :service :names [:RDJFCB]} ; Job File Control Block lesen
    65 {:code 65 :hex "41" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    66 {:code 66 :hex "42" :status :service :names [:BTAMTEST]} ; BTAM-Test anfordern
    67 {:code 67 :hex "43" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    68 {:code 68 :hex "44" :status :service :names [:SYNADAF :SYNADRLS]} ; E/A-Fehlertext erstellen oder freigeben
    69 {:code 69 :hex "45" :status :service :names [:BSP]} ; Um einen Block zurücksetzen
    70 {:code 70 :hex "46" :status :service :names [:GSERV]} ; Grafikdienst aufrufen
    71 {:code 71 :hex "47" :status :service :names [:ASGNBFR :BUFINQ :RLSEBFR]} ; Puffer zuweisen, abfragen oder zurückgeben
    72 {:code 72 :hex "48" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
    73 {:code 73 :hex "49" :status :service :names [:SPAR]} ; Priorität einer Attention-Routine festlegen
    74 {:code 74 :hex "4A" :status :service :names [:DAR]} ; Systemdienst DAR aufrufen
    75 {:code 75 :hex "4B" :status :service :names [:DQUEUE]} ; Warteschlangendienst aufrufen
    76 {:code 76 :hex "4C" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
    77 {:code 77 :hex "4D" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    78 {:code 78 :hex "4E" :status :service :names [:LSPACE]} ; Freien Platz eines Datenträgers ermitteln
    79 {:code 79 :hex "4F" :status :service :names [:STATUS]} ; Taskstatus steuern
    80 {:code 80 :hex "50" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    81 {:code 81 :hex "51" :status :service :names [:SETDEV :SETPRT]} ; Geräte- oder Druckereinstellungen ändern
    82 {:code 82 :hex "52" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    83 {:code 83 :hex "53" :status :service :names [:SMFEWTM :SMFWTM]} ; SMF-Datensatz schreiben
    84 {:code 84 :hex "54" :status :service :names [:GRAPHICS]} ; Grafikverarbeitung anfordern
    85 {:code 85 :hex "55" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
    86 {:code 86 :hex "56" :status :service :names [:ATLAS]} ; Veralteter ATLAS-Dienst
    87 {:code 87 :hex "57" :status :service :names [:DOM]} ; Operatornachricht entfernen
    88 {:code 88 :hex "58" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    89 {:code 89 :hex "59" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    90 {:code 90 :hex "5A" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
    91 {:code 91 :hex "5B" :status :service :names [:VOLSTAT]} ; Datenträgerstatus abfragen
    92 {:code 92 :hex "5C" :status :service :names [:TCBEXCP]} ; E/A-Zählung für eine Task abfragen
    93 {:code 93 :hex "5D" :status :service :names [:TGET :TPG :TPUT]} ; Terminalein- und -ausgabe durchführen
    94 {:code 94 :hex "5E" :status :service :names [:GTDEVSIZ :GTSIZE :GTTERM :STATTN :STAUTOCP :STAUTOLN :STBREAK :STCC :STCLEAR :STCOM :STFSMODE :STLINENO :STSIZE :STTMPMD :STTRAN :TCLEARQ]} ; Terminalparameter und Warteschlange steuern
    95 {:code 95 :hex "5F" :status :service :names [:SYSEVENT]} ; Systemereignis melden
    96 {:code 96 :hex "60" :status :service :names [:STAX]} ; Attention-Exit einrichten
    97 {:code 97 :hex "61" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
    98 {:code 98 :hex "62" :status :service :names [:PROTECT]} ; Schutzattribute verwalten
    99 {:code 99 :hex "63" :status :service :names [:DYNALLOC]} ; Datenbestände dynamisch zuweisen oder freigeben
   100 {:code 100 :hex "64" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
   101 {:code 101 :hex "65" :status :service :names [:QTIP]} ; TSO/E und MCP über Adressräume hinweg verbinden
   102 {:code 102 :hex "66" :status :service :names [:AQCTL]} ; AQCTL-Dienst anfordern
   103 {:code 103 :hex "67" :status :service :names [:XLATE]} ; Zeichen übersetzen
   104 {:code 104 :hex "68" :status :service :names [:TOPCTL]} ; Terminalsteuerung anfordern
   105 {:code 105 :hex "69" :status :service :names [:IMGLIB]} ; Image-Bibliothek verwenden
   106 {:code 106 :hex "6A" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   107 {:code 107 :hex "6B" :status :service :names [:MODESET]} ; Ausführungsmodus oder Schutzschlüssel wechseln
   108 {:code 108 :hex "6C" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   109 {:code 109 :hex "6D" :status :service :names [:ESR :ESPIE :IFAUSAGE :MFDATA :MFSTART :MSGDISP :OUTADD :OUTDEL]} ; Erweiterte Dienste vom Typ 4 auswählen
   110 {:code 110 :hex "6E" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   111 {:code 111 :hex "6F" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
   112 {:code 112 :hex "70" :status :service :names [:PGRLSE]} ; Virtuelle Seiten freigeben
   113 {:code 113 :hex "71" :status :service :names [:PGANY :PGFIX :PGFREE :PGLOAD :PGOUT]} ; Seiten im Hauptspeicher verwalten
   114 {:code 114 :hex "72" :status :service :names [:EXCPVR]} ; Kanalprogramm mit realen Adressen starten
   115 {:code 115 :hex "73" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   116 {:code 116 :hex "74" :status :service :names [:ESR :CALLDISP :CHNGNTRY :IECTATNR :IECTCHGA :IECTRDTI :RESETPL]} ; Erweiterte Dienste vom Typ 1 auswählen
   117 {:code 117 :hex "75" :status :service :names [:DEBCHK]} ; Data Extent Block überprüfen
   118 {:code 118 :hex "76" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   119 {:code 119 :hex "77" :status :service :names [:TESTAUTH]} ; Berechtigung prüfen
   120 {:code 120 :hex "78" :status :service :names [:GETMAIN :FREEMAIN]} ; Speicher oberhalb der 16-MiB-Grenze verwalten
   121 {:code 121 :hex "79" :status :service :names [:VSAM]} ; Interner VSAM-Aufruf ohne Makro
   122 {:code 122 :hex "7A" :status :service :names [:ESR :EVENTS :LINK :LOAD :XCTL :STIMERE :VALIDATE]} ; Erweiterte Dienste vom Typ 2 auswählen
   123 {:code 123 :hex "7B" :status :service :names [:PURGEDQ]} ; Warteschlangeneinträge entfernen
   124 {:code 124 :hex "7C" :status :service :names [:TPIO]} ; Teleprocessing-E/A anfordern
   125 {:code 125 :hex "7D" :status :service :names [:EVENTS]} ; Ereignisse verwalten (Typ 1)
   126 {:code 126 :hex "7E" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   127 {:code 127 :hex "7F" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   128 {:code 128 :hex "80" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   129 {:code 129 :hex "81" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   130 {:code 130 :hex "82" :status :service :names [:RACHECK]} ; Ressourcenzugriff prüfen
   131 {:code 131 :hex "83" :status :service :names [:RACINIT]} ; Sicherheitsumgebung initialisieren
   132 {:code 132 :hex "84" :status :service :names [:RACLIST]} ; RACF-Profile bereitstellen
   133 {:code 133 :hex "85" :status :service :names [:RACDEF]} ; Ressourcenprofil verwalten
   134 {:code 134 :hex "86" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   135 {:code 135 :hex "87" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   136 {:code 136 :hex "88" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   137 {:code 137 :hex "89" :status :service :names [:ESR]} ; Erweiterte Dienste vom Typ 6 auswählen
   138 {:code 138 :hex "8A" :status :service :names [:PGSER]} ; Seitendienst anfordern
   139 {:code 139 :hex "8B" :status :service :names [:CVAF :CVAFDIR :CVAFDSM :CVAFSEQ :CVAFVOL :CVAFVRF]} ; Auf VTOC und Index zugreifen
   140 {:code 140 :hex "8C" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   141 {:code 141 :hex "8D" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   142 {:code 142 :hex "8E" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   143 {:code 143 :hex "8F" :status :service :names [:CIPHER :EMK :GENKEY :RETKEY]} ; Kryptodienst auswählen
   144 {:code 144 :hex "90" :status :no-macro :names [:INTERNAL]} ; Kein Makro in Tabelle 4-1 angegeben
   145 {:code 145 :hex "91" :status :reserved :names [:RESERVED]} ; Im Referenzprofil reserviert
   146 {:code 146 :hex "92" :status :service :names [:BPESVC]} ; BPESVC-Systemdienst aufrufen
   147 {:code 147 :hex "93" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   148 {:code 148 :hex "94" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   149 {:code 149 :hex "95" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   150 {:code 150 :hex "96" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   151 {:code 151 :hex "97" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   152 {:code 152 :hex "98" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   153 {:code 153 :hex "99" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   154 {:code 154 :hex "9A" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   155 {:code 155 :hex "9B" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   156 {:code 156 :hex "9C" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   157 {:code 157 :hex "9D" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   158 {:code 158 :hex "9E" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   159 {:code 159 :hex "9F" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   160 {:code 160 :hex "A0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   161 {:code 161 :hex "A1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   162 {:code 162 :hex "A2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   163 {:code 163 :hex "A3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   164 {:code 164 :hex "A4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   165 {:code 165 :hex "A5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   166 {:code 166 :hex "A6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   167 {:code 167 :hex "A7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   168 {:code 168 :hex "A8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   169 {:code 169 :hex "A9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   170 {:code 170 :hex "AA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   171 {:code 171 :hex "AB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   172 {:code 172 :hex "AC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   173 {:code 173 :hex "AD" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   174 {:code 174 :hex "AE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   175 {:code 175 :hex "AF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   176 {:code 176 :hex "B0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   177 {:code 177 :hex "B1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   178 {:code 178 :hex "B2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   179 {:code 179 :hex "B3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   180 {:code 180 :hex "B4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   181 {:code 181 :hex "B5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   182 {:code 182 :hex "B6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   183 {:code 183 :hex "B7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   184 {:code 184 :hex "B8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   185 {:code 185 :hex "B9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   186 {:code 186 :hex "BA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   187 {:code 187 :hex "BB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   188 {:code 188 :hex "BC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   189 {:code 189 :hex "BD" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   190 {:code 190 :hex "BE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   191 {:code 191 :hex "BF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   192 {:code 192 :hex "C0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   193 {:code 193 :hex "C1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   194 {:code 194 :hex "C2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   195 {:code 195 :hex "C3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   196 {:code 196 :hex "C4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   197 {:code 197 :hex "C5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   198 {:code 198 :hex "C6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   199 {:code 199 :hex "C7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   200 {:code 200 :hex "C8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   201 {:code 201 :hex "C9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   202 {:code 202 :hex "CA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   203 {:code 203 :hex "CB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   204 {:code 204 :hex "CC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   205 {:code 205 :hex "CD" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   206 {:code 206 :hex "CE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   207 {:code 207 :hex "CF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   208 {:code 208 :hex "D0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   209 {:code 209 :hex "D1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   210 {:code 210 :hex "D2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   211 {:code 211 :hex "D3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   212 {:code 212 :hex "D4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   213 {:code 213 :hex "D5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   214 {:code 214 :hex "D6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   215 {:code 215 :hex "D7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   216 {:code 216 :hex "D8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   217 {:code 217 :hex "D9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   218 {:code 218 :hex "DA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   219 {:code 219 :hex "DB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   220 {:code 220 :hex "DC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   221 {:code 221 :hex "DD" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   222 {:code 222 :hex "DE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   223 {:code 223 :hex "DF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   224 {:code 224 :hex "E0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   225 {:code 225 :hex "E1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   226 {:code 226 :hex "E2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   227 {:code 227 :hex "E3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   228 {:code 228 :hex "E4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   229 {:code 229 :hex "E5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   230 {:code 230 :hex "E6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   231 {:code 231 :hex "E7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   232 {:code 232 :hex "E8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   233 {:code 233 :hex "E9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   234 {:code 234 :hex "EA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   235 {:code 235 :hex "EB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   236 {:code 236 :hex "EC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   237 {:code 237 :hex "ED" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   238 {:code 238 :hex "EE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   239 {:code 239 :hex "EF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   240 {:code 240 :hex "F0" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   241 {:code 241 :hex "F1" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   242 {:code 242 :hex "F2" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   243 {:code 243 :hex "F3" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   244 {:code 244 :hex "F4" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   245 {:code 245 :hex "F5" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   246 {:code 246 :hex "F6" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   247 {:code 247 :hex "F7" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   248 {:code 248 :hex "F8" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   249 {:code 249 :hex "F9" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   250 {:code 250 :hex "FA" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   251 {:code 251 :hex "FB" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   252 {:code 252 :hex "FC" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   253 {:code 253 :hex "FD" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   254 {:code 254 :hex "FE" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
   255 {:code 255 :hex "FF" :status :unlisted :names [:UNLISTED]} ; Keine Zuordnung in Tabelle 4-1
  })


(defn- ^{:static true :edit "2026-12-20"} stub
  "Markiert den fehlenden Dienst oder löst im strikten Modus eine Ausnahme aus."
  [cpu ir]
  (when (:strict-svc? cpu)
    (throw (ex-info "Unimplemented SVC" (assoc (:last-svc cpu) :ir ir))))
  (assoc cpu :last-svc (assoc (:last-svc cpu) :stub? true)))


(defn ^{:static true :edit "2026-12-20"} svc-000
  "SVC 000 (EXCP/XDAP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EXCP/XDAP


(defn ^{:static true :edit "2026-12-20"} svc-001
  "SVC 001 (WAIT/WAITR/PRTOV). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; WAIT/WAITR/PRTOV


(defn ^{:static true :edit "2026-12-20"} svc-002
  "SVC 002 (POST). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; POST


(defn ^{:static true :edit "2026-12-20"} svc-003
  "SVC 003 (EXIT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EXIT


(defn ^{:static true :edit "2026-12-20"} svc-004
  "SVC 004 (GETMAIN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GETMAIN


(defn ^{:static true :edit "2026-12-20"} svc-005
  "SVC 005 (FREEMAIN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; FREEMAIN


(defn ^{:static true :edit "2026-12-20"} svc-006
  "SVC 006 (LINK/LINKX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; LINK/LINKX


(defn ^{:static true :edit "2026-12-20"} svc-007
  "SVC 007 (XCTL/XCTLX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; XCTL/XCTLX


(defn ^{:static true :edit "2026-12-20"} svc-008
  "SVC 008 (LOAD). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; LOAD


(defn ^{:static true :edit "2026-12-20"} svc-009
  "SVC 009 (DELETE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DELETE


(defn ^{:static true :edit "2026-12-20"} svc-010
  "SVC 010 (GETMAIN/FREEMAIN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GETMAIN/FREEMAIN


(defn ^{:static true :edit "2026-12-20"} svc-011
  "SVC 011 (TIME). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TIME


(defn ^{:static true :edit "2026-12-20"} svc-012
  "SVC 012 (SYNCH/SYNCHX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SYNCH/SYNCHX


(defn ^{:static true :edit "2026-12-20"} svc-013
  "SVC 013 (ABEND). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ABEND


(defn ^{:static true :edit "2026-12-20"} svc-014
  "SVC 014 (SPIE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SPIE


(defn ^{:static true :edit "2026-12-20"} svc-015
  "SVC 015 (ERREXCP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ERREXCP


(defn ^{:static true :edit "2026-12-20"} svc-016
  "SVC 016 (PURGE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PURGE


(defn ^{:static true :edit "2026-12-20"} svc-017
  "SVC 017 (RESTORE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESTORE


(defn ^{:static true :edit "2026-12-20"} svc-018
  "SVC 018 (BLDL/FIND). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; BLDL/FIND


(defn ^{:static true :edit "2026-12-20"} svc-019
  "SVC 019 (OPEN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; OPEN


(defn ^{:static true :edit "2026-12-20"} svc-020
  "SVC 020 (CLOSE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CLOSE


(defn ^{:static true :edit "2026-12-20"} svc-021
  "SVC 021 (STOW). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; STOW


(defn ^{:static true :edit "2026-12-20"} svc-022
  "SVC 022 (OPEN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; OPEN


(defn ^{:static true :edit "2026-12-20"} svc-023
  "SVC 023 (CLOSE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CLOSE


(defn ^{:static true :edit "2026-12-20"} svc-024
  "SVC 024 (DEVTYPE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DEVTYPE


(defn ^{:static true :edit "2026-12-20"} svc-025
  "SVC 025 (TRKBAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TRKBAL


(defn ^{:static true :edit "2026-12-20"} svc-026
  "SVC 026 (CATALOG/INDEX/LOCATE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CATALOG/INDEX/LOCATE


(defn ^{:static true :edit "2026-12-20"} svc-027
  "SVC 027 (OBTAIN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; OBTAIN


(defn ^{:static true :edit "2026-12-20"} svc-028
  "SVC 028 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-029
  "SVC 029 (SCRATCH). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SCRATCH


(defn ^{:static true :edit "2026-12-20"} svc-030
  "SVC 030 (RENAME). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RENAME


(defn ^{:static true :edit "2026-12-20"} svc-031
  "SVC 031 (FEOV). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; FEOV


(defn ^{:static true :edit "2026-12-20"} svc-032
  "SVC 032 (REALLOC). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; REALLOC


(defn ^{:static true :edit "2026-12-20"} svc-033
  "SVC 033 (IOHALT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; IOHALT


(defn ^{:static true :edit "2026-12-20"} svc-034
  "SVC 034 (MGCR/MGCRE/QEDIT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; MGCR/MGCRE/QEDIT


(defn ^{:static true :edit "2026-12-20"} svc-035
  "SVC 035 (WTO/WTOR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; WTO/WTOR


(defn ^{:static true :edit "2026-12-20"} svc-036
  "SVC 036 (WTL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; WTL


(defn ^{:static true :edit "2026-12-20"} svc-037
  "SVC 037 (SEGLD/SEGWT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SEGLD/SEGWT


(defn ^{:static true :edit "2026-12-20"} svc-038
  "SVC 038 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-039
  "SVC 039 (LABEL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; LABEL


(defn ^{:static true :edit "2026-12-20"} svc-040
  "SVC 040 (EXTRACT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EXTRACT


(defn ^{:static true :edit "2026-12-20"} svc-041
  "SVC 041 (IDENTIFY). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; IDENTIFY


(defn ^{:static true :edit "2026-12-20"} svc-042
  "SVC 042 (ATTACH/ATTACHX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ATTACH/ATTACHX


(defn ^{:static true :edit "2026-12-20"} svc-043
  "SVC 043 (CIRB). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CIRB


(defn ^{:static true :edit "2026-12-20"} svc-044
  "SVC 044 (CHAP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CHAP


(defn ^{:static true :edit "2026-12-20"} svc-045
  "SVC 045 (OVLYBRCH). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; OVLYBRCH


(defn ^{:static true :edit "2026-12-20"} svc-046
  "SVC 046 (STIMERM/TTIMER). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; STIMERM/TTIMER


(defn ^{:static true :edit "2026-12-20"} svc-047
  "SVC 047 (STIMER/STIMERM). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; STIMER/STIMERM


(defn ^{:static true :edit "2026-12-20"} svc-048
  "SVC 048 (DEQ). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DEQ


(defn ^{:static true :edit "2026-12-20"} svc-049
  "SVC 049 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-050
  "SVC 050 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-051
  "SVC 051 (SDUMP/SDUMPX/SNAP/SNAPX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SDUMP/SDUMPX/SNAP/SNAPX


(defn ^{:static true :edit "2026-12-20"} svc-052
  "SVC 052 (RESTART). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESTART


(defn ^{:static true :edit "2026-12-20"} svc-053
  "SVC 053 (RELEX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RELEX


(defn ^{:static true :edit "2026-12-20"} svc-054
  "SVC 054 (DISABLE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DISABLE


(defn ^{:static true :edit "2026-12-20"} svc-055
  "SVC 055 (EOV). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EOV


(defn ^{:static true :edit "2026-12-20"} svc-056
  "SVC 056 (ENQ/RESERVE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ENQ/RESERVE


(defn ^{:static true :edit "2026-12-20"} svc-057
  "SVC 057 (FREEDBUF). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; FREEDBUF


(defn ^{:static true :edit "2026-12-20"} svc-058
  "SVC 058 (RELBUF/REQBUF). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RELBUF/REQBUF


(defn ^{:static true :edit "2026-12-20"} svc-059
  "SVC 059 (OLTEP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; OLTEP


(defn ^{:static true :edit "2026-12-20"} svc-060
  "SVC 060 (ESTAE/STAE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ESTAE/STAE


(defn ^{:static true :edit "2026-12-20"} svc-061
  "SVC 061 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-062
  "SVC 062 (DETACH). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DETACH


(defn ^{:static true :edit "2026-12-20"} svc-063
  "SVC 063 (CHKPT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CHKPT


(defn ^{:static true :edit "2026-12-20"} svc-064
  "SVC 064 (RDJFCB). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RDJFCB


(defn ^{:static true :edit "2026-12-20"} svc-065
  "SVC 065 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-066
  "SVC 066 (BTAMTEST). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; BTAMTEST


(defn ^{:static true :edit "2026-12-20"} svc-067
  "SVC 067 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-068
  "SVC 068 (SYNADAF/SYNADRLS). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SYNADAF/SYNADRLS


(defn ^{:static true :edit "2026-12-20"} svc-069
  "SVC 069 (BSP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; BSP


(defn ^{:static true :edit "2026-12-20"} svc-070
  "SVC 070 (GSERV). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GSERV


(defn ^{:static true :edit "2026-12-20"} svc-071
  "SVC 071 (ASGNBFR/BUFINQ/RLSEBFR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ASGNBFR/BUFINQ/RLSEBFR


(defn ^{:static true :edit "2026-12-20"} svc-072
  "SVC 072 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-073
  "SVC 073 (SPAR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SPAR


(defn ^{:static true :edit "2026-12-20"} svc-074
  "SVC 074 (DAR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DAR


(defn ^{:static true :edit "2026-12-20"} svc-075
  "SVC 075 (DQUEUE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DQUEUE


(defn ^{:static true :edit "2026-12-20"} svc-076
  "SVC 076 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-077
  "SVC 077 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-078
  "SVC 078 (LSPACE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; LSPACE


(defn ^{:static true :edit "2026-12-20"} svc-079
  "SVC 079 (STATUS). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; STATUS


(defn ^{:static true :edit "2026-12-20"} svc-080
  "SVC 080 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-081
  "SVC 081 (SETDEV/SETPRT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SETDEV/SETPRT


(defn ^{:static true :edit "2026-12-20"} svc-082
  "SVC 082 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-083
  "SVC 083 (SMFEWTM/SMFWTM). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SMFEWTM/SMFWTM


(defn ^{:static true :edit "2026-12-20"} svc-084
  "SVC 084 (GRAPHICS). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GRAPHICS


(defn ^{:static true :edit "2026-12-20"} svc-085
  "SVC 085 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-086
  "SVC 086 (ATLAS). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ATLAS


(defn ^{:static true :edit "2026-12-20"} svc-087
  "SVC 087 (DOM). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DOM


(defn ^{:static true :edit "2026-12-20"} svc-088
  "SVC 088 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-089
  "SVC 089 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-090
  "SVC 090 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-091
  "SVC 091 (VOLSTAT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; VOLSTAT


(defn ^{:static true :edit "2026-12-20"} svc-092
  "SVC 092 (TCBEXCP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TCBEXCP


(defn ^{:static true :edit "2026-12-20"} svc-093
  "SVC 093 (TGET/TPG/TPUT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TGET/TPG/TPUT


(defn ^{:static true :edit "2026-12-20"} svc-094
  "SVC 094 (GTDEVSIZ/GTSIZE/GTTERM/STATTN/STAUTOCP/STAUTOLN/STBREAK/STCC/STCLEAR/STCOM/STFSMODE/STLINENO/STSIZE/STTMPMD/STTRAN/TCLEARQ). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GTDEVSIZ/GTSIZE/GTTERM/STATTN/STAUTOCP/STAUTOLN/STBREAK/STCC/STCLEAR/STCOM/STFSMODE/STLINENO/STSIZE/STTMPMD/STTRAN/TCLEARQ


(defn ^{:static true :edit "2026-12-20"} svc-095
  "SVC 095 (SYSEVENT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; SYSEVENT


(defn ^{:static true :edit "2026-12-20"} svc-096
  "SVC 096 (STAX). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; STAX


(defn ^{:static true :edit "2026-12-20"} svc-097
  "SVC 097 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-098
  "SVC 098 (PROTECT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PROTECT


(defn ^{:static true :edit "2026-12-20"} svc-099
  "SVC 099 (DYNALLOC). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DYNALLOC


(defn ^{:static true :edit "2026-12-20"} svc-100
  "SVC 100 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-101
  "SVC 101 (QTIP). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; QTIP


(defn ^{:static true :edit "2026-12-20"} svc-102
  "SVC 102 (AQCTL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; AQCTL


(defn ^{:static true :edit "2026-12-20"} svc-103
  "SVC 103 (XLATE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; XLATE


(defn ^{:static true :edit "2026-12-20"} svc-104
  "SVC 104 (TOPCTL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TOPCTL


(defn ^{:static true :edit "2026-12-20"} svc-105
  "SVC 105 (IMGLIB). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; IMGLIB


(defn ^{:static true :edit "2026-12-20"} svc-106
  "SVC 106 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-107
  "SVC 107 (MODESET). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; MODESET


(defn ^{:static true :edit "2026-12-20"} svc-108
  "SVC 108 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-109
  "SVC 109 (ESR/ESPIE/IFAUSAGE/MFDATA/MFSTART/MSGDISP/OUTADD/OUTDEL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ESR/ESPIE/IFAUSAGE/MFDATA/MFSTART/MSGDISP/OUTADD/OUTDEL


(defn ^{:static true :edit "2026-12-20"} svc-110
  "SVC 110 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-111
  "SVC 111 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-112
  "SVC 112 (PGRLSE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PGRLSE


(defn ^{:static true :edit "2026-12-20"} svc-113
  "SVC 113 (PGANY/PGFIX/PGFREE/PGLOAD/PGOUT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PGANY/PGFIX/PGFREE/PGLOAD/PGOUT


(defn ^{:static true :edit "2026-12-20"} svc-114
  "SVC 114 (EXCPVR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EXCPVR


(defn ^{:static true :edit "2026-12-20"} svc-115
  "SVC 115 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-116
  "SVC 116 (ESR/CALLDISP/CHNGNTRY/IECTATNR/IECTCHGA/IECTRDTI/RESETPL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ESR/CALLDISP/CHNGNTRY/IECTATNR/IECTCHGA/IECTRDTI/RESETPL


(defn ^{:static true :edit "2026-12-20"} svc-117
  "SVC 117 (DEBCHK). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; DEBCHK


(defn ^{:static true :edit "2026-12-20"} svc-118
  "SVC 118 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-119
  "SVC 119 (TESTAUTH). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TESTAUTH


(defn ^{:static true :edit "2026-12-20"} svc-120
  "SVC 120 (GETMAIN/FREEMAIN). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; GETMAIN/FREEMAIN


(defn ^{:static true :edit "2026-12-20"} svc-121
  "SVC 121 (VSAM). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; VSAM


(defn ^{:static true :edit "2026-12-20"} svc-122
  "SVC 122 (ESR/EVENTS/LINK/LOAD/XCTL/STIMERE/VALIDATE). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ESR/EVENTS/LINK/LOAD/XCTL/STIMERE/VALIDATE


(defn ^{:static true :edit "2026-12-20"} svc-123
  "SVC 123 (PURGEDQ). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PURGEDQ


(defn ^{:static true :edit "2026-12-20"} svc-124
  "SVC 124 (TPIO). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; TPIO


(defn ^{:static true :edit "2026-12-20"} svc-125
  "SVC 125 (EVENTS). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; EVENTS


(defn ^{:static true :edit "2026-12-20"} svc-126
  "SVC 126 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-127
  "SVC 127 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-128
  "SVC 128 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-129
  "SVC 129 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-130
  "SVC 130 (RACHECK). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RACHECK


(defn ^{:static true :edit "2026-12-20"} svc-131
  "SVC 131 (RACINIT). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RACINIT


(defn ^{:static true :edit "2026-12-20"} svc-132
  "SVC 132 (RACLIST). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RACLIST


(defn ^{:static true :edit "2026-12-20"} svc-133
  "SVC 133 (RACDEF). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RACDEF


(defn ^{:static true :edit "2026-12-20"} svc-134
  "SVC 134 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-135
  "SVC 135 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-136
  "SVC 136 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-137
  "SVC 137 (ESR). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; ESR


(defn ^{:static true :edit "2026-12-20"} svc-138
  "SVC 138 (PGSER). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; PGSER


(defn ^{:static true :edit "2026-12-20"} svc-139
  "SVC 139 (CVAF/CVAFDIR/CVAFDSM/CVAFSEQ/CVAFVOL/CVAFVRF). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CVAF/CVAFDIR/CVAFDSM/CVAFSEQ/CVAFVOL/CVAFVRF


(defn ^{:static true :edit "2026-12-20"} svc-140
  "SVC 140 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-141
  "SVC 141 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-142
  "SVC 142 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-143
  "SVC 143 (CIPHER/EMK/GENKEY/RETKEY). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; CIPHER/EMK/GENKEY/RETKEY


(defn ^{:static true :edit "2026-12-20"} svc-144
  "SVC 144 (INTERNAL). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; INTERNAL


(defn ^{:static true :edit "2026-12-20"} svc-145
  "SVC 145 (RESERVED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; RESERVED


(defn ^{:static true :edit "2026-12-20"} svc-146
  "SVC 146 (BPESVC). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; BPESVC


(defn ^{:static true :edit "2026-12-20"} svc-147
  "SVC 147 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-148
  "SVC 148 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-149
  "SVC 149 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-150
  "SVC 150 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-151
  "SVC 151 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-152
  "SVC 152 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-153
  "SVC 153 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-154
  "SVC 154 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-155
  "SVC 155 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-156
  "SVC 156 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-157
  "SVC 157 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-158
  "SVC 158 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-159
  "SVC 159 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-160
  "SVC 160 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-161
  "SVC 161 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-162
  "SVC 162 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-163
  "SVC 163 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-164
  "SVC 164 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-165
  "SVC 165 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-166
  "SVC 166 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-167
  "SVC 167 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-168
  "SVC 168 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-169
  "SVC 169 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-170
  "SVC 170 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-171
  "SVC 171 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-172
  "SVC 172 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-173
  "SVC 173 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-174
  "SVC 174 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-175
  "SVC 175 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-176
  "SVC 176 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-177
  "SVC 177 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-178
  "SVC 178 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-179
  "SVC 179 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-180
  "SVC 180 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-181
  "SVC 181 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-182
  "SVC 182 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-183
  "SVC 183 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-184
  "SVC 184 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-185
  "SVC 185 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-186
  "SVC 186 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-187
  "SVC 187 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-188
  "SVC 188 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-189
  "SVC 189 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-190
  "SVC 190 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-191
  "SVC 191 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-192
  "SVC 192 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-193
  "SVC 193 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-194
  "SVC 194 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-195
  "SVC 195 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-196
  "SVC 196 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-197
  "SVC 197 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-198
  "SVC 198 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-199
  "SVC 199 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-200
  "SVC 200 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-201
  "SVC 201 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-202
  "SVC 202 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-203
  "SVC 203 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-204
  "SVC 204 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-205
  "SVC 205 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-206
  "SVC 206 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-207
  "SVC 207 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-208
  "SVC 208 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-209
  "SVC 209 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-210
  "SVC 210 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-211
  "SVC 211 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-212
  "SVC 212 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-213
  "SVC 213 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-214
  "SVC 214 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-215
  "SVC 215 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-216
  "SVC 216 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-217
  "SVC 217 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-218
  "SVC 218 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-219
  "SVC 219 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-220
  "SVC 220 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-221
  "SVC 221 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-222
  "SVC 222 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-223
  "SVC 223 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-224
  "SVC 224 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-225
  "SVC 225 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-226
  "SVC 226 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-227
  "SVC 227 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-228
  "SVC 228 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-229
  "SVC 229 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-230
  "SVC 230 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-231
  "SVC 231 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-232
  "SVC 232 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-233
  "SVC 233 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-234
  "SVC 234 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-235
  "SVC 235 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-236
  "SVC 236 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-237
  "SVC 237 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-238
  "SVC 238 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-239
  "SVC 239 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-240
  "SVC 240 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-241
  "SVC 241 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-242
  "SVC 242 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-243
  "SVC 243 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-244
  "SVC 244 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-245
  "SVC 245 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-246
  "SVC 246 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-247
  "SVC 247 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-248
  "SVC 248 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-249
  "SVC 249 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-250
  "SVC 250 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-251
  "SVC 251 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-252
  "SVC 252 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-253
  "SVC 253 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-254
  "SVC 254 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(defn ^{:static true :edit "2026-12-20"} svc-255
  "SVC 255 (UNLISTED). Standard-Stub ohne Gastimplementierung. Im strikten Modus wird der Aufruf abgewiesen."
  [cpu ir] (stub cpu ir)) ; UNLISTED


(def ^{:static true :edit "2026-12-20"} jump-table
  "Datenbindung jump-table für SVC-Katalog und austauschbare Supervisor-Routinen."
  {
     0 #'svc-000 ; 00 EXCP/XDAP
     1 #'svc-001 ; 01 WAIT/WAITR/PRTOV
     2 #'svc-002 ; 02 POST
     3 #'svc-003 ; 03 EXIT
     4 #'svc-004 ; 04 GETMAIN
     5 #'svc-005 ; 05 FREEMAIN
     6 #'svc-006 ; 06 LINK/LINKX
     7 #'svc-007 ; 07 XCTL/XCTLX
     8 #'svc-008 ; 08 LOAD
     9 #'svc-009 ; 09 DELETE
    10 #'svc-010 ; 0A GETMAIN/FREEMAIN
    11 #'svc-011 ; 0B TIME
    12 #'svc-012 ; 0C SYNCH/SYNCHX
    13 #'svc-013 ; 0D ABEND
    14 #'svc-014 ; 0E SPIE
    15 #'svc-015 ; 0F ERREXCP
    16 #'svc-016 ; 10 PURGE
    17 #'svc-017 ; 11 RESTORE
    18 #'svc-018 ; 12 BLDL/FIND
    19 #'svc-019 ; 13 OPEN
    20 #'svc-020 ; 14 CLOSE
    21 #'svc-021 ; 15 STOW
    22 #'svc-022 ; 16 OPEN
    23 #'svc-023 ; 17 CLOSE
    24 #'svc-024 ; 18 DEVTYPE
    25 #'svc-025 ; 19 TRKBAL
    26 #'svc-026 ; 1A CATALOG/INDEX/LOCATE
    27 #'svc-027 ; 1B OBTAIN
    28 #'svc-028 ; 1C RESERVED
    29 #'svc-029 ; 1D SCRATCH
    30 #'svc-030 ; 1E RENAME
    31 #'svc-031 ; 1F FEOV
    32 #'svc-032 ; 20 REALLOC
    33 #'svc-033 ; 21 IOHALT
    34 #'svc-034 ; 22 MGCR/MGCRE/QEDIT
    35 #'svc-035 ; 23 WTO/WTOR
    36 #'svc-036 ; 24 WTL
    37 #'svc-037 ; 25 SEGLD/SEGWT
    38 #'svc-038 ; 26 RESERVED
    39 #'svc-039 ; 27 LABEL
    40 #'svc-040 ; 28 EXTRACT
    41 #'svc-041 ; 29 IDENTIFY
    42 #'svc-042 ; 2A ATTACH/ATTACHX
    43 #'svc-043 ; 2B CIRB
    44 #'svc-044 ; 2C CHAP
    45 #'svc-045 ; 2D OVLYBRCH
    46 #'svc-046 ; 2E STIMERM/TTIMER
    47 #'svc-047 ; 2F STIMER/STIMERM
    48 #'svc-048 ; 30 DEQ
    49 #'svc-049 ; 31 RESERVED
    50 #'svc-050 ; 32 RESERVED
    51 #'svc-051 ; 33 SDUMP/SDUMPX/SNAP/SNAPX
    52 #'svc-052 ; 34 RESTART
    53 #'svc-053 ; 35 RELEX
    54 #'svc-054 ; 36 DISABLE
    55 #'svc-055 ; 37 EOV
    56 #'svc-056 ; 38 ENQ/RESERVE
    57 #'svc-057 ; 39 FREEDBUF
    58 #'svc-058 ; 3A RELBUF/REQBUF
    59 #'svc-059 ; 3B OLTEP
    60 #'svc-060 ; 3C ESTAE/STAE
    61 #'svc-061 ; 3D INTERNAL
    62 #'svc-062 ; 3E DETACH
    63 #'svc-063 ; 3F CHKPT
    64 #'svc-064 ; 40 RDJFCB
    65 #'svc-065 ; 41 RESERVED
    66 #'svc-066 ; 42 BTAMTEST
    67 #'svc-067 ; 43 RESERVED
    68 #'svc-068 ; 44 SYNADAF/SYNADRLS
    69 #'svc-069 ; 45 BSP
    70 #'svc-070 ; 46 GSERV
    71 #'svc-071 ; 47 ASGNBFR/BUFINQ/RLSEBFR
    72 #'svc-072 ; 48 INTERNAL
    73 #'svc-073 ; 49 SPAR
    74 #'svc-074 ; 4A DAR
    75 #'svc-075 ; 4B DQUEUE
    76 #'svc-076 ; 4C INTERNAL
    77 #'svc-077 ; 4D RESERVED
    78 #'svc-078 ; 4E LSPACE
    79 #'svc-079 ; 4F STATUS
    80 #'svc-080 ; 50 RESERVED
    81 #'svc-081 ; 51 SETDEV/SETPRT
    82 #'svc-082 ; 52 RESERVED
    83 #'svc-083 ; 53 SMFEWTM/SMFWTM
    84 #'svc-084 ; 54 GRAPHICS
    85 #'svc-085 ; 55 INTERNAL
    86 #'svc-086 ; 56 ATLAS
    87 #'svc-087 ; 57 DOM
    88 #'svc-088 ; 58 RESERVED
    89 #'svc-089 ; 59 RESERVED
    90 #'svc-090 ; 5A RESERVED
    91 #'svc-091 ; 5B VOLSTAT
    92 #'svc-092 ; 5C TCBEXCP
    93 #'svc-093 ; 5D TGET/TPG/TPUT
    94 #'svc-094 ; 5E GTDEVSIZ/GTSIZE/GTTERM/STATTN/STAUTOCP/STAUTOLN/STBREAK/STCC/STCLEAR/STCOM/STFSMODE/STLINENO/STSIZE/STTMPMD/STTRAN/TCLEARQ
    95 #'svc-095 ; 5F SYSEVENT
    96 #'svc-096 ; 60 STAX
    97 #'svc-097 ; 61 INTERNAL
    98 #'svc-098 ; 62 PROTECT
    99 #'svc-099 ; 63 DYNALLOC
   100 #'svc-100 ; 64 INTERNAL
   101 #'svc-101 ; 65 QTIP
   102 #'svc-102 ; 66 AQCTL
   103 #'svc-103 ; 67 XLATE
   104 #'svc-104 ; 68 TOPCTL
   105 #'svc-105 ; 69 IMGLIB
   106 #'svc-106 ; 6A RESERVED
   107 #'svc-107 ; 6B MODESET
   108 #'svc-108 ; 6C RESERVED
   109 #'svc-109 ; 6D ESR/ESPIE/IFAUSAGE/MFDATA/MFSTART/MSGDISP/OUTADD/OUTDEL
   110 #'svc-110 ; 6E RESERVED
   111 #'svc-111 ; 6F INTERNAL
   112 #'svc-112 ; 70 PGRLSE
   113 #'svc-113 ; 71 PGANY/PGFIX/PGFREE/PGLOAD/PGOUT
   114 #'svc-114 ; 72 EXCPVR
   115 #'svc-115 ; 73 RESERVED
   116 #'svc-116 ; 74 ESR/CALLDISP/CHNGNTRY/IECTATNR/IECTCHGA/IECTRDTI/RESETPL
   117 #'svc-117 ; 75 DEBCHK
   118 #'svc-118 ; 76 RESERVED
   119 #'svc-119 ; 77 TESTAUTH
   120 #'svc-120 ; 78 GETMAIN/FREEMAIN
   121 #'svc-121 ; 79 VSAM
   122 #'svc-122 ; 7A ESR/EVENTS/LINK/LOAD/XCTL/STIMERE/VALIDATE
   123 #'svc-123 ; 7B PURGEDQ
   124 #'svc-124 ; 7C TPIO
   125 #'svc-125 ; 7D EVENTS
   126 #'svc-126 ; 7E RESERVED
   127 #'svc-127 ; 7F RESERVED
   128 #'svc-128 ; 80 RESERVED
   129 #'svc-129 ; 81 RESERVED
   130 #'svc-130 ; 82 RACHECK
   131 #'svc-131 ; 83 RACINIT
   132 #'svc-132 ; 84 RACLIST
   133 #'svc-133 ; 85 RACDEF
   134 #'svc-134 ; 86 RESERVED
   135 #'svc-135 ; 87 RESERVED
   136 #'svc-136 ; 88 RESERVED
   137 #'svc-137 ; 89 ESR
   138 #'svc-138 ; 8A PGSER
   139 #'svc-139 ; 8B CVAF/CVAFDIR/CVAFDSM/CVAFSEQ/CVAFVOL/CVAFVRF
   140 #'svc-140 ; 8C UNLISTED
   141 #'svc-141 ; 8D UNLISTED
   142 #'svc-142 ; 8E UNLISTED
   143 #'svc-143 ; 8F CIPHER/EMK/GENKEY/RETKEY
   144 #'svc-144 ; 90 INTERNAL
   145 #'svc-145 ; 91 RESERVED
   146 #'svc-146 ; 92 BPESVC
   147 #'svc-147 ; 93 UNLISTED
   148 #'svc-148 ; 94 UNLISTED
   149 #'svc-149 ; 95 UNLISTED
   150 #'svc-150 ; 96 UNLISTED
   151 #'svc-151 ; 97 UNLISTED
   152 #'svc-152 ; 98 UNLISTED
   153 #'svc-153 ; 99 UNLISTED
   154 #'svc-154 ; 9A UNLISTED
   155 #'svc-155 ; 9B UNLISTED
   156 #'svc-156 ; 9C UNLISTED
   157 #'svc-157 ; 9D UNLISTED
   158 #'svc-158 ; 9E UNLISTED
   159 #'svc-159 ; 9F UNLISTED
   160 #'svc-160 ; A0 UNLISTED
   161 #'svc-161 ; A1 UNLISTED
   162 #'svc-162 ; A2 UNLISTED
   163 #'svc-163 ; A3 UNLISTED
   164 #'svc-164 ; A4 UNLISTED
   165 #'svc-165 ; A5 UNLISTED
   166 #'svc-166 ; A6 UNLISTED
   167 #'svc-167 ; A7 UNLISTED
   168 #'svc-168 ; A8 UNLISTED
   169 #'svc-169 ; A9 UNLISTED
   170 #'svc-170 ; AA UNLISTED
   171 #'svc-171 ; AB UNLISTED
   172 #'svc-172 ; AC UNLISTED
   173 #'svc-173 ; AD UNLISTED
   174 #'svc-174 ; AE UNLISTED
   175 #'svc-175 ; AF UNLISTED
   176 #'svc-176 ; B0 UNLISTED
   177 #'svc-177 ; B1 UNLISTED
   178 #'svc-178 ; B2 UNLISTED
   179 #'svc-179 ; B3 UNLISTED
   180 #'svc-180 ; B4 UNLISTED
   181 #'svc-181 ; B5 UNLISTED
   182 #'svc-182 ; B6 UNLISTED
   183 #'svc-183 ; B7 UNLISTED
   184 #'svc-184 ; B8 UNLISTED
   185 #'svc-185 ; B9 UNLISTED
   186 #'svc-186 ; BA UNLISTED
   187 #'svc-187 ; BB UNLISTED
   188 #'svc-188 ; BC UNLISTED
   189 #'svc-189 ; BD UNLISTED
   190 #'svc-190 ; BE UNLISTED
   191 #'svc-191 ; BF UNLISTED
   192 #'svc-192 ; C0 UNLISTED
   193 #'svc-193 ; C1 UNLISTED
   194 #'svc-194 ; C2 UNLISTED
   195 #'svc-195 ; C3 UNLISTED
   196 #'svc-196 ; C4 UNLISTED
   197 #'svc-197 ; C5 UNLISTED
   198 #'svc-198 ; C6 UNLISTED
   199 #'svc-199 ; C7 UNLISTED
   200 #'svc-200 ; C8 UNLISTED
   201 #'svc-201 ; C9 UNLISTED
   202 #'svc-202 ; CA UNLISTED
   203 #'svc-203 ; CB UNLISTED
   204 #'svc-204 ; CC UNLISTED
   205 #'svc-205 ; CD UNLISTED
   206 #'svc-206 ; CE UNLISTED
   207 #'svc-207 ; CF UNLISTED
   208 #'svc-208 ; D0 UNLISTED
   209 #'svc-209 ; D1 UNLISTED
   210 #'svc-210 ; D2 UNLISTED
   211 #'svc-211 ; D3 UNLISTED
   212 #'svc-212 ; D4 UNLISTED
   213 #'svc-213 ; D5 UNLISTED
   214 #'svc-214 ; D6 UNLISTED
   215 #'svc-215 ; D7 UNLISTED
   216 #'svc-216 ; D8 UNLISTED
   217 #'svc-217 ; D9 UNLISTED
   218 #'svc-218 ; DA UNLISTED
   219 #'svc-219 ; DB UNLISTED
   220 #'svc-220 ; DC UNLISTED
   221 #'svc-221 ; DD UNLISTED
   222 #'svc-222 ; DE UNLISTED
   223 #'svc-223 ; DF UNLISTED
   224 #'svc-224 ; E0 UNLISTED
   225 #'svc-225 ; E1 UNLISTED
   226 #'svc-226 ; E2 UNLISTED
   227 #'svc-227 ; E3 UNLISTED
   228 #'svc-228 ; E4 UNLISTED
   229 #'svc-229 ; E5 UNLISTED
   230 #'svc-230 ; E6 UNLISTED
   231 #'svc-231 ; E7 UNLISTED
   232 #'svc-232 ; E8 UNLISTED
   233 #'svc-233 ; E9 UNLISTED
   234 #'svc-234 ; EA UNLISTED
   235 #'svc-235 ; EB UNLISTED
   236 #'svc-236 ; EC UNLISTED
   237 #'svc-237 ; ED UNLISTED
   238 #'svc-238 ; EE UNLISTED
   239 #'svc-239 ; EF UNLISTED
   240 #'svc-240 ; F0 UNLISTED
   241 #'svc-241 ; F1 UNLISTED
   242 #'svc-242 ; F2 UNLISTED
   243 #'svc-243 ; F3 UNLISTED
   244 #'svc-244 ; F4 UNLISTED
   245 #'svc-245 ; F5 UNLISTED
   246 #'svc-246 ; F6 UNLISTED
   247 #'svc-247 ; F7 UNLISTED
   248 #'svc-248 ; F8 UNLISTED
   249 #'svc-249 ; F9 UNLISTED
   250 #'svc-250 ; FA UNLISTED
   251 #'svc-251 ; FB UNLISTED
   252 #'svc-252 ; FC UNLISTED
   253 #'svc-253 ; FD UNLISTED
   254 #'svc-254 ; FE UNLISTED
   255 #'svc-255 ; FF UNLISTED
  })


(defn ^{:static true :edit "2026-12-20"} install
  "Return a CPU with a local SVC override. A handler receives [cpu ir]."
  [cpu code handler]
  (when-not (and (contains? catalog code)
                 (or (fn? handler) (and (var? handler) (fn? @handler))))
    (throw (ex-info "Invalid SVC binding" {:code code})))
  (assoc-in cpu [:svc-table code] handler))


(defn ^{:static true :edit "2026-12-20"} dispatch
  "Sucht zuerst im Gast die Dienstnummer, protokolliert PC und SVC und ruft anschließend den Handler auf."
  [cpu [_ _ _ code :as ir]]
  (let [handler (get (:svc-table cpu) code (get jump-table code))
        state (assoc cpu :last-svc (assoc (get (get cpu :svc-catalog catalog) code) :pc (:pc cpu)))]
    (when-not handler (throw (ex-info "Unknown SVC" {:code code})))
    (let [result (handler state ir)]
      (if (nil? result) state result))))
