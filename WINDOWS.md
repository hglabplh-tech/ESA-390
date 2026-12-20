# ESA390 0.27 · Operator und Gastfenster

[EPROP, SMSG und MSG ALL](EPROP.md) · [Berechtigungen](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


Mit einer grafischen Java-Laufzeit ab Version 17 startet das JAR die Operator-Konsole. POWER ON und IPL 249 starten einen gemeinsamen CP. Bei der Ersteinrichtung PASSWORD MAIN und PASSWORD OPERATOR verwenden. LOGON oder LOGIN öffnet jeweils ein neues Fenster mit 3270-Anmeldung. LOGON MAIN und LOGIN OPERATOR fragen das Kennwort direkt ab. Es bleibt bei einer aktiven Sitzung je Kennung. Der Terminalmodus --text verwendet weiterhin die serielle Eingabe.

Jedes Fenster hat einen eigenen seriellen Java-Executor. Nur die Verarbeitung von Swing-Ereignissen und Dialogen teilt sich den Event Dispatch Thread. 3270-Dialoge gehören zum Dokument des jeweiligen Gastfensters. Die Operator-Konsole hat kein Gasttoken. CMS und VSE erhalten eine eigene Eingabezeile. LOGOFF und das Schließen des Fensters betreffen den Gast. Bei einem laufenden Befehl wird das Abmelden nach dessen Ende verarbeitet. Das Schließen der Operator-Konsole beendet den CP. POWER OFF und SYSTEM RESET entziehen allen Fenstern ihre Sitzungen. Offene Editoränderungen vorher speichern.

Die CP-Instanz, Volumes und CICS-Regionen werden geteilt. Die jeweilige Gastmaschine hält private Tokens, den eigenen Job und den Transaktionsdialog. Der Eingang in CICS unter einer fremden VSE-Kennung benötigt weiterhin deren Anmeldung. Der CP serialisiert kritische Verzeichnis- und Dateizugriffe. Unabhängige Sitzungen garantieren daher keine parallelen physischen Schreibvorgänge.
