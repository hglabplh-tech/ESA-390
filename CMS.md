# VM/CMS · Register und Speicher am Supervisor Call

Das Profil bildet eine Teilmenge des Conversational Monitor System ab. Es trennt drei Zeitpunkte. Die Anwendung liefert Eingaben vor dem SVC. CMS würde einen Eintrittsrahmen für das Zielprogramm erzeugen. Das Programm würde beim Rücksprung einen Ergebniscode liefern. Nur die Auswertung bereits vorhandener Eingaben ist implementiert. Die VM erzeugt keinen Eintrittsrahmen, führt keine Hostdienste aus und schreibt keinen Erfolgscode.

## Start

Im Projektverzeichnis mit Clojure CLI `clojure -M examples/cms.clj` starten. Mit `lein test` die Tests ausführen. Für die eigene VM zuerst `cms/install` aufrufen und danach einzelne Dienste mit `svc/install` ersetzen. Die Installation ersetzt die SVC-Tabelle dieser CPU. Das MVS-Profil bleibt bei anderen CPUs unverändert.

```clojure
(require '[esa390.cms :as cms] '[esa390.svc :as svc]
         '[esa390.interpreter :as vm] '[esa390.parser :as p])

(defn own-202 [cpu ir]
  (let [{:keys [command tokens plist eplist] :as args} (cms/decode-202 cpu)]
    ;; Eigene Implementierung hier einsetzen. Solange nur Befund speichern.
    (assoc cpu :decoded args)))

(def guest (-> (vm/initial-state) cms/install (svc/install 202 own-202)))
;; Vor vm/run noch R1 und :memory wie in examples/cms.clj einrichten.
```

Der normale Stub legt den Befund unter `[:last-svc :args]` ab. Daneben stehen `:ir`, `:gpr`, `:psw`, `:pc`, `:code` und `:stub?`. Das PSW ist dort eine Momentaufnahme. Mit `:strict-svc? true` wird nach der Auswertung eine ExceptionInfo mit dem Befund ausgelöst. Sonst läuft die VM zum nächsten IR-Eintrag weiter. Bei echtem SVC 202 muss die spätere Implementierung auch die Fehleradresse im Aufruflayout berücksichtigen. Keine echte SVC-Unterbrechung, keine automatische Speicherreservierung, keine Änderung des CC. Unbekannte Codes bleiben im CMS-Profil und erhalten einen gemeinsamen Rohdaten-Stub.

## SVC 202 · X'0ACA' unmittelbar vor der Instruktion

| Eingabe | Verbindlichkeit | Auswertung |
|---|---|---|
| Instruktionsadresse | unter 16 MiB | Byteposition aus :locations oder PSW-IA |
| R1 Bits 0–7 (IBM) | erforderlich | Aufruftyp, höchstwertiges Byte |
| R1 Bits 8–31 | erforderlich | PLIST-Adresse unter 16 MiB, Maske 00FFFFFF |
| R0 | abhängig vom Aufruftyp | Adresse der EPLIST, sonst nur Rohwert |
| R2–R15 | keine pauschale Vorbelegung verlangt | Momentaufnahme für eigene Dienste |
| R15 nach Rückkehr | Ausgabe des späteren Dienstes | Returncode, vom Stub unverändert |

Beispiel R1 = X'0B000100' bezeichnet Typ X'0B' und PLIST bei X'100'. R1 = X'00000100' verwendet dieselbe Liste ohne EPLIST. Der Speicher ist ab Adresse null indiziert. `cms/storage` liest Bytes, `cms/word` ein vorzeichenloses Big-Endian-Vollwort. Die Zeichenkodierung ist über `:cms-charset` wählbar, Standard Cp037.

| Typ hex | Bedeutung | Verhalten der Referenz |
|---|---|---|
| 00 | Programm | Tokenliste |
| 01 | EXEC oder ECF | Tokenliste und EPLIST |
| 02 | SUBCOM | Spezifische Liste, EPLIST je Schnittstelle explizit einschalten |
| 03 | NONUCXE | Tokenliste und EPLIST |
| 04 | NONUCXT | Tokenliste, CMS setzt Typ beim Eintritt auf 00 um |
| 05 | Funktionsaufruf | PLIST roh, EPLIST-Grundfelder |
| 06 | Sofortkommando | Bei SVC 202 abgewiesen |
| 0B | Terminalaufruf | Tokenliste und EPLIST |
| 0C–0E | CMS EXEC mit unterschiedlichen Meldungsoptionen | Tokenliste |
| 10, FE, FF | Sonderliste, Kommandoende, Dienstaufruf | Rohdaten |
| sonstige | nicht definiert im Profil | Rohdaten |

Die automatische Auswahl ist eine VM-Voreinstellung. Bei abweichenden Verträgen `:cms-eplist?` explizit setzen. Die PLIST für normale Kommandos besteht aus acht Byte langen EBCDIC-Feldern mit Leerzeichen rechts. Acht FF-Bytes schließen sie ab. Das erste Feld ist der Kommandoname. `:cms-scan-limit` begrenzt die Anzahl gelesener Felder inklusive Abschluss auf standardmäßig 256, maximal 4096. Für binäre oder nicht abgeschlossene Listen vorab `:cms-layout :opaque` oder `:header` wählen. Dann stehen der Zeiger bzw. die ersten acht Bytes für eigene Kontrollblockdecoder bereit. Der Decoder erkennt keine FSCB-Variante automatisch.

| EPLIST ab R0 | Feld | Zugriff |
|---|---|---|
| +0 | EPLCMD | Zeiger auf Kommandotoken |
| +4 | EPLARGBG | Beginn der Argumente |
| +8 | EPLARGND | Ende, in dieser Referenz exklusiv |
| +12 und folgende | Benutzerwort und weitere Daten | je nach Dienst separat lesen |

## Bereits aufgebauter Programmeintritt

`(cms/program-entry cpu)` ausdrücklich erst beim Eintritt aufrufen. Das Ergebnis enthält die dekodierten Parameter und die folgenden Felder.

| Register | Belegung |
|---|---|
| R0 | EPLIST bei entsprechender Aufrufform |
| R1 | PLIST-Adresse gemäß AMODE des Ziels |
| R2 | SCBLOCK nur bei gesetztem USESCBLK |
| R3–R11 | kein allgemeiner Eingabevertrag |
| R12, R15 | Einsprungadresse |
| R13 | USERSAVE des aufgerufenen Programms |
| R14 | Rückkehradresse zur CMS-Linkage |

R13+96 enthält USECTYP, +97 USEUFLG und +100 USEMFLG. Masken in USEMFLG sind 80 für CMSCALL, 40 für den 31-Bit-Aufrufer, 20 für SCBLOCK und 10 für eine EPLIST bei CMSCALL. Der Decoder unterstützt 24 und 31 Bit. Er prüft keinen tatsächlichen Kontrolltransfer. SVC 203 und 204 liefern vor dem Aufruf rohe Register. Für 204 kann `:cms-decode-204` eine eigene Funktion mit den Argumenten cpu und ir aufnehmen. Die öffentliche CMSCALL-Makroschnittstelle ist vom binären SVC-Eintritt zu unterscheiden.

## Ausgewählte OS-Kompatibilitätsaufrufe

Die Registerauswertung orientiert sich an der OS/MVS-Konvention. Sie ist eine Arbeitshilfe für die genannten Varianten. Nicht alle Optionen eines MVS-Makros sind in CMS verfügbar. Wo nur ein Zeiger geliefert wird, bleibt die Auswertung des Zielblocks dem eigenen Dienst überlassen.

| SVC dezimal | Dienst | Eingaben im Stub |
|---|---|---|
| 0 | EXCP/XDAP | R1 IOB bei EXCP, R0 optional roh |
| 1 | WAIT | R0 Anzahl und Langwartebit, R1 ECB oder komplementierte Listenadresse. Letztes Zeigerwort mit gesetztem oberstem Bit |
| 2 | POST | R0 Postcode, R1 ECB oder markierte Liste mit ECB, ASCB und ERRET |
| 3 | EXIT | R15 als möglicher Rückgabewert aufgezeichnet |
| 4, 5 | GETMAIN, FREEMAIN | R1 Parameterlistenzeiger |
| 6 | LINK | R15 Listenzeiger, R1 optionale Anwenderparameter |
| 7 | XCTL | R15 Listenzeiger |
| 8 | LOAD | R0 Anforderung roh, R1 DCB und Flags |
| 9 | DELETE | R0 zeigt auf acht Byte Modulnamen |
| 10 | GETMAIN/FREEMAIN | R0 oben Subpool, unten 24 Bit Länge. R1 negativ für Anforderung, sonst Adresse der Freigabe |
| 11 | TIME | R1 niederwertiges Optionsbyte, R0 je Format Ausgabefeld |
| 13 | ABEND | R1 und R0 als Rohwerte für Abschluss und Grund |
| 14 | SPIE | R1 PICA-Zeiger |

## IBM-Quellen

- [CMS Application Development Guide for Assembler, Kapitel 5, insbesondere Tabellen 10 und 11 sowie SVC 202 Call Type Values](https://www.ibm.com/support/pages/zvm/library/720pdfs/72625703.pdf#page=73)
- [EPLIST-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/eplist.html) und [USERSAVE-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/usersave.html)
- [Simulated OS/MVS Supervisor Calls](https://www.ibm.com/docs/en/zvm/7.2.0?topic=macros-simulated-osmvs-supervisor-calls)
- [MVS Diagnosis Reference, Kapitel 4, Register und GTF-Felder](https://publibfp.boulder.ibm.com/epubs/pdf/iea2v2c0.pdf#page=120)

Die Quellen stammen aus unterschiedlichen Releases. Das Profil ist keine vollständige Nachbildung einer bestimmten historischen VM/ESA-Version.
