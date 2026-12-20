# SVC-Referenz · z/OS V1R13

Quelle ist [IBM MVS Diagnosis Reference, Kapitel 4, Tabellen 4-1 und 4-2](https://publibfp.boulder.ibm.com/epubs/pdf/iea2v2c0.pdf#page=120). Das Profil zeigt Makrozuordnungen und ausgewählte Dienstnamen. Die genaue Unterfunktion kann von Registern und Parameterlisten abhängen. Die Namen beschreiben den vorgesehenen Dienst. Alle Einträge sind zunächst Stubs.

| Dez | Hex | Makro oder Dienst | Funktion | Stub |
|---:|---|---|---|---|
| 0 | 00 | EXCP / XDAP | Kanalprogramm anstoßen | `svc-000` |
| 1 | 01 | WAIT / WAITR / PRTOV | Auf Ereignisse warten oder Druckerüberlauf behandeln | `svc-001` |
| 2 | 02 | POST | Ereignis als eingetreten melden | `svc-002` |
| 3 | 03 | EXIT | Kontrolle an das System zurückgeben | `svc-003` |
| 4 | 04 | GETMAIN | Speicher unter 16 MiB anfordern (R) | `svc-004` |
| 5 | 05 | FREEMAIN | Speicher zurückgeben | `svc-005` |
| 6 | 06 | LINK / LINKX | Modul mit Rückkehr aufrufen | `svc-006` |
| 7 | 07 | XCTL / XCTLX | Kontrolle an anderes Modul übertragen | `svc-007` |
| 8 | 08 | LOAD | Modul laden | `svc-008` |
| 9 | 09 | DELETE | Modulreferenz freigeben | `svc-009` |
| 10 | 0A | GETMAIN / FREEMAIN | Speicher unter 16 MiB verwalten | `svc-010` |
| 11 | 0B | TIME | Uhrzeit und Datum abfragen | `svc-011` |
| 12 | 0C | SYNCH / SYNCHX | Synchronen Routinenaufruf veranlassen | `svc-012` |
| 13 | 0D | ABEND | Abnormales Ende melden | `svc-013` |
| 14 | 0E | SPIE | Behandlung von Programmunterbrechungen einrichten | `svc-014` |
| 15 | 0F | ERREXCP | E/A-Fehler bearbeiten | `svc-015` |
| 16 | 10 | PURGE | E/A-Aufträge aus Warteschlange nehmen | `svc-016` |
| 17 | 11 | RESTORE | E/A-Aufträge wiederherstellen | `svc-017` |
| 18 | 12 | BLDL / FIND | Verzeichniseinträge suchen (Typ D) | `svc-018` |
| 19 | 13 | OPEN | Datenbestände öffnen | `svc-019` |
| 20 | 14 | CLOSE | Datenbestände schließen | `svc-020` |
| 21 | 15 | STOW | PDS-Verzeichnis ändern | `svc-021` |
| 22 | 16 | OPEN | Öffnen mit TYPE=J | `svc-022` |
| 23 | 17 | CLOSE | Temporär schließen mit TYPE=T | `svc-023` |
| 24 | 18 | DEVTYPE | Gerätetyp abfragen | `svc-024` |
| 25 | 19 | TRKBAL | Restplatz einer Spur berechnen | `svc-025` |
| 26 | 1A | CATALOG / INDEX / LOCATE | Katalogeinträge bearbeiten oder suchen | `svc-026` |
| 27 | 1B | OBTAIN | DSCB aus dem VTOC lesen | `svc-027` |
| 28 | 1C | RESERVED | Im Referenzprofil reserviert | `svc-028` |
| 29 | 1D | SCRATCH | Datenbestand löschen | `svc-029` |
| 30 | 1E | RENAME | Datenbestand umbenennen | `svc-030` |
| 31 | 1F | FEOV | Datenträgerwechsel erzwingen | `svc-031` |
| 32 | 20 | REALLOC | Zuweisung ändern | `svc-032` |
| 33 | 21 | IOHALT | E/A anhalten | `svc-033` |
| 34 | 22 | MGCR / MGCRE / QEDIT | Systemkommando oder Warteschlangenänderung anfordern | `svc-034` |
| 35 | 23 | WTO / WTOR | Operatornachricht mit optionaler Antwort ausgeben | `svc-035` |
| 36 | 24 | WTL | Protokollnachricht schreiben | `svc-036` |
| 37 | 25 | SEGLD / SEGWT | Overlay-Segment laden oder darauf warten | `svc-037` |
| 38 | 26 | RESERVED | Im Referenzprofil reserviert | `svc-038` |
| 39 | 27 | LABEL | Datenträgerkennzeichnung bearbeiten | `svc-039` |
| 40 | 28 | EXTRACT | Systeminformationen extrahieren | `svc-040` |
| 41 | 29 | IDENTIFY | Zusätzlichen Programmeinstieg bekannt machen | `svc-041` |
| 42 | 2A | ATTACH / ATTACHX | Untertask starten | `svc-042` |
| 43 | 2B | CIRB | Unterbrechungsanforderungsblock erstellen | `svc-043` |
| 44 | 2C | CHAP | Taskpriorität ändern | `svc-044` |
| 45 | 2D | OVLYBRCH | Overlay-Verzweigung bearbeiten | `svc-045` |
| 46 | 2E | STIMERM / TTIMER | Timer prüfen oder abbrechen | `svc-046` |
| 47 | 2F | STIMER / STIMERM | Timer setzen | `svc-047` |
| 48 | 30 | DEQ | Ressourcensperre freigeben | `svc-048` |
| 49 | 31 | RESERVED | Im Referenzprofil reserviert | `svc-049` |
| 50 | 32 | RESERVED | Im Referenzprofil reserviert | `svc-050` |
| 51 | 33 | SDUMP / SDUMPX / SNAP / SNAPX | Speicherabbild anfordern | `svc-051` |
| 52 | 34 | RESTART | Wiederanlauf anfordern | `svc-052` |
| 53 | 35 | RELEX | Exklusive Kontrolle aufgeben | `svc-053` |
| 54 | 36 | DISABLE | Unterbrechungen sperren | `svc-054` |
| 55 | 37 | EOV | Datenträgerende verarbeiten | `svc-055` |
| 56 | 38 | ENQ / RESERVE | Ressourcenzugriff koordinieren | `svc-056` |
| 57 | 39 | FREEDBUF | Datenpuffer freigeben | `svc-057` |
| 58 | 3A | RELBUF / REQBUF | Puffer freigeben oder anfordern | `svc-058` |
| 59 | 3B | OLTEP | Online-Gerätetest unterstützen | `svc-059` |
| 60 | 3C | ESTAE / STAE | Fehlerbehandlungsroutine registrieren | `svc-060` |
| 61 | 3D | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-061` |
| 62 | 3E | DETACH | Untertask abtrennen | `svc-062` |
| 63 | 3F | CHKPT | Wiederanlaufpunkt erstellen | `svc-063` |
| 64 | 40 | RDJFCB | Job File Control Block lesen | `svc-064` |
| 65 | 41 | RESERVED | Im Referenzprofil reserviert | `svc-065` |
| 66 | 42 | BTAMTEST | BTAM-Test anfordern | `svc-066` |
| 67 | 43 | RESERVED | Im Referenzprofil reserviert | `svc-067` |
| 68 | 44 | SYNADAF / SYNADRLS | E/A-Fehlertext erstellen oder freigeben | `svc-068` |
| 69 | 45 | BSP | Um einen Block zurücksetzen | `svc-069` |
| 70 | 46 | GSERV | Grafikdienst aufrufen | `svc-070` |
| 71 | 47 | ASGNBFR / BUFINQ / RLSEBFR | Puffer zuweisen, abfragen oder zurückgeben | `svc-071` |
| 72 | 48 | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-072` |
| 73 | 49 | SPAR | Priorität einer Attention-Routine festlegen | `svc-073` |
| 74 | 4A | DAR | Systemdienst DAR aufrufen | `svc-074` |
| 75 | 4B | DQUEUE | Warteschlangendienst aufrufen | `svc-075` |
| 76 | 4C | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-076` |
| 77 | 4D | RESERVED | Im Referenzprofil reserviert | `svc-077` |
| 78 | 4E | LSPACE | Freien Platz eines Datenträgers ermitteln | `svc-078` |
| 79 | 4F | STATUS | Taskstatus steuern | `svc-079` |
| 80 | 50 | RESERVED | Im Referenzprofil reserviert | `svc-080` |
| 81 | 51 | SETDEV / SETPRT | Geräte- oder Druckereinstellungen ändern | `svc-081` |
| 82 | 52 | RESERVED | Im Referenzprofil reserviert | `svc-082` |
| 83 | 53 | SMFEWTM / SMFWTM | SMF-Datensatz schreiben | `svc-083` |
| 84 | 54 | GRAPHICS | Grafikverarbeitung anfordern | `svc-084` |
| 85 | 55 | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-085` |
| 86 | 56 | ATLAS | Veralteter ATLAS-Dienst | `svc-086` |
| 87 | 57 | DOM | Operatornachricht entfernen | `svc-087` |
| 88 | 58 | RESERVED | Im Referenzprofil reserviert | `svc-088` |
| 89 | 59 | RESERVED | Im Referenzprofil reserviert | `svc-089` |
| 90 | 5A | RESERVED | Im Referenzprofil reserviert | `svc-090` |
| 91 | 5B | VOLSTAT | Datenträgerstatus abfragen | `svc-091` |
| 92 | 5C | TCBEXCP | E/A-Zählung für eine Task abfragen | `svc-092` |
| 93 | 5D | TGET / TPG / TPUT | Terminalein- und -ausgabe durchführen | `svc-093` |
| 94 | 5E | GTDEVSIZ / GTSIZE / GTTERM / STATTN / STAUTOCP / STAUTOLN / STBREAK / STCC / STCLEAR / STCOM / STFSMODE / STLINENO / STSIZE / STTMPMD / STTRAN / TCLEARQ | Terminalparameter und Warteschlange steuern | `svc-094` |
| 95 | 5F | SYSEVENT | Systemereignis melden | `svc-095` |
| 96 | 60 | STAX | Attention-Exit einrichten | `svc-096` |
| 97 | 61 | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-097` |
| 98 | 62 | PROTECT | Schutzattribute verwalten | `svc-098` |
| 99 | 63 | DYNALLOC | Datenbestände dynamisch zuweisen oder freigeben | `svc-099` |
| 100 | 64 | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-100` |
| 101 | 65 | QTIP | TSO/E und MCP über Adressräume hinweg verbinden | `svc-101` |
| 102 | 66 | AQCTL | AQCTL-Dienst anfordern | `svc-102` |
| 103 | 67 | XLATE | Zeichen übersetzen | `svc-103` |
| 104 | 68 | TOPCTL | Terminalsteuerung anfordern | `svc-104` |
| 105 | 69 | IMGLIB | Image-Bibliothek verwenden | `svc-105` |
| 106 | 6A | RESERVED | Im Referenzprofil reserviert | `svc-106` |
| 107 | 6B | MODESET | Ausführungsmodus oder Schutzschlüssel wechseln | `svc-107` |
| 108 | 6C | RESERVED | Im Referenzprofil reserviert | `svc-108` |
| 109 | 6D | ESR / ESPIE / IFAUSAGE / MFDATA / MFSTART / MSGDISP / OUTADD / OUTDEL | Erweiterte Dienste vom Typ 4 auswählen | `svc-109` |
| 110 | 6E | RESERVED | Im Referenzprofil reserviert | `svc-110` |
| 111 | 6F | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-111` |
| 112 | 70 | PGRLSE | Virtuelle Seiten freigeben | `svc-112` |
| 113 | 71 | PGANY / PGFIX / PGFREE / PGLOAD / PGOUT | Seiten im Hauptspeicher verwalten | `svc-113` |
| 114 | 72 | EXCPVR | Kanalprogramm mit realen Adressen starten | `svc-114` |
| 115 | 73 | RESERVED | Im Referenzprofil reserviert | `svc-115` |
| 116 | 74 | ESR / CALLDISP / CHNGNTRY / IECTATNR / IECTCHGA / IECTRDTI / RESETPL | Erweiterte Dienste vom Typ 1 auswählen | `svc-116` |
| 117 | 75 | DEBCHK | Data Extent Block überprüfen | `svc-117` |
| 118 | 76 | RESERVED | Im Referenzprofil reserviert | `svc-118` |
| 119 | 77 | TESTAUTH | Berechtigung prüfen | `svc-119` |
| 120 | 78 | GETMAIN / FREEMAIN | Speicher oberhalb der 16-MiB-Grenze verwalten | `svc-120` |
| 121 | 79 | VSAM | Interner VSAM-Aufruf ohne Makro | `svc-121` |
| 122 | 7A | ESR / EVENTS / LINK / LOAD / XCTL / STIMERE / VALIDATE | Erweiterte Dienste vom Typ 2 auswählen | `svc-122` |
| 123 | 7B | PURGEDQ | Warteschlangeneinträge entfernen | `svc-123` |
| 124 | 7C | TPIO | Teleprocessing-E/A anfordern | `svc-124` |
| 125 | 7D | EVENTS | Ereignisse verwalten (Typ 1) | `svc-125` |
| 126 | 7E | RESERVED | Im Referenzprofil reserviert | `svc-126` |
| 127 | 7F | RESERVED | Im Referenzprofil reserviert | `svc-127` |
| 128 | 80 | RESERVED | Im Referenzprofil reserviert | `svc-128` |
| 129 | 81 | RESERVED | Im Referenzprofil reserviert | `svc-129` |
| 130 | 82 | RACHECK | Ressourcenzugriff prüfen | `svc-130` |
| 131 | 83 | RACINIT | Sicherheitsumgebung initialisieren | `svc-131` |
| 132 | 84 | RACLIST | RACF-Profile bereitstellen | `svc-132` |
| 133 | 85 | RACDEF | Ressourcenprofil verwalten | `svc-133` |
| 134 | 86 | RESERVED | Im Referenzprofil reserviert | `svc-134` |
| 135 | 87 | RESERVED | Im Referenzprofil reserviert | `svc-135` |
| 136 | 88 | RESERVED | Im Referenzprofil reserviert | `svc-136` |
| 137 | 89 | ESR | Erweiterte Dienste vom Typ 6 auswählen | `svc-137` |
| 138 | 8A | PGSER | Seitendienst anfordern | `svc-138` |
| 139 | 8B | CVAF / CVAFDIR / CVAFDSM / CVAFSEQ / CVAFVOL / CVAFVRF | Auf VTOC und Index zugreifen | `svc-139` |
| 140 | 8C | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-140` |
| 141 | 8D | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-141` |
| 142 | 8E | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-142` |
| 143 | 8F | CIPHER / EMK / GENKEY / RETKEY | Kryptodienst auswählen | `svc-143` |
| 144 | 90 | INTERNAL | Kein Makro in Tabelle 4-1 angegeben | `svc-144` |
| 145 | 91 | RESERVED | Im Referenzprofil reserviert | `svc-145` |
| 146 | 92 | BPESVC | BPESVC-Systemdienst aufrufen | `svc-146` |
| 147 | 93 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-147` |
| 148 | 94 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-148` |
| 149 | 95 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-149` |
| 150 | 96 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-150` |
| 151 | 97 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-151` |
| 152 | 98 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-152` |
| 153 | 99 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-153` |
| 154 | 9A | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-154` |
| 155 | 9B | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-155` |
| 156 | 9C | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-156` |
| 157 | 9D | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-157` |
| 158 | 9E | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-158` |
| 159 | 9F | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-159` |
| 160 | A0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-160` |
| 161 | A1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-161` |
| 162 | A2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-162` |
| 163 | A3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-163` |
| 164 | A4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-164` |
| 165 | A5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-165` |
| 166 | A6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-166` |
| 167 | A7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-167` |
| 168 | A8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-168` |
| 169 | A9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-169` |
| 170 | AA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-170` |
| 171 | AB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-171` |
| 172 | AC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-172` |
| 173 | AD | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-173` |
| 174 | AE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-174` |
| 175 | AF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-175` |
| 176 | B0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-176` |
| 177 | B1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-177` |
| 178 | B2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-178` |
| 179 | B3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-179` |
| 180 | B4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-180` |
| 181 | B5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-181` |
| 182 | B6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-182` |
| 183 | B7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-183` |
| 184 | B8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-184` |
| 185 | B9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-185` |
| 186 | BA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-186` |
| 187 | BB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-187` |
| 188 | BC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-188` |
| 189 | BD | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-189` |
| 190 | BE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-190` |
| 191 | BF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-191` |
| 192 | C0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-192` |
| 193 | C1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-193` |
| 194 | C2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-194` |
| 195 | C3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-195` |
| 196 | C4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-196` |
| 197 | C5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-197` |
| 198 | C6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-198` |
| 199 | C7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-199` |
| 200 | C8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-200` |
| 201 | C9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-201` |
| 202 | CA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-202` |
| 203 | CB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-203` |
| 204 | CC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-204` |
| 205 | CD | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-205` |
| 206 | CE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-206` |
| 207 | CF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-207` |
| 208 | D0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-208` |
| 209 | D1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-209` |
| 210 | D2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-210` |
| 211 | D3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-211` |
| 212 | D4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-212` |
| 213 | D5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-213` |
| 214 | D6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-214` |
| 215 | D7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-215` |
| 216 | D8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-216` |
| 217 | D9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-217` |
| 218 | DA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-218` |
| 219 | DB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-219` |
| 220 | DC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-220` |
| 221 | DD | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-221` |
| 222 | DE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-222` |
| 223 | DF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-223` |
| 224 | E0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-224` |
| 225 | E1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-225` |
| 226 | E2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-226` |
| 227 | E3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-227` |
| 228 | E4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-228` |
| 229 | E5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-229` |
| 230 | E6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-230` |
| 231 | E7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-231` |
| 232 | E8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-232` |
| 233 | E9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-233` |
| 234 | EA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-234` |
| 235 | EB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-235` |
| 236 | EC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-236` |
| 237 | ED | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-237` |
| 238 | EE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-238` |
| 239 | EF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-239` |
| 240 | F0 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-240` |
| 241 | F1 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-241` |
| 242 | F2 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-242` |
| 243 | F3 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-243` |
| 244 | F4 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-244` |
| 245 | F5 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-245` |
| 246 | F6 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-246` |
| 247 | F7 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-247` |
| 248 | F8 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-248` |
| 249 | F9 | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-249` |
| 250 | FA | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-250` |
| 251 | FB | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-251` |
| 252 | FC | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-252` |
| 253 | FD | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-253` |
| 254 | FE | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-254` |
| 255 | FF | UNLISTED | Keine Zuordnung in Tabelle 4-1 | `svc-255` |
