# ESA/390 0.65.0 command reference

[CP code pages and UTF-8 file storage](CODEPAGE.md)

[Full-screen FILELIST and CP user commands](FILELIST.md)

[CMS, CP and MVS command lines](COMMAND-LINES.md) · [Command index](COMMAND-INDEX.md)

[Editor, session ports and portable images](RELEASE-0.51.md)

## Boot and shutdown

From the extracted esa390 directory run `sh start.sh`. To select a state directory for each launch, put its absolute path in ~/.esa390/state-dir.txt or supply the same option each time.

    sh start.sh --state-dir "$HOME/Virtual Machines/ESA390"

An empty folder creates a new lab. To move a machine, copy the stopped system or extract shutdown.zip into a new empty folder. See [recovery](STATE.md) and [build instructions](BUILD.md).

| Operator command | Purpose |
|---|---|
| POWER ON | Run startup checks |
| IPL 249 | Load CP and lock the selected directory |
| STATUS | Display the machine state |
| QUERY STATE | Show the path and the last saved generation while CP is running |
| PASSWORD MAIN | Initialize MAIN. Enter the password in the separate prompt |
| PASSWORD OPERATOR | Initialize interactive operator access. The command service also works without this login |
| CP PASSWORD MAIN / CP PASSWORD OPERATOR | Equivalent initial setup at the trusted operator console |
| LOGIN MAIN | Open the sign-on screen with the user ID filled in |
| START SCREEN 5 | Open five independent login windows. Valid counts range from 1 to 30 |
| NET3270 START 3270 | Listen on loopback. See [controller settings](EXTENSIONS.md#controller) for LAN access |
| NET3270 STATUS or NET3270 STOP | Check the port or disconnect network terminals |
| SYSTEM RESET | Stop CP and prepare for IPL |
| POWER OFF or SHUTDOWN | Stop CP and write shutdown.zip after IPL. Wait for completion |
| EXIT | Exit the text console |

## Messages and operator requests

| CMS command | Result |
|---|---|
| MSG DEV Please call | Deliver directly to an attached, non-minimized terminal |
| CP MSG DEV Test | Send directly to CP, including from the XEDIT command field |
| NOTE DEV Call tomorrow | Leave a persistent note even when DEV is offline |
| RECEIVE NOTE | Retrieve and remove incoming notes |
| MSG OPERATOR QUERY NAMES | As MAIN, ask for the signed-on users |
| CP MSG OPERATOR QUERY USERID | Verify the command service. MAIN receives OPERATOR as the result |
| MSG OPERATOR FORCE USER DEV | Force DEV offline with the necessary rights. Unsaved changes are lost |
| MSG OPERATOR MSG ALL Maintenance in 10 minutes | Broadcast an announcement. No shutdown is scheduled |
| RECEIVE MSG | Retrieve operator replies, broadcasts and ordinary text addressed to the interactive operator |
| SET SMSG ON or SET SMSG OFF | Enable or disable program messages. Reception defaults to OFF. Sending remains available |
| SMSG DEV STATUS | Queue a program message if the recipient accepts SMSG |
| RECEIVE SMSG | Read and clear program messages |
| SMSG SYSLOG ALL 100 | With permission, place the latest 100 log records in the reader |
| QUERY RDR then READ RDR L | Inspect the reader and read its oldest available class L file |

Direct MSG covers the existing screen. Enter advances through pages and messages before restoring the underlying panel. It never submits that panel. Background jobs keep running. Direct messages have no second copy in RECEIVE MSG. A missing screen returns `DEV not logged on at a terminal`. Window attachment cannot establish physical presence. Each terminal accepts up to 32 messages of up to 4096 characters each.

Count SYSLOG entries containing `DIRECT TO=`. Each includes UTC time, sender, target and status. DELIVERED indicates acceptance by the terminal, OFFLINE an unavailable recipient and FULL an exhausted queue. Do not count the generic MSG command record again. The log excludes message text. See [logging](IO-SYSLOG.md).

### OPERATOR exception

Authorized commands run independently of interactive operator sign-on. Ordinary service requests return RC 0 with a result or RC 8 with an error and queue a copy for RECEIVE MSG. Password and login-panel commands have special responses. SMSG OPERATOR is disabled. A user without transport rights can send plain text to an online operator. Such text does not execute.

Example for MAIN with an unused ID in a fresh lab

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV ABC
    MSG OPERATOR PASSWORD DEV
    MSG OPERATOR GRANT DEV MSG OPERATOR
    MSG OPERATOR GRANT DEV QUERY USERS VIA MSG

DEV can now issue `MSG OPERATOR QUERY USERS`. MAIN can revoke the operation using `MSG OPERATOR REVOKE DEV QUERY USERS VIA MSG`, then remove the route using `MSG OPERATOR REVOKE DEV MSG OPERATOR`. See [privileges](PRIVILEGES.md), [EPROP](EPROP.md) and [CP](CP.md).

## Guest commands

| Environment | Command | Purpose |
|---|---|---|
| CMS | LIST FILES A1 or LIST FILES P1 | List private or shared files |
| CMS | CD B1 then PWD | Change and display the active disk |
| CMS | FILE LIST A | Open the interactive directory. Prefix a file with COPY * (COPY1 DATA B) |
| CMS | XEDIT TEST DATA A | Edit text. F2 selects text, F4 commands, F6 saves, F12 saves and exits |
| XEDIT | C or paired CC | Mark one line or a block. F inserts after the target, P before. I with a source inserts after, I alone adds blank lines |
| CMS | PRINT3270 | Send the text screen to the printer queue. Inspect with QUERY PRT and READ PRT |
| CMS or TSO | EXEC GRAPH | Draw the example and press Enter to return |
| CMS | CC CDEMO A then CRUN CDEMO A | Compile and run the sample with the integrated compiler |
| VSE | CC CALLC then RUN CALLC | Compile, link and execute a stored C member |
| MVS TSO | CC MAIN.C MAIN.ASM then CRUN MAIN.ASM | Build and execute a private C program. See [C90](C90.md) |
| CMS | LOGOFF | End the session |
| MVS guest | IPL 250 | Boot the installed guest at this address |
| MVS guest | S PTHREAD or SPAWN PTHREAD 2 | Run one mixed task job or submit two separate jobs |
| Operator | TSO MVSG | Open sign-on for an active MVS guest |
| TSO | ISPF | Open the menu. Use 1 for browse, 2 for edit, 3.4 for data sets, 6 for commands and PF3 to return |
| CMS | CICS RUN member or CICS START txid | [DOS/VSE execution](CICS-C.md) |
| CMS | CICSDEMO STATUS or CICSDEMO DEMO | Inspect the teaching region or invoke the sample transaction |

## Further references

- [CMS and XEDIT](CMS-GRID.md), [macros](XEDIT.md), [transfer](TRANSFER.md), [tapes](HET.md)
- [Assembler and binding](ASSEMBLE.md), [SVC](SVC.md), [object decks](docs/OBJECT-DECK.md)
- [REXX and 3270](REXX-3270.md), [panel syntax](PANEL-STREAM.md), [attributes](PANEL-ATTRIBUTES.md)
- [VSE](VSE/README.md), [VSAM](VSAM.md), [EXEC CICS and return codes](CICS/COMMANDS.md)
- [MVS installation](MVS/README.md), [TSO accounts](MVS/TSO.md), [ISPF](MVS/SESSION.md)
- [Maintenance](MAINTENANCE.md), [source index](SOURCES.md)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## CMS ICONV

    ICONV fn ft fm outfn outft outfm (FROMCODE IBM-037 TOCODE IBM-1047

Creates a new variable-record text file. Specify both file IDs in full.
See [code pages](CODEPAGE.md#convert-an-existing-cms-text-file) for aliases and limits.
