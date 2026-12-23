# Quelltextverzeichnis · ESA/390

Die Tabellen führen zu den Projektquellen. Die Kurztexte stammen aus den Dateiköpfen. Die einzelnen Clojure-Funktionen sind direkt vor ihren Parametern beschrieben. Historische Fremdquellen und Build-Ausgaben sind ausgenommen.

[Befehle](BEFEHLE.md) · [Wartung](MAINTENANCE.md) · [Datenformate](docs/OBJECT-DECK.md) · [Systemzustand](STATE.md)

## Prüfverfahren

Im Projektverzeichnis zuerst `python3 tools/source_index.py` und dann `python3 tools/check_docs.py` ausführen. Der erste Lauf prüft die Ressourcenpfade und erstellt diese Datei neu. Der zweite kontrolliert lokale Markdown-Ziele, Abstände, Funktionsmetadaten und Docstrings in Clojure sowie die öffentlichen HostIO-Methoden. Diese Strukturprüfung bewertet nicht die fachliche Vollständigkeit jeder Erklärung.

## src

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [src/esa390/Instructions.clj](src/esa390/Instructions.clj) | Befehlskatalog und Mnemonics. |
| [src/esa390/PANEL.mac](src/esa390/PANEL.mac) | Marshal panel arguments for the guest terminal services. |
| [src/esa390/PSW.clj](src/esa390/PSW.clj) | Programmstatuswort und Condition Code. |
| [src/esa390/VSAM.mac](src/esa390/VSAM.mac) | Build parameter lists for the VSAM supervisor call. |
| [src/esa390/address_resolution.clj](src/esa390/address_resolution.clj) | Symbolauflösung und Basisregisterwahl. |
| [src/esa390/assembly.clj](src/esa390/assembly.clj) | Assemblerdurchläufe und Adresszähler. |
| [src/esa390/assets.clj](src/esa390/assets.clj) | Ressourcen aus Projektbaum oder JAR. |
| [src/esa390/attributes3270.clj](src/esa390/attributes3270.clj) | Feldattribute, typisierte SFE-Paare und lokale Palette. |
| [src/esa390/auth.clj](src/esa390/auth.clj) | Passwortprüfung und gespeicherte Prüfwerte. |
| [src/esa390/cc.clj](src/esa390/cc.clj) | Register, Hauptspeicher und Condition Codes. |
| [src/esa390/channel.clj](src/esa390/channel.clj) | Kanalprogramme und Gerätezugriffe. |
| [src/esa390/classic.clj](src/esa390/classic.clj) | CKD-, ECKD- und FBA-Abbilder. |
| [src/esa390/cms/decode.clj](src/esa390/cms/decode.clj) | Decodierung geladener CMS-Module. |
| [src/esa390/cms/disks.clj](src/esa390/cms/disks.clj) | private Minidisks und schreibgeschützte Programmlinks. |
| [src/esa390/cms/grid.clj](src/esa390/cms/grid.clj) | In-place 3270 terminal for CMS. See CMS-GRID.md. |
| [src/esa390/cms/het.clj](src/esa390/cms/het.clj) | Sitzungsgebundenes, schreibgeschütztes Hercules-Bandgerät 181. |
| [src/esa390/cms/interpreter.asm](src/esa390/cms/interpreter.asm) | CMS script engine. R8 instruction number, R9 comparison mask. |
| [src/esa390/cms/module.clj](src/esa390/cms/module.clj) | CMS-Linker und Modulformat. |
| [src/esa390/cms/script.clj](src/esa390/cms/script.clj) | CMS-Sprachwahl und EXEC-2-Laufzeit. |
| [src/esa390/cms.clj](src/esa390/cms.clj) | Dekodierung der CMS-SVC-Parameter. |
| [src/esa390/cmsfs.clj](src/esa390/cmsfs.clj) | CMS-Dateisystem und persistente Plattenbelegung. |
| [src/esa390/conditions.clj](src/esa390/conditions.clj) | bedingte Assemblierung. |
| [src/esa390/console.clj](src/esa390/console.clj) | CP-Textkonsole. |
| [src/esa390/controls.clj](src/esa390/controls.clj) | Steueranweisungen des Assemblers. |
| [src/esa390/cp.clj](src/esa390/cp.clj) | Benutzer, Sitzungen und virtuelle Geräte. |
| [src/esa390/dasd.clj](src/esa390/dasd.clj) | logische Datensätze auf ESADASD-Volumes. |
| [src/esa390/directives.clj](src/esa390/directives.clj) | Konstanten und Speicherdefinitionen. |
| [src/esa390/dispatch.clj](src/esa390/dispatch.clj) | Sprungtabelle der Maschinenbefehle. |
| [src/esa390/display.clj](src/esa390/display.clj) | grafische 3270-Sitzung. |
| [src/esa390/emit.clj](src/esa390/emit.clj) | Ausgabe binärer Objektkarten. |
| [src/esa390/eprop.clj](src/esa390/eprop.clj) | Geschützte REXX-Verarbeitung für Extended Programmable Operator. |
| [src/esa390/es9000.clj](src/esa390/es9000.clj) | Startkonsole und Sitzungswechsel. |
| [src/esa390/execute.clj](src/esa390/execute.clj) | Ausführung von ESA-Maschinenbefehlen. |
| [src/esa390/expressions.clj](src/esa390/expressions.clj) | relative und absolute Assemblerausdrücke. |
| [src/esa390/floating_point.clj](src/esa390/floating_point.clj) | Gleitkommakonstanten und Bitdarstellung. |
| [src/esa390/formats.clj](src/esa390/formats.clj) | Operandenprüfung nach Befehlsformat. |
| [src/esa390/guest.clj](src/esa390/guest.clj) | Gastkonsole mit CP-Anmeldung. |
| [src/esa390/handlers.clj](src/esa390/handlers.clj) | Zuordnung der Maschinenbefehle zu Ausführungsroutinen. |
| [src/esa390/host_io.clj](src/esa390/host_io.clj) | Gemeinsamer Hostkanal für physische Dateioperationen. |
| [src/esa390/interpreter.clj](src/esa390/interpreter.clj) | Befehlszyklus des IR-Interpreters. |
| [src/esa390/ipl.clj](src/esa390/ipl.clj) | Startplatte und Initial Program Load. |
| [src/esa390/jcl.clj](src/esa390/jcl.clj) | Dateizuordnungen und Jobschritte. |
| [src/esa390/lab.clj](src/esa390/lab.clj) | Aufbau der Beispielinstallation. |
| [src/esa390/linkage.clj](src/esa390/linkage.clj) | Symbolverzeichnis, Text- und Relokationskarten. |
| [src/esa390/literal_pools.clj](src/esa390/literal_pools.clj) | Literale und LTORG. |
| [src/esa390/login.clj](src/esa390/login.clj) | Declarative sign-on panels. See CMS-GRID.md. |
| [src/esa390/machine.clj](src/esa390/machine.clj) | externe Ausführung über Maschinenadapter. |
| [src/esa390/macros.clj](src/esa390/macros.clj) | Makroparameter und Textersetzung. |
| [src/esa390/mvs/ispf.clj](src/esa390/mvs/ispf.clj) | TSO line environment, REXX bindings and ISPF panels. |
| [src/esa390/mvs/station.clj](src/esa390/mvs/station.clj) | MVS-Gastinstallation und Lebenszyklus der Adressräume. |
| [src/esa390/mvs/storage.clj](src/esa390/mvs/storage.clj) | Sparse guest virtual addresses and coalescing storage subpool. |
| [src/esa390/mvs/supervisor.clj](src/esa390/mvs/supervisor.clj) | MVS-Gast mit kooperierendem und zeitscheibengesteuertem Taskwechsel. |
| [src/esa390/mvs/tso.clj](src/esa390/mvs/tso.clj) | Lokale MVS-Profile und TSO-Sitzungen. Aufruf unter dem CP-Lock. |
| [src/esa390/object_deck.clj](src/esa390/object_deck.clj) | Maschinenbytes und 80-Byte-Objektkarten. |
| [src/esa390/opcodes.clj](src/esa390/opcodes.clj) | numerische ESA-Operationscodes. |
| [src/esa390/panel_stream.clj](src/esa390/panel_stream.clj) | Panelquelltext und binäre Bildschirmdaten. |
| [src/esa390/parser.clj](src/esa390/parser.clj) | Zerlegung von Assemblerzeilen. |
| [src/esa390/privileged.clj](src/esa390/privileged.clj) | Ausführungsgrenze zwischen Gast und virtuellem Supervisor. |
| [src/esa390/relocations.clj](src/esa390/relocations.clj) | externe Symbole und Adresskorrekturen. |
| [src/esa390/rexx/diag.clj](src/esa390/rexx/diag.clj) | CMS REXX/VM Diagnosefunktionen. Felder und Grenzen siehe DIAG.md. |
| [src/esa390/rexx/expression.clj](src/esa390/rexx/expression.clj) | REXX-Ausdrücke und Konvertierungsfunktionen. |
| [src/esa390/rexx/files.clj](src/esa390/rexx/files.clj) | REXX-Dateizugriffe. |
| [src/esa390/rexx/panel.clj](src/esa390/rexx/panel.clj) | REXX-Paneldialog. |
| [src/esa390/rexx/parse.clj](src/esa390/rexx/parse.clj) | REXX-Schablonen und Variablenzuweisung. |
| [src/esa390/rexx/runtime.clj](src/esa390/rexx/runtime.clj) | REXX-Steuerfluss und ADDRESS. |
| [src/esa390/rights.clj](src/esa390/rights.clj) | Explizite CP-Berechtigungen für Transport, Operation und Zielkonto. |
| [src/esa390/sections.clj](src/esa390/sections.clj) | CSECT- und DSECT-Verarbeitung. |
| [src/esa390/source.clj](src/esa390/source.clj) | OPSYN-Ersetzungen im Quelltext. |
| [src/esa390/spool.clj](src/esa390/spool.clj) | virtuelle Ein- und Ausgabewarteschlangen. |
| [src/esa390/state.clj](src/esa390/state.clj) | Durable VM directory, portable shutdown archive and per-root change counter. |
| [src/esa390/subsystem3270.clj](src/esa390/subsystem3270.clj) | 3270-Bildschirmpuffer, Felder und AID-Tasten. |
| [src/esa390/svc.clj](src/esa390/svc.clj) | SVC-Katalog und austauschbare Supervisor-Routinen. |
| [src/esa390/syslog.clj](src/esa390/syslog.clj) | Geschützter CP-Dienst für Systemereignisse und Reader-Auszüge. |
| [src/esa390/terminal.clj](src/esa390/terminal.clj) | Kompatibilität zum 3270-Subsystem. |
| [src/esa390/transfer.clj](src/esa390/transfer.clj) | Dateitransfer zwischen Hostrechner und CMS. |
| [src/esa390/vsam.clj](src/esa390/vsam.clj) | VSAM-Katalog und Datensatzoperationen. |
| [src/esa390/vse/VSE.mac](src/esa390/vse/VSE.mac) | R4 selects the logical file. See VSE/README.md for the ABI. |
| [src/esa390/vse/batch.clj](src/esa390/vse/batch.clj) | JCL-Jobausführung und Rücklieferung. |
| [src/esa390/vse/station.clj](src/esa390/vse/station.clj) | VSE-Installation und Jobübermittlung. |
| [src/esa390/vse/supervisor.clj](src/esa390/vse/supervisor.clj) | VSE-Dienste und Phasenübersetzung. |
| [src/esa390/vse.clj](src/esa390/vse.clj) | VSE-Gastlaufzeit. |
| [src/esa390/vtoc.clj](src/esa390/vtoc.clj) | Inhaltsverzeichnis der CKD-Platte. |
| [src/esa390/xedit/core.clj](src/esa390/xedit/core.clj) | XEDIT-Zeilenpuffer und Kommandos. |
| [src/esa390/xedit/filelist.clj](src/esa390/xedit/filelist.clj) | XEDIT-Dateiliste und Präfixaktionen. |
| [src/esa390/xedit/host.clj](src/esa390/xedit/host.clj) | CMS-Dateizugriff des Editors. |
| [src/esa390/xedit/panel.clj](src/esa390/xedit/panel.clj) | XEDIT-Bildschirm und Eingabefelder. |

## CICS/src

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [CICS/src/cics/compiler.clj](CICS/src/cics/compiler.clj) | CICS-Übersetzung und Bindung installierter Phasen. |
| [CICS/src/cics/region.clj](CICS/src/cics/region.clj) | CICS-Taskausführung und gemeinsame Ressourcenseiten. |
| [CICS/src/cics/session.clj](CICS/src/cics/session.clj) | CICS-Anmeldung und Folgetransaktionen. |
| [CICS/src/cics/tables.clj](CICS/src/cics/tables.clj) | binäre CICS-Tabellen und Feldpositionen. |
| [CICS/src/cics/translate.clj](CICS/src/cics/translate.clj) | Umsetzung von EXEC CICS in Assembler. |

## java

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [java/esa390/dasd/ClassicDisk.java](java/esa390/dasd/ClassicDisk.java) | /** Uncompressed single-file Hercules 3390 and 512-byte 3370 images. */ |
| [java/esa390/dasd/HostIO.java](java/esa390/dasd/HostIO.java) | JAVA |
| [java/esa390/dasd/Volume.java](java/esa390/dasd/Volume.java) | /** VM-only track image. One contiguous extent per fixed-record file. */ |
| [java/esa390/dasd/Vsam.java](java/esa390/dasd/Vsam.java) | /** Logical access methods on ESADASD, independent of the ISA and guest language. */ |
| [java/esa390/dasd/VsamCli.java](java/esa390/dasd/VsamCli.java) | /** Binary-safe access from programs that can launch Java. Each process owns the volume lock. */ |

## test

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [test/esa390/accounts.clj](test/esa390/accounts.clj) | Regressionstests für accounts. |
| [test/esa390/boot_test.clj](test/esa390/boot_test.clj) | Regressionstests für boot. |
| [test/esa390/cics_install_test.clj](test/esa390/cics_install_test.clj) | Regressionstests für cics install. |
| [test/esa390/core_test.clj](test/esa390/core_test.clj) | Regressionstests für core. |
| [test/esa390/cp_test.clj](test/esa390/cp_test.clj) | Regressionstests für cp. |
| [test/esa390/dasd_test.clj](test/esa390/dasd_test.clj) | Regressionstests für dasd. |
| [test/esa390/desktop_test.clj](test/esa390/desktop_test.clj) | Repeatable headless Swing and stream tests. |
| [test/esa390/eprop_test.clj](test/esa390/eprop_test.clj) | Empfangsschalter, Rundruf, EXEC-Auswahl und getrennte Rechte. |
| [test/esa390/host_io_test.clj](test/esa390/host_io_test.clj) | FIFO, parallele Gastzugriffe und getrennte Reader. |
| [test/esa390/install_test.clj](test/esa390/install_test.clj) | Regressionstests für install. |
| [test/esa390/ispf_test.clj](test/esa390/ispf_test.clj) | MVS guest integration through real services and a simulated keyboard. |
| [test/esa390/list_test.clj](test/esa390/list_test.clj) | Regressionstests für list. |
| [test/esa390/module_test.clj](test/esa390/module_test.clj) | Regressionstests für module. |
| [test/esa390/mvs_test.clj](test/esa390/mvs_test.clj) | Installation, IPL und Taskwechsel über die CP-Schnittstelle. |
| [test/esa390/panel_test.clj](test/esa390/panel_test.clj) | Regressionstests für panel. |
| [test/esa390/rexx_test.clj](test/esa390/rexx_test.clj) | Regressionstests für rexx. |
| [test/esa390/rights_test.clj](test/esa390/rights_test.clj) | Rechteprüfung über CP, Operatornachrichten und Neustart. |
| [test/esa390/state_test.clj](test/esa390/state_test.clj) | Cold boot and portable state regression. |
| [test/esa390/stream_test.clj](test/esa390/stream_test.clj) | Regressionstests für stream. |
| [test/esa390/system_test.clj](test/esa390/system_test.clj) | Regressionstests für system. |
| [test/esa390/transfer_test.clj](test/esa390/transfer_test.clj) | Regressionstests für transfer. |
| [test/esa390/tso_test.clj](test/esa390/tso_test.clj) | 3270-Anmeldung, Rechte und persistente Profile. |
| [test/esa390/vse_test.clj](test/esa390/vse_test.clj) | Regressionstests für vse. |
| [test/esa390/windows_test.clj](test/esa390/windows_test.clj) | Gleichzeitige Benutzer mit gemeinsamem CP und unabhängigen Swing-Modellen. |
| [test/esa390/xedit_test.clj](test/esa390/xedit_test.clj) | Regressionstests für xedit. |

## CICS/test

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [CICS/test/cics/region_test.clj](CICS/test/cics/region_test.clj) | Regressionstests für region. |

## tools

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [tools/check-hercules.sh](tools/check-hercules.sh) | SH |
| [tools/check_docs.py](tools/check_docs.py) | PY |
| [tools/screens.clj](tools/screens.clj) | CLJ |
| [tools/source_index.py](tools/source_index.py) | PY |

## CICS/kernel

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [CICS/kernel/resources.asm](CICS/kernel/resources.asm) | File control and queues. See CICS/COMMANDS.md for service IDs. |
| [CICS/kernel/start.asm](CICS/kernel/start.asm) | Authenticate before allocating a task. See CICS/COMMANDS.md. |
| [CICS/kernel/sync.asm](CICS/kernel/sync.asm) | Shared ownership, commit and rollback. See CICS/COMMANDS.md. |

## CMS

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [CMS/BUILD.EXEC](CMS/BUILD.EXEC) | /* Batch editor example */ |
| [CMS/CLIENT.EXEC](CMS/CLIENT.EXEC) | /* REXX - Load CLIENT STREAM and expose modified fields through the FIELD stem. */ |
| [CMS/CLIENT.PANEL](CMS/CLIENT.PANEL) | PANEL |
| [CMS/COLORS.EXEC](CMS/COLORS.EXEC) | /* REXX - show a compiled panel and keep the hidden field private. */ |
| [CMS/COLORS.PANEL](CMS/COLORS.PANEL) | PANEL |
| [CMS/COUNT.REXX](CMS/COUNT.REXX) | /* REXX - Sum the integers from one to the argument. */ |
| [CMS/DIAGDEMO.EXEC](CMS/DIAGDEMO.EXEC) | /* REXX - console request, response prefix and storage size */ |
| [CMS/FILELIST.EXEC](CMS/FILELIST.EXEC) | /* FILE LIST A — open a transient XEDIT directory */ |
| [CMS/FLACT.XEDIT](CMS/FLACT.XEDIT) | /* Invoked for the prefix of a selected file */ |
| [CMS/FLINIT.XEDIT](CMS/FLINIT.XEDIT) | /* Directory profile */ |
| [CMS/HELLO.EXEC](CMS/HELLO.EXEC) | /* REXX - Write a greeting from the CMS command environment. */ |
| [CMS/HETUNZIP.EXEC](CMS/HETUNZIP.EXEC) | /* REXX - concatenate records per tape file and preserve binary bytes. */ |
| [CMS/NOTE.EXEC](CMS/NOTE.EXEC) | /* REXX - compose an offline note, ENTER sends, PF3 cancels. */ |
| [CMS/OFFUSER.EXEC](CMS/OFFUSER.EXEC) | /* REXX - EPROP example. CP checks the target before forwarding. */ |
| [CMS/ONLINE.EXEC](CMS/ONLINE.EXEC) | /* REXX - EPROP example. Return the logged-on user IDs. */ |
| [CMS/PROFILE.EXEC](CMS/PROFILE.EXEC) | /* REXX - system fallback. Put PROFILE EXEC on your own A disk to override. */ |
| [CMS/PROFILE.XEDIT](CMS/PROFILE.XEDIT) | /* Local editor profile */ |
| [CMS/RECORDS.EXEC](CMS/RECORDS.EXEC) | /* REXX - Round-trip record stems through EXECIO on disk A. */ |
| [CMS/RXPANEL.EXEC](CMS/RXPANEL.EXEC) | /* REXX interactive 3278-2 example */ |
| [CMS/STAMP.XEDIT](CMS/STAMP.XEDIT) | /* Prefix the current record with its line number */ |
| [CMS/TEMPLATE.EXEC](CMS/TEMPLATE.EXEC) | /* REXX - Exercise positional and delimited PARSE templates. */ |
| [CMS/TOTAL.EXEC](CMS/TOTAL.EXEC) | EXEC 2 - add three arguments and branch on the sign. |
| [CMS/VMLOGIN.PANEL](CMS/VMLOGIN.PANEL) | PANEL |
| [CMS/XEDIT.EXEC](CMS/XEDIT.EXEC) | /* Shared CMS editor entry point */ |

## MVS

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [MVS/HELLO.PANEL](MVS/HELLO.PANEL) | PANEL |
| [MVS/ISPF.PANEL](MVS/ISPF.PANEL) | PANEL |
| [MVS/MULTI.ASSEMBLE](MVS/MULTI.ASSEMBLE) | Two TCBs share the same ECB. See MVS/README.md for the guest ABI. |
| [MVS/MVSBOOT.asm](MVS/MVSBOOT.asm) | ASM |
| [MVS/MVSDEMO.JCL](MVS/MVSDEMO.JCL) | JCL |
| [MVS/SHARED.ASSEMBLE](MVS/SHARED.ASSEMBLE) | ASSEMBLE |
| [MVS/TASK.mac](MVS/TASK.mac) | Educational MVS macros with register ABI documented in MVS/SESSION.md |
| [MVS/samples/HELLO.EXEC](MVS/samples/HELLO.EXEC) | /* REXX */ |

## VSE

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [VSE/CICBUILD.JCL](VSE/CICBUILD.JCL) | JCL |
| [VSE/CICPAN.ASSEMBLE](VSE/CICPAN.ASSEMBLE) | Example panel flow. See CICS/COMMANDS.md for task handoff. |
| [VSE/COMPILE.JCL](VSE/COMPILE.JCL) | JCL |
| [VSE/COPYJOB.JCL](VSE/COPYJOB.JCL) | JCL |
| [VSE/FETCH.JCL](VSE/FETCH.JCL) | JCL |
| [VSE/HELLOV.ASSEMBLE](VSE/HELLOV.ASSEMBLE) | Print one line through the VSE supervisor and end the job. |
| [VSE/RUNV.JCL](VSE/RUNV.JCL) | JCL |
| [VSE/VCLIENT.ASSEMBLE](VSE/VCLIENT.ASSEMBLE) | Insert a customer row using the VSAM service. |
| [VSE/VCOPY.ASSEMBLE](VSE/VCOPY.ASSEMBLE) | Copy 80-byte records until GET reports end of input. |
| [VSE/VSJOB.JCL](VSE/VSJOB.JCL) | JCL |

## examples

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [examples/VsamRead.java](examples/VsamRead.java) | JAVA |
| [examples/add.asm](examples/add.asm) | Add the two fullwords addressed through R12 and store the result. |
| [examples/answer.asm](examples/answer.asm) | Return a sample result to the module caller. |
| [examples/bind.jcl](examples/bind.jcl) | JCL |
| [examples/cc.asm](examples/cc.asm) | Test the condition code set by comparing R2 with R3. |
| [examples/check_deck.py](examples/check_deck.py) | PY |
| [examples/client.asm](examples/client.asm) | Load a named STREAM from CMS before displaying its fields. |
| [examples/cms.clj](examples/cms.clj) | Beispiel für Dekodierung der CMS-SVC-Parameter. |
| [examples/cms_lab.clj](examples/cms_lab.clj) | Beispiel für cms lab. |
| [examples/console_preview.clj](examples/console_preview.clj) | Beispiel für console preview. |
| [examples/cp.clj](examples/cp.clj) | Beispiel für Benutzer, Sitzungen und virtuelle Geräte. |
| [examples/fields.asm](examples/fields.asm) | Map record fields without allocating bytes in the program. |
| [examples/float_macro.asm](examples/float_macro.asm) | Expand the floating-point example before encoding. |
| [examples/fortran.asm](examples/fortran.asm) | DOUBLE PRECISION DOT PRODUCT, THREE COMPONENTS |
| [examples/host.asm](examples/host.asm) | Exercise the interface between guest code and host services. |
| [examples/interpreter.clj](examples/interpreter.clj) | Beispiel für Befehlszyklus des IR-Interpreters. |
| [examples/multi.asm](examples/multi.asm) | Multiple sections for the deck test. See docs/OBJECT-DECK.md. |
| [examples/mvs.jcl](examples/mvs.jcl) | JCL |
| [examples/operator.asm](examples/operator.asm) | Issue a request from a guest to the operator. |
| [examples/order.asm](examples/order.asm) | Use VSAM services to access order records. |
| [examples/panel.asm](examples/panel.asm) | Demonstrate the panel macros and terminal I/O. |
| [examples/preview.clj](examples/preview.clj) | Beispiel für preview. |
| [examples/record.asm](examples/record.asm) | Access the sample data one record at a time. |
| [examples/record.jcl](examples/record.jcl) | JCL |
| [examples/services.clj](examples/services.clj) | Beispiel für services. |
| [examples/step.clj](examples/step.clj) | Beispiel für step. |
| [examples/svc.clj](examples/svc.clj) | Beispiel für SVC-Katalog und austauschbare Supervisor-Routinen. |
| [examples/terminal.clj](examples/terminal.clj) | Beispiel für Kompatibilität zum 3270-Subsystem. |
| [examples/volumes.clj](examples/volumes.clj) | Beispiel für volumes. |
| [examples/vsam.asm](examples/vsam.asm) | Use the VSAM macros to address the sample cluster. |
| [examples/vsam.clj](examples/vsam.clj) | Beispiel für VSAM-Katalog und Datensatzoperationen. |
| [examples/vsam.jcl](examples/vsam.jcl) | JCL |
| [examples/vsam.py](examples/vsam.py) | PY |
| [examples/vse.jcl](examples/vse.jcl) | JCL |
| [examples/vtoc.clj](examples/vtoc.clj) | Beispiel für Inhaltsverzeichnis der CKD-Platte. |

## native

| Quelle | Kurzbeschreibung oder Typ |
|---|---|
| [native/ipl.asm](native/ipl.asm) | Load the initial execution state from the startup volume. |
| [native/vm370.py](native/vm370.py) | PY |

