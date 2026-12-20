# ESA390 0.31.0 · Wegweiser für die Weiterentwicklung

[EPROP, SMSG und MSG ALL](EPROP.md) · [Berechtigungen](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


[Operator und Fenster](WINDOWS.md) · [I/O und SYSLOG](IO-SYSLOG.md) · [CP-Rechte](PRIVILEGES.md)


Die Version 0.24 führt die neuen CICS-Dienste ein. 0.25 enthält zusätzlich Quellkommentare, Funktionsbeschreibungen und überprüfbare Dokumentationsregeln. Vor einem Update das ausgeschaltete CP-Verzeichnis sichern. Alle installierten CICS-Phasen neu übersetzen, weil jede Phase ihren eigenen Kernel enthält. Die [Ersteinrichtung](QUICKSTART-0.23.md) gilt weiterhin mit dem neuen JAR-Namen.

## Welche Datei muss ich ändern?

| Aufgabe | Einstieg | Wichtige Grenze |
|---|---|---|
| Neues Mnemonic | [Instructions](src/esa390/Instructions.clj), [Opcodes](src/esa390/opcodes.clj), [Formate](src/esa390/formats.clj) | Die Parserkennung allein liefert noch keine Binärcodierung. Den Rückweg im [CMS-Decoder](src/esa390/cms/decode.clj) prüfen. |
| Objektkarten und Linker | [Spezifikation mit Referenzfall](docs/OBJECT-DECK.md) | Das Maschinenformat, die Karten und das CMS-Modul sind drei getrennte Ebenen. |
| Maschinenbefehl ausführen | [Dispatch](src/esa390/dispatch.clj), [Handler](src/esa390/handlers.clj), [CC](src/esa390/cc.clj), [PSW](src/esa390/PSW.clj) | Ein Handler erhält CPU und IR. Bei machine/step ist ein Maschinenadapter erforderlich. CC über das PSW-Atom setzen. |
| Supervisor-Aufruf | [SVC](src/esa390/svc.clj), [VSE-Supervisor](src/esa390/vse/supervisor.clj) | Die für den Gast installierte Tabelle hat Vorrang. Ein Eintrag im Standardkatalog kann ein Stub sein. |
| Neue CP- oder CMS-Kommandos | [Startkonsole](src/esa390/es9000.clj), [CP](src/esa390/cp.clj), [CMS-Platten](src/esa390/cms/disks.clj) | Authentifizierung und Schreibschutz auch bei REXX-Aufrufen beibehalten. Änderungen am CP-Verzeichnis über commit! veröffentlichen. |
| REXX und XEDIT | [Laufzeit](src/esa390/rexx/runtime.clj), [Editor](src/esa390/xedit/host.clj), [Dateiliste](src/esa390/xedit/filelist.clj) | FILELIST.EXEC lädt FLINIT.XEDIT. FLACT.XEDIT verarbeitet die angegebene Zeile. Bereits installierte Makros werden bei erneuter Installation geschont. |
| Panel und Tastatur | [Panel-Stream](src/esa390/panel_stream.clj), [3270](src/esa390/subsystem3270.clj) | Änderungen an CLIENT.PANEL mit PANELC CLIENT A übersetzen. Anschließend die betroffenen CICS-Phasen neu binden. |
| Plattenzugriff | [Java-DASD](java/esa390/dasd), [Clojure-Adapter](src/esa390/dasd.clj), [VSAM](src/esa390/vsam.clj) | Für geöffnete Volumes with-open verwenden. Die vom Emulator verwendeten Formate unterscheiden sich. |
| CICS | [Befehle und Speicherlayout](CICS/COMMANDS.md), [Übersetzer](CICS/src/cics/translate.clj), [Kernel](CICS/kernel), [Session](CICS/src/cics/session.clj) | Die Regionssperre schützt gemeinsame Seiten. Keine Terminaleingabe unter gehaltener Sperre abwarten. |

## Eigene EXEC-CICS-Anweisung ergänzen

1. Im Übersetzer die zulässigen Operanden explizit festlegen. Unbekannte, doppelte und fehlende Operanden sowie falsche Längen abweisen.
2. In [resources.asm](CICS/kernel/resources.asm) nach Ressourcenklasse verzweigen. Den Ressourcennamen vor dem Zugriff gegen die Tabelle prüfen und die Berechtigung über AUTH nachweisen.
3. Bei synchronisierten Änderungen die private Seite benutzen. [sync.asm](CICS/kernel/sync.asm) veröffentlicht sie bei COMMIT oder verwirft sie bei BACKOUT. Die administrativen Dateischalter gelten dagegen sofort für die Region.
4. Bei einer Layoutänderung [layout.py](CICS/layout.py) bearbeiten und mit Python 3 erneut ausführen. Die generierten Copybooks und layout.edn zusammen übernehmen. Die absoluten Offsets im Assembler und in [region.clj](CICS/src/cics/region.clj) separat prüfen.
5. Positivfall, falsche Berechtigung, gesperrte Ressource, Rollback und freigegebene Tasks in [region_test.clj](CICS/test/cics/region_test.clj) prüfen. Den Installationsweg deckt [cics_install_test.clj](test/esa390/cics_install_test.clj) ab.

## Quellkonventionen

Zwischen zwei Definitionsblöcken bleiben zwei leere Zeilen. Ein einleitender Kommentar gehört zum folgenden Block. Die erste Zeile beschreibt die Datei. Die Beschreibung einer Funktion folgt hinter ihrem Namen und vor der ersten Parameterliste. Die Metadaten gehören zum Symbol. Ein Beispiel für eine reine Hilfsfunktion folgt.

```clojure
(defn ^{:static true :edit "2026-12-20"} card-offset
  "Wandelt eine einsbasierte Kartennummer in einen Byteoffset um."
  [n]
  (* 80 (dec n)))
```

Das Feld :edit enthält das Datum der letzten redaktionellen Bearbeitung. :static ist ein Projektmerkmal für fest definierte Vars. Daraus folgt weder Reinheit noch eine Garantie direkter JVM-Aufrufe. Dynamische Bindungen wie *io* bleiben mit :dynamic true und :static false überschreibbar. Für Dokumentation im REPL dienen clojure.repl/doc und die Schlüssel :doc, :arglists, :static und :edit von meta auf der Var.

## Ausführbare Beispiele und feste Datenformate

Die Kartenformate und Paneldaten werden separat dokumentiert, damit keine zusätzlichen Kommentarzeilen als Eingabe im Gast landen.

| Beispiel | Zweck |
|---|---|
| [CICBUILD](VSE/CICBUILD.JCL) | Übersetzt CICPAN mit CICS-Option und speichert den verknüpften Panel-Stream. |
| [COMPILE](VSE/COMPILE.JCL) und [RUNV](VSE/RUNV.JCL) | Installieren HELLOV und rufen die persistierte Phase auf. |
| [COPYJOB](VSE/COPYJOB.JCL) und [FETCH](VSE/FETCH.JCL) | Erzeugen DEMO.OUTPUT und liefern die Datei an OUTPUT DATA A. RETURN steht unmittelbar hinter JOB. |
| [VSJOB](VSE/VSJOB.JCL) | Richtet den KSDS ein und führt den Beispielzugriff aus. Die Anlage nur einmal ausführen. |
| [CLIENT](CMS/CLIENT.PANEL) | NUMBER ist numerisch, CUSTOMER ist das Namensfeld, STATUS eine Ausgabe. Die KEY-Zeilen ordnen AID-Tasten Befehle zu. |
| [JCL-Beispiele](examples) | mvs.jcl und vse.jcl zeigen die beiden Syntaxvarianten. bind.jcl ist für einen externen Binder vorgesehen. |

## Nach einer Änderung

Im Projektverzeichnis mit JDK 17 oder neuer und Leiningen arbeiten.

```sh
python3 tools/check_docs.py
sh build-java.sh
lein test
lein uberjar
sh start.sh --text
```

Für den isolierten Test des ausgelieferten JARs ohne vorhandenes CP-Verzeichnis eignet sich der folgende Aufruf.

```sh
java -Duser.home="$(mktemp -d)" -jar ESA390-0.32.0.jar --text
```

Die Prüfung der Dokumentationskonventionen erfasst die obersten defn- und defn--Formen sowie die Abstände der Definitionsblöcke. Sie bewertet die fachliche Richtigkeit der Texte nicht. Historische Drittquellen und Build-Ausgaben sind von der Bearbeitung ausgenommen.

## Änderungen 0.29 und 0.30

[HostIO.java](java/esa390/dasd/HostIO.java) legt die Reihenfolge pro offenem Gerätekanal fest. Der Abschluss eines Auftrags gibt die nächste Arbeit frei. Der [I/O-Test](test/esa390/host_io_test.clj) prüft getrennte Thread-Identitäten, Java-21-Unterstützung, Fehlerweiterleitung und FIFO.

Bei Änderungen der Berechtigungen müssen der direkte Weg, MSG OPERATOR und [EPROP](EPROP.md) getrennt geprüft werden. Der [EPROP-Test](test/esa390/eprop_test.clj) enthält dazu ein selbst geschriebenes WHO EXEC und einen abgewiesenen Versuch, darüber Vollrechte zu erteilen. Der [Dokumentationsprüfer](tools/check_docs.py) kontrolliert zusätzlich die lokalen Markdown-Dateiverweise und die Javadoc-Kommentare öffentlicher Methoden des I/O-Controllers. Fachliche Aussagen und externe URLs sind weiterhin manuell zu prüfen.
