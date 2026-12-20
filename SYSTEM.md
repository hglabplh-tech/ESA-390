# ESA/390 0.13.0 · Bildschirm und Systemdienste

[EPROP, SMSG und MSG ALL](EPROP.md) · [Berechtigungen](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


## Zwei getrennte Betriebsarten

Die Clojure-VM interpretiert den eigenen Intermediate Code. Sie hat einen lokalen Bildschirm und eigene Systemdienste. Für einen echten IPL startet das separate Python-Werkzeug Hercules mit vier historischen VM/370-Platten und einem TN3270-Client. Die beiden Systeme teilen weder Benutzer noch Hauptspeicher noch laufende Sitzungen. VM/370 läuft im S/370-Modus. Der Test ist kein Nachweis für das Booten von z/OS oder VM/ESA.

## Lokalen 3270 starten

JDK 17 oder neuer mit Desktop-Unterstützung, Clojure CLI und ein Projektverzeichnis mit Schreibzugriff werden benötigt. Bei Leiningen führt `lein test` die Java-Kompilierung mit aus. Die passwortgeschützte Anmeldung braucht ein echtes Terminal mit Java System.console().

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/terminal.clj
clojure -M examples/services.clj
clojure -M -m esa390.console cp-home
```

Einmalig in der Betreiberkonsole ausführen. PASSWORD und LOGIN fragen das Passwort separat ohne Echo ab.

```text
CREATE USER HARRY 1M 8M
PASSWORD HARRY
LOGIN HARRY
SCREEN
```

In das grüne Fenster `QUERY STORAGE` schreiben und Enter drücken. PF3 schließt das Fenster. SCREEN initialisiert die lokale Kommandomaske. SCREEN GUEST zeigt stattdessen den Datenstrom des Gastes an. ESC bedeutet dort CLEAR. F1 bis F12 entsprechen PF1 bis PF12. Umschalt zusammen mit F1 bis F12 liefert PF13 bis PF24. Tab sucht ein ungeschütztes Feld. Die Anzeige zeigt jeweils einen Auszug langer Antworten. RECEIVE und READ entnehmen Nachrichten und Dateien vollständig. Bei langen Inhalten die Textkonsole verwenden.

### 3278 Modell 2

24 Zeilen, 80 Spalten, EBCDIC Cp037. Die Implementierung verarbeitet Write, Erase/Write, Erase/Write Alternate mit gleicher Geometrie, WCC für Tastaturfreigabe und MDT-Reset sowie SBA, SF, IC, PT, RA und EUA in Grundformen. Die Feldattribute berücksichtigen Eingabeschutz, numerische Eingaben, Helligkeit, ausgeblendete Zeichen und MDT. Die Read-Modified-Antwort enthält AID, Cursoradresse und geänderte Felder mit SBA. Einfache PA- und CLEAR-Antworten sind kurz. Die API arbeitet auf Datenstromebene. Sie ist kein eigener TN3270E-Server. Es fehlen insbesondere erweiterte Attribute, vollständige Fehler- und Tastaturzustände sowie Partitionen.

| Privater VM-Aufruf | Verhalten |
|---|---|
| SVC 248 | R1 zeigt auf den Ausgabestrom einschließlich Befehl und WCC, R0 enthält die Byteanzahl |
| SVC 249 | R1 zeigt auf den Antwortpuffer, R0 enthält die Kapazität. Erfolg liefert Länge in R0 und 0 in R15. R15 = 4 bedeutet noch keine Eingabe |

`examples/terminal.clj` schreibt eine Maske, gibt HARRY ein und prüft den Datenweg. `examples/preview.clj` rendert eine Auswahl aus dem echten Startprotokoll mit dem eigenen Renderer. 3270-IPL.png ist diese Rekonstruktion. Die Live-Konsole des historischen Gastes benutzt x3270 oder s3270.

## Zugang und Berechtigungen

Die Betreiberkonsole und der gesamte Hostprozess sind vertrauenswürdig. Sie haben Zugriff auf alle Sitzungen. Für einen einzelnen eingeschränkten Benutzer nach Beenden dieser Konsole im selben Verzeichnis `clojure -M -m esa390.guest cp-home HARRY` starten. Ein Benutzer ohne Passwort kann dieses Frontend nicht verwenden. Bestehende Konten ohne Passwort bleiben nur über LOGON im Betreiberkontext verfügbar. Angemeldete Benutzer vor einem Passwortwechsel abmelden.

Kennwörter mit 12 bis 512 Zeichen werden mit PBKDF2-HMAC-SHA256, 600000 Iterationen und je 16 zufälligen Salt-Bytes verarbeitet. Verzeichnis, Notizen und Spoolinhalte sind unverschlüsselt. Zugriff auf den Arbeitsordner und die Host-Shell muss der Betreiber außerhalb der Simulation schützen. Die Implementierung ist keine Mehrmandanten-Sicherheitsgrenze.

`SET PRIVILEGE HARRY OPERATOR` erlaubt Befehle wie `ADMIN QUERY USERS`. `SET PRIVILEGE HARRY USER` entzieht die Berechtigung. USER ist Standard. Die zwei Rollen ersetzen keine IBM-Berechtigungsklassen. Der lokale Betreiber kann weiterhin direkt verwalten.

## FBA und CMS-Dateibefehle

Die folgenden Befehle setzen einen abgemeldeten, bereits angelegten Benutzer HARRY voraus. FORMAT erstellt eine neue Datei. Für das Beispiel einen freien Gerätenamen verwenden.

```text
FORMAT DATA01 FBA 2048 cms.3370
REGISTER DATA FBA cms.3370
ASSIGN DISK HARRY 191 DATA 2 2046 RW
LOGIN HARRY
CMSFORMAT 191
ACCESS 191 A
WRITE TEST TEXT A Guten Morgen!
FILELIST A
TYPE TEST TEXT A
RELEASE A
```

CMSFORMAT funktioniert nur auf unbeschriebenen FBA-Bereichen ab Block 2. Beim nächsten Login reicht ACCESS. ERASE TEST TEXT A entfernt eine Datei. CPFS ist ein eigenes Textdateisystem mit zwei abwechselnden Generationen und CRC32, maximal 4 MiB je Generation. Das Kapazitätslimit umfasst den EDN-Verwaltungsanteil. Die lokalen Befehle unterstützen keine originalen CMS-FST- und ADT-Strukturen. Dateimodi und Zugriffsrechte werden bei jedem Zugriff geprüft. Rohzugriffe auf dieselbe Minidisk können das Dateisystem zerstören.

## Reader, Punch und Printer

```text
SPOOL PUNCH TO HARRY
SPOOL PUNCH CLASS A
PUNCH Karte 1|Karte 2
QUERY RDR
READ RDR A
SPOOL PUNCH TO OFF
SPOOL PRT COPIES 2
PRINT Erste Zeile|Zweite Zeile
QUERY PRT
READ PRT
```

RDR, PUN und PRT haben getrennte persistente Warteschlangen. Ein senkrechter Strich trennt Sätze. Die Programme akzeptieren maximal 80 Zeichen pro Karte und 132 pro Druckzeile. SPOOL PUN HOLD oder NOHOLD beeinflusst neue Dateien. HOLD, FREE und PURGE erwarten eine Dateinummer. TRANSFER gefolgt von Nummer und Benutzer leitet an dessen Reader weiter. DRAIN RDR und START RDR sperren bzw. aktivieren die Entnahme. READ liefert die nächste freigegebene Kopie und verbraucht sie. Grenzen sind 1000 Dateien insgesamt und 10000 Sätze pro Datei.

Ein Eingabedeck vom Reader kann mit `SUBMIT 200 MVS` oder `SUBMIT 200 VSE` auf einer unter 200 zugeordneten ESADASD-Platte laufen. Der Job wird nur nach erfolgreicher Verarbeitung aus der Reader-Warteschlange genommen. Jede SYSOUT-Ausgabe erscheint als Printer-Datei. Testbeispiel unter test/esa390/system_test.clj, reader-job. Keine vollständige Emulation von JES, RSCS, POWER, Gerätestörungen, Remote-Spooling oder absturzsicherer Transaktion zwischen Job und Warteschlange.

## CPU-Planung

`cp/submit!` liefert ein Java Future. Vier Worker führen unabhängige Gastläufe parallel aus. Ein zweiter gleichzeitig laufender Job derselben Sitzung wird abgewiesen. Gerätezugriffe und Verzeichnisänderungen sind serialisiert. Der Test verwendet eine gemeinsame CyclicBarrier für zwei tatsächlich gleichzeitig aktive Gäste. Der Pool arbeitet auf Programmebene ohne präemptive VM-Zeitscheiben. Es gelten weiterhin die Schrittgrenzen des Interpreters.

## CCW und VTOC

`esa390.channel/start!` erhält CP, Session, Geräteadresse als Zeichenkette und die Adresse des ersten 8-Byte-CCW im Gast. Unterstützt sind synchrone Format-0-Befehlsketten mit DEFINE EXTENT 63, LOCATE RECORD 47 und READ DATA 06/86 bzw. WRITE DATA 05/85 (hex). Die Gastadressen sind 24 Bit breit. Jeder Locate betrifft genau einen vorhandenen Satz mit passender Länge. Das Beispiel in system_test.clj prüft Lesen, Schreiben und Schreibverbote. Nicht implementiert sind u. a. komplette Sense-Daten, IDA, TIC, Datenverkettung, Unterbrechungen und echte Multitrack-Fortsetzung. Die lokale Implementierung ist kein vollständiger ECKD-Controller.

`clojure -M examples/vtoc.clj` benötigt das externe Hercules-Programm dasdload im PATH. Es erzeugt eine neue 3390-Platte mit echtem VTOC und überprüft das Ergebnis über den Java-Reader. Die Clojure-Funktion vtoc/catalog verfolgt VOL1 zum Format-4-DSCB und liest das Verzeichnis. Format 1 liefert Dateinamen, Primärextents, Satzformat, Satz- und Blocklänge. Andere DSCBs bleiben als Rohdaten erhalten. vtoc/create! erzeugt neue leere sequenzielle FB-Dateien über das externe Werkzeug. Keine In-place-Freiplatzverwaltung, keine beliebige Erweiterung bestehender VTOCs, kein vollständiger Index- oder Format-3-Support.

## VM/370 unter Hercules starten

Benötigt werden Python 3, Hercules 3.13 mit den 3270- und CKD-Modulen und s3270 für den automatischen Test oder x3270 für ein Desktopfenster. Der lokale TCP-Port 33270 muss frei sein. Die Konsolen sind nur an 127.0.0.1 gebunden. Auf gemeinsam genutzten Rechnern können andere lokale Prozesse sie erreichen. Das Testsystem in einer isolierten Umgebung verwenden.

```sh
python3 native/vm370.py ./vm370-archives --fetch --test
python3 native/vm370.py ./vm370-archives
```

Die Option --fetch lädt die vier historischen Archive aus [Andy Norries VM/370 Four Pack bei ibiblio](https://www.ibiblio.org/jmaynard/) und prüft die in native/volumes.sha256 festgehaltenen SHA-256-Werte. Die Archive sind nicht Teil dieses ZIP. Alternativ die vier ZIPs manuell in das angegebene Verzeichnis legen. Falls nötig --modules mit dem Hercules-Modulverzeichnis ergänzen. Das mitgelieferte VM/370-Profil verwendet S/370, 16 MiB, vier 3350-Platten, 3270, Reader, Punch und zwei Drucker. Der Gast startet vom Gerät 0249. Im interaktiven Betrieb die Uhrzeitfrage mit NO und die Startfrage mit COLD beantworten. Nach HOLDING die CLEAR-Taste betätigen. Zum Beenden SHUTDOWN eingeben und erst nach Bestätigung das Fenster schließen.

Jeder Start entpackt frische, temporäre Plattenkopien. Alle Änderungen am historischen Gast gehen nach Beenden verloren. Der Test automatisiert die Bedienung, fragt QUERY USERS ab und wartet auf SHUTDOWN COMPLETE. native/IPL.txt enthält die aufeinanderfolgenden Terminalausgaben des Tests. Das Backend nutzt Hercules für Kanalprogramme und die klassische VM/370-Systemsoftware. Der Boot der 3350-Platten prüft keine 3390-ECKD-Sonderfunktionen. Der eigene CP bleibt davon getrennt.

## Referenzen

- [IBM 3270 Data Stream Programmer’s Reference](https://www.bitsavers.org/pdf/ibm/3270/GA23-0059-0_3270_Data_Stream_Programmers_Reference_Jan1981.pdf)
- [IBM CMS User’s Guide](https://www.ibm.com/support/pages/zvm/library/720pdfs/72626604.pdf)
- [Linux s390 ECKD device structures](https://github.com/torvalds/linux/blob/master/drivers/s390/block/dasd_eckd.h)
- [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)
