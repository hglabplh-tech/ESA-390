# ESA390 CMS User Guide and Compatibility Reference

CMS is an interactive guest environment hosted by the ESA390 CP.
This guide describes the implemented guest, not every command of IBM z/VM.
For low-level SVC 202 linkage and control blocks see [CMS.md](CMS.md).

## Logon and command environment

Log on with an assigned user ID and password in a connected 3270
session. CP owns virtual machines, attached devices and permissions;
CMS owns the user's accessed file modes and command environment.
Use CP before a CP command from CMS (for example CP QUERY USERID).
CMS, CP and TSO command namespaces are distinct. HELP COMMANDS shows
implemented commands; HELP MISSING/REFERENCE is not a promise that all
listed IBM commands are implemented. Use [command lines](COMMAND-LINES.md)
and [command index](COMMAND-INDEX.md).

## Minidisks and logical files

Use ACCESS to map a previously attached and formatted disk to a file
mode. Format only a new blank disk under the operator's direction:
CMSFORMAT overwrites its contents. A file identifier consists of name,
type and mode (FN FT FM). A typical workflow on an existing accessible
disk is:

```text
ACCESS 191 A
LISTFILE * * A
XEDIT EXAMPLE EXEC A
TYPE EXAMPLE EXEC A
COPYFILE EXAMPLE EXEC A BACKUP EXEC A
FILELIST
RELEASE A
```

FILELIST supplies a full-screen file browser; XEDIT edits records.
See [FILELIST](FILELIST.md), [XEDIT](XEDIT.md) and [key profiles](PF-PROFILES.md).
Use ERASE only when removal is intended. A read-only minidisk cannot
be modified by the command line, C or PIPE.

## EXECs and output capture

Create a member of type EXEC starting with a REXX comment. EXEC name
runs the member. Use ADDRESS CMS or ADDRESS CP explicitly. Results
can be sent to a named stem using WITH OUTPUT STEM; the .0 element is
the record count, and .1 onward contain the supplied output records.

```rexx
/* REXX */
address CP 'QUERY USERID' WITH OUTPUT STEM who.
if rc = 0 then say who.1
address CMS 'LISTFILE * * A' WITH OUTPUT STEM members.
if rc = 0 then do i = 1 to members.0
  say members.i
end
```

See [REXX return data](REXX-RETURN.md), [panel data](PANELS.md),
[DIAG](DIAG.md) and [CMS Pipelines](PIPE.md). The PIPE stage STEM also
works directly on REXX variables; command RC remains separate.

## Application development

| Task | ESA390 interface |
| --- | --- |
| Compile assembler | ASSEMBLE; LOAD; START or GENMOD |
| Compile C | CC and CRUN |
| Compile FORTRAN | FORTVS or FORTRAN; LOAD and START or RUN |
| Compile COBOL | COBOL or FCOBOL; LOAD and START or RUN |
| Compile panel stream | PANELC; PANELD for display |
| Run REXX | EXEC, with explicit ADDRESS environment |
| Network access | SOCKET in REXX, TCPCLIENT in PIPE, TCPIP FILE device in C |

Read [assembler](ASSEMBLE.md), [C90](C90.md), [FORTRAN](FORTRAN.md),
[COBOL](COBOL.md), [COBOL sequential files](COBOL-FILES.md), [panel compiler](PANEL-COMPILE.md), [C devices](C-DEVICES.md) and
[TCP/IP](TCPIP.md). These are guest interpreter/object formats, not
general binary compatibility guarantees for IBM language products.
The lab PANELDEMO command installs example members to a writable disk.

## IBM reference path

- [z/VM 7.4 CMS Commands and Utilities Reference (SC24-6260)](https://www.ibm.com/support/pages/zvm/library/740pdfs/74626003.pdf)
- [Entering CMS Commands](https://www.ibm.com/docs/en/zvm/7.4.0?topic=concepts-entering-cms-commands)
- [CP command in CMS](https://www.ibm.com/docs/en/zvm/7.3.0?topic=cc-cp)
- [CMS commands used with REXX](https://www.ibm.com/docs/en/zvm/7.2.0?topic=cms-commands-used-rexx-execs)
- [IBM EXECIO](https://www.ibm.com/docs/en/zvm/7.4.0?topic=commands-execio)
- [Official library (CMS Primer, CMS User's Guide, XEDIT and other publications)](https://www.ibm.com/support/pages/zvm/library/740pdfs.html)
- [IBM CMS Pipelines documentation index](https://www.ibm.com/support/pages/zvm/pipelines/index.html)

Use the IBM publications for full product syntax; consult ESA390's
release guides for the actual implemented subset and extensions.
