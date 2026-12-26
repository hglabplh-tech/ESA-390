# ESA/390 documentation

[Features](FEATURES.md) · [Command reference](COMMANDS.md) · [Regression results](REGRESSION-0.82.4.md)

[0.82.4 command guide](README-0.82.4.md) · SYSPROF, AUTOLOG, TSO, file dates and ADDRESS HOST migration

[Programmable REXX ADDRESS environments](RXENV.md)

[REXX ADDRESS HOST and upload privileges](HOST.md)

[PL/I compiler, built-ins and examples](PLI.md)
[PL/I regression guide](PLI-TESTS.md)

[CP code pages and UTF-8 file storage](CODEPAGE.md)

[Command arguments and REXX returns](ARGUMENTS.md)

[0.80.1 guide](RELEASE-0.80.1.md) · [COBOL jobs](RELEASE-0.77.0.md) · [COBOL CICS](RELEASE-0.78.0.md) · [FORTRAN jobs](RELEASE-0.79.0.md) · [FORTRAN CICS](RELEASE-0.80.0.md)

The full 0.82.4 archive includes the [API index](api/index.html), [Clojure functions](api/functions.html) and [Java classes](api/java/index.html). For source-only patches use the build below.
[COBOL COPY and CALL](COBOL-CALL.md) · [Release 0.76.0](RELEASE-0.76.0.md)

[COBOL numeric storage](COBOL-NUMERIC.md) · [Release 0.75.0](RELEASE-0.75.0.md)

[COBOL data layout](COBOL-DATA.md) · [Release 0.74.0](RELEASE-0.74.0.md)

[COBOL sequential files](COBOL-FILES.md) · [Release 0.73.0](RELEASE-0.73.0.md)

[COBOL-72](COBOL.md) · [Release 0.72.0](RELEASE-0.72.0.md)

[Release 0.71.0](RELEASE-0.71.0.md) · [CMS User Guide](CMS-GUIDE.md)
[0.70.1 build hotfix](RELEASE-0.70.1.md)

[Release 0.70.0](RELEASE-0.70.0.md) · [Cross-guest panel compiler](PANEL-COMPILE.md) · [TCP/IP](TCPIP.md) · [Pipelines](PIPE.md) · [FORTRAN 77](FORTRAN.md)

[Release 0.65.0: PF profiles, TSO named IPC, DIAG, ISPF and DOS VSAM](RELEASE-0.65.0.md) · [PF profiles](PF-PROFILES.md) · [ISPF](ISPF.md) · [DIAG](DIAG.md) · [DOS VSAM](DOS-VSAM.md)

[Release 0.64.0: Full-screen FILELIST and CP user commands](RELEASE-0.64.0.md) · [FILELIST guide](FILELIST.md)

[Release 0.63.0: Named IPC between MVS jobs](RELEASE-0.63.0.md)

[Named IPC between MVS jobs](MVS-NAMED-IPC.md) · [Private MVS IPC](MVS-IPC.md) · [Parallel MVS C threads and guest processes](MVS-PARALLEL.md) · [REXX command result stems](REXX-RETURN.md)

[Release 0.59.0: feature map and upgrade](RELEASE-0.59.0.md)

[C/assembler scalar linkage and runnable examples](C-ASSEMBLER.md)

[EXEC CICS in C, DOS/VSE transactions and MVS jobs](CICS-C.md)

[Panel return data, command capture and MVS C examples](RETURNS.md)

[Guest C library, devices and storage services](C-DEVICES.md)

## Build the API reference

From the project directory, use Leiningen and a full JDK 17 or newer with the jdk.javadoc module.

    lein with-profile +documentation run

The shortcut is `lein documentation`. For an offline rebuild use `lein -o with-profile +documentation run`. The profile replaces the normal application dependencies with the bundled runtime/clojure.jar and uses [the documentation generator](tools/documentation.clj) as its main namespace. It skips application AOT compilation. The application build still uses the normal [project settings](project.clj).

Without Leiningen on macOS or Linux, run the same generator directly.

    java -cp 'runtime/clojure.jar:tools' clojure.main -m documentation

Open `target/documentation/index.html` in a browser. Keep the directory together when copying the output. The reference contains source excerpts and private APIs. Review it before publishing. The output is generated under target and can be rebuilt after `lein clean`.

## What the build checks

The Clojure reader inspects namespace forms, public and private functions, macros and test definitions in src, CICS/src, test, CICS/test, tools and examples. It disables reader evaluation and never loads the guest namespaces. Each function page shows the declaration, arities, docstring, file location and expandable source. A test uses :doc metadata because deftest takes a body directly. Local bindings and anonymous functions appear inside the enclosing source. Dynamically generated functions are outside the static inventory.

JavaDoc reads Java adapters and examples, including private members. The profile uses -private, -Xdoclint:all and -Werror. Missing documentation and JavaDoc warnings fail the build. Follow the API link on JavaDoc pages to return to the Clojure reference.

After changing sources or guides, run these checks from the same directory.

    python3 tools/source_index.py
    python3 tools/check_docs.py
    lein documentation
    python3 tools/check_html.py

The Python checks cover local files and fragment targets. They do not contact external sites. Review English prose, examples and technical claims separately. Keep guest test data and legacy file paths intact.

## Project guides

- [ESA390 0.31.0 · CMS and DOS/VSE](ASSEMBLE.md)
- [Build and launch on macOS and Linux](BUILD.md)
- [C development on CMS, MVS and DOS/VSE](C90.md)
- [CICS 0.34 | Task lifecycle and storage](CICS/COMMANDS.md)
- [CICS starter region · 0.13.0](CICS/README.md)
- [CMS 0.14 · REXX and load modules](CMS-0.14.md)
- [Swing 3270 terminal · Harald Glab-Plhak](CMS-GRID.md)
- [CMS 0.35.0](CMS-TRANSIENT.md)
- [VM/CMS · Register and memory on the supervisor call](CMS.md)
- [ESA390 0.50.0 · Color names](COLORS.md)
- [Command coverage in ESA/390 0.55.0](COMMAND-INDEX.md)
- [ESA/390 0.55.0 guest command lines](COMMAND-LINES.md)
- [ESA/390 0.55.0 command reference](COMMANDS.md)
- [ESA/390 0.13.0 · Control Program](CP.md)
- [DOS/VSE and MVS · Virtual disks and job control](DASD-JCL.md)
- [REXX/VM · DIAG and DIAGRC · 0.37.0](DIAG.md)
- [ESA390 0.30 · EPROP and operator messages](EPROP.md)
- [ESA/390 assembler, macro processor and interpreter](ESA390-HLASM.md)
- [Instruction routes · 0.11.0](EXECUTION.md)
- [ESA/390 0.55.0 · Release and integration guide](EXTENSIONS.md)
- [ESA390 0.32.0 · CMS tape drive 181](HET.md)
- [0.20.0 — CP users and CMS disks](INSTALL.md)
- [ESA390 0.26 · Host-I/O and SYSLOG](IO-SYSLOG.md)
- [ESA390 0.36.0 · Machine authority](MACHINE-RIGHTS.md)
- [ESA390 0.31.0 · Guide to further development](MAINTENANCE.md)
- [MVS guest 0.46.0](MVS/README.md)
- [MVS teaching system · 0.46](MVS/SESSION.md)
- [MVS / TSO guest access · 0.46.0](MVS/TSO.md)
- [Extended 3270 fields · 0.50.0](PANEL-ATTRIBUTES.md)
- [ESA/390 0.18.0 — PANEL and STREAM](PANEL-STREAM.md)
- [CP, CMS, 3270 and HFP · 0.12.0](PANELS.md)
- [CP privileges · ESA390 0.31.0](PRIVILEGES.md)
- [ESA390 0.23.0 | From CP to a CICS panel](QUICKSTART-0.23.md)
- [ESA/390 0.55.0](README.md)
- [REXX syntax review · 0.38.0](REGINA.md)
- [ESA/390 0.51.0](RELEASE-0.51.md)
- [ESA/390 0.18.0 • Standalone launcher, XEDIT and REXX panels](REXX-3270.md)
- [ESA/390 source index](SOURCES.md)
- [ES/9000 local lab · 0.55.0](START.md)
- [Cold boot and portable VM state](STATE.md)
- [SVC reference · z/OS V1R13](SVC.md)
- [ESA/390 0.13.0 · Screen and system services](SYSTEM.md)
- [ESA/390 0.18.0 • Local file transfer](TRANSFER.md)
- [ESA/390 0.11.0 · VSAM and execution guide](VSAM.md)
- [DOS/VSE batch station 0.19](VSE/README.md)
- [ESA390 0.27 · Operator and guest window](WINDOWS.md)
- [XEDIT for ESA/390 0.17.0](XEDIT.md)
- [From source text to object deck](docs/OBJECT-DECK.md)
- [ESA/390 – Directives and Command Directories](history/Direktiven.md)
- [Extension of directives](history/ESA390.md)
- [ESA/390 – Host data, addresses and object decks](history/Host-Erweiterungen.md)
