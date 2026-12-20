# ESA390 0.30 · EPROP und Operatornachrichten

## Anmeldung und Migration

Vor dem Update das ausgeschaltete CP-Verzeichnis sichern. Die Kennung EPROP ist ab dieser Version reserviert. CP lehnt eine vorhandene fremde Kennung gleichen Namens ab, damit sie keine Administratorrechte erbt. In diesem Fall Daten und Zuordnungen zunächst im alten System auf eine neue Kennung übertragen. Alte Regeln für SMSG an OPERATOR sowie VIA SMSG werden beim Laden entfernt. Es gibt keine automatische Umwandlung in MSG-Rechte.

EPROP ist ein voll privilegierter CMS-Benutzer. Nur einem vertrauenswürdigen Verwalter das Kennwort geben. Für einen neuen Laboraufbau sind die Platten und Beispielprogramme bereits eingerichtet. Für ein bestehendes CP-Verzeichnis als MAIN zunächst den Installationsbefehl ausführen. Er ergänzt fehlende Beispiele, vorhandene Programme bleiben erhalten.

    MSG OPERATOR INSTALL CMS EPROP AB
    MSG OPERATOR PASSWORD EPROP

Das Passwort nur im separaten Dialog eingeben. EPROP in einem eigenen Fenster anmelden und zum Empfang freischalten.

    LOGON EPROP
    SET SMSG ON
    QUERY SMSG
    FILELIST A

EPROP bleibt für den Dienst angemeldet. Im Textmodus mit nur einer Sitzung können EPROP und ein anderer Absender nicht gleichzeitig angemeldet sein. Für mehrere Textsitzungen eignet sich die vertrauenswürdige lokale CP-Konsole mit LOGIN und SWITCH. Das grafische JAR verwaltet die Fenster am selben CP.

## Freigabe eines ungefährlichen Auftrags

Die folgenden Freigaben als MAIN für ein vorhandenes Konto DEV einrichten. Für EPROP sind **drei getrennte Prüfungen** vorgesehen. Die erste öffnet den Eingang. Die zweite benennt das EXEC. Die dritte erlaubt die tatsächlich erzeugte Operation.

    MSG OPERATOR GRANT DEV SMSG EPROP
    MSG OPERATOR GRANT DEV EXEC EPROP ONLINE
    MSG OPERATOR GRANT DEV QUERY NAMES VIA EPROP
    QUERY RIGHTS DEV

Als DEV ausführen.

    SET SMSG ON
    SMSG EPROP ONLINE
    RECEIVE SMSG

Gleichwertig ist SMSG EPROP EXEC ONLINE. Das Resultat des Aufrufs enthält den Namen und RC. Bei eingeschaltetem Empfang liegt zusätzlich die Ausgabe in der SMSG-Warteschlange. Der Absender benötigt keine Freigabe für MSG OPERATOR und keine direkte QUERY-NAMES-Berechtigung. Schon erteilte Direktrechte bleiben separat bestehen. Für eine strikt vermittelte Rolle diese mit QUERY RIGHTS prüfen und bei Bedarf explizit entziehen.

## Eigenes REXX-EXEC

Als EPROP mit XEDIT WHO EXEC A eine Datei auf der eigenen 191 erstellen. Das erste Beispiel gibt die Operatoridentität zurück.

```rexx
/* REXX */
address CP 'MSG OPERATOR QUERY USERID'
exit rc
```

Als MAIN freigeben.

    GRANT DEV EXEC EPROP WHO
    GRANT DEV QUERY USERID VIA EPROP

Danach kann DEV bei freigeschaltetem Eingang SMSG EPROP WHO senden. Die Quelldatei wird bei jeder Anfrage neu von EPROPs privater 191/A gelesen. Weder die P-Platte noch die A-Platte des Antragstellers liefert den Code. Das EXEC wird synchron mit eigener Variablenumgebung ausgeführt. Es kann Argumente mit PARSE ARG verarbeiten. Es erhält keinen interaktiven Eingabekanal und keine CMS-Datei- oder Paneldienste. Der zulässige Hostbefehl lautet ADDRESS CP 'MSG OPERATOR ...'. Der ursprüngliche Benutzer wird für jeden erzeugten Auftrag erneut geprüft. Rückgabecode 8 signalisiert einen abgewiesenen Operatorauftrag. Nur vertrauenswürdige, kurze EXECs einsetzen, da ihre Ausführung unter der CP-Sperre erfolgt.

Das zweite Beispiel OFFUSER EXEC A beendet eine angemeldete Testsitzung. Ungespeicherte Eingaben können verloren gehen. Die beiden Freigaben begrenzen den Auftrag auf TEST.

    GRANT DEV EXEC EPROP OFFUSER
    GRANT DEV FORCE USER TEST VIA EPROP

Aufruf als DEV mit SMSG EPROP OFFUSER TEST. Ein anderes Ziel scheitert, solange keine weitere passende Regel vorliegt. REVOKE DEV EXEC EPROP OFFUSER entzieht das Programm sofort. Ein Stern anstelle des Programmnamens erfasst auch zukünftige EXECs. VIA EPROP muss für die zugelassene Operation ausdrücklich angegeben werden. Passwortänderungen sind über den EXEC-Dienst ausgeschlossen.

## Nachrichten und Empfang

| Eingabe | Wirkung |
|---|---|
| SET SMSG ON bzw. Z SMSG ON oder Z ON | Empfang für die aktuelle Sitzung aktivieren |
| SET SMSG OFF bzw. Z SMSG OFF oder Z OFF | Neue SMSG-Eingänge ausschalten, Versand bleibt möglich |
| QUERY SMSG | true bei aktivem Empfang, sonst false |
| RECEIVE SMSG | Bereits gespeicherte SMSG abholen und die Warteschlange leeren |
| MSG OPERATOR QUERY USERS | Direkte Operatoranfrage mit entsprechender Freigabe |
| SMSG SYSLOG LOG 50 | Logauszug in den Reader der Klasse L stellen |
| MSG ALL Wartung um 22 Uhr | Nachricht an alle aktuell angemeldeten Sitzungen einschließlich Absender |
| MSG OPERATOR MSG ALL Wartung um 22 Uhr | Rundruf über OPERATOR |
| RECEIVE MSG | Normale Nachrichten und Rundrufe abholen |

Jede neue Sitzung beginnt mit SMSG OFF. Ein eigenes PROFILE EXEC darf danach den Empfang aktivieren. CP erkennt das unveränderte alte MAIN-Laborprofil und ersetzt beim Ausführen dessen automatisches ON durch OFF. Benutzerdateien bleiben erhalten. Auch bei OFF bleiben MSG und der virtuelle Reader verfügbar. OPERATOR lehnt SMSG als Befehlsweg unabhängig vom Empfangsschalter ab. Eine SMSG-Anfrage an EPROP setzt dessen aktiven Empfang voraus.

Ein Rundruf ist reiner Text und fährt das System nicht herunter. Die grafischen Sitzungsfenster zeigen neue Rundrufe sofort zusätzlich zur normalen MSG-Warteschlange. Im Textmodus RECEIVE MSG verwenden. Für die eingeschränkte Freigabe eines direkten Rundrufs genügt GRANT DEV MSG ALL VIA DIRECT. Volladministratoren besitzen sie bereits.

## Einstieg in die Quellen

- [EPROP](src/esa390/eprop.clj) prüft den Programmaufruf und schränkt die REXX-Umgebung ein.
- [CP](src/esa390/cp.clj) prüft die Sitzung, liest den Quelltext und stellt Nachrichten zu.
- [Rechte](src/esa390/rights.clj) trennt direkte, vermittelte und per MSG eingehende Aufträge.
- [ONLINE.EXEC](CMS/ONLINE.EXEC) und [OFFUSER.EXEC](CMS/OFFUSER.EXEC) sind die mitgelieferten Beispiele.
- [Tests](test/esa390/eprop_test.clj) decken auch verweigerte Aufrufe, Profilvorgaben und die Migration ab.
