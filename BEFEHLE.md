# ESA/390 0.48.0 · Bedienung und Befehle

## Vom Start zur Sitzung

Im entpackten Verzeichnis startet `sh start.sh` das System. Bei einem eigenen Speicherort einmalig den absoluten Pfad in die Datei `~/.esa390/state-dir.txt` schreiben oder bei jedem Start denselben Parameter verwenden.

    sh start.sh --state-dir "$HOME/Virtual Machines/ESA390"

Ein leerer Ordner erzeugt ein neues Labor. Für einen Umzug die ausgeschaltete Maschine kopieren oder das Abschaltarchiv in einen neuen Ordner entpacken. [Speicherverfahren und Wiederherstellung](STATE.md) · [Kompilierung](BUILD.md)

| Operatorfenster | Zweck |
|---|---|
| POWER ON | Startprüfungen durchführen |
| IPL 249 | CP laden und das ausgewählte Systemverzeichnis sperren |
| STATUS | Betriebszustand der Maschine anzeigen |
| QUERY STATE | Verzeichnispfad und bei laufendem CP die zuletzt geschriebene Generation anzeigen |
| PASSWORD MAIN | Bei Ersteinrichtung das Passwort für MAIN setzen. Das Kennwort nur im Eingabefeld eingeben |
| PASSWORD OPERATOR | Das interaktive Operatorkonto initialisieren. Der Befehlsdienst funktioniert bereits ohne dessen Anmeldung |
| LOGIN MAIN | Anmeldebildschirm mit vorbelegter Kennung öffnen |
| START SCREEN 5 | Fünf unabhängige Anmeldefenster öffnen. Auch 1 bis 4 sind möglich |
| SYSTEM RESET | CP herunterfahren und für erneutes IPL vorbereiten |
| POWER OFF oder SHUTDOWN | CP schließen und nach IPL das Archiv shutdown.zip schreiben. Abschluss abwarten |
| EXIT | Textkonsole beenden |

## Nachrichten und Operatorbefehle

| Eingabe in CMS | Wirkung |
|---|---|
| MSG DEV Bitte zurückrufen | Bildschirmnachricht an DEV. Angemeldete Sitzung mit angeschlossenem, nicht minimiertem 3270-Fenster erforderlich |
| CP MSG DEV Test | Direkt an CP weiterreichen, auch aus der XEDIT-Befehlszeile |
| NOTE DEV Rückruf morgen | Notiz im CP-Verzeichnis hinterlegen, auch bei abgemeldetem Empfänger |
| RECEIVE NOTE | Gespeicherte Notizen abrufen und aus dem Eingang entfernen |
| MSG OPERATOR QUERY NAMES | Als MAIN die angemeldeten Kennungen über den Operator abfragen |
| CP MSG OPERATOR QUERY USERID | Dienst prüfen. Als MAIN liefert die Antwort OPERATOR |
| MSG OPERATOR FORCE USER DEV | Bei entsprechender Berechtigung DEV abmelden. Ungespeicherte Eingaben gehen verloren |
| MSG OPERATOR MSG ALL Wartung in 10 Minuten | Über den Dienst einen Rundruf senden. Er löst kein Herunterfahren aus |
| RECEIVE MSG | Operatorantworten, Rundrufe und gegebenenfalls einfache Post an OPERATOR abholen |
| SET SMSG ON oder SET SMSG OFF | Empfang von Programmnachrichten schalten. Standard ist OFF. Senden bleibt möglich |
| SMSG DEV STATUS | Programmnachricht an eine empfangsbereite Sitzung schicken |
| RECEIVE SMSG | Programmnachrichten abholen und Warteschlange leeren |
| SMSG SYSLOG ALL 100 | Mit Berechtigung die letzten 100 Protokolleinträge in den Reader stellen |
| QUERY RDR und danach READ RDR L | Reader prüfen und die älteste freie Datei der Klasse L lesen |

Eine direkte MSG überdeckt die bisherige Anzeige. Enter blättert zur nächsten Seite, dann zur nächsten Meldung und schließlich zurück. Die Taste wird nicht an XEDIT oder das wartende Panel geschickt. Die Anzeige unterbricht weder die CPU noch Hintergrundjobs. Es gibt keine zweite Kopie über RECEIVE MSG. Bei fehlendem Bildschirm erscheint `DEV not logged on at a terminal`. Das Programm erkennt die Fensteranbindung, keine physische Anwesenheit. Pro Fenster sind 32 Meldungen mit jeweils maximal 4096 Zeichen möglich.

SYSLOG erfasst Zeit in UTC, Absender, Ziel und Status. Für eine Auswertung die Zeilen mit `DIRECT TO=` zählen. DELIVERED bedeutet Annahme durch das Terminal, OFFLINE fehlende Erreichbarkeit und FULL volle Warteschlange. Der allgemeine MSG-Eintrag ist kein weiterer Versand. Der Text wird nicht protokolliert. [SYSLOG und Rotation](IO-SYSLOG.md)

### Ausnahme OPERATOR

Der Befehlsdienst läuft unabhängig vom interaktiven Login. MAIN und andere berechtigte Absender erhalten für reguläre Dienstaufträge direkt RC 0 mit Ergebnis oder RC 8 mit Fehler sowie eine Kopie über RECEIVE MSG. Passwortdialog und Veröffentlichung des Login-Panels haben eigene Rückgaben. SMSG OPERATOR ist gesperrt. Ohne Transportrecht kann ein Benutzer einem angemeldeten OPERATOR Text schicken. Dieser Text löst keinen Befehl aus.

Beispiel für MAIN in einem neuen Labor. Nur für eine noch freie Kennung verwenden.

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV ABC
    MSG OPERATOR PASSWORD DEV
    MSG OPERATOR GRANT DEV MSG OPERATOR
    MSG OPERATOR GRANT DEV QUERY USERS VIA MSG

DEV darf jetzt `MSG OPERATOR QUERY USERS` ausführen. Die Freigabe gilt ausschließlich für diesen Weg. MAIN entzieht sie mit `MSG OPERATOR REVOKE DEV QUERY USERS VIA MSG`. Die Transportberechtigung bleibt bis `MSG OPERATOR REVOKE DEV MSG OPERATOR` bestehen. [Rechte und Zielkonten](PRIVILEGES.md) · [EPROP](EPROP.md) · [CP und Platten](CP.md)

## Arbeiten im Gast

| Umgebung und Beispiel | Zweck |
|---|---|
| CMS · LIST FILES A1 oder LIST FILES P1 | Eigene bzw. freigegebene Dateien auflisten |
| CMS · CD B1 und PWD | Arbeitsplatte wechseln und anzeigen |
| CMS · FILE LIST A | Interaktive Dateiliste öffnen. Vor einer Datei etwa COPY * (KOPIE DATA B) eintragen |
| CMS · XEDIT TEST DATA A | Datei bearbeiten. F2 Text, F4 Kommando, F6 speichern, F12 speichern und schließen |
| XEDIT · C oder zweimal CC | Zeile oder Block markieren. F nach dem Ziel, P davor, I mit Kopierquelle nach dem Ziel. I allein fügt Leerzeilen ein |
| CMS · LOGOFF | Sitzung beenden |
| MVS · IPL 250 | Installierten Gast mit dieser Geräteadresse starten |
| Operatorfenster · TSO MVSG | Anmeldung an der gestarteten MVS-Maschine MVSG öffnen |
| TSO · ISPF | Grundmenü öffnen. 1 Anzeige, 2 Editor, 3.4 Dateiliste, 6 Befehle, PF3 zurück |
| CMS · CICS STATUS | Status der Lehrregion abfragen |
| CMS · CICS DEMO | Beispieltransaktion mit Panel aufrufen |

## Fachreferenzen

- [CMS und XEDIT](CMS-GRID.md), [Makros](XEDIT.md), [Dateitransfer](TRANSFER.md), [Band](HET.md)
- [Assembler und Modulbindung](ASSEMBLE.md), [SVC](SVC.md), [Objektkarten](docs/OBJECT-DECK.md)
- [REXX und 3270](REXX-3270.md), [Paneldefinition](PANEL-STREAM.md), [Attribute](PANEL-ATTRIBUTES.md)
- [VSE](VSE/README.md), [VSAM](VSAM.md), [EXEC CICS und Rückgabecodes](CICS/COMMANDS.md)
- [MVS einrichten](MVS/README.md), [TSO-Konten](MVS/TSO.md), [ISPF](MVS/SESSION.md)
- [Wartung](MAINTENANCE.md), [Quelltextverzeichnis](QUELLEN.md)
