# DOS/VSE und MVS · Virtuelle Platten und Job Control

## Erster Lauf

Voraussetzung ist ein JDK ab 17. Im entpackten Verzeichnis esa390 mit Leiningen arbeiten. Das Java-Quellverzeichnis ist java. Die Beispiele benötigen das Projektverzeichnis als Arbeitsverzeichnis.

```sh
lein test
lein trampoline run -m clojure.main examples/volumes.clj
```

Alternativ mit Clojure CLI auf macOS oder Linux ausführen.

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/volumes.clj
```

Das Beispiel erzeugt zwei neue Images in einem temporären Ordner und gibt dessen Pfad aus. Der MVS-Job legt DEMO.INPUT an und schreibt zwei EBCDIC-Sätze. Der explizite Aufruf d/copy! überträgt die Daten auf VSE001. Der VSE-Job kopiert sie nach DEMO.OUTPUT und gibt sie als Druckausgabe zurück. ASMCOPY kopiert außerdem den ersten Satz über den Gastspeicher nach DEMO.ASM. Am Ende öffnet das Beispiel die VSE-Platte erneut.

## Eigene Platte

```clojure
(require '[esa390.dasd :as d] '[esa390.jcl :as j])
(d/format! "arbeit.img" :vse "VSE001" 10)
(with-open [v (d/mount "arbeit.img")]
  (d/create! v "DEMO.INPUT" {:track 2 :tracks 1 :lrecl 80})
  (d/write-lines! v "DEMO.INPUT" ["Erster Satz" "Zweiter Satz"])
  (prn (j/run! {:system :vse :volumes {"VSE001" v}} (slurp "examples/vse.jcl")))
  (prn (d/directory v)))
```

Für MVS verwendet man `(d/format! "mvs.img" :mvs "MVS001" 10)`. format! akzeptiert ausschließlich neue Dateinamen. Eine vorhandene Platte öffnet man direkt mit mount. Der Benutzer wählt alle Hostpfade. Jobkarten können keine Hostpfade öffnen. Je Image ist ein exklusiver Zugriff möglich. Jobs auf gemeinsam verwendeten Images nacheinander ausführen.

## Plattenaufbau ESADASD v1

| Bereich | Aufbau |
|---|---|
| Geometrie | 1 bis 65535 Zylinder mit 15 Spuren zu je 65536 Bytes |
| Spur 0 | Header und VTOC-ähnliches Verzeichnis mit 511 Einträgen |
| Header | ESADASD und Versionsbyte 01, VOL1, MVS oder VSE, sechsstellige VOLSER mit Leerzeichen, Zylinderzahl |
| Verzeichniseintrag | 128 Bytes, davon 4 Status, 44 Name, je 4 Startspur, Spurenanzahl, LRECL und Satzanzahl, Rest reserviert |
| Daten | ein zusammenhängender Bereich pro Datei, Satznummer ab 0, kein Satz über eine Spurgrenze |
| Kodierung | Ganzzahlen Big Endian, Namen und Text Cp037, binäre Sätze unverändert |

Absolute Spur = Zylinder × 15 + Kopf. Position des Satzes i bei n Sätzen pro Spur = (Startspur + floor(i/n)) × 65536 + (i mod n) × LRECL. Die VSE-Variante erlaubt feste Extents und Dateinamen bis 44 Zeichen. MVS prüft zusätzlich die Qualifier. Ohne Startspur wird jeweils die erste ausreichend große Lücke gewählt. d/records und d/store! verarbeiten Bytearrays. Das letzte Argument von store! schaltet zwischen Anhängen (true) und Ersetzen (false) um. d/lines entfernt abschließende Leerzeichen. d/delete! gibt die Spuren frei, ohne sie sicher zu löschen.

Das hier beschriebene ESADASD-Format ist ein eigenes Lehr- und Testformat. Die getrennte CKD- und FBA-Schicht ist in [CP.md](CP.md) beschrieben. Für ESADASD selbst besteht keine Binärkompatibilität mit IBM CKD/ECKD, FBA, Hercules, den historischen 3350-Abbildern oder realen DSCBs. Die VM bildet weder IPL noch Kanalprogramme, VSAM, PDS, Mehrfach-Extents oder eine Systemkatalog-Datenbank nach. Die satzweise Java-API unterstützt Direktzugriff. Kopierjobs laden alle Sätze in den Arbeitsspeicher. Es gibt kein Journal und keine Wiederherstellung nach Stromausfall.

## Jobsprachen

Ein Aufruf verarbeitet einen Job. Unbekannte Programme und nicht unterstützte Karten führen zu einer Exception. Die eingebaute Programmliste lässt sich je Aufruf durch :programs erweitern. Ein Programm erhält :system, :step, :pgm und :files und liefert eine Ergebnismap mit optionalem :rc. Die Resultate stehen unter :results. Programme sind vertrauenswürdiger Clojure-Code aus der VM-Konfiguration.

| Profil | Implementierter Ausschnitt |
|---|---|
| MVS | JOB, benanntes EXEC PGM, DD mit DSN/DSNAME, VOL=SER, DISP, SPACE in TRK/CYL, festes DCB, DUMMY, SYSOUT=*, DD * bis /* und Fortsetzung nach Komma |
| MVS-Programme | IEFBR14 für Allocation und IEBGENER für satzgleiches Kopieren ohne Steuerkarten |
| DOS/VSE | JOB, ASSGN, DLBL mit einfachem SD-Dateinamen, EXTENT für vorhandene Dateien oder Typ 1 mit Sequenz 0, EXEC, /& |
| VM-Hilfsprogramme | VMALLOC, VMCOPY und VMPRINT sind eigene Programmbeispiele |
| DOS/VSE-Geräte | :devices ordnet auf Wunsch z. B. "X'150'" der VOLSER "VSE001" zu. DISK akzeptiert die VOLSER der EXTENT-Karte. DLBL und EXTENT gelten für den nächsten Schritt. |

DISP=NEW erzeugt eine Datei. OLD und SHR öffnen vorhandene Dateien ohne differenzierte Sharing-Semantik. MOD hängt an. Ohne VOL=SER werden vorhandene Namen über die gemounteten Verzeichnisse gesucht. Für neue Dateien hilft :default-volume. KEEP und CATLG belassen die Datei im Volume-Verzeichnis. Ohne normale Disposition bleibt sie ebenfalls erhalten. DELETE nach Erfolg entfernt sie. Bei einer Exception werden neu angelegte Dateien des laufenden Schritts entfernt, außer bei explizitem KEEP. Änderungen an bestehenden Dateien werden nicht zurückgesetzt. UNIT und BLKSIZE sind Hinweise ohne physische Wirkung. Nur primärer Platz wird vergeben. Es gibt keine automatische Konvertierung unterschiedlicher LRECL. PROC, COND und SYSIPT-Datenkarten werden nicht verarbeitet.

## Übergang zum ESA/390-Interpreter

Siehe examples/record.asm, examples/record.jcl und examples/volumes.clj. Der VSE-Adapter erhält die bereits aufgelösten Dateien unter :devices. SVC 14 beendet hier die Programmausführung mit :termination :eoj. Die Jobumgebung übernimmt die unteren zwölf Bits aus R15 als vereinbarten Ergebniscode. Weitere SVCs werden nur über explizite Bindungen aktiviert. Das VSE-Profil fällt nie auf MVS- oder CMS-Dienste zurück.

| Private Beispiele | Eingabe | Ausgabe |
|---|---|---|
| SVC 240 | R0 Satzindex ab 0, R1 Zieladresse, INFILE | Satz im Speicher, R15 = 0 oder 4 bei Dateiende |
| SVC 241 | R1 Quelladresse, OUTFILE | Satz angehängt, R15 = 0 |

240 und 241 sind ausschließlich die in diesem Beispiel gewählten Nummern. Die Lese- und Schreibfunktion wird jeweils mit vse/record-service an einen logischen Namen gebunden. Der Handler berücksichtigt das AMODE-Bit im PSW. Bei ungültiger Adresse oder voller Platte wird der Schritt mit einem Fehler beendet.

## Quellen für die Konventionen

- [IBM Redbooks, Introduction to the New Mainframe — IBM z/VSE Basics](https://www.redbooks.ibm.com/redbooks/pdfs/sg247436.pdf#page=158)
- [IBM DOS/VSE Logical Transients and Dump Phases, SVC 14](https://bitsavers.trailing-edge.com/pdf/ibm/370/DOS_VSE/SY33-8553-4_DOS_VSE_Logical_Transients_and_Dump_Phases_PLM_Feb79.pdf#page=12)
- [IBM, Reusable JCL — Creating a data set](https://www.ibm.com/docs/en/zos-basic-skills?topic=sample-reusable-jcl-creating-data-set)
