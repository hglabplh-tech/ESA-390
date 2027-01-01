# ESA/390 0.84.5

[Install](README-0.84.5.md) · [RACF administration](labs/845/RACF.md) · [MariaDB from CMS](labs/845/mariadb/README.md) · [Release notes](RELEASE-0.84.5.md)

# ESA/390 0.84.4

[Install](README-0.84.4.md) · [CICS LINK, XCTL, START, CECI and CEDF](labs/844/README.md) · [ADMIN and CICSREG](labs/844/admin/README.md) · [XEDIT commands and limits](RELEASE-0.84.4.md)

# ESA/390 0.84.3 features

[Install 0.84.3](README-0.84.3.md) · [BLIP and CICS full-screen transaction entry](labs/843/README.md) · [Persistent load format and limits](RELEASE-0.84.3.md)

- From an authorized CMS terminal, use `CP DIAL MVSG` or `CP DIAL VSE` for full-screen CICS on an online guest. PF3 returns to CMS. See [the DIAL lab](labs/843/README.md#enter-cics-from-an-existing-cms-session).
- Publish supported CICS jobs with CICSLIB, register programs and transaction IDs with CEDA, then enter FULL and type BLIP.
- NEXT and FAST demonstrate deferred and immediate RETURN TRANSID.

[Install 0.84.2](README-0.84.2.md) · [Release notes](RELEASE-0.84.2.md) · [MVS and VSE job examples](labs/842/README.md)

- Separate DSNHPC or ARIPRPx SQL preparation, CICS translation, compilation, link-edit and execution in four languages.
- CMS private VSAM scratch storage via `CP DEFINE T3390 AS 291 CYL 4` and `CP QUERY TDISK`. **CP DETACH 291 or LOGOFF destroys the scratch disk.**

[Install 0.84.1](README-0.84.1.md) · [CICS file capacity and multi-file VSAMIO](RELEASE-0.84.1.md) · [Keyed guest calls](RELEASE-0.84.0.md)

[Access lab for this maintenance build](ACCESS-LAB.md) covers VSE REXXC and RXRUN, VSAMIO, alternate keys, CMS FILEDEF VSAM and transaction examples on CMS, MVS and DOS/VSE.

## 0.83.8 cumulative additions

* [Host clocks and VMLOGIN](LOGIN-838.md)
* [ALGOL runtime rebuild and C90 libraries](UNIX-ALGOL-838.md)
* [CMS, MVS and DOS/VSE file ports](guest/io/README.md)
* [Scheme 48 host trust](SCHEME48-TRUST.md) and [C compatibility headers](guest/s48unix/README.md)

[0.83.7 installation](README-0.83.7.md) · [0.83.6 changes](README-0.83.6.md) · [C90 and assembler](C90-837.md) · [Scheme 48](SCHEME48-837.md)

- CMS header aliases and translation-unit definitions
- Variadic calls, structured initialization and nonlocal returns
- Private tag namespaces, link maps, forward data addresses and explicit assembler bindings
- Upstream Scheme 48 deck, checksums and CMS build procedure

[0.83.5 installation](README-0.83.5.md) · [0.83.4 changes](README-0.83.4.md) · [C90 compiler](C90-835.md) · [Scheme 48 tests](SCHEME48-835.md)

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

- Editable prefixes of 1–75 characters. Column operands, typed arguments and guarded CMS examples.

[0.83.2 installation](README-0.83.2.md) · [ALGOL runtime](ALGOL-832.md) · [HTTP and QUIC](HTTP.md)

- Build the historical ALGOL F runtime from 36 guest assembler units.
- Run scalar math, recursive procedures and integer or real card I/O.
- Exchange QUIC text or hex data on an application-selected ALPN protocol.
- Share an outbound HTTP/1.1, HTTP/2 and HTTP/3 text client across six languages and PIPE.

[0.83.1 installation](README-0.83.1.md) · [Rebuild ALGOL F under CMS](CMS-BUILD.md)

- Rebuild ALGOL F from fixed cards on MAIN C or privately from P using BUILD EXEC.
- Bind phase groups from BIND files and protect generated files with NEW.
- Boot guest assembler and integer C90 code from a private FBA disk.
- Define SVC handlers, including nested calls and a guest replacement for SVC 202.
- Read 3270 AIDs and reader records, write the screen, punch and printer.
- Compile arithmetic ALGOL F examples with the historical compiler under CMS or MVS.

[Guest system programming](GUEST-830.md) · [CMS and MVS ALGOL](ALGOL-830.md) · [Install 0.83.0](README-0.83.0.md)

[OS macros and the ALGOL F compiler](OS-829.md) · [Conditional assembly](MACRO-828.md)

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

[Private HOST transfers](HOST-GRANTS.md) covers GRANT and REVOKE for UPLOAD, DOWNLOAD, DIR and EXISTS, including BULKXFR examples.

[HOST administration](HOST-ADMIN.md) covers live CP and offline directory settings, defaults and scoped grants.

**0.82.4 correction** — [FILELIST keys and deletion confirmation](FILELIST.md) · [Local first login and password confirmation](INSTALL.md)

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples.

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

[ADDRESS HOST named directories](HOST.md#named-directories-in-address-host) — USE UPLOAD alias and USE DOWNLOAD alias select authorized paths for one EXEC.

[REXX list built-ins](REXX-LISTS.md) — ListInit, ListColumn, ListStyle, ListDisplay, ListUp, ListDown, ListCursor and ListSelect support colors, underlining, PF7/PF8, multiple selections and mixed file-based panels.
[ListControl and ListHeading](REXX-LISTS.md#file-defined-list-control-and-equivalent-exec) support an explicit REXX-enabled control or a layout built entirely by an EXEC.


[Start the machine](START.md) · [Command reference](COMMANDS.md) · [Regression results](REGRESSION-0.82.4.md)

## Operator changes in 0.82.4

- QUERY USER userid reports local session status. [QUERY DIRECTORY](COMMANDS.md#query-directory-userid--esa390-vm-extension) is a separately authorized ESA390 extension for offline and online definitions.

- Preview missing CMS timestamps on one writable FBA minidisk with `ADDRESS HOST 'MIGRATE DATES A CHECK'`. Review capacity, back up the stopped VM and use APPLY only on the intended disk.
- Run the supplied [DATEMIG EXEC](CMS/DATEMIG.EXEC) for the same operation. Migration requires MAIN or OPERATOR and an enabling HOST policy.
- Keep existing disks online without reformatting. `LISTFILES * * A (ALLDATES` and `FILELIST * * A (ALLDATES` show creation and last update in UTC. A dash indicates missing information. A tilde marks an estimate based on migration time.
- Follow the [operator guide](README-0.82.4.md) to install and verify SYSPROF, check disconnected guests and sign on to TSO.

## CP and terminals

- [Manage users and privileges](PRIVILEGES.md), guest sessions, storage, disks, spool routing and operator messages.
- Maintain OPERATOR A through MAIN D. At CP IPL, [SYSPROF EXEC](SERVICES.md) can issue AUTOLOG for installed guests. TSO requires a separate user sign-on.
- Use local 3270 screens, network terminals, login panels and [guest EBCDIC code pages](CODEPAGE.md). Convert compatible text files with ICONV.
- Compare configuration versions and plan [offline migrations](MIGRATION.md) independently of CMS directory dates.

## CMS workspace

- Access minidisks, manage file definitions, browse directories with [FILELIST](FILELIST.md) and edit records with [XEDIT](XEDIT.md).
- Process reader, punch, printer and tape data. Combine filters, sources and sinks with [CMS Pipelines](PIPE.md).
- Compile, display and decode [3270 panels](PANELS.md). Configure key assignments and run editor macros.

## Programming and automation

- [Assemble and link programs](COMMANDS.md#08-language-processors-and-linkage) using guest assembler, C90, PL/I, FORTRAN 77 or COBOL facilities. Use the batch chapter for the corresponding job steps.
- Run EXEC2 or REXX. Use [EXECIO](EXECIO.md) for record, spool and CP operations. Collect output in stems and check return codes before issuing another command.
- Register [ADDRESS handlers](RXENV.md) in REXX, C, PL/I or assembler. RESIDENT and SYSTEM services can retain state. SYSTEM requests are serialized.
- Use [HOST](HOST.md) for controlled file exchange and [TCP/IP](TCPIP.md) for permitted network operations.

- [Language lab](LANGUAGE-LAB.md) checkpoint 7 in CMS, MVS and DOS/VSE.

## Guest operating systems

- Submit jobs to [DOS/VSE](VSE/README.md), inspect catalogs and phases, and define CICS programs, maps and transactions.
- Work with the [MVS console](MVS/README.md), submit batch jobs and manage allocated data sets from [TSO](MVS/TSO.md).
- Consult the [coverage index](COMMAND-INDEX.md) for aliases and reference-only names. Each teaching implementation supports a subset of the corresponding IBM environment.
