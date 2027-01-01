[LAN client and optional MariaDB startup](LAN-START.md)

[Administration, reset and delegation](ADMIN-GUIDE.md) · [SET and QUERY ZONE and CODEPAGE](ZONE.md) · [World zones](TIME-ZONES.md)

# ESA/390 0.84.5

[Direct MariaDB administration from CMS](guestdb-direct/README.md)

[Mac database setup](MAC-MARIADB.md) · [License](LICENSE) · [Code of conduct](CODE_OF_CONDUCT.md) · [Copyright © 2026, 2027 Harald Glab-Plhak and ESA/390 contributors](COPYRIGHT)

[Install](README-0.84.5.md) · [RACF administration](labs/845/RACF.md) · [MariaDB from CMS](labs/845/mariadb/README.md) · [Release notes](RELEASE-0.84.5.md)

# ESA/390 0.84.4

[Install](README-0.84.4.md) · [CICS LINK, XCTL, START, CECI and CEDF](labs/844/README.md) · [ADMIN and CICSREG](labs/844/admin/README.md) · [XEDIT commands and limits](RELEASE-0.84.4.md)

# ESA/390 0.84.3

[Install 0.84.3](README-0.84.3.md) · [BLIP and CICS full-screen transaction entry](labs/843/README.md) · [Persistent load format and limits](RELEASE-0.84.3.md)

- From an authorized CMS terminal, use `CP DIAL MVSG` or `CP DIAL VSE` for full-screen CICS on an online guest. PF3 returns to CMS. See [the DIAL lab](labs/843/README.md#enter-cics-from-an-existing-cms-session).
- Publish supported CICS jobs with CICSLIB, register programs and transaction IDs with CEDA, then enter FULL and type BLIP.
- NEXT and FAST demonstrate deferred and immediate RETURN TRANSID.

[Install 0.84.2](README-0.84.2.md) · [Release notes](RELEASE-0.84.2.md) · [MVS and VSE job examples](labs/842/README.md)

- Separate DSNHPC or ARIPRPx SQL preparation, CICS translation, compilation, link-edit and execution in four languages.
- CMS private VSAM scratch storage via `CP DEFINE T3390 AS 291 CYL 4` and `CP QUERY TDISK`. **CP DETACH 291 or LOGOFF destroys the scratch disk.**

[VSAM and SQL lab for CMS, DOS/VSE and MVS](labs/841/README.md)

[Install 0.84.1](README-0.84.1.md) · [CICS file capacity and multi-file VSAMIO](RELEASE-0.84.1.md) · [Keyed guest calls](RELEASE-0.84.0.md)

[Access lab for this maintenance build](ACCESS-LAB.md) covers VSE REXXC and RXRUN, VSAMIO, alternate keys, CMS FILEDEF VSAM and transaction examples on CMS, MVS and DOS/VSE.

[VSE REXX, CMS VSAM and SQL examples](VSE-REXX.md)

[MariaDB setup, host SQL console and guest examples](MARIADB.md)

[Install 0.83.8](README-0.83.8.md) · [Release notes](RELEASE-0.83.8.md) · [All versions](RELEASES.md) · [Manage Scheme accounts](SCHEME48-TRUST.md)

[Guest C libraries and ALGOL](UNIX-ALGOL-838.md) | [C90 file ports](guest/io/README.md) | [Scheme 48 headers](guest/s48unix/README.md) | [Verification log](verification/ESA838.txt)

[0.83.8 login panel gallery and installation](LOGIN-838.md)

[Automatic Scheme 48 sessions and shared C/P installation](SCHEME48-AUTO.md)


[Build, extend and restart Scheme 48](SCHEME48-DEVELOPMENT.md)

[ANSI C90 compiler handbook](C90-HANDBOOK.md) · [0.83.8 regression results](verification/ESA838.txt)

[Start here — install the emulator and build Scheme 48](INSTALL-837.md)

[0.83.7 installation](README-0.83.7.md) · [0.83.6 changes](README-0.83.6.md) · [C90 and assembler](C90-837.md) · [Scheme 48](SCHEME48-837.md)

[0.83.5 installation](README-0.83.5.md) · [0.83.4 changes](README-0.83.4.md) · [C90 compiler](C90-835.md) · [Scheme 48 tests](SCHEME48-835.md)

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

[0.83.2 installation](README-0.83.2.md) · [ALGOL runtime](ALGOL-832.md) · [HTTP and QUIC](HTTP.md)


[Rebuild ALGOL F under CMS](CMS-BUILD.md)

[Guest system programming](GUEST-830.md) · [CMS and MVS ALGOL](ALGOL-830.md) · [Install 0.83.1](README-0.83.1.md)

[OS macros and the ALGOL F compiler](OS-829.md) · [Conditional assembly](MACRO-828.md)

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

[Release history](RELEASES.md) · [Batch and GUI](CLI.md) · [Regression](verification/ESA832.txt)

[Private HOST transfers](HOST-GRANTS.md) covers GRANT and REVOKE for UPLOAD, DOWNLOAD, DIR and EXISTS, including BULKXFR examples.

[HOST administration](HOST-ADMIN.md) covers live CP and offline directory settings, defaults and scoped grants.

[Offline disk backup, verification and restore](DISK-BACKUP.md)
[REXXC for CMS and MVS TSO](REXXC.md) embeds EXEC source in assembler data.
[Mac recovery and keyboard verification](MAC-RECOVERY.md) · [Keyboard mapping](CMS-GRID.md)
**0.82.4 correction** — [FILELIST keys and deletion confirmation](FILELIST.md) · [Local first login and password confirmation](INSTALL.md)

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples. See the [regression report](REGRESSION-SVC202.md).

[Cumulative HOST and panel installation](INSTALL-USELISTS.md)

![3278-2 login with the four-colour VM logo and UserID and Password fields](CMS/panels/VMLOGIN.png)

The 80 × 24 preview comes from the bundled [VMLOGIN panel](CMS/panels/VMLOGIN.PANEL). The cursor starts at row 19, column 15. An identical copy is available as [VMRETRO](CMS/panels/VMRETRO.PANEL) with its [preview](CMS/panels/VMRETRO.png). A saved local login panel can override this default.

[Language lab](LANGUAGE-LAB.md) · [Features](FEATURES.md) · [Command reference](COMMANDS.md) · [Regression results](REGRESSION-0.82.4.md)

[0.82.4 command guide](README-0.82.4.md) · SYSPROF, AUTOLOG, TSO, file dates and ADDRESS HOST migration

[System scheduling and IPL](SERVICES.md)

[Programmable REXX ADDRESS environments](RXENV.md)

[REXX ADDRESS HOST and upload privileges](HOST.md)

[PL/I compiler, built-ins and examples](PLI.md)
[PL/I regression guide](PLI-TESTS.md)

[Offline administration and configuration migration](MIGRATION.md)

[VM format version and offline migration](VM-VERSION.md)

[Fixed-column source, CMS linkage and CDABS](CARDS.md)

[CP code pages and UTF-8 file storage](CODEPAGE.md)

[Teaching labs](LESSONS.md)

Code page update based on the 0.81.2 Teaching Edition. Start with LESSONS.md.

[C90 arguments and REXX return values](ARGUMENTS.md)

[EXECIO record I/O and spool examples](EXECIO.md)
[C90 guest command interface](C-COMMANDS.md)


[REXX built-in functions](REXX-BUILTINS.md)

[REXX blocks, loops and recursive procedures](REXX-CONTROL.md)

[CP DISCONNECT and reconnection](DISCONNECT.md)

[Local 3270 logon recovery](SCREEN-0.80.4.md)

[Portable Java build, application icon and startup](BUILD.md) · [Previous AOT hotfix](HOTFIX-0.80.2.md)

[Release and verification guide](RELEASE-0.80.1.md) · [Documentation](DOCUMENTATION.md) · [Packaged API](api/index.html)

[FORTRAN transactions](RELEASE-0.80.0.md)

[FORTRAN batch](RELEASE-0.79.0.md)

[COBOL CICS](RELEASE-0.78.0.md)

[COBOL batch](RELEASE-0.77.0.md)

[Release 0.76.0](RELEASE-0.76.0.md) · [COBOL COPY and subprogram linkage](COBOL-CALL.md)

[Release 0.75.0](RELEASE-0.75.0.md) · [COBOL numeric storage and editing](COBOL-NUMERIC.md)

[Release 0.74.0](RELEASE-0.74.0.md) · [COBOL data layout](COBOL-DATA.md)

[Release 0.73.0 — COBOL-72 sequential file I/O](RELEASE-0.73.0.md) · [COBOL files](COBOL-FILES.md)

[Release 0.72.0 — COBOL-72 phase 1](RELEASE-0.72.0.md) · [COBOL guide](COBOL.md)

[Release 0.71.0 — IBM-oriented TCP/IP and CMS Pipelines](RELEASE-0.71.0.md)

[Release 0.70.1 — Java build hotfix](RELEASE-0.70.1.md)

[Release 0.70.0 — Panel compiler for CMS, VSE/CICS and MVS](RELEASE-0.70.0.md)

[Release 0.69.0 — TCP/IP](RELEASE-0.69.0.md) · [TCP/IP devices](TCPIP.md)

[Release 0.68.0 — CMS Pipelines](RELEASE-0.68.0.md) · [PIPE reference](PIPE.md)

[Release 0.67.0 — FORTRAN ENTRY, record I/O and FORMAT](RELEASE-0.67.0.md)

[CMS FORTRAN 77 commands and examples](FORTRAN.md)

[XEDIT insert mode and Alt+P](XEDIT.md) · [Named panel results, hidden fields and global logon](PANELS.md)

[Release 0.65.0: PF profiles, TSO named IPC, DIAG, ISPF and DOS VSAM](RELEASE-0.65.0.md) · [PF profiles](PF-PROFILES.md) · [ISPF](ISPF.md) · [DIAG](DIAG.md) · [DOS VSAM](DOS-VSAM.md)

[Release 0.64.0: Full-screen FILELIST and CP user commands](RELEASE-0.64.0.md) · [FILELIST guide](FILELIST.md)

[Release 0.63.0: Named IPC between MVS jobs](RELEASE-0.63.0.md)

[Named IPC between MVS jobs](MVS-NAMED-IPC.md) · [Private MVS IPC](MVS-IPC.md) · [Parallel MVS C threads and guest processes](MVS-PARALLEL.md) · [REXX command result stems](REXX-RETURN.md)

[Release 0.59.0: feature map and upgrade](RELEASE-0.59.0.md)

[C/assembler scalar linkage and runnable examples](C-ASSEMBLER.md)

[Maintenance fix: 3270 foreground switching, XEDIT INS/OVR and CP PASSWORD](FIX-0.58.0.md)

[EXEC CICS in C, DOS/VSE transactions and MVS jobs](CICS-C.md)

[Panel return data, command capture and MVS C examples](RETURNS.md)

[Guest C library, devices and storage services](C-DEVICES.md)

Generate the [Clojure API and JavaDoc](DOCUMENTATION.md) with `lein with-profile +documentation run`. Open `target/documentation/index.html`.

[CMS, CP and MVS command lines](COMMAND-LINES.md) · [Command index](COMMAND-INDEX.md)

[Editor, session ports and portable images](RELEASE-0.51.md)

[C compiler for CMS, MVS and VSE](C90.md)

[Release guide and patch instructions](EXTENSIONS.md) · [Terminal and printer](EXTENSIONS.md#controller)
[Command reference](COMMANDS.md) · [Source index](SOURCES.md)

[VM state directory and restore](STATE.md)

[ISPF and MVS services](MVS/SESSION.md)

[Swing terminal, sign-on, commands and full-screen editing](CMS-GRID.md)

[Build and launch](BUILD.md) · [MVS installation, IPL, jobs and SVCs](MVS/README.md)
[MVS user administration and TSO logon](MVS/TSO.md)


[Palette](COLORS.md) · [Interactive color selector](COLORS.html) ·
[3270 attributes](PANEL-ATTRIBUTES.md) ·
[Regina syntax review](REGINA.md) ·
[REXX DIAG](DIAG.md) ·
[Machine authority](MACHINE-RIGHTS.md) ·
[EXECLOAD and NOTE](CMS-TRANSIENT.md) · [CICS conditions](CICS/COMMANDS.md) ·
[HET tape drive 181](HET.md) ·
[CMS ASSEMBLE, LOAD, GENMOD and VSE LNKEDT](ASSEMBLE.md)
[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


[Operator and windows](WINDOWS.md) · [I/O and SYSLOG](IO-SYSLOG.md) · [CP privileges](PRIVILEGES.md)

See [maintenance guide](MAINTENANCE.md) and [CICS commands](CICS/COMMANDS.md). Recompile existing CICS phases.
Start with [the 0.23.0 installation and CICS walkthrough](QUICKSTART-0.23.md).
Read [TRANSFER.md](TRANSFER.md) for UPLOAD and DOWNLOAD between your Mac and CMS.
Read [PANEL and STREAM](PANEL-STREAM.md) for the panel compiler, decoder and examples.
See [Launcher and REXX panels](REXX-3270.md) for java -jar startup and A-disk macros.
See [XEDIT.md](XEDIT.md) for the full-screen editor, prefix commands and REXX macros.
Start with [CMS-0.14.md](CMS-0.14.md) for a fresh lab, PROFILE EXEC, REXX, LOAD, GENMOD and START.
Start with [START.md](START.md) for the processor console, CMS languages and assembler CICS.
See [PANELS.md](PANELS.md) for the operator accounts, assembler terminal and HFP examples.

Start with [VSAM.md](VSAM.md) for IDCAMS, assembler macros, Java and Clojure record access and native execution. [EXECUTION.md](EXECUTION.md) lists all 503 handler routes.

See [SYSTEM.md](SYSTEM.md) for the 3270 terminal, password login, parallel execution, disk and spool services, and the independently tested VM/370 IPL using Hercules.
Start the local Control Program with `clojure -M -m esa390.console cp-home` after compiling Java. See [CP.md](CP.md) for user management, virtual devices, messaging and format limits. Run `clojure -M examples/cp.clj` for an isolated example.
 
Start with [DASD-JCL.md](DASD-JCL.md) for the Java disk, MVS and DOS/VSE job examples. JDK 17+ is required. Leiningen compiles Java automatically. For Clojure CLI, run `sh build-java.sh` first.
See [ESA390-HLASM.md](ESA390-HLASM.md) for the English reference, test instructions, limitations and complete project catalog. Earlier notes in history describe previous releases.

## Historical test collection

Open the corpus guide (`historical/README.md`, Complete ZIP only) for source paths, archive provenance and limitations. The historical data is outside the Clojure classpath. Run `lein test` from this directory. To verify the bundle before editing, run `shasum -a 256 -c SHA256SUMS`.

## Supervisor calls

See [SVC.md](SVC.md) for all 256 codes and [examples/svc.clj](examples/svc.clj) for a local handler. The selected profile is IBM z/OS V1R13, independent of the instruction-set profile.

## VM/CMS reference

Read [CMS.md](CMS.md) for the register contract and [examples/cms.clj](examples/cms.clj) for an executable decoding example. CMS is selected per CPU. The default remains the MVS-family profile.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

[Guest C library additions and runtime-only ALGOL F build](UNIX-ALGOL-838.md)
