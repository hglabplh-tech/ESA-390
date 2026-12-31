# Command coverage in ESA/390 0.82.4

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[Command formats by environment](COMMANDS.md)

## 0.82.4 command supplement

The following scoped commands and EXECs supplement the historical command tables.

| Name or search term | Syntax and scope |
| --- | --- |
| SYSPROF | Automatic SYSPROF EXEC A at CP IPL. Edit on MAIN D. |
| AUTOLOG / AUTOLOGON | Only `ADDRESS CP 'AUTOLOG guest [TSO]'` is implemented in SYSPROF. Omit brackets. |
| TSO | `TSO MVSG SYSADM` in text mode or `TSO MVSG` in the GUI. |
| LISTFILE / LISTFILES | `LISTFILES * * A (ALLDATES` lists both timestamps. LABEL or DATE lists last change. |
| FILELIST | `FILELIST * * A (ALLDATES` or `EXEC FILELIST * * A (ALLDATES`. |
| MIGRATE DATES | `ADDRESS HOST 'MIGRATE DATES A CHECK'` previews. Replace CHECK with APPLY to write. |
| DATEMIG | `EXEC DATEMIG A CHECK` or `EXEC DATEMIG A APPLY` after installing the wrapper. |

See the [0.82.4 command guide](README-0.82.4.md) for options, permissions, return codes and recovery.

See [documentation](DOCUMENTATION.md) and [command lines](COMMAND-LINES.md) for operand restrictions, references and security boundaries. A handler means some functionality is implemented. An alias shares a handler. Reference-only names are not counted as executable. The index covers command names, not all operands, subcommands, optional products or external EXECs.

## CMS

148 supported spellings including 25 aliases in the alias table. 91 of 181 names in the reference inventory have a route.

| Verb | In reference inventory | Implementation |
|---|---|---|
| ACC | — | Alias of ACCESS |
| ACCESS | Yes | Handler |
| ACCESSMO | Yes | Reference only |
| AMSERV | Yes | Reference only |
| APPEND | — | Handler |
| ASMGEND | Yes | Reference only |
| ASSEMBLE | Yes | Handler |
| ASSGN | Yes | Reference only |
| BROWSE | Yes | Alias of TYPE |
| CATCHECK | Yes | Reference only |
| CC | — | Handler |
| CD | — | Handler |
| CICS | — | Handler |
| CLRSCRN | Yes | Handler |
| CMDCALL | Yes | Reference only |
| CMSBATCH | Yes | Reference only |
| CMSFORMAT | — | Handler |
| COBOL | — | Handler |
| COBOL72 | — | Handler |
| COMPARE | Yes | Handler |
| CONWAIT | Yes | Reference only |
| COPY | — | Handler |
| COPYAPP | — | Handler |
| COPYF | — | Alias of COPYFILE |
| COPYFILE | Yes | Handler |
| COUNT | — | Handler |
| CP | Yes | Environment prefix only |
| CREATE | Yes | Handler |
| CRUN | — | Handler |
| CSLGEN | Yes | Reference only |
| CSLLIST | Yes | Reference only |
| CSLMAP | Yes | Reference only |
| CSRBDICV | Yes | Reference only |
| CSRCMPEV | Yes | Reference only |
| DATE | — | Handler |
| DCSSGEN | Yes | Reference only |
| DEBUG | Yes | Reference only |
| DEFAULTS | Yes | Handler |
| DELETE | Yes | Handler |
| DEPRINT | Yes | Reference only |
| DESBUF | Yes | Handler |
| DEVTYPE | Yes | Handler |
| DIRATTR | Yes | Reference only |
| DIRLIST | Yes | Alias of FILELIST |
| DISCARD | — | Alias of ERASE |
| DISK | Yes | Handler |
| DLBL | Yes | Reference only |
| DOSGEN | Yes | Reference only |
| DOSLIB | Yes | Reference only |
| DOSLKED | Yes | Reference only |
| DRAIN | — | Handler |
| DROPBUF | Yes | Handler |
| DSERV | Yes | Reference only |
| EDIT | Yes | Alias of XEDIT |
| ER | — | Alias of ERASE |
| ERASE | Yes | Handler |
| ESERV | Yes | Reference only |
| ESTATE | Yes | Alias of STATE |
| ESTATEW | Yes | Alias of STATEW |
| ETRACE | Yes | Reference only |
| EXEC | Yes | Handler |
| EXEC2 | — | Handler |
| EXECDROP | Yes | Handler |
| EXECIO | Yes | REXX only |
| EXECLIST | — | Handler |
| EXECLOAD | Yes | Handler |
| EXECMAP | Yes | Alias of EXECLIST |
| EXECOS | Yes | Reference only |
| EXECSTAT | Yes | Alias of EXECLIST |
| EXECUPDT | Yes | Reference only |
| FCOBOL | — | Handler |
| FETCH | Yes | Reference only |
| FILE | — | Handler |
| FILEATTR | Yes | Handler |
| FILEDEF | Yes | Handler |
| FILELIST | Yes | Handler |
| FILESTCK | Yes | Handler |
| FIND | — | Handler |
| FINDSTAK | Yes | Handler |
| FINIS | Yes | Handler |
| FIXCENT | Yes | Reference only |
| FL | — | Alias of FILELIST |
| FLST | Yes | Alias of FILELIST |
| FLVIEW | — | Handler |
| FORMAT | Yes | Alias of CMSFORMAT |
| FORT77 | — | Handler |
| FORTRAN | — | Handler |
| FORTVS | — | Handler |
| FREE | — | Handler |
| GENCMD | Yes | Reference only |
| GENDIRT | Yes | Reference only |
| GENMOD | Yes | Handler |
| GENMSG | Yes | Reference only |
| GETFMADR | Yes | Handler |
| GLOBAL | Yes | Handler |
| GLOBALV | Yes | Handler |
| GRANT | Yes | Reference only |
| HELP | Yes | Handler |
| HELPCONV | Yes | Reference only |
| HOLD | — | Handler |
| ICONV | Yes | Handler |
| IDENTIFY | Yes | Handler |
| IMMCMD | Yes | Reference only |
| INCLUDE | Yes | Reference only |
| ISPF | — | Handler |
| L | — | Alias of LISTFILE |
| LABELDEF | Yes | Handler |
| LANGGEN | Yes | Reference only |
| LANGMERG | Yes | Reference only |
| LIST | — | Handler |
| LISTDIR | Yes | Alias of FILELIST |
| LISTDS | Yes | Alias of FILELIST |
| LISTF | — | Alias of LISTFILE |
| LISTFILE | Yes | Handler |
| LISTFILES | — | Handler |
| LISTIO | Yes | Handler |
| LKED | Yes | Reference only |
| LOAD | Yes | Handler |
| LOADLIB | Yes | Reference only |
| LOADMOD | Yes | Handler |
| LOGINPANEL | — | Handler |
| MACLIB | Yes | Reference only |
| MACLIST | Yes | Handler |
| MAKEBUF | Yes | Handler |
| MODMAP | Yes | Handler |
| MODUL | — | Handler |
| MODULE | — | Handler |
| MOREHELP | Yes | Alias of HELP |
| MOVEFILE | Yes | Handler |
| NAMEFIND | Yes | Handler |
| NAMES | Yes | Handler |
| NETDATA | Yes | Reference only |
| NETLCNVT | Yes | Reference only |
| NOTE | Yes | Handler |
| NUCXDROP | Yes | Handler |
| NUCXLOAD | Yes | Handler |
| NUCXMAP | Yes | Handler |
| OPTION | Yes | Reference only |
| OSRUN | Yes | Reference only |
| PANELC | — | Handler |
| PANELD | — | Handler |
| PARSECMD | Yes | Reference only |
| PEEK | Yes | Handler |
| PIPE | Yes | Handler |
| PIPMOD | Yes | Reference only |
| PL1 | — | Handler |
| PLI | — | Handler |
| PLILINK | — | Handler |
| PRELOAD | Yes | Handler |
| PRINT | Yes | Handler |
| PROGMAP | Yes | Handler |
| PSCREEN | Yes | Reference only |
| PSERV | Yes | Reference only |
| PUNCH | Yes | Handler |
| PURGE | — | Handler |
| PWD | — | Handler |
| Q | — | Alias of QUERY |
| QUERY | Yes | Handler |
| RDR | Yes | Alias of RDRLIST |
| RDRLIST | Yes | Handler |
| READ | — | Handler |
| READCARD | Yes | Handler |
| RECEIVE | Yes | Handler |
| REL | — | Alias of RELEASE |
| RELEASE | Yes | Handler |
| RELOCATE | Yes | Reference only |
| REN | — | Handler |
| RENAME | Yes | Handler |
| REPRINT | Yes | Reference only |
| RESERVE | Yes | Reference only |
| RETURN | Yes | Reference only |
| REVOKE | Yes | Reference only |
| REXX | — | Handler |
| RSERV | Yes | Reference only |
| RTNDROP | Yes | Reference only |
| RTNLOAD | Yes | Reference only |
| RTNMAP | Yes | Reference only |
| RTNSTATE | Yes | Reference only |
| RUN | Yes | Handler |
| SADT | Yes | Reference only |
| SAMGEN | Yes | Reference only |
| SAMPNSS | Yes | Reference only |
| SAVEFD | Yes | Handler |
| SEGGEN | Yes | Reference only |
| SEGMENT | Yes | Reference only |
| SENDFILE | Yes | Handler |
| SENTRIES | Yes | Handler |
| SET | Yes | Handler |
| SETKEY | Yes | Reference only |
| SETPRT | Yes | Reference only |
| SHRLDR | Yes | Reference only |
| SORT | Yes | Handler |
| SPOOL | — | Handler |
| SSERV | Yes | Reference only |
| STACK | — | Handler |
| STAG | Yes | Reference only |
| START | Yes | Handler |
| STATE | Yes | Handler |
| STATEW | Yes | Handler |
| STDEBUG | Yes | Reference only |
| STORMAP | Yes | Handler |
| SUBMIT | — | Handler |
| SUBPMAP | Yes | Handler |
| SVCTRACE | Yes | Reference only |
| SYNONYM | Yes | Handler |
| T | — | Alias of TYPE |
| TAPE | Yes | Handler |
| TAPEMAC | Yes | Reference only |
| TAPPDS | Yes | Reference only |
| TELL | Yes | Handler |
| TERSE | Yes | Reference only |
| TIME | — | Handler |
| TRACECTL | Yes | Reference only |
| TRANSFER | — | Handler |
| TXTLIB | Yes | Reference only |
| TYPE | Yes | Handler |
| UPDATE | Yes | Reference only |
| USERID | Yes | Handler |
| VALIDATE | Yes | Handler |
| VMFLKED | Yes | Reference only |
| VMFLOAD | Yes | Reference only |
| VMFMAC | Yes | Reference only |
| VMFPLC | Yes | Reference only |
| VMFPLC2 | Yes | Reference only |
| VMFPLCD | Yes | Reference only |
| VMFTXT | Yes | Reference only |
| VMLINK | Yes | Reference only |
| VMSIZE | Yes | Handler |
| VSCREEN | Yes | Reference only |
| WAKEUP | Yes | Reference only |
| WINDOW | Yes | Reference only |
| WRITE | — | Handler |
| X | — | Handler |
| XEDIT | Yes | Handler |
| XMITMSG | Yes | Alias of TELL |
| XRDR | Yes | Alias of RDRLIST |
| YDISK | Yes | Reference only |
| ZAP | Yes | Reference only |

## TSO

75 supported spellings including 19 aliases in the alias table. 29 of 41 names in the reference inventory have a route.

| Verb | In reference inventory | Implementation |
|---|---|---|
| ADDUSER | — | Handler |
| ALLOC | — | Handler |
| ALLOCATE | Yes | Alias of ALLOC |
| ALTUSER | — | Handler |
| APPEND | — | Handler |
| ASM | — | Handler |
| ATTRIB | Yes | Handler |
| BROWSE | — | Handler |
| CALL | Yes | Alias of ASM |
| CAN | — | Alias of CANCEL |
| CANCEL | Yes | Handler |
| CC | — | Handler |
| COMPARE | — | Handler |
| COPY | — | Handler |
| CRUN | — | Handler |
| DEL | — | Alias of DELETE |
| DELETE | Yes | Handler |
| DELUSER | — | Handler |
| DRAIN | — | Handler |
| E | — | Alias of EDIT |
| EDIT | Yes | Handler |
| END | Yes | Reference only |
| EX | — | Alias of EXEC |
| EXEC | Yes | Handler |
| EXECIO | — | REXX only |
| EXECUTIL | Yes | Reference only |
| FREE | Yes | Handler |
| HELP | Yes | Handler |
| HOLD | — | Handler |
| ISPF | — | Handler |
| LINK | Yes | Reference only |
| LIST | — | Alias of LISTDS |
| LISTA | — | Alias of LISTALC |
| LISTALC | Yes | Handler |
| LISTBC | Yes | Handler |
| LISTC | — | Alias of LISTCAT |
| LISTCAT | Yes | Handler |
| LISTD | — | Alias of LISTDS |
| LISTDS | Yes | Handler |
| LISTUSER | — | Handler |
| LOADGO | Yes | Alias of ASM |
| LOGOFF | Yes | Terminal command |
| LOGON | Yes | Reference only |
| MVSSERV | Yes | Reference only |
| OUT | — | Alias of OUTPUT |
| OUTDES | Yes | Reference only |
| OUTPUT | Yes | Handler |
| PANELC | — | Handler |
| PANELD | — | Handler |
| PASSWORD | — | Handler |
| PDF | — | Alias of ISPF |
| PRINT | — | Handler |
| PRINTDS | Yes | Handler |
| PROFILE | Yes | Handler |
| PROTECT | Yes | Reference only |
| PUNCH | — | Handler |
| PURGE | — | Handler |
| QUERY | — | Handler |
| RACONVRT | Yes | Reference only |
| READ | — | Handler |
| RECEIVE | Yes | Handler |
| REN | — | Alias of RENAME |
| RENAME | Yes | Handler |
| REXX | — | Handler |
| RUN | Yes | Alias of ASM |
| SEND | Yes | Handler |
| SMCOPY | Yes | Reference only |
| SMFIND | Yes | Reference only |
| SMPUT | Yes | Reference only |
| SORT | — | Handler |
| SPOOL | — | Handler |
| ST | — | Alias of STATUS |
| STATUS | Yes | Handler |
| SUB | — | Alias of SUBMIT |
| SUBMIT | Yes | Handler |
| TERMINAL | Yes | Handler |
| TEST | Yes | Reference only |
| TIME | Yes | Handler |
| TRANSMIT | Yes | Handler |
| TSOEXEC | Yes | Handler |
| TSOLIB | Yes | Handler |
| TYPE | — | Handler |
| USERID | — | Handler |
| VIEW | — | Alias of BROWSE |
| VSAM | — | Handler |
| WRITE | — | Handler |
| XMIT | — | Alias of TRANSMIT |

## MVS console

33 supported spellings including 0 aliases in the alias table. 18 of 63 names in the reference inventory have a route.

| Verb | In reference inventory | Implementation |
|---|---|---|
| ACTIVATE | Yes | Reference only |
| C | — | Handler |
| CANCEL | Yes | Handler |
| CHNGDUMP | Yes | Reference only |
| CMDS | Yes | Handler |
| CONFIG | Yes | Reference only |
| CONTROL | Yes | Reference only |
| D | — | Handler |
| DEVSERV | Yes | Handler |
| DISPLAY | Yes | Handler |
| DUMP | Yes | Handler |
| DUMPDS | Yes | Reference only |
| F | — | Handler |
| FORCE | Yes | Handler |
| HALT | Yes | Handler |
| HELP | — | Handler |
| IOACTION | Yes | Reference only |
| IPL | — | Handler |
| JOBS | — | Handler |
| LIBRARY | Yes | Reference only |
| LOG | Yes | Handler |
| LOGOFF | Yes | Reference only |
| LOGON | Yes | Reference only |
| MODE | Yes | Reference only |
| MODIFY | Yes | Handler |
| MONITOR | Yes | Handler |
| MOUNT | Yes | Reference only |
| P | — | Handler |
| PAGEADD | Yes | Reference only |
| PAGEDEL | Yes | Reference only |
| QUIESCE | Yes | Handler |
| REPLY | Yes | Reference only |
| RESET | Yes | Handler |
| ROUTE | Yes | Reference only |
| S | — | Handler |
| SEND | Yes | Reference only |
| SET | Yes | Handler |
| SETALLOC | Yes | Reference only |
| SETAPPC | Yes | Reference only |
| SETAUTOR | Yes | Reference only |
| SETCEE | Yes | Reference only |
| SETCON | Yes | Reference only |
| SETCPU | — | Handler |
| SETETR | Yes | Reference only |
| SETGRS | Yes | Reference only |
| SETGTZ | Yes | Reference only |
| SETHS | Yes | Reference only |
| SETICSF | Yes | Reference only |
| SETIOS | Yes | Reference only |
| SETLOAD | Yes | Reference only |
| SETLOGR | Yes | Reference only |
| SETLOGRC | Yes | Reference only |
| SETMF | Yes | Reference only |
| SETOMVS | Yes | Reference only |
| SETPROG | Yes | Reference only |
| SETRRS | Yes | Reference only |
| SETSLICE | — | Handler |
| SETSMF | Yes | Reference only |
| SETSMS | Yes | Reference only |
| SETSSI | Yes | Reference only |
| SETUNI | Yes | Reference only |
| SETXCF | Yes | Reference only |
| SLIP | Yes | Reference only |
| SPAWN | — | Handler |
| START | Yes | Handler |
| STATUS | — | Handler |
| STOP | Yes | Handler |
| STOPMN | Yes | Handler |
| SWAP | Yes | Reference only |
| SWITCH | Yes | Reference only |
| TIME | — | Handler |
| TRACE | Yes | Reference only |
| UNLOAD | Yes | Reference only |
| USERID | — | Handler |
| VARY | Yes | Reference only |
| WRITELOG | Yes | Handler |
| WRITLOG | Yes | Handler |
| Z | — | Handler |
