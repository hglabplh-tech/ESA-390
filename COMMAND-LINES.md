# ESA/390 0.65.0 guest command lines

[Disconnect and resume a guest](DISCONNECT.md)
[Panel compilation in all guests](PANEL-COMPILE.md) · [PIPE command](PIPE.md) · [TCP/IP interfaces](TCPIP.md)

[Full-screen FILELIST and CP user commands](FILELIST.md)

[EXEC CICS in C, DOS/VSE transactions and MVS jobs](CICS-C.md)

[Complete implemented and reference-only command index](COMMAND-INDEX.md) · [Installation](BUILD.md) · [Upgrade from 0.57.0](EXTENSIONS.md) · [CP permissions](PRIVILEGES.md)

The project implements a teaching subset of CMS, MVS and TSO/E with its own local extensions. The command index tracks names at the verb level. It does not imply matching abbreviations, return codes, syntax or facilities for every IBM release. Use the same JAR for client and server.

## Routing

An unprefixed command first matches the active guest vocabulary and operands. CMS checks local synonyms and implicit EXEC or MODULE names before a host-only verb. A guest failure, including a read-only disk, never triggers a retry. If the guest has no matching handler, CP checks its registered operations under the current identity. An unknown command and a denied operation are different errors. This also applies to ADDRESS COMMAND.

For example, FORCE 123 on the MVS console addresses a job. FORCE USER DEV addresses a CP account. MVS FORCE USER DEV fails locally. A TSO login has a separate read-only CP interface even when its parent MVS guest has grants. Explicit ADDRESS CMS, ADDRESS MVS and ADDRESS TSO restrict execution to the guest.

### MAIN

QUERY RIGHTS shows the direct and delegated operations. QUERY USERS runs directly. CREATE USER DEV 1M runs through the internal MSG OPERATOR service, including when written as CP CREATE USER DEV 1M. The caller receives the command result and can inspect the operator reply with RECEIVE MSG. An explicit MSG OPERATOR returns the original reply envelope. The operator window can be closed. PASSWORD uses a separate protected prompt and never places secret text in the message queue.

Use exactly one user ID operand: `PASSWORD DEV`, `CP PASSWORD DEV`, `MSG OPERATOR PASSWORD DEV` or `CP MSG OPERATOR PASSWORD DEV`. An authorized MAIN session uses its OPERATOR delegation; other accounts still require the appropriate direct or MSG authorization. Enter the new password in the separate hidden 3270 field, then Enter to confirm (Escape cancels). The target account must be logged off. Extra operands, including an inline password, are rejected with usage guidance and are not echoed or recalled by the VM/CMS terminal. At the trusted operator console before the initial MAIN/OPERATOR credential exists, `PASSWORD MAIN` and `CP PASSWORD MAIN` are equivalent. Do not put credential text on any command line. The password is still hashed by the existing salted PBKDF2 implementation. See [Permissions](PRIVILEGES.md).


### Environments

| Input | Destination |
|---|---|
| CMS line without prefix, ADDRESS COMMAND in CMS | CMS, then CP on a lookup miss |
| MVS console without prefix | MVS system commands, then CP on a lookup miss |
| TSO line without prefix, ADDRESS COMMAND in TSO | TSO/E, then the restricted CP interface on a lookup miss |
| CMS prefix or ADDRESS CMS | Only CMS in the current CMS session |
| MVS prefix or ADDRESS MVS | Only the active MVS command interface (console or TSO/E) |
| TSO prefix or ADDRESS TSO in TSO | Only TSO/E |
| CP prefix or ADDRESS CP | Only CP with the current identity. TSO permits read-only QUERY USERID, SYSTEM, TIME and STORAGE |
| ADDRESS ISPF or ISPEXEC | DISPLAY PANEL(name) |
| ADDRESS XEDIT | Active CMS editor and macros |

CMS and TSO REXX EXECs start in COMMAND. XEDIT macros retain XEDIT. Only automatic dispatch interprets a leading environment prefix. Prefixes are consumed once. For example, CMS CP QUERY USERS and CP CP QUERY USERS both return Unknown command. An explicit prefix cannot open another guest session.

    /* REXX */
    address CMS 'QUERY USERS'
    say rc                     /* -3, no such CMS query */
    address COMMAND 'QUERY USERS'
    say rc                     /* 0 if authorized by CP, otherwise 8 */
    address CP 'TYPE DEMO DATA A'
    say rc                     /* -3, TYPE belongs to CMS */

The requested COMMAND combination is specific to this project. The parser normalizes the verb while retaining mixed-case payloads. ADDRESS with no operand swaps the last two environments. ADDRESS VALUE resolves a computed name. A one-clause ADDRESS does not change the default environment. Unsupported commands in REXX report RC -3. Failed I/O and denied requests normally return RC 8. Individual services retain their own return codes.

On the CMS command line SET IMPCP OFF disables unprefixed fallback for host-only commands. CP remains available explicitly. LOGOFF stays available. SET IMPEX OFF disables implicit program search. Explicit EXEC and RUN still work. Only a matching CP operation can trigger automatic delegation. CP messaging, cross-user operations, guest administration and machine controls keep their own checks. A TSO SPECIAL account has no automatic CP privileges.

    HELP COMMANDS
    HELP MISSING
    HELP REFERENCE
    HELP ALLOC

Use HELP ALLOC in TSO. Each environment reports its own vocabulary.

## CMS

    QUERY ACCESSED
    ACCESS 191 R1 (RR)
    TYPE DEMO DATA R
    RELEASE R
    FILEDEF INPUT DISK DEMO DATA A
    QUERY FILEDEF INPUT
    PIPE < DEMO DATA A | upper | sort | take 3 | console
    SORT DEMO DATA A SORTED DATA B
    COMPARE DEMO DATA A SORTED DATA B
    SENDFILE DEMO DATA A TO DEV
    RDRLIST
    READCARD INBOX DATA A

The receive target must be new. A failed disk write preserves the reader item. SENDFILE uses text cards up to 80 columns. Create the receiving account first. COPYFILE, MOVEFILE, SORT and the pipeline output stage protect existing destinations. MOVEFILE writes the target before removing the source. It is not a two-disk transaction. APPEND name type mode text adds a line. COPYAPP accepts two full file IDs. FIND name type mode text returns matching records. COUNT returns the line count.

CPFS checks the current mapping on I/O and enforces write mode. ACCESS with RR, RO or READONLY can further restrict a mode. Releasing a mode invalidates its file access. This restriction belongs to the access letter. The underlying device keeps its original assignment.

FILEDEF accepts a DISK target. FINIS dd and FILEDEF dd CLEAR remove it. SAVEFD name type mode records definitions as text. LABELDEF stores session labels. GLOBALV SET, GET, PUT, LIST and DELETE manage session values. STACK, FILESTCK, PEEK, SENTRIES, FINDSTAK, MAKEBUF, DROPBUF and DESBUF use the current input queue. Buffer boundaries are queue positions. NAMES reads userid NAMES A. NAMEFIND matches text within those records. SYNONYM alias command installs a session alias and SYNONYM alias OFF removes it.

PIPE accepts a DISK or < file source, LITERAL, STACK or a REXX STEM. Filters include SORT, REVERSE, UNIQUE, UPPER, LOWER, LOCATE, NLOCATE, TAKE, DROP and COUNT. Output can go to CONSOLE, STACK, STEM or a new file via >. This is a linear pipeline. There are no external shell stages.

NUCXLOAD name and PRELOAD name retain a validated ESA module in the session. NUCXMAP lists resident names. NUCXDROP name removes one. Running a retained module uses the same program-state and privilege checks as START. These are local module operations, not CMS nucleus modifications.

### CMS EXEC example

    /* REXX */
    address command 'CMS FILEDEF INFILE DISK DEMO DATA A'
    if rc <> 0 then exit rc
    address cms 'EXECIO * DISKR INFILE (STEM rows. FINIS'
    if rc <> 0 then exit rc
    say rows.0
    address command 'CP QUERY USERID'
    address command 'CMS QUERY ACCESSED'
    address cp 'QUERY SYSTEM'
    exit rc

## MVS system console

    DISPLAY IPLINFO
    D U
    D TS
    D CPU
    SET CPU=2
    F DISPATCH,SLICE=128
    MONITOR JOBNAMES
    S IEFBR14
    D MONITOR
    STOPMN JOBNAMES
    D JOBS

QUIESCE blocks new jobs. RESET RESUME accepts new submissions again. HALT EOD needs an idle system. FORCE followed by a numeric job ID requests cooperative cancellation inside the guest. Only an explicitly prefixed CP FORCE can target a VM. DUMP returns a guest status snapshot without memory contents. LOG and WRITELOG keep a bounded guest message history. DEVSERV lists configured devices. The console has no access to private TSO data sets through CMS file commands.

## TSO/E

    ATTRIB CARDS RECFM(F) LRECL(80)
    ALLOC FI(INFILE) DA(DEMO.DATA) NEW USING(CARDS)
    WRITE DEMO.DATA First record
    APPEND DEMO.DATA Second record
    LISTALC
    FREE FI(INFILE)
    ALLOC FI(INFILE) DA(DEMO.DATA) SHR
    BROWSE DEMO.DATA
    COPY DEMO.DATA COPY.DATA
    RENAME COPY.DATA SAVED.DATA
    PRINTDS SAVED.DATA
    STATUS
    CP QUERY USERID

The short ALLOC name V 132 form remains available. NEW supports RECFM, LRECL and TRACKS. The private file system keeps F or V record semantics without IBM block packing. OLD and MOD attach existing data sets. In this implementation SHR is a read-only DD for EXECIO. A read-only guest disk is also opened read-only by Java, regardless of the DD name. A DD is per TSO login and FREE releases it without deleting the data set. Use VSAM commands for catalogued clusters. PRINTDS uses the private printer spool.

SEND userid message, LISTBC, TRANSMIT userid DATASET(name) and RECEIVE use local mailboxes scoped to the guest and recipient identity. RECEIVE takes one item. TRANSMIT sends text records within the same guest, up to 65,536 characters. No network mail is sent.

TSOLIB ACTIVATE prefix selects a prefix for unqualified EXEC names. TSOLIB DISPLAY and DEACTIVATE inspect and clear that selection. TSOEXEC runs a local command under the current identity. Use the terminal password prompt for profile changes. ISPF and PDF invoke the primary menu.

### TSO EXEC example

Save the following as READIT.EXEC and enter EXEC READIT with INFILE allocated.

    /* REXX */
    address mvs 'USERID'
    address cp 'QUERY USERID'
    address command 'MVS LISTALC'
    address tso 'EXECIO * DISKR INFILE (STEM in. FINIS'
    if rc <> 0 then exit rc
    say in.0
    exit 0

## Sources and coverage

The reference inventory groups compound names under their first verb. CMS uses chapter 2 of IBM SC24-6260-74. Window-border keys, product utilities and optional subsystems are outside the verb count. The MVS and TSO inventories are selected reference names. See HELP MISSING for unsupported names including shared file services, parts of the library toolchain and hardware-specific controls.

- [IBM z/VM 7.4 CMS Commands and Utilities Reference](https://www.ibm.com/support/pages/zvm/library/740pdfs/74626003.pdf)
- [IBM REXX/VM Reference](https://www.ibm.com/support/pages/zvm/library/710pdfs/71631400.pdf)
- [IBM TSO/E Command Reference](https://publibfp.boulder.ibm.com/epubs/pdf/ikj4c590.pdf)
- [IBM MVS System Commands](https://publibz.boulder.ibm.com/epubs/pdf/iea3g114.pdf)

Regenerate the index after a build with the following command.

    java -cp target/ESA390-0.65.0.jar clojure.main tools/command-index.clj

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)


## Language compiler commands

CMS supports `FORTVS name [mode]` / `FORTRAN` / `FORT77` for
[FORTRAN 77](FORTRAN.md), and `COBOL name [mode]` / `COBOL72` /
`FCOBOL` for the initial [COBOL-72 interpreter](COBOL.md).
Both produce validated language-specific TEXT decks. Use LOAD and
START or RUN. [COBOL file I/O](COBOL-FILES.md) supports logical
CMS file assignments through FILEDEF. Neither compiler claims native
IBM object compatibility.
