# CP-Rechte · ESA390 0.31.0

## Kleinstes vollständiges Beispiel

MAIN oder ein Volloperator kann Rechte auch dann ändern, wenn der Empfänger gerade angemeldet ist. Für das Beispiel müssen DEV und TEST bereits existieren. In einer frischen Installation lassen sie sich unter MAIN anlegen.

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV AB
    MSG OPERATOR PASSWORD DEV
    MSG OPERATOR CREATE USER TEST 1M
    MSG OPERATOR INSTALL CMS TEST AB
    MSG OPERATOR PASSWORD TEST

Das Passwort ausschließlich in der separaten Abfrage eingeben. Danach als MAIN die folgenden Regeln eintragen.

    MSG OPERATOR GRANT DEV MSG OPERATOR
    MSG OPERATOR GRANT DEV QUERY USERS VIA MSG
    MSG OPERATOR GRANT DEV FORCE USER TEST VIA MSG
    QUERY RIGHTS DEV

DEV in einem eigenen Fenster anmelden. QUERY RIGHTS zeigt die zugeteilten Regeln. TEST nur für den Abmeldetest anmelden und ungespeicherte Daten vorher sichern.

    QUERY RIGHTS
    CP MSG OPERATOR QUERY USERS
    RECEIVE MSG
    MSG OPERATOR FORCE USER TEST

Der letzte Befehl trennt die Sitzung TEST. Eine Anfrage über MSG liefert direkt eine Antwort und legt sie zusätzlich in die MSG-Eingangsliste. RC 0 bestätigt den Operatorauftrag, RC 8 meldet eine Ablehnung oder einen Ausführungsfehler. Ein gewöhnliches MSG an einen angemeldeten OPERATOR bleibt ohne die entsprechende Befehlsfreigabe eine Textnachricht.

## Entziehen und Prüfen

    REVOKE DEV FORCE USER TEST VIA MSG
    QUERY RIGHTS DEV
    REVOKE DEV MSG OPERATOR

REVOKE entfernt genau die angegebene Regel. Andere passende Regeln bleiben wirksam. Die Entziehung des Nachrichtenwegs lässt die einzelnen Befehlsregeln im Verzeichnis stehen. Der Entzug wirkt bei der nächsten Autorisierung, auch ohne erneutes LOGON. Schon laufende Befehle werden nicht rückgängig gemacht.

Für vollständige Verwaltung einschließlich Weitergabe von Rechten stehen diese beiden Alternativen zur Verfügung.

    GRANT DEV ALL
    REVOKE DEV ALL

GRANT ALL setzt die Operatorrolle. REVOKE ALL setzt die Rolle USER und löscht sämtliche Einzelregeln. Das ältere SET PRIVILEGE DEV USER ändert nur die Rolle und erhält Einzelregeln. MAIN, OPERATOR und EPROP sind die reservierten Verwalter. SYSLOG bleibt ein Dienstkonto ohne Anmeldung. Die Regelverwaltung selbst ist Volladministratoren vorbehalten. Für getrennte Zuständigkeiten gezielte Freigaben bevorzugen.

## Welche Freigaben sind möglich?

| Beispiel | Bedeutung |
|---|---|
| GRANT DEV MSG OPERATOR | Direkte Befehle per MSG an OPERATOR zulassen |
| GRANT DEV SMSG EPROP | Programmaufträge an EPROP zulassen |
| GRANT DEV EXEC EPROP ONLINE | Das benannte REXX-Programm zulassen |
| GRANT DEV QUERY NAMES VIA EPROP | Abfrage durch ein freigegebenes EPROP-Programm erlauben |
| GRANT DEV MSG ALL VIA DIRECT | Direkten Rundruf erlauben |
| GRANT DEV QUERY USERS VIA DIRECT | Benutzerverzeichnis direkt über CP abfragen |
| GRANT DEV QUERY USER TEST | Informationen zu TEST ohne Passwortprüfwert |
| GRANT DEV QUERY NAMES | Angemeldete Kennungen auflisten |
| GRANT DEV QUERY TIME | Systemzeit erfragen |
| GRANT DEV QUERY USERID VIA MSG | Identität des ausführenden Operators abfragen |
| GRANT DEV CREATE USER TEST | Konto TEST anlegen |
| GRANT DEV CHANGE USER TEST | Speicherdefinition von TEST ändern |
| GRANT DEV PASSWORD TEST VIA MSG | Kennwort über MSG OPERATOR PASSWORD TEST in der Startkonsole neu setzen |
| GRANT DEV FORCE USER TEST | TEST abmelden |
| GRANT DEV DROP USER TEST | TEST nach der Abmeldung löschen |
| GRANT DEV INSTALL CMS TEST | CMS installieren |
| GRANT DEV INSTALL VSE BATCH | VSE unter BATCH einrichten |
| GRANT DEV INSTALL CICS BATCH | CICS unter BATCH einrichten |
| GRANT DEV ASSIGN DISK TEST | Geprüfte Zuordnung einer Minidisk zu TEST |
| GRANT DEV LINK DISK TEST DEV2 | Leseverknüpfung von TEST nach DEV2 einrichten |
| GRANT DEV DETACH DISK DEV2 | Verknüpfung bei DEV2 lösen |
| GRANT DEV DROP DISK TEST | Eigene Plattenzuordnung von TEST entfernen |
| GRANT DEV SYSLOG ALL | Systemweite SYSLOG-Auszüge anfordern |
| GRANT DEV CICS STATUS | Status der lokalen Beispielregion abfragen |

VIA DIRECT erlaubt den direkten CP-Aufruf, VIA MSG die Nachricht an OPERATOR. Regeln ohne VIA gelten direkt sowie über ein separat freigegebenes MSG OPERATOR. VIA EPROP gilt nur für die vermittelte Ausführung und muss explizit erteilt werden. Die Kanalrechte, EXEC EPROP, SYSLOG ALL und CICS STATUS haben keinen VIA-Zusatz. Der [EPROP-Leitfaden](EPROP.md) erklärt die Umstellung und die drei Freigabestufen.

Ein ausgelassenes Ziel bedeutet alle passenden Kennungen, ebenso ein Stern. Daher für begrenzte Zuständigkeiten den exakten Namen angeben. Bei LINK DISK sind beide Kennungen relevant. Die Prüfung umfasst die betroffenen Benutzer, keine Einzeladressen oder Dateinamen. Regeln sind namensgebunden und gelten auch bei späterer Wiederverwendung einer Kennung. Vor dem Löschen eines Kontos die zugehörigen Freigaben prüfen. Administrative Änderungen an bereits privilegierten Zielkonten, ihren Platten oder Passwörtern bleiben Volladministratoren vorbehalten. FORCE und Leseabfragen folgen dem zugeteilten Zielbereich.

## Wartung

[Policy](src/esa390/rights.clj) zerlegt die Regeln und prüft Ziel und Kanal. [CP](src/esa390/cp.clj) wertet sie vor dem Aufruf aus und speichert Änderungen zusammen mit dem Verzeichnis in cp.edn. Vergabe und Prüfung erfolgen unter der CP-Sperre. REXX ADDRESS CP und die CMS-SVC-Brücke benutzen dieselbe Kommandoschnittstelle. Die lokale API cp/admin! sowie die separate Entwicklerkonsole setzen einen vertrauenswürdigen Host voraus. Kein Gastprogramm darf diese Host-API direkt erhalten.

Für die Überprüfung siehe [Rechtetests](test/esa390/rights_test.clj), [Fenstertests](test/esa390/windows_test.clj) und [I/O-Tests](test/esa390/host_io_test.clj).
