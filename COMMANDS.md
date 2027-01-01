[Administration, reset and delegation](ADMIN-GUIDE.md) · [SET and QUERY ZONE and CODEPAGE](ZONE.md) · [World zones](TIME-ZONES.md)

[MARIA, ADDRESS MARIADB and the database utilities](guestdb-direct/README.md)

# ESA/390 0.84.5

[Install](README-0.84.5.md) · [RACF administration](labs/845/RACF.md) · [MariaDB from CMS](labs/845/mariadb/README.md) · [Release notes](RELEASE-0.84.5.md)

# ESA/390 0.84.4

[Install](README-0.84.4.md) · [CICS LINK, XCTL, START, CECI and CEDF](labs/844/README.md) · [ADMIN and CICSREG](labs/844/admin/README.md) · [XEDIT commands and limits](RELEASE-0.84.4.md)

# ESA/390 0.84.3 command reference

[Install 0.84.3](README-0.84.3.md) · [BLIP and CICS full-screen transaction entry](labs/843/README.md) · [Persistent load format and limits](RELEASE-0.84.3.md)

- From an authorized CMS terminal, use `CP DIAL MVSG` or `CP DIAL VSE` for full-screen CICS on an online guest. PF3 returns to CMS. See [the DIAL lab](labs/843/README.md#enter-cics-from-an-existing-cms-session).
- Publish supported CICS jobs with CICSLIB, register programs and transaction IDs with CEDA, then enter FULL and type BLIP.
- NEXT and FAST demonstrate deferred and immediate RETURN TRANSID.

[Install 0.84.2](README-0.84.2.md) · [Release notes](RELEASE-0.84.2.md) · [MVS and VSE job examples](labs/842/README.md)

- Separate DSNHPC or ARIPRPx SQL preparation, CICS translation, compilation, link-edit and execution in four languages.
- CMS private VSAM scratch storage via `CP DEFINE T3390 AS 291 CYL 4` and `CP QUERY TDISK`. **CP DETACH 291 or LOGOFF destroys the scratch disk.**

[Install 0.84.1](README-0.84.1.md) · [CICS file capacity and multi-file VSAMIO](RELEASE-0.84.1.md) · [Keyed guest calls](RELEASE-0.84.0.md)

[Access lab for this maintenance build](ACCESS-LAB.md) covers VSE REXXC and RXRUN, VSAMIO, alternate keys, CMS FILEDEF VSAM and transaction examples on CMS, MVS and DOS/VSE.

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[0.83.7 installation](README-0.83.7.md) · [0.83.6 changes](README-0.83.6.md) · [C90 and assembler](C90-837.md) · [Scheme 48](SCHEME48-837.md)

[0.83.5 installation](README-0.83.5.md) · [0.83.4 changes](README-0.83.4.md) · [C90 compiler](C90-835.md) · [Scheme 48 tests](SCHEME48-835.md)

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

Use `PREFIX width [column ...]` inside )CONTROL LIST or `call ListPrefix width, columns` in REXX. The application dispatches LISTVERB.j with LISTPARM.j and LISTARGS.j.

[0.83.2 installation](README-0.83.2.md) · [ALGOL runtime](ALGOL-832.md) · [HTTP and QUIC](HTTP.md)

## CMS runtime libraries and HTTP

- `GENMOD name dest (LIBRARY source work NEW|REPLACE` collects TEXT decks named in name BIND on source and publishes name TEXT on dest.
- `FILEDEF SYSIN DISK name type mode` supplies FB80 text input to a binary guest.
- `FILEDEF dd DISK name type mode` maps an output DD to a new text member. Use FINIS dd afterwards.
- `ADDRESS TCPIP 'HTTP version method url'` runs one request under the operator allowlist.
- `PIPE QUIC alpn IPv4:port text | CONSOLE` sends one bidirectional stream. QUICHEX transfers hexadecimal bytes. Both operations also work with ADDRESS TCPIP.
- `PIPE HTTP version method url | CONSOLE` prints the actual status and body.

[0.83.1 installation](README-0.83.1.md) · [Rebuild ALGOL F under CMS](CMS-BUILD.md)

## CMS compiler builds

- `ASSEMBLE name mode (LEGACY target work NEW|REPLACE [macro ...]` assembles fixed cards with a macro prelude.
- `LOAD name (PHASES mode work` binds the groups declared in name BIND.
- `GENMOD name dest (NEW|REPLACE` writes the matching binary module.

See the [build procedure](CMS-BUILD.md) before invoking BUILD. Pin its source disk with EXECLOAD first.

[Guest system programming](GUEST-830.md) · [CMS and MVS ALGOL](ALGOL-830.md) · [Install 0.83.0](README-0.83.0.md)

[OS macros and the ALGOL F compiler](OS-829.md) · [Conditional assembly](MACRO-828.md)

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

[Private HOST transfers](HOST-GRANTS.md) covers GRANT and REVOKE for UPLOAD, DOWNLOAD, DIR and EXISTS, including BULKXFR examples.

[HOST administration](HOST-ADMIN.md) covers live CP and offline directory settings, defaults and scoped grants.

[Offline disk backup, verification and restore](DISK-BACKUP.md)
[REXXC for CMS and MVS TSO](REXXC.md) embeds EXEC source in assembler data.
**0.82.4 correction** — [FILELIST keys and deletion confirmation](FILELIST.md) · [Local first login and password confirmation](INSTALL.md)

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples.

`PANELDEMO LIST` on the local ES/9000 console adds missing [HOST and list examples](LIST-GUEST.md) to the current CMS A disk. Existing files are preserved.

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

[ADDRESS HOST named directories](HOST.md#named-directories-in-address-host) — USE UPLOAD alias and USE DOWNLOAD alias select authorized paths for one EXEC.

[REXX list built-ins](REXX-LISTS.md) — ListInit, ListColumn, ListStyle, ListDisplay, ListUp, ListDown, ListCursor and ListSelect support colors, underlining, PF7/PF8, multiple selections and mixed file-based panels.
[ListControl and ListHeading](REXX-LISTS.md#file-defined-list-control-and-equivalent-exec) support an explicit REXX-enabled control or a layout built entirely by an EXEC.


[Operator walkthrough](README-0.82.4.md) · [Name index](COMMAND-INDEX.md) · [Features](FEATURES.md) · [Authorization](PRIVILEGES.md)

## Reading a command description

Select the environment first. At a CMS prompt, `CP QUERY NAMES` explicitly selects CP. In a REXX EXEC write `ADDRESS CP 'QUERY NAMES'` and save `RC` immediately. The next host command can replace it. A successful request can still leave a guest disconnected. Use its status command to check the outcome.

- Enter uppercase keywords as shown. Substitute local values for lowercase operands. Square brackets mark optional operands. Braces group choices. A vertical bar separates alternatives except inside a PIPE specification. An ellipsis permits repetition.
- A left parenthesis starts CMS options. For example, enter `LISTFILE * * A (ALLDATES`. Do not type the square brackets. Parentheses in function calls and CICS operands are literal.
- `fid` means `fn ft fm`, the CMS file name, type and mode, as in `HELLO EXEC A`. Use an accessed disk letter for `fm` and a virtual address such as `191` for `vdev`. Use wildcards only where supported. A host path and a CMS file ID identify different objects.
- Use administrative commands only with the required authority. Back up the stopped VM before changing its configuration or formatting volumes. Examples with VSE, MVSG and SYSADM assume those IDs exist.

The index covers registered CMS, MVS and TSO names in this release. CP, editor, dialog and language sections describe their own entry points. Commands supplied by site EXECs or user registrations vary. Linked chapters give additional operand rules. This reference describes the teaching system and does not imply full IBM compatibility.

## Contents
- [01 Local ES/9000 console](#01-local-es9000-console)
- [02 CP sessions and communication](#02-cp-sessions-and-communication)
- [03 CP directory, authorization and installation](#03-cp-directory-authorization-and-installation)
- [04 SYSPROF at CP IPL](#04-sysprof-at-cp-ipl)
- [05 CMS directory and file processing](#05-cms-directory-and-file-processing)
- [06 CMS definitions, queues and extensions](#06-cms-definitions-queues-and-extensions)
- [07 Reader, printer, punch and tape](#07-reader-printer-punch-and-tape)
- [08 Language processors and linkage](#08-language-processors-and-linkage)
- [09 XEDIT, panels and foreground tools](#09-xedit-panels-and-foreground-tools)
- [10 REXX instructions and ADDRESS](#10-rexx-instructions-and-address)
- [11 EXECIO in ADDRESS CMS](#11-execio-in-address-cms)
- [12 ADDRESS HOST](#12-address-host)
- [13 DOS/VSE, guest jobs and CICS](#13-dosvse-guest-jobs-and-cics)
- [14 MVS operator console](#14-mvs-operator-console)
- [15 TSO/E session and profiles](#15-tsoe-session-and-profiles)
- [16 TSO/E data sets and foreground execution](#16-tsoe-data-sets-and-foreground-execution)
- [17 XEDIT command field](#17-xedit-command-field)
- [18 REXX panel and dialog environments](#18-rexx-panel-and-dialog-environments)
- [19 ADDRESS TCPIP](#19-address-tcpip)
- [20 Offline administration](#20-offline-administration)
- [21 Local administration console](#21-local-administration-console)
- [22 FILELIST command field](#22-filelist-command-field)
- [23 EXEC2 scripts](#23-exec2-scripts)
- [24 Batch language processors](#24-batch-language-processors)

## 01 Local ES/9000 console

[Usage notes and examples](START.md)

| Format | Purpose and result |
| --- | --- |
| `POWER ON` | Run device checks and prepare for IPL. |
| `IPL 249 \| LOAD 249` | Load CP from the selected state directory and execute the operator profile. |
| `STATUS` | Inspect the CPU and control program status. |
| `QUERY STATE` | Show the state directory and saved generation before signing on. |
| `PASSWORD MAIN \| PASSWORD OPERATOR` | Set the initial credential using the protected prompt. |
| `LOGIN [userid] \| LOGON [userid]` | Sign on or reconnect to a disconnected VM. |
| `START SCREEN n` | Open 1 to 30 independent graphical terminals. |
| `SCREEN [GUEST]` | Attach the command screen or the guest display. |
| `NET3270 START port` | Start the configured terminal listener. |
| `NET3270 STATUS \| NET3270 STOP` | Inspect the listener or close its connections. |
| `UPLOAD fn ft fm [format] [REPLACE] path` | Import a local file. Existing targets are protected by default. |
| `DOWNLOAD fn ft fm [format] path` | Export to a new local file. Use TEXT for source or BINARY for opaque bytes. |
| `TAPE MOUNT path` | Mount a host tape image from the trusted console. |
| `PANEL` | Attach the guest panel display. |
| `PANELDEMO` | Install missing laboratory examples. |
| `CICSDEMO {SAVE\|SHOW\|DEMO\|AREA\|STATUS}` | Exercise the local demonstration region. |
| `VSEDEMO` | Prepare the DOS/VSE demonstration. |
| `TSO guest [userid]` | Open TSO sign-on. Enter credentials at the separate prompt. |
| `MVSINIT userid` | Initialize the first TSO administrator from the owning MVS console. |
| `SYSTEM RESET \| SYSRESET` | Stop CP and return to the ready state. Save guest work first. |
| `POWER OFF \| SHUTDOWN` | Stop CP and wait for state archival. |
| `EXIT` | Leave the text console. |

Start with `QUERY STATE`. Verify the directory before IPL. Local UPLOAD reads a host path. In an EXEC use the restricted HOST interface in section 12.

## 02 CP sessions and communication

[Usage notes and examples](CP.md)

| Format | Purpose and result |
| --- | --- |
| `QUERY USERID` | Return the effective user ID. |
| `QUERY NAMES` | List attached and disconnected sessions. DSC indicates a disconnected guest. |
| `QUERY USERS` | List directory users, including offline accounts. |
| `QUERY USER userid` or `QUERY USERS userid` | Show the guest console address or DSC. Offline and unknown IDs both return userid NOT LOGGED ON. |
| `QUERY DIRECTORY [userid]` | **ESA390 VM extension**. Inspect configured accounts even when logged off. |
| `QUERY SYSTEM \| QUERY PROFILE` | Inspect the guest type or PROFILE execution status. |
| `QUERY STORAGE \| QUERY DISK` | Show storage limits or assigned minidisks. |
| `QUERY IO \| QUERY TIME` | Inspect host I/O status or time. |
| `QUERY LANGUAGE \| QUERY EMSG \| QUERY SMSG` | Inspect language, diagnostics or special message acceptance. |
| `QUERY ZONE [LIST [prefix]]` | Read the clock ID, offset and time, or list matching identifiers. Example `CP QUERY ZONE LIST Australia/`. |
| `SET ZONE identifier` | MAIN or privileged operator. Immediate and persistent. Example `CP SET ZONE Europe/Dublin`. CLOCK and TIMEZONE are synonyms for ZONE on SET and QUERY. See [examples](ZONE.md). |
| `QUERY CODEPAGE [LIST]` | Show the active and pending EBCDIC pages or list CP037, CP273, CP1047 and CP1141. |
| `SET CODEPAGE page` | MAIN or privileged operator. Example `CP SET CODEPAGE CP1141`. Reopen the VM state to activate a changed page. |
| `SET EMSG {ON\|OFF\|CODE\|TEXT}` | Choose the diagnostic display. |
| `SET SMSG {ON\|OFF} \| Z SMSG {ON\|OFF}` | Enable or disable special messages. |
| `DEFINE STORAGE size` | Reset virtual storage within the directory limit. Save work first. |
| `MSG userid text` | Deliver a message to another user. |
| `MSG ALL text` | Broadcast subject to authorization. |
| `MSG OPERATOR command` | Request an authorized operation through the operator service. |
| `SMSG userid text` | Send a special message to a receiver that accepts it. |
| `SMSG SYSLOG LOG [n]` | Request recent log records. |
| `SMSG EPROP {ONLINE\|OFFUSER} [arguments]` | Send an event to the configured event processor. |
| `NOTE userid text` | Store a persistent message for the recipient. |
| `RECEIVE {MSG\|SMSG\|NOTE}` | Collect and clear the corresponding messages. |
| `DISCONNECT [HOLD]` | Release the console and retain the VM. DISC through DISCONNEC are accepted. |
| `LOGOFF` | End the VM session and release its resident handlers. |
| `FORCE [USER] userid [DISC]` | Terminate a session or detach its console with authority. |

The single-guest form follows the [IBM status query](https://www.ibm.com/docs/en/zvm/7.2.0?topic=zvm-check-status-users) for a local guest. For example, `CP QUERY USER MVS` can report a terminal address or DSC (logged on with a disconnected console). A session alone does not establish that the guest IPL completed. ESA390 uses local offline message text. SSI and EXTENDED are outside this implementation. The operand-free `QUERY USERS` retains the ESA390 ID list for existing EXECs.

### QUERY DIRECTORY [userid] — ESA390 VM extension

This VM needs a separate command to inspect persistent definitions, including offline guests. This is a project-specific command outside IBM CP. The first two output lines identify the extension and its purpose. Without an operand, the remaining lines show all configured IDs and their session status. With an ID, the command adds storage limits in bytes, role, disk addresses, volumes, modes and explicit grants. Unknown directory IDs raise an error.

MAIN and OPERATOR can inspect the directory. Use `GRANT DEV QUERY DIRECTORY MVS VIA DIRECT` to allow a single entry or `GRANT DEV QUERY DIRECTORY * VIA DIRECT` for all entries. A QUERY USER grant only permits status queries. Programs reading the former QUERY USER map must switch to the new text format and obtain directory permission.

## 03 CP directory, authorization and installation

[Usage notes and examples](PRIVILEGES.md)

| Format | Purpose and result |
| --- | --- |
| `CREATE USER userid size [maximum]` | Define an account. For example, CREATE USER DEV 1M. |
| `CHANGE USER userid STORAGE size [maximum]` | Update directory storage while the user is offline. |
| `DROP USER userid` | Remove an eligible offline account. Check dependencies first. |
| `PASSWORD userid` | Change a permitted offline user's credential at the separate prompt. |
| `SET PRIVILEGE userid {USER\|OPERATOR}` | Change a non-reserved account's role. |
| `QUERY RIGHTS [userid]` | Review direct and delegated rights. |
| `GRANT userid operation [operands] [VIA route]` | Grant a supported operation. Example route MSG. |
| `REVOKE userid operation [operands] [VIA route]` | Remove the corresponding grant. |
| `ADMIN command` | Request an administrative operation in the current authorization context. |
| `INSTALL DEFAULTS` | Initialize default accounts only where they are absent. |
| `INSTALL CMS userid [AB\|ABC]` | Provision CMS disks and program links. |
| `ASSIGN DISK userid vdev volume start length {R\|RW}` | Assign a non-overlapping extent in device units. |
| `LINK DISK owner source targetUser targetAddr R` | Add a direct read-only link. The automatic SYSPROF link is separate. |
| `DETACH DISK userid vdev` | Remove a linked assignment. |
| `DROP DISK userid vdev` | Remove an owned assignment subject to device checks. |
| `INSTALL VSE userid vdev serial cylinders sender` | Install an offline VSE guest with a CMS submitter. |
| `INSTALL MVS userid vdev serial cylinders sender` | Create its SYSRES and authorize the submitter. |
| `INSTALL VSAM userid vdev serial cylinders catalog` | Add a VSAM volume to the installed guest. |
| `INSTALL CICS userid` | Configure the CICS service for an installed VSE account. |

## 04 SYSPROF at CP IPL

[Usage notes and examples](SERVICES.md)

| Format | Purpose and result |
| --- | --- |
| `ADDRESS CP 'AUTOLOG VSE'` | Start the installed VSE guest and disconnect its console. |
| `ADDRESS CP 'AUTOLOG MVSG [TSO]'` | IPL the named MVS guest. Omit brackets. TSO login remains personal. |

Place `SYSPROF EXEC` on OPERATOR A, shared as MAIN D. The bootstrap recognizes `AUTOLOG` inside this profile. `AUTOLOGON` is not an alias. Check `CP QUERY NAMES` after CP IPL. Sign on to TSO separately.

## 05 CMS directory and file processing

[Usage notes and examples](FILELIST.md)

| Format | Purpose and result |
| --- | --- |
| `ACCESS vdev fm [(RR\|RO\|READONLY]` | Access a disk. The optional parenthesized operand restricts writes. |
| `RELEASE fm` | Remove the access letter from the session. |
| `CMSFORMAT vdev` | Initialize a blank FBA minidisk. Never use to upgrade an existing file system. |
| `QUERY [topic [operand]]` | List known topics or display a CMS setting. |
| `SET option value` | Set a supported session option. |
| `USERID \| IDENTIFY` | Report session identity. |
| `TIME \| DATE` | Report time or date. |
| `VMSIZE` | Display virtual machine storage. |
| `GETFMADR fm` | Return the address for an accessed mode. |
| `DEVTYPE vdev` | Identify the device type. |
| `CD fm \| DISK fm` | Select a current disk. |
| `PWD` | Show the current disk. |
| `LISTFILE [pattern] [(LABEL\|DATE\|ALLDATES]` | Return matching file IDs, optionally with UTC dates. |
| `LISTFILES [pattern] [(LABEL\|DATE\|ALLDATES]` | Plural spelling for the same scan. |
| `LIST FILES [pattern]` | Request a programmatic file list. |
| `FILELIST [pattern] [(LABEL\|DATE\|ALLDATES]` | Open the interactive directory. Programmatic use returns IDs. |
| `FILE LIST [pattern] \| FLVIEW [pattern]` | Open the transient FILELIST buffer. |
| `STATE fid` | Test for an existing member. |
| `STATEW fid` | Check existence and write eligibility. |
| `FILEATTR fid` | Inspect stored file attributes. |
| `VALIDATE fid` | Validate the syntax of a file identifier. |
| `TYPE fid` | Display the file text. |
| `WRITE fid text` | Write or replace guest text on an accessed writable disk. |
| `CREATE FILE fid` | Create an empty file without replacing an existing target. |
| `APPEND fid text` | Append a record. |
| `COPY srcfid dstfid \| COPYFILE srcfid dstfid` | Copy into a new target. |
| `COPYAPP srcfid dstfid` | Append source records to the destination. |
| `MOVEFILE srcfid dstfid` | Copy and then erase the source. The two operations are not atomic. |
| `RENAME srcfid dstfid \| REN srcfid dstfid` | Rename within one disk and keep both dates. |
| `DELETE fid \| ERASE fid` | Remove the selected member and its date entry. |
| `COMPARE srcfid dstfid` | Compare file contents. RC 4 means different. |
| `COUNT fid` | Count text records. |
| `FIND fid text` | Select matching records. |
| `SORT srcfid dstfid` | Sort records into a new file. |
| `ICONV srcfid dstfid (FROMCODE source TOCODE target` | Convert text using explicit source and destination IDs. |
| `HELP [COMMANDS\|REFERENCE\|verb]` | List implemented names or query a command. |
| `DEFAULTS` | Inspect active option defaults. |
| `CLRSCRN` | Clear the current screen. |

CMS QUERY topics include `CMSLEVEL CMSREL USERID IDENTIFY TIME DATE SYSTEM PROFILE ACCESSED DISKS DISK FILEDEF FILEATTR STORAGE VMSIZE SEARCH EXEC EXECLOAD SYNONYM GLOBAL LANGUAGE EMSG SMSG RDR PRT PUN PUNCH READER PRINTER`. Check the prefix when a CP topic has the same spelling.

    ICONV fn ft fm outfn outft outfm (FROMCODE IBM-037 TOCODE IBM-1047

Creates a new variable-record text file. Specify both file IDs in full.
See [code pages](CODEPAGE.md#convert-an-existing-cms-text-file) for aliases and limits.

## 06 CMS definitions, queues and extensions

[Usage notes and examples](COMMAND-LINES.md)

| Format | Purpose and result |
| --- | --- |
| `FILEDEF dd DISK fid` | Bind a file to a logical DD name. |
| `FILEDEF dd CLEAR \| FINIS dd` | Remove a disk binding. |
| `LISTIO` | Display definitions. |
| `SAVEFD fid` | Write file definitions as text. |
| `LABELDEF [dd [value]]` | Inspect or set session labels. |
| `GLOBAL [group names]` | Set or show a global library list. |
| `GLOBALV {SET name value\|GET name\|PUT name\|LIST\|DELETE name}` | Manage shared session variables. PUT reads a REXX variable. |
| `SYNONYM [alias {command\|OFF}]` | List, define or remove a synonym. |
| `STACK text` | Append to the input queue. |
| `FILESTCK fid` | Queue file records in order. |
| `SENTRIES \| PEEK` | Count pending entries or inspect the first. |
| `FINDSTAK text` | Find a matching stack entry. |
| `MAKEBUF \| DROPBUF \| DESBUF` | Mark the queue, discard entries after the last mark or clear all entries. |
| `PIPE source \| stage ... \| sink` | Run a linear record pipeline. Vertical bars here are literal. |
| `NAMES \| NAMEFIND text` | Read the user's names file or search for matching entries. |
| `MODMAP \| PROGMAP` | Inspect program mappings. |
| `STORMAP \| SUBPMAP` | Inspect storage mappings. |
| `NUCXLOAD name \| PRELOAD name` | Retain a validated module in the session. |
| `NUCXMAP \| NUCXDROP name` | List retained modules or remove one. |
| `EXECLOAD name EXEC fm` | Load script source into the CMS session. |
| `EXECLIST \| EXECDROP name` | List retained scripts or remove one. |
| `MACLIST [fm]` | List XEDIT macros. |
| `NOTE [userid]` | Use the CMS note facility. |
| `TELL userid text` | Send a guest message. |

### PIPE stages

| Stage | Operands / purpose |
| --- | --- |
| `<`, `DISK` | Read FN FT [FM] |
| `LITERAL` | One record: text or quoted text |
| `CONSOLE`, `CONS` | Input from current REXX input callback until EOF, otherwise the queued input; final output to terminal |
| `STACK` | Drain input stack, or append output records |
| `STEM` | Read or replace a REXX stem with .0 count |
| `VAR` | One REXX scalar record |
| `CP`, `CMS` | Execute a command as the requesting user; preserve RC |
| `SORT` | [ASCENDING or DESCENDING] [start-end] |
| `REVERSE`, `UNIQUE` | Reverse record order; discard duplicate records globally |
| `UPPER`, `LOWER`, `XLATE`, `TRANSLATE` | Case conversion; XLATE UPPER or LOWER |
| `LOCATE`, `NLOCATE` | Select or reject records containing /text/ |
| `FIND`, `NFIND` | Select or reject record prefixes |
| `TAKE`, `DROP` | [FIRST or LAST] count |
| `COUNT` | LINES (default), BYTES/CHARS, WORDS |
| `CHOP` | Column count or /delimiter/ |
| `STRIP` | BOTH, LEADING or TRAILING |
| `CHANGE` | /old/new/ (all occurrences) |
| `SPLIT`, `JOIN` | /delimiter/ |
| `DUPLICATE` | Number of additional copies of each record |
| `SPEC`, `SPECS` | Pairs: column range, NUMBER or /literal/; position or NEXT |
| `>`, `DISK` | Create FN FT [FM] (refuse overwrite) |
| `>>` | Append FN FT [FM] |
| `QUEUE`, `HOLE` | Append stack, or discard |

## 07 Reader, printer, punch and tape

[Usage notes and examples](HET.md)

| Format | Purpose and result |
| --- | --- |
| `SENDFILE fid TO userid` | Send text cards to a reader. |
| `RDRLIST` | List reader items. |
| `READCARD [fid]` | Read an eligible card file, optionally into CMS. |
| `QUERY {RDR\|PRT\|PUN}` | Inspect spool items. |
| `SPOOL PUNCH TO {userid\|OFF}` | Route punched cards to a reader or cancel routing. |
| `SPOOL {PUNCH\|PRINTER} {CLASS c\|HOLD\|NOHOLD\|COPIES n}` | Set output defaults. Copies range from 1 to 99. |
| `PUNCH text \| PRINT text` | Publish one or more cards or lines. Separate records with a literal vertical bar. |
| `READ queue [class]` | Read the next eligible spool file. |
| `HOLD id \| FREE id` | Hold or release an owned spool item. |
| `TRANSFER id userid` | Move a spool item to the recipient's reader. |
| `PURGE id` | Delete an owned spool file. |
| `DRAIN queue \| START queue` | Suspend or resume spool processing. |
| `TAPE {STATUS\|REWIND\|FSF\|FSR\|UNLOAD}` | Inspect, reposition or unload the mounted tape. |
| `TAPE UNPACK mode [( [TEXT or BINARY] [CHECK]]` | Restore named CMS members from CMSHET1. Use (CHECK for a dry run. See [examples](HET.md). |
| `TAPE READ [fid]` | Read the next tape file. |
| `EXEC HETUNZIP fm` | Run the supplied extraction EXEC. |

## 08 Language processors and linkage

[Usage notes and examples](ASSEMBLE.md)

| Format | Purpose and result |
| --- | --- |
| `ASSEMBLE fn [ASSEMBLE] [fm] [(kind [layout] [OUTPUT out [fm]]]` | Assemble one source. Kind is TEXT, TXT, IR, INTERPRETER or BOTH. Layout is FIXED, FREE or AUTO. |
| `CC fn [fm] [(GNU]` | Compile guest C90 into assembler source. Use the project C runtime. |
| `CC fn fm (CPP [MAP]` | Preprocess to an I member on the selected disk. |
| `CC fn fm (OBJECT [MAP]` | Write one COBJ unit for linking. |
| `CLINK output fm unit [unit ...] [ASM=name:arity] [(MAP]` | Link COBJ and optional fullword assembler helpers. MAP reports the layout without writing an executable. |
| `CRUN fn [fm [arguments]]` | Execute generated assembly with parsed command words in argc and argv. |
| `PLI fn [fm] [(option] \| PL1 fn [fm] [(option]` | Compile PL/I with ASM, ASSEMBLE, TEXT, BOTH, OBJECT or CALLABLE. |
| `PLILINK output unit [unit ...]` | Bind PLIOBJ members on A. Write ASSEMBLE and TEXT on A. |
| `FORTVS fn [fm] \| FORTRAN fn [fm] \| FORT77 fn [fm]` | Compile a FORTRAN member for the guest FORTRAN 77 runtime. |
| `COBOL fn [fm] \| COBOL72 fn [fm] \| FCOBOL fn [fm]` | Prepare a COBOL source deck for LOAD or RUN. |
| `LOAD name [name ...] [(TEXT\|TXT\|IR] [START]` | Load compatible objects. Use LOAD name (START to run immediately. |
| `LOADMOD name [fm]` | Load a saved CMS module. |
| `GENMOD [name [fm]]` | Save the loaded guest image as a module. |
| `MODUL name [fm] \| MODULE name [fm]` | Generate a module from the named TEXT deck when available. |
| `START [entry]` | Start the loaded image. Use START alone for interpreted COBOL and FORTRAN decks. |
| `RUN name [arguments]` | Resolve an EXEC, MODULE or TEXT program. Check for same-name EXEC files. |
| `EXEC name [arguments]` | Run a CMS EXEC using source detection. |
| `EXEC2 name [arguments]` | Select the EXEC2 interpreter. |
| `REXX name [arguments]` | Select the REXX interpreter. |

For `HELLO C A`, issue `CC HELLO A` and then `CRUN HELLO A`. Check the compiler result before running the program. For batch job steps see section 24.

## 09 XEDIT, panels and foreground tools

[Usage notes and examples](XEDIT.md)

| Format | Purpose and result |
| --- | --- |
| `XEDIT fn [ft [fm]] [(options] \| X fn [ft [fm]] [(options]` | Edit a member. Examples include NOPROF, WIDTH 120 and RECFM=V120. |
| `LOGINPANEL {NEW\|EDIT\|PREVIEW} [name [fm]]` | Create, edit or validate a login panel as MAIN. Default VMLOGIN A. |
| `PANELC name [fm] [AS target [fm]]` | Compile PANEL source to a STREAM member. |
| `PANELD name [fm] [AS target [fm]]` | Decode STREAM into new PANEL source. |
| `ISPF` | Enter the guest dialog environment. |
| `CICS RUN member [TO guest]` | Run an authorized application through the VSE region. |
| `CICS START transid [TO guest]` | Start a defined region transaction. |

### Registered aliases

| Alias | Equivalent command |
| --- | --- |
| `ACC [operands]` | Use the operands and restrictions of `ACCESS`. |
| `BROWSE [operands]` | Use the operands and restrictions of `TYPE`. |
| `COPYF [operands]` | Use the operands and restrictions of `COPYFILE`. |
| `DIRLIST [operands]` | Use the operands and restrictions of `FILELIST`. |
| `DISCARD [operands]` | Use the operands and restrictions of `ERASE`. |
| `EDIT [operands]` | Use the operands and restrictions of `XEDIT`. |
| `ER [operands]` | Use the operands and restrictions of `ERASE`. |
| `ESTATE [operands]` | Use the operands and restrictions of `STATE`. |
| `ESTATEW [operands]` | Use the operands and restrictions of `STATEW`. |
| `EXECMAP [operands]` | Use the operands and restrictions of `EXECLIST`. |
| `EXECSTAT [operands]` | Use the operands and restrictions of `EXECLIST`. |
| `FL [operands]` | Use the operands and restrictions of `FILELIST`. |
| `FLST [operands]` | Use the operands and restrictions of `FILELIST`. |
| `FORMAT [operands]` | Use the operands and restrictions of `CMSFORMAT`. |
| `L [operands]` | Use the operands and restrictions of `LISTFILE`. |
| `LISTDIR [operands]` | Use the operands and restrictions of `FILELIST`. |
| `LISTDS [operands]` | Use the operands and restrictions of `FILELIST`. |
| `LISTF [operands]` | Use the operands and restrictions of `LISTFILE`. |
| `MOREHELP [operands]` | Use the operands and restrictions of `HELP`. |
| `Q [operands]` | Use the operands and restrictions of `QUERY`. |
| `RDR [operands]` | Use the operands and restrictions of `RDRLIST`. |
| `REL [operands]` | Use the operands and restrictions of `RELEASE`. |
| `T [operands]` | Use the operands and restrictions of `TYPE`. |
| `XMITMSG [operands]` | Use the operands and restrictions of `TELL`. |
| `XRDR [operands]` | Use the operands and restrictions of `RDRLIST`. |

## 10 REXX instructions and ADDRESS

[Usage notes and examples](REXX-CONTROL.md)

| Format | Purpose and result |
| --- | --- |
| `name = expression` | Assign a scalar or compound variable. A stem default uses a trailing dot. |
| `SAY [expression]` | Write a terminal line. |
| `ARG template \| PULL template` | Parse uppercased arguments or input. |
| `PARSE [UPPER\|LOWER\|CASELESS] source template` | Parse ARG, PULL or other supported sources. PARSE ARG preserves case. |
| `PUSH expression \| QUEUE expression` | Place a line at the front or end of the data queue. |
| `DROP name ...` | Remove variable bindings. |
| `IF condition THEN clause [ELSE clause]` | Select one clause. Use a DO group for multiple statements. |
| `DO [count] \| DO FOREVER \| DO i = start TO end [BY step]` | Begin a group or controlled loop. |
| `DO WHILE condition \| DO UNTIL condition` | Test before or after a loop body. |
| `END [name]` | Terminate a group. |
| `ITERATE [name] \| LEAVE [name]` | Continue or leave a repetitive group. |
| `CALL routine [arg [,arg ...]]` | Call a routine and inspect RESULT on return. |
| `label: PROCEDURE [EXPOSE name ...]` | Start an internal routine with local variables and optional shared names. |
| `RETURN [expression]` | Return from a procedure. |
| `EXIT [expression]` | Terminate the EXEC. Use EXIT 0 for normal completion. |
| `SIGNAL label` | Transfer to a known label. |
| `INTERPRET expression` | Evaluate generated REXX clauses. |
| `NUMERIC DIGITS [n] \| NUMERIC FUZZ [n] \| NUMERIC FORM [form]` | Set arithmetic controls. Forms include SCIENTIFIC and ENGINEERING. |
| `NOP` | Execute an empty branch. |
| `ADDRESS [environment [expression]]` | Switch environments or direct a single command. Bare ADDRESS exchanges current and previous environments. |
| `ADDRESS VALUE expression` | Select the environment dynamically. |
| `ADDRESS env expression WITH OUTPUT STEM prefix.` | Capture lines in prefix.1 onward and their count in prefix.0. |
| `REGISTER ENVIRONMENT name language member scope [initial]` | Register C, PLI, ASM or REXX. Scope is TRANSIENT, RESIDENT or SYSTEM. |
| `QUERY ENVIRONMENT name` | Test visibility in the current call. |
| `UNREGISTER ENVIRONMENT name \| DROP ENVIRONMENT name` | Remove an eligible idle registration. |
| `ADDRESS RXENV 'EXEC name [args]'` | Invoke an EXEC through the guest control interface. |
| `RXREADY:` | Mark the REXX event boundary. C uses RXREADY(), PL/I uses CALL RXREADY and assembly uses an RXREADY label. |
| `PARSE [UPPER\|LOWER\|CASELESS] VAR name template` | Parse a named variable. |
| `PARSE VALUE expression WITH template` | Evaluate and split an expression. |
| `PARSE {ARG\|PULL\|SOURCE\|VERSION\|NUMERIC\|AUTHOR\|LINEIN\|EXTERNAL} template` | Choose the input to parse. |
| `LINEIN([file[,line[,count]]]) \| CHARIN([file[,position[,count]]])` | Read a line or characters. Positions start at one. |
| `LINEOUT(file[,text[,line]]) \| CHAROUT(file[,text[,position]])` | Write text. Omit text to close the named stream. |
| `CHARS(file) \| LINES(file)` | Report remaining characters or records. |
| `STREAM(file[,'S'])` | Report READY or UNKNOWN. |
| `STREAM(file,'C',action)` | Use OPEN, OPEN READ, OPEN WRITE, CLOSE, RESET, QUERY EXISTS or QUERY SIZE. OPEN WRITE REPLACE clears the file. |
| `OUTTRAP([stem])` | Select a capture stem and return the previous setting. Use OUTTRAP('OFF') to disable. |
| `DIAG(code[,arguments]) \| DIAGRC(code[,arguments])` | Issue a CMS diagnostic by hexadecimal code. DIAGRC includes the status prefix. |
| `SOCKET(operation[,arguments])` | Use an enabled TCP/IP service. See the TCPIP chapter for operation-specific arguments. |
| `RXENV(request)` | Pass a request to the guest service interface. |

### Arguments, results and environment functions

`PARSE ARG` preserves case. A comma in the template starts the next argument. Use `ARG()` to count supplied argument positions. A single CMS command tail can contain several words.

~~~rexx
/* REXX */
parse arg name
if name = '' then name = 'World'
say 'Hello' name
exit 0
~~~

`RXREGISTER(name,language,member,scope,initial)` registers a handler. Inside it, `RXCMD()` and `RXNAME()` identify the request and service. `RXWORD()` reads the service word and `RXSET(n)` stages its replacement. See [handler lifecycle](RXENV.md) for the resident entry point and the C, PL/I and assembler interfaces.

### Text and words

| Syntax | Result |
|---|---|
| ABBREV(long,short[,minimum]) | Prefix match with minimum abbreviation length |
| CENTER(text,n[,pad]), CENTRE(text,n[,pad]) | Center or crop to width |
| COMPARE(a,b[,pad]) | First differing character, zero if equal after padding |
| COPIES(text,n) | Repeat n times |
| DELSTR(text,start[,length]) | Remove characters |
| DELWORD(text,start[,count]) | Remove words and following blanks |
| FIND(text,phrase), WORDPOS(phrase,text[,start]) | First matching word number |
| INDEX(text,needle[,start]), POS(needle,text[,start]) | Forward search |
| LASTPOS(needle,text[,start]) | Backward search |
| INSERT(new,old[,position[,length[,pad]]]) | Insert a fixed or natural width |
| OVERLAY(new,old[,start[,length[,pad]]]) | Replace from start, default 1 |
| JUSTIFY(text,n[,pad]) | Spread padding between words |
| LEFT(text,n[,pad]), RIGHT(text,n[,pad]) | Fit to width |
| LENGTH(text), REVERSE(text) | Length or reversed string |
| SPACE(text[,n[,pad]]) | Normalize word gaps |
| STRIP(text[,option[,char]]) | Remove leading, trailing or both ends (L/T/B) |
| SUBSTR(text,start[,length[,pad]]) | Extract characters |
| SUBWORD(text,start[,count]) | Extract words preserving internal spaces |
| TRANSLATE(text[,out[,in[,pad]]]) | Uppercase or table substitution |
| VERIFY(text,reference[,option[,start]]) | First nonmember (N) or member (M) |
| WORD(text,n), WORDINDEX(text,n), WORDLENGTH(text,n), WORDS(text) | Word, position, length or count |
| XRANGE([first[,last]]) | Inclusive EBCDIC byte range with wraparound |

UPPER and LOWER remain available as local extensions.

### Bytes and conversions

BITAND, BITOR and BITXOR accept (first[,second[,pad]]). Without a pad
the longer operand keeps its unmatched bytes. C2X, X2C, B2X and X2B take
one argument. C2D and D2C take an optional byte width. X2D and D2X take
a hexadecimal digit width. Supplying width to C2D or X2D selects signed
interpretation. Negative decimal inputs require an explicit width.

### Numeric controls

ABS(x), SIGN(x), MAX(x,...), MIN(x,...), TRUNC(x[,places]),
FORMAT(x[,before[,after[,exponentWidth[,trigger]]]]) and RANDOM([min[,max[,seed]]]).
RANDOM(n) selects 0 through n. A seed restarts a JVM sequence inside the EXEC.
It does not reproduce an IBM generator's exact sequence.

DIGITS(), FUZZ(), FORM() and PARSE NUMERIC report the active settings.
Use NUMERIC DIGITS n, NUMERIC FUZZ n and NUMERIC FORM ENGINEERING or
SCIENTIFIC. Internal calls inherit and restore these settings. Defaults are
9, 0 and SCIENTIFIC. Precision is capped at 10000. Computations use Java
decimal arithmetic. Extreme exponents, rounding and output notation can
differ from IBM. FORMAT supports explicit exponential notation.

### Variables and context

DATATYPE(text[,option]) supports A B C D L M N S U W X. The C and D
checks inspect shift delimiters and byte pairs only. Full DBCS processing
is outside this single-byte emulator.
SOURCELINE([n]) provides source text or line count, USERID() the guest
account when supplied by CMS or TSO, and LINESIZE() the 80-column width.

VALUE(name[,newValue[,selector]]) returns the old value. In CMS the selector
is GLOBAL, SESSION or LASTING optionally followed by a group. GLOBAL shares
the in-memory table with GLOBALV in the default group. SESSION and LASTING
also write SESSION GLOBALV A or LASTING GLOBALV A, using an emulator-specific
file format. Only LASTING is restored at fresh login before PROFILE EXEC.
Existing files with incompatible headers are refused. The selectors require
a CMS context. The caller needs write access to A for file updates.

#### SYMBOL — test a variable name

Use `SYMBOL('MYVAR')` or `SYMBOL("MYVAR")` to test MYVAR itself. Without
quotes, `SYMBOL(myvar)` evaluates MYVAR first and tests its contents as a
name. Use that form only for intentional indirect lookup.

| Result | Meaning in this release |
| --- | --- |
| `LIT` | Valid variable name with no assigned value, including after DROP. |
| `VAR` | Assigned variable, including an empty string. |
| `BAD` | Invalid variable name according to the guest assignment grammar, such as `123ABC`. |

~~~rexx
/* REXX */
drop myvar
say symbol('MYVAR')    /* LIT */
myvar = ""
say symbol("MYVAR")    /* VAR */
myvar = 'OTHER'
drop other
say symbol(myvar)      /* LIT because OTHER is unassigned */
say symbol('MYVAR')    /* VAR */
drop myvar
say symbol('MYVAR')    /* LIT */
say symbol('123ABC')   /* BAD */
~~~

Run [SYMBOL EXEC](CMS/SYMBOL.EXEC) in CMS to try both forms.

## 11 EXECIO in ADDRESS CMS

[Usage notes and examples](EXECIO.md)

| Format | Purpose and result |
| --- | --- |
| `EXECIO count DISKR fn ft [fm] [first] (options` | Read disk records starting at the saved position or a one-based record. |
| `EXECIO count DISKW fn ft [fm] [first [format [length]]] (options` | Append by default or overwrite at an explicit record. |
| `EXECIO count {DISKR\|DISKW} dd [first] (options` | Resolve a FILEDEF binding. |
| `EXECIO count CARD (options` | Consume records from an eligible reader file. |
| `EXECIO count {PUNCH\|PRINT} (options` | Publish a spool item. Maximum widths are 80 and 132 respectively. |
| `EXECIO count CP (options STRING command` | Execute an authorized CP command. Zero suppresses capture. |

Use a count from 0 through 65536 or `*` for all available records. In `EXECIO * DISKR DEMO DATA A` the asterisk is the count. Specify an accessed disk for reproducible results.

| Option | Effect |
|---|---|
| STEM r. | r.0 is the count, r.1 through r.n hold the lines. A star write uses r.0. |
| VAR v | Transfer a single record with count 1. |
| STRING text | Use the rest of the command as one literal output record or CP command. Put it last. A final parenthesis belongs to the data. |
| FIFO, LIFO | Append to the stack or push each line to the front. Regular reads default to FIFO. Output consumes the stack from the front. |
| SKIP | Consume without delivering any lines. |
| FIND /text/, LOCATE /text/, AVOID /text/ | Stop on a case-sensitive prefix, substring or absent substring. Use another delimiter if needed. |
| ZONE a b | Restrict the search to inclusive columns. Use * for the last column. |
| MARGINS a b | Select columns for transfer after searching. |
| RECFM F or V, LRECL n | New CMS disk files only. Fixed records default to 80 and are padded. Existing attributes are protected. |
| TRUNC n | Emulator extension. Clip transferred text to n characters. Bare TRUNC on output uses the record or device width. |
| FINIS | Reset disk position or discard the unread remainder of the current reader file. |

Search returns the matching record and a second line containing the relative
count and, for DISKR, the absolute record number. Stack searches default to LIFO,
so the numbers come off first. STEM always receives the matching text first.
CARD reads one eligible spool file at a time and retains unused cards in the
current session. PUNCH and PRINT publish a job per nonempty call, respecting
routing, class, hold and copies. Their widths are 80 and 132. CP uses the
active session's authorization and reads the command from the queue if STRING is omitted.

~~~rexx
/* REXX */
address CMS 'EXECIO * DISKR DEMO DATA A (STEM rows. FINIS'
if rc <> 0 then exit rc
do i = 1 to rows.0
  say rows.i
end
address CMS 'EXECIO * CP (STEM reply. STRING QUERY NAMES'
exit rc
~~~

## 12 ADDRESS HOST

[Usage notes and examples](HOST.md)

| Format | Purpose and result |
| --- | --- |
| `DIR [pattern] [(STEM prefix.]` | List eligible upload names in sorted order. |
| `EXISTS [UPLOAD\|DOWNLOAD] filename` | Test a regular file. RC 8 indicates absence. |
| `UPLOAD fn ft fm [format] [REPLACE] filename` | Transfer to an eligible writable guest disk from the configured upload directory. |
| `DOWNLOAD fn ft fm [format] filename` | Publish to a new file under the configured download directory. |
| `MIGRATE DATES fm CHECK` | Count affected files and check available directory capacity without writing. |
| `MIGRATE DATES fm APPLY` | Apply estimated timestamps to missing values on one writable CMS disk. |
| `EXEC DATEMIG fm [CHECK\|APPLY]` | CMS wrapper, default CHECK. Install the supplied EXEC on the search path. |

Run `ADDRESS HOST 'MIGRATE DATES A CHECK'` first. A HOST upload grant does not confer migration authority. Only an authorized MAIN or OPERATOR can apply the change. See the [backup and verification procedure](README-0.82.4.md).

## 13 DOS/VSE, guest jobs and CICS

[Usage notes and examples](VSE/README.md)

| Format | Purpose and result |
| --- | --- |
| `SUBMIT name [JCL fm] TO guest` | Send a VSE job from authorized CMS storage. |
| `RECEIVE VSE [reader-id]` | Collect VSE output from the reader. |
| `QUERY VSE` | List accessible VSE guests. |
| `QUERY VTOC [guest] \| QUERY LISTCAT [guest]` | Inspect volume contents or catalog entries. |
| `QUERY JOBS [guest] \| QUERY PHASES [guest]` | Inspect job or phase inventory. |
| `JCL name \| GCL name \| TCL name` | Resubmit an installed job deck from the VSE console. |
| `RUN phase` | Execute an installed phase. |
| `CSOURCE name source \| CEXEC name text` | Store a C or EXEC member in the VSE guest library. |
| `CC name [(GNU]` | Build the local C phase or generate GNU output. |
| `CLIST name [type]` | Retrieve a library member. Default ASSEMBLE. |
| `CRUN phase` | Execute a linked C phase. |
| `PANELSRC name source` | Store multiline panel source. |
| `PANELGET name [PANEL\|STREAM] \| PANELLIST` | Inspect one member or list panel members. |
| `PANELC name [AS target] \| PANELD name [AS target]` | Compile or decode a local panel. |
| `CICS [guest]` | Enter the authorized region from the console. |
| `CEDA DEFINE PROGRAM(name) SOURCE(member)` | Register a program in the region. |
| `CEDA DEFINE MAPSET(name) STREAM(member)` | Bind a mapset. |
| `CEDA DEFINE TRANSACTION(id) PROGRAM(name) MAPSET(name)` | Associate a transaction, program and mapset. |
| `CEMT INQUIRE resource \| CEDA VIEW resource` | Inspect resources in the active region. |
| `START transid \| QUIT` | Invoke a defined transaction or leave the region. |

Use SUBMIT, RECEIVE and QUERY from CMS. Enter guest library commands at the VSE console and CEDA or CEMT inside CICS.

## 14 MVS operator console

[Usage notes and examples](MVS/README.md)

| Format | Purpose and result |
| --- | --- |
| `SUBMIT fn ft fm TO guest` | Submit from the authorized CMS sender. |
| `RECEIVE MVS guest jobid` | Collect the MVS report from CMS. |
| `IPL vdev` | Boot the assigned SYSRES from the MVS guest console. |
| `HELP [verb] \| CMDS` | Inspect the local command table. |
| `USERID \| TIME` | Display the guest owner or time. |
| `DISPLAY topic \| D topic` | Topics include IPLINFO, U, TS, TSO, CPU, M, MACHINES, AS, ASIDS, A, JOBS, JOB id, MONITOR, T and TIME. |
| `DEVSERV` | Display devices using D U. |
| `START task \| S task` | Start DEMO, IEFBR14, PTHREAD, MULTI or SHARED. |
| `SPAWN {PTHREAD\|MULTI\|SHARED} n` | Start 1 to 4 demonstration jobs subject to the active job limit. |
| `STATUS \| JOBS` | List jobs. |
| `CANCEL jobid \| C jobid \| STOP jobid \| P jobid \| FORCE jobid` | Request cancellation of an active numeric job ID. |
| `SETCPU n \| SET CPU=n` | Configure 1 to 4 simulated CPUs. |
| `SETSLICE n \| SET SLICE=n` | Select a quantum from 1 to 4096. |
| `MODIFY DISPATCH,CPU=n \| F DISPATCH,SLICE=n` | Change a dispatch setting. Both verbs accept both keys. |
| `MONITOR JOBNAMES \| STOPMN JOBNAMES` | Start or stop job-name monitoring. |
| `LOG [text] \| WRITLOG [text] \| WRITELOG [text]` | Read the console log or append a line. |
| `DUMP` | Return guest status and selected job fields. |
| `QUIESCE \| RESET RESUME` | Pause or resume dispatcher activity. |
| `Z EOD \| HALT EOD` | End an idle MVS system. Active jobs prevent shutdown. |

## 15 TSO/E session and profiles

[Usage notes and examples](MVS/TSO.md)

| Format | Purpose and result |
| --- | --- |
| `HELP [verb]` | List supported commands and references. |
| `USERID \| PROFILE \| TIME \| TERMINAL` | Show the signed-on TSO identity, account profile, time or screen geometry. |
| `QUERY {USERID\|SYSTEM\|TIME\|STORAGE\|RDR\|PRT\|PUN}` | Inspect guest information or spool queues. |
| `CP QUERY {USERID\|TIME\|SYSTEM}` | Use the restricted CP view available from TSO. |
| `LISTUSER [userid\|*]` | Inspect a profile. Other accounts require SPECIAL. |
| `ADDUSER userid [SPECIAL]` | Create a profile using the protected password prompt. |
| `ALTUSER userid {REVOKE\|RESUME\|SPECIAL\|NOSPECIAL\|PASSWORD}` | Change a TSO profile with SPECIAL. |
| `DELUSER userid` | Remove a profile while preserving administrative access. |
| `PASSWORD` | Change the current credential through the prompt. |
| `SUBMIT {DEMO\|MULTI\|SHARED\|IEFBR14}` | Submit a named demonstration job. |
| `STATUS \| OUTPUT jobid \| CANCEL jobid` | List visible jobs, inspect output or request cancellation. |
| `SEND userid text \| LISTBC \| RECEIVE` | Send a message, list broadcasts or collect an inbox item. |
| `TRANSMIT userid DATASET(dsname)` | Send records from a private data set. |
| `PRINTDS dsname` | Send a sequential data set to the guest printer. |
| `PRINT text \| PUNCH text` | Publish lines using the personal spool service. |
| `SPOOL device option [value] \| READ queue [class]` | Configure output or consume a spool file. |
| `HOLD id \| PURGE id \| DRAIN queue` | Hold, remove or suspend spool work. |
| `LOGOFF` | End the TSO login and return to the previous console. |

## 16 TSO/E data sets and foreground execution

[Usage notes and examples](MVS/SESSION.md)

| Format | Purpose and result |
| --- | --- |
| `ATTRIB key RECFM(format) LRECL(n)` | Define reusable F or V record attributes. |
| `ALLOC dsname [format length]` | Create a sequential data set using the compact form. |
| `ALLOC FI(dd) DA(dsname) {NEW\|SHR\|OLD\|MOD} [USING(key)]` | Bind a DD. SHR is read only. Explicit RECFM, LRECL and TRACKS may be supplied. |
| `LISTALC \| FREE FI(dd)` | Show or release session DD bindings. |
| `LISTDS [prefix] \| LISTCAT [prefix]` | List matching data sets. |
| `TYPE dsname \| BROWSE dsname \| EDIT dsname` | Display or edit records. |
| `WRITE dsname text \| APPEND dsname text` | Replace or extend a sequential data set. |
| `COPY source target \| RENAME source target` | Create a copy or change the data set name. |
| `SORT source target \| COMPARE source target` | Order records or compare two data sets. |
| `DELETE dsname` | Delete the specified data set. |
| `VSAM LISTCAT \| VSAM DEFINE cluster \| VSAM DELETE cluster` | List or administer the lab KSDS catalog. DEFINE uses a four-byte key at offset zero. |
| `VSAM PUT cluster record \| VSAM GET cluster key` | Store a record or retrieve it by key. |
| `VSAM SCAN cluster \| VSAM ERASE cluster key` | Read in key order or erase one record. |
| `ASM source [cluster]` | Execute assembler with an optional VSAM handle at DD 1. |
| `CC source target` | Compile guest C into the target assembler data set. |
| `CRUN target [arguments]` | Run compiled guest C with command operands. |
| `PANELC source [AS target] \| PANELD source [AS target]` | Compile a panel data set or decode a stream. |
| `ISPF` | Enter the menu interface. |
| `TSOLIB ACTIVATE dsname \| TSOLIB DEACTIVATE \| TSOLIB DISPLAY` | Select, clear or inspect the current library. |
| `TSOEXEC command` | Issue one TSO command without recursive TSOEXEC. |
| `EXEC dsname [args] \| REXX dsname [args]` | Invoke a REXX data set in the guest. |
| `EXECIO count {DISKR\|DISKW} dd [position] (STEM name. [FINIS]` | Use an allocated DD from TSO REXX. |

### Registered aliases

| Alias | Equivalent command |
| --- | --- |
| `ALLOCATE [operands]` | Use the operands and restrictions of `ALLOC`. |
| `CALL [operands]` | Use the operands and restrictions of `ASM`. |
| `CAN [operands]` | Use the operands and restrictions of `CANCEL`. |
| `DEL [operands]` | Use the operands and restrictions of `DELETE`. |
| `E [operands]` | Use the operands and restrictions of `EDIT`. |
| `EX [operands]` | Use the operands and restrictions of `EXEC`. |
| `LIST [operands]` | Use the operands and restrictions of `LISTDS`. |
| `LISTA [operands]` | Use the operands and restrictions of `LISTALC`. |
| `LISTC [operands]` | Use the operands and restrictions of `LISTCAT`. |
| `LISTD [operands]` | Use the operands and restrictions of `LISTDS`. |
| `LOADGO [operands]` | Use the operands and restrictions of `ASM`. |
| `OUT [operands]` | Use the operands and restrictions of `OUTPUT`. |
| `PDF [operands]` | Use the operands and restrictions of `ISPF`. |
| `REN [operands]` | Use the operands and restrictions of `RENAME`. |
| `RUN [operands]` | Use the operands and restrictions of `ASM`. |
| `ST [operands]` | Use the operands and restrictions of `STATUS`. |
| `SUB [operands]` | Use the operands and restrictions of `SUBMIT`. |
| `VIEW [operands]` | Use the operands and restrictions of `BROWSE`. |
| `XMIT [operands]` | Use the operands and restrictions of `TRANSMIT`. |

## 17 XEDIT command field

[Usage notes and examples](XEDIT.md)

| Format | Purpose and result |
| --- | --- |
| `TOP \| BOTTOM \| BOT` | Position at the top or bottom sentinel. |
| `NEXT [n] \| N [n] \| DOWN [n] \| DOW [n] \| UP [n] \| U [n]` | Move by records. |
| `FORWARD [n] \| F [n] \| BACKWARD [n] \| B [n]` | Move by editor pages. |
| `LEFT [n] \| RIGHT [n]` | Adjust the active column. |
| `LOCATE target \| LOC target \| L target \| FIND target` | Go to a number, point or search target. |
| `RLOCATE` | Repeat the previous search. |
| `CHANGE /old/new/ [count] [G] \| CH /old/new/ \| C /old/new/` | Replace text in the selected span. |
| `RCHANGE` | Repeat the previous substitution. |
| `INPUT text \| IN text \| I text` | Insert one line. |
| `ADD [n] \| A [n]` | Insert blank records. |
| `REPLACE text \| REP text \| R text` | Replace the current record. |
| `DELETE [n] \| DEL [n] \| D [n]` | Delete a span of records. |
| `DUPLICATE [n] \| DUP [n]` | Repeat a record. |
| `UPPERCASE [n] \| LOWERCASE [n] \| SORT [n]` | Transform a range of records. |
| `JOIN \| SPLIT [column]` | Join the following line or split a line at a column. |
| `PRESERVE \| RESTORE` | Save and retrieve editor settings. |
| `SET keyword value` | Set options such as CASE, RECFM, LRECL, INSERT, WIDTH and PF bindings. |
| `QUERY keyword \| Q keyword` | Display an editor property. |
| `EXTRACT /keyword/ \| EX /keyword/` | Return editor information to a macro. |
| `MSG text \| MESSAGE text \| EMSG text` | Set the message area. |
| `UNDO \| REDO` | Move through edit history. |
| `GET fid` | Insert records from another member. |
| `PREFIX line code ... \| PFX line code ...` | Apply prefix commands by record number. |
| `RESET` | Clear pending prefix work. |
| `CMS command \| COMMAND command` | Issue a guest-specific or routed command. |
| `MACRO name [args] \| RELOAD` | Run a macro or reload cached sources. |
| `CMDLINE \| EDIT \| OUTPUT [n]` | Select command input, editing or previous command output. |
| `NEXTFILE \| F2` | Rotate the buffer ring. |
| `SAVE [fid] \| S [fid]` | Save and remain in the editor. |
| `FILE [fid] \| FF [fid]` | Save and close. |
| `QUIT \| QQUIT` | Close a clean buffer or explicitly discard unsaved changes. |
| `HELP` | Show the editor's short command summary. |

## 18 REXX panel and dialog environments

[Usage notes and examples](PANELS.md)

| Format | Purpose and result |
| --- | --- |
| `ADDRESS PANEL 'CLEAR' \| ADDRESS PANEL 'RESET'` | Clear the dynamic panel definition. |
| `ATTR style attributes` | Define a reusable field style in ADDRESS PANEL. |
| `FIELD name row column length options [value]` | Define an input field. |
| `OUTPUT name row column length options text` | Add protected output. |
| `TEXT row column text \| TITLE row column text` | Place static text. |
| `KEY aid action` | Bind an attention key to an action. |
| `SET name value` | Change a panel field. |
| `SET RETURN DATA {stem.\|OFF}` | Select the output stem or disable the binding. |
| `LOAD name [fm] \| STREAM name [fm]` | Read a compiled stream. |
| `SAVE name [fm]` | Save the current panel as a stream. |
| `COMPILE name [fm] [AS target [fm]] \| DECODE name [fm] [AS target [fm]]` | Convert source and stream representations. |
| `SHOW \| DISPLAY` | Present a panel and collect its reply. |
| `ADDRESS ISPEXEC 'DISPLAY PANEL(name)' \| ADDRESS ISPF 'DISPLAY PANEL(name)'` | Display a dialog panel and return named fields. |

## 19 ADDRESS TCPIP

[Usage notes and examples](TCPIP.md)

| Format | Purpose and result |
| --- | --- |
| `CONNECT IPv4:port` | Open an allowed numeric endpoint and return a handle. |
| `SEND handle text \| SENDHEX handle hex` | Transmit bytes without appending a newline. |
| `RECV handle [count] \| RECVHEX handle [count]` | Receive up to count bytes. RC 4 denotes EOF. |
| `SHUTDOWN handle` | Close the output direction only. |
| `CLOSE handle` | Release the connection. |
| `XFER IPv4:port [text]` | Exchange one LF-terminated request and receive until EOF. |

## 20 Offline administration

[Usage notes and examples](MIGRATION.md)

| Format | Purpose and result |
| --- | --- |
| `vm-admin HELP \| vm-admin VERSION \| vm-admin NEW-ID` | Inspect the command set, report the stamp or generate an identifier. |
| `vm-admin CONSOLE stateDir` | Enter the offline console with CP stopped. |
| `vm-admin FORMAT kind serial units image` | Create a new volume. Do not format a disk to add timestamps. |
| `vm-admin REGISTER stateDir volume kind image` | Associate an existing physical image with a volume name. |
| `vm-admin SKELETON EXPORT stateDir file` | Export a configuration template for review. |
| `vm-admin SKELETON VALIDATE file` | Validate a template before planning. |
| `vm-admin SKELETON DIFF old new` | Compare two templates. |
| `vm-admin MIGPLAN old new plan` | Generate a plan for review. |
| `vm-admin MIGRATE CHECK stateDir [planOrDirectory]` | Validate the plan without committing it. |
| `vm-admin MIGRATE APPLY stateDir [planOrDirectory]` | Apply an approved configuration migration with CP stopped. |
| `vm-admin MIGRATE HISTORY stateDir` | Inspect previous operations. |
| `vm-admin MIGRATE ROLLBACK stateDir backupZip` | Restore the saved configuration after reviewing the archive. |
| `vm-admin MIGRATE EXTERNAL stateDir program` | Run a selected external converter offline. Verify the resulting configuration before IPL. |

Here `vm-admin` identifies the offline launcher. Use the launcher supplied for your installation. A VM configuration migration and a CMS file date backfill are separate operations.

## 21 Local administration console

[Usage notes and examples](CP.md)

| Format | Purpose and result |
| --- | --- |
| `LOGON userid` | Enter a guest session. |
| `OPERATOR \| SWITCH userid` | Return to the operator or select an online session. |
| `IMPORTTEXT name file` | Import a local text member in the current session. |
| `IMPORTASM name file \| IMPORTEXEC name file \| IMPORTXEDIT name file` | Copy host source into the corresponding file type on A. |
| `RUNASM path` | Run an assembler source from the host. |
| `PANEL [path]` | Open the local panel facility. |
| `FORMAT serial kind units path` | Initialize a volume. Use a new path only. |
| `REGISTER volume kind path` | Register a physical image. |
| `EXIT` | Leave the console. |

## 22 FILELIST command field

[Usage notes and examples](FILELIST.md)

| Format | Purpose and result |
| --- | --- |
| `QUIT \| QQUIT \| EXIT` | Close the file list. |
| `CMDLINE \| MSG text \| HELP` | Focus the command line, display a message or show key hints. |
| `SET PFnumber command` | Assign a FILELIST key, for example SET PF5 XEDIT. |
| `QUERY PF [number] \| OUTPUT` | Inspect keys or advance to the next output line. |
| `RESET \| REFRESH` | Clear pending prefixes or reread the directory. |
| `TOP \| BOTTOM` | Move to the first or last item. |
| `DOWN [n] \| NEXT [n] \| UP [n]` | Move by rows. |
| `FORWARD [n] \| BACKWARD [n]` | Move by pages. |
| `MACRO name [arguments]` | Run a directory macro. |
| `PFX row prefix` | Apply a prefix to a current file row. |
| `FLERASE fid \| FLTYPE fid` | Delete or display the specified file. |
| `FLCOPY fid * (target` | Copy a listed file to the target file ID. |
| `X fid \| XEDIT fid` | Open a file in the editor. |
| `CMS command \| COMMAND command` | Send a command to CMS. |

## 23 EXEC2 scripts

[Usage notes and examples](COMMAND-LINES.md)

| Format | Purpose and result |
| --- | --- |
| `&TYPE text \| SAY text` | Display a line after substitution. |
| `&name = value` | Assign a script variable. |
| `-label` | Mark a branch destination. |
| `&GOTO label \| SIGNAL label` | Transfer to a label. |
| `&IF condition action` | Execute an action conditionally. |
| `&ERROR action` | Specify error handling. |
| `&TRACE setting` | Accepted for compatibility. No trace output is generated. |
| `&EXIT [code] \| EXIT [code] \| RETURN [code]` | Terminate the script and report a return code. |

## 24 Batch language processors

[Usage notes and examples](MVS/README.md)

| Format | Purpose and result |
| --- | --- |
| `//step EXEC PGM=CC` | Translate C. Use CRUN for execution. See MVS/CBATCH.JCL. |
| `//step EXEC PGM=PLI` | Translate PL/I. Use PLIRUN for execution. See CMS/PLMVS.JCL. |
| `//step EXEC PGM={COBOL\|IGYCRCTL}` | Translate COBOL. Use COBRUN for execution. See CMS/COBMVS.JCL. |
| `//step EXEC PGM=FORTVS` | Translate FORTRAN. Use FORTRUN for execution. See CMS/F77M.JCL. |
| `// EXEC {CC\|PLI\|COBOL\|FORTVS},SOURCE=name` | Compile a VSE library member. See VSE/CBUILD.JCL and CMS/PLVSE.JCL. |
| `// EXEC LNKEDT,PHASE=name` | Link the VSE phase. |
| `// EXEC name` | Run the linked phase. See CMS/COBVSE.JCL and CMS/F77V.JCL. |

These are job steps. Retain the JOB card, input definitions and termination records from the named sample deck.

## CP administration extensions in 0.82.7

| Command | Purpose |
| --- | --- |
| CP GRANT userid QUERY HOST | Allow a private listing only. |
| CP REVOKE userid QUERY HOST | Withdraw listing permission immediately. |
| CP QUERY HOST [UPLOAD or DOWNLOAD] | Show assigned aliases for authorized guests. |
| CP MSG OPERATOR CLI HELP | List live commands for MAIN. |
| CP MSG OPERATOR CLI RELEASE | Show software version. |
| CP MSG OPERATOR CLI VERSION | Show configuration ID. |
| CP MSG OPERATOR CLI VOLUMES | List volumes with kind and unit count. |
| CP MSG OPERATOR CLI DISKS userid | List device mappings. |
| CP MSG OPERATOR CLI NEWDISK userid vdev serial [MiB] | Create and assign a fresh CMS disk. |

## Named HOST directories in 0.82.7

    CP DEFINE HOST {UPLOAD|DOWNLOAD} alias directory [PRIVATE|SHARED]
    CP SET HOST {UPLOAD|DOWNLOAD} alias {PRIVATE|SHARED}

MAIN may relay these through CP MSG OPERATOR. DEFINE preserves grants when
correcting a mapping. Review recipients before sharing or changing a path.

## 0.83.0 machine and guest commands

| Environment | Format | Operation |
|---|---|---|
| CP | `CP IPL vdev` | Read a private ESABOOT1 image from a mapped three-hex-digit FBA address. Starts the program in the current virtual machine. |
| CMS | `EXEC ALGINST alias` | Upload the shared files as MAIN, stopping at an existing target. |
| CMS | `ALGOL fn` | Run ALGOL MODULE. Read fn ALGOL A and create fn LISTING A and, on success, fn TEXT A. |
| CMS | `LOAD fn` | Resolve a deferred-length object with symbolic END via the TEXT search path. |
| CMS | `START` | Start the loaded program. |
| CMS | `RUN fn` | Load and start. An EXEC or MODULE with the same name takes precedence over TEXT. |
| CMS | `SUBMIT fn JCL fm TO userid` | Send a job to the authorized MVS user. |
| MVS JCL | `EXEC PGM=ALGMVS` | Execute a supplied STEPLIB module with SYSIN and SYSPRINT. |
| MVS JCL | `EXEC PGM=LOADER` | Bind the previous successful SYSLIN with the supplied runtime DD and execute. |

See [Guest programming](GUEST-830.md) and [ALGOL](ALGOL-830.md) for return codes, register use and examples.
