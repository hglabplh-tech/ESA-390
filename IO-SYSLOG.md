# ESA390 0.26 · Host-I/O und SYSLOG

Der virtuelle Operator startet mit CP den Dienst SYSLOG. Dieses Konto hat keine interaktive Anmeldung und keine CMS-Platten. Bei einem vorhandenen gleichnamigen Benutzer bricht der Start ab, um dessen Daten zu bewahren. In diesem Fall vor dem Upgrade das Konto im alten System sichern und auf eine andere Kennung migrieren. Verzeichnisse nur bei geschlossenem CP kopieren.

    QUERY IO
    SMSG SYSLOG LOG 100
    QUERY RDR
    READ RDR L
    CP SMSG SYSLOG ERRORS 20
    READ RDR L

LOG liefert die neuesten Einträge in Zeitfolge. ERRORS schränkt die Auswahl auf Fehler ein. MINE zeigt eigene Einträge, auch für Administratoren. ALL erfordert MAIN oder die Rolle OPERATOR. GET vor dem Auswahlwort ist optional. Die Obergrenze beträgt 1000 Einträge je Abfrage, Standard 100. READ RDR L verbraucht die älteste freie Reader-Datei der Klasse L. Die Rückgabe ist ein Schnappschuss. Der Dienst liest niemals einen vom Absender vorgegebenen Pfad.

SYSLOG.LOG liegt neben cp.edn. Ab 1 MiB wird beim nächsten Eintrag die Datei als SYSLOG.1.LOG gesichert und die vorherige Generation ersetzt. Die beiden Generationen überstehen einen Neustart. UTC, Schweregrad, Benutzerkennung und Ereigniscode bleiben erhalten. Befehlsargumente, Fehlertexte, Dateiinhalte und Kennwörter werden nicht übernommen. Protokolliert werden CP-Start und -Ende, Anmeldung, Abmeldung, FORCE, ausgewählte Änderungen, Aufträge mit RC und Fehler der Kommando- und Gastverarbeitung. Der Dienst ist kein lückenloses Audit. Scheitert das Protokollieren selbst, erscheint eine Meldung auf stderr.

## Physischer Pfad

CMS-Dateisystem und SVC 250/251 erreichen ClassicDisk für FBA, CKD und ECKD. VSE-SVC 0, 240 und 241 sowie VSAM 247 und CICS-Publikation nutzen die Plattenadapter. Volume und ClassicDisk öffnen die eigentlichen Java-Kanäle über [HostIO.java](java/esa390/dasd/HostIO.java). CP-Verzeichnis, Reader, Transfers und Objektkarten nutzen denselben Kanal über [host_io.clj](src/esa390/host_io.clj). Das Terminal hat seinen eigenen Ereignispfad.

Ab 0.29 erhält jede Anforderung einen eigenen kurzlebigen Thread ESA390-IO-<Nummer>. Java 21 und neuer verwenden virtuelle Threads, Java 17 bis 20 jeweils einen Daemon-Plattformthread. QUERY IO zeigt mit :virtual die tatsächlich gewählte Betriebsart. Der Host begrenzt die Zahl offener externer Aufträge auf 512.

Jeder geöffnete Gerätekanal besitzt eine eigene FIFO. Eine zweite Operation am selben Kanal beginnt erst nach Abschluss der vorherigen, auch bei Fehler oder Abbruch. Verschiedene Geräte können unabhängig arbeiten. Allgemeine Dateidienste einschließlich CP-Metadaten und SYSLOG verwenden eine gemeinsame FIFO. Die logischen CP- und Dateisperren bleiben erhalten.

submit! liefert ein Future. call! wartet auf den Abschluss und reicht die Ausnahme weiter. Der aufrufende Gast behält seinen Puffer bis zur Fertigmeldung. Unterbrechungen schließen keinen fremden Kanal. Geschachtelte physische Aufträge verwenden einen eigenen Thread im laufenden Auftrag und warten nicht erneut auf dessen FIFO. Ein solcher Auftrag darf keine CP-, Geräte- oder Swing-Sperre anfordern. Bei geschachtelten Aufträgen immer auf die Fertigmeldung warten. Logische Transaktionen, SYNCPOINT und die Registerkonventionen bleiben beim Aufrufer.

QUERY IO zeigt abgeschlossene und fehlgeschlagene Anforderungen sowie mit :queued die Anzahl offener externer Aufträge einschließlich laufender Operationen für diese JVM. Der Controller betrifft die emulierten Dateioperationen. Plattforminterne Zugriffe wie Klassenladen, Dateiauswahl, Pfadprüfungen und externe Hercules-Prozesse bleiben außerhalb.
