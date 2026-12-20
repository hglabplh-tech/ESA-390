# ESA/390 0.13.0 · Control Program

[EPROP, SMSG und MSG ALL](EPROP.md) · [Berechtigungen](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


Das lokale CP verwaltet Benutzer, Gastzustände und Minidisks. Die Befehlssprache ist an VM/CMS angelehnt. CREATE, CHANGE, DROP und die vereinfachten Zuweisungen sind eigene Verwaltungsbefehle. Die Konsole ist ausschließlich für den lokalen Betreiber vorgesehen. PASSWORD und LOGIN schützen einzelne Konten. Die lokale Betreiberkonsole selbst bleibt privilegiert. Für den eingeschränkten Zugang siehe SYSTEM.md. Wer die Konsole bedienen kann, darf mit OPERATOR die Verwaltung aufrufen und mit SWITCH jede aktive Sitzung auswählen. Das Verfahren eignet sich für einen Simulator mit vertrauenswürdigem Bediener.

## Start

Das entpackte Projektverzeichnis ist das Arbeitsverzeichnis. JDK 17 oder neuer und Clojure CLI beziehungsweise Leiningen werden benötigt. Bei Leiningen werden die Java-Klassen automatisch kompiliert.

```sh
lein test
lein run -m esa390.console cp-home
```

Alternativ mit Clojure CLI auf macOS oder Linux

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/cp.clj
clojure -M -m esa390.console cp-home
```

Das Beispiel erzeugt ein eigenes temporäres Verzeichnis. Ein Konsolenlauf speichert die Benutzer und Zuordnungen in cp-home/cp.edn. Bereits existierende Platten werden nicht überschrieben. Das folgende Beispiel einmal in einem leeren Arbeitsverzeichnis ausführen. Nach einem Neustart genügen LOGON und QUERY.

```text
FORMAT PACK01 ECKD 4 pack.3390
REGISTER PACK01 ECKD pack.3390
FORMAT BLOCK1 FBA 2048 block.3370
REGISTER BLOCK1 FBA block.3370
CREATE USER HARRY 1M 8M
CREATE USER MARIA 1M 4M
CHANGE USER MARIA STORAGE 2M
ASSIGN DISK HARRY 191 PACK01 1 2 RW
ASSIGN DISK MARIA 191 BLOCK1 2 1024 RW
LINK DISK HARRY 191 MARIA 192 R
QUERY USERS
LOGON MARIA
SET SMSG ON
LOGON HARRY
DEFINE STORAGE 2M
QUERY STORAGE
MSG MARIA Guten Morgen!
SMSG MARIA STATUS READY
SWITCH MARIA
RECEIVE MSG
RECEIVE SMSG
QUERY DISK
LOGOFF
SWITCH HARRY
NOTE MARIA Die Datei steht auf 192 bereit.
LOGOFF
EXIT
```

Nach dem erneuten Start mit demselben CP-Verzeichnis

```text
LOGON MARIA
RECEIVE NOTE
LOGOFF
QUERY USER MARIA
EXIT
```

## Verzeichnis und Gerätezuteilung

| Operatorbefehl | Wirkung |
|---|---|
| CREATE USER id size [max] | Benutzer anlegen. Ohne max gilt size als Obergrenze |
| CHANGE USER id STORAGE size [max] | Standard und optional Maximum ändern. Der Benutzer muss abgemeldet sein |
| DROP USER id | Abgemeldeten Benutzer, dessen Notizen im Eingang, Zuweisungen und abhängige Links entfernen. Images und Daten bleiben erhalten |
| QUERY USERS bzw. QUERY USER id | Benutzerliste oder Verzeichniseintrag abfragen |
| FORMAT volser CKD/ECKD/FBA units path | Neue Platte anlegen. Einen der drei Typnamen einsetzen |
| REGISTER id typ path | Vorhandenes Image unter einem internen Namen eintragen. Typ CKD, ECKD, FBA oder JCL |
| ASSIGN DISK id vdev pack start length R/RW | Bereich exklusiv zuordnen. R oder RW angeben |
| LINK DISK owner src target dst R | Direktes Nur-Lese-Mapping auf die Minidisk des Eigentümers einrichten |
| DETACH DISK id vdev | Nur-Lese-Link entfernen |
| DROP DISK id vdev | Zuweisung und alle abhängigen Links entfernen |
| LOGON id, SWITCH id, OPERATOR | Neue Sitzung starten, aktive auswählen oder Verwaltung aufrufen |
| EXIT | Alle Sitzungen und das CP schließen |

Geräteadressen sind hexadezimal, Start und Länge dezimal. Die Einheiten sind Zylinder für CKD und ECKD, Blöcke für FBA. Start 0 ist zulässig und enthält dann je nach Bereich die Volumekennung. Für Datenbereiche auf neu formatierten Images empfiehlt sich mindestens Zylinder 1 beziehungsweise Block 2. Die Zuordnung übersetzt relative Adressen. Sie erzeugt keine separaten VOL1-Kennungen pro Teilbereich. Bei einer Neuzuweisung eines alten Bereichs sieht der nächste Benutzer die vorhandenen Daten. DROP löscht sie nicht sicher.

Das Verzeichnis speichert absolute Imagepfade und Notizen im Klartext. Das CP-Verzeichnis und die Images müssen unter der Kontrolle des Betreibers bleiben. Ein Dateilock verhindert einen zweiten CP-Prozess auf demselben Verzeichnis. Innerhalb des Prozesses werden die Operationen serialisiert. Keine Images während des Betriebs austauschen oder extern beschreiben.

## Gastbefehle

| Befehl | Verhalten |
|---|---|
| QUERY USERID, QUERY STORAGE, QUERY DISK, QUERY SMSG | Eigene Identität, Speicher, Geräte oder SMSG-Status abfragen |
| DEFINE STORAGE 4M | Gast-CPU und Speicher zurücksetzen. Gilt bis LOGOFF. Werte 64K bis 64M, begrenzt durch das Benutzermaximum |
| MSG id Text | Live-Nachricht für angemeldeten Empfänger |
| SET SMSG ON oder SET SMSG OFF | Empfang besonderer Programmnachrichten schalten. Standard ist OFF |
| SMSG id Text | Separate Programmwarteschlange des angemeldeten Empfängers |
| NOTE id Text | Einzeilige CMS-ähnliche Notiz, auch an abgemeldete Benutzer. Kein Editor oder RSCS-Versand |
| RECEIVE MSG, RECEIVE SMSG, RECEIVE NOTE | Jeweilige Warteschlange anzeigen und leeren |
| LOGOFF | Sitzung, CPU, Gast-RAM und Live-Nachrichten verwerfen |

Notizen überstehen einen Neustart. Live-Nachrichten werden nicht dauerhaft gespeichert. Die Textlänge ist auf 4096 Zeichen begrenzt. Die lokale Konsole verarbeitet Benutzernamen ohne Unterscheidung der Groß- und Kleinschreibung. Jeder Benutzer hat höchstens eine aktive Sitzung. Ausreichend JVM-Heap für alle aktiven Gäste und temporäre Speicherkopien vorsehen.

## Java-Platten und Interoperabilität

Die unkomprimierte 3390-Datei hat einen 512-Byte-Header CKD_P370, 15 Köpfe und 56832 Imagebytes je Spur. Java liest und schreibt Home Address, R0, Count, Key und Data. Größere Sätze müssen in das Spurabbild passen. Es gibt keine exakte physische Berechnung aller gerätespezifischen Abstände. Einzeldateien mit normalen CCHH-Adressen werden unterstützt. Die 3370-Datei ist ein lineares Abbild mit 512 Byte je Block. Bei den hier erzeugten FBA-Images liegt VOL1 im zweiten Block. Der Typ FBA ist bei fremden Raw-Dateien nicht zuverlässig automatisch erkennbar.

ECKD verwendet dieselbe 3390-Datei. esa390.classic/define-extent und locate-record modellieren die logische Bereichsauswahl mit Zugriffskontrolle. Es gibt keine vollständige Ausführung binärer CCW-Ketten, keine Controller- oder Sense-Emulation, kein IPL und keine Unterstützung für CCKD, CFBA, Shadow Files oder geteilte Images. Weder FORMAT noch ASSIGN erzeugt ein bootfähiges Gastbetriebssystem oder einen vollständigen IBM-VTOC.

Der Test tools/check-hercules.sh benötigt das separate Hercules-Paket mit dasdinit und dasdcopy im Suchpfad. Er vergleicht neue 3390-Images mit zwei Zylindern und 3370-Images mit 128 Blöcken direkt mit den Hercules-Ausgaben. Danach werden ein Schlüsselsatz beziehungsweise ein Block verändert, die Medien durch Hercules kopiert und die Kopien byteweise verglichen. Getestet mit Hercules 3.13. Die Images im temporären Testordner werden vom Skript entfernt.

## Clojure und Gastzugriff

```clojure
(require '[esa390.cp :as cp])
;; Nach dem Konsolenbeispiel, bei geschlossener Konsole
(with-open [host (cp/open! "cp-home")]
  (let [a (cp/logon! host "HARRY")
        b (cp/logon! host "MARIA")]
    (cp/io! host a "191" :write 0 0 1 [42] [1 2 3])
    (prn (cp/io! host b "192" :read 0 0 1))
    (cp/io! host b "191" :write-block 0 (repeat 512 64))
    (prn (take 8 (cp/io! host b "191" :read-block 0)))))
```

Die Funktionen admin!, logon! und register! sind nur für den Host vorgesehen. Gastcode erhält über cp/run! die CPU seiner Sitzung. cp/load! und cp/peek-memory übertragen Bytes. SVC 202 akzeptiert eine eingezäunte EBCDIC-Tokenliste für MSG, SMSG, NOTE, RECEIVE, SET und QUERY. Rückgaben stehen unter :response. Das ist eine lokale Brücke, keine vollständige CMS-Linkage.

| Privater Aufruf | Register |
|---|---|
| SVC 250 lesen | R0 Pufferkapazität, R1 Zieladresse, R2 Geräteadresse, R3 relativer Block oder Zylinder, bei CKD zusätzlich R4 Kopf und R5 Satznummer |
| SVC 251 schreiben | Wie beim Lesen, R0 Nutzlänge und R1 Quelladresse |

Bei Erfolg steht 0 in R15, beim Lesen die Länge in R0. Ein FBA-Schreibzugriff benötigt 512 Byte. Der private CKD-Schreibaufruf setzt einen leeren Schlüssel. Für Schlüssel die Funktion cp/io! verwenden. Fehler werden als Exceptions gemeldet. Die privaten SVC-Nummern sind keine IBM-CP-Befehle.

Die bestehende JCL-Schicht nutzt weiter ESADASD. Ein solches Image unter REGISTER WORK JCL arbeit.img registrieren und mit ASSIGN DISK HARRY 200 WORK 0 1 RW vollständig zuordnen. Danach über (cp/job! host a "200" :mvs source) oder :vse aufrufen. Rohe CKD/FBA-Medien und IBM-Datenbestände auf diesen Medien sind unterschiedliche Ebenen. Der JCL-Interpreter verwaltet keine echten IBM-DSCBs.
