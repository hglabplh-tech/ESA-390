# ESA390 0.82.4 services

## Operator startup in 0.82.4

The temporary OPERATOR session executes SYSPROF EXEC A on its dedicated
disk at IPL. MAIN can edit the same file with XEDIT SYSPROF EXEC D.
Only the automatically invoked profile receives the AUTOLOG handler.

| REXX in SYSPROF | Meaning |
| --- | --- |
| `ADDRESS CP 'AUTOLOG VSE'` | Start the installed VSE guest disconnected. |
| `ADDRESS CP 'AUTOLOG MVSG'` | IPL the MVS guest from its configured address. |
| `ADDRESS CP 'AUTOLOG MVSG TSO'` | Optional MVS-only keyword. Personal TSO login remains separate. |

Use the installed guest IDs. AUTOLOGON is not a supported alias.
Check CP QUERY NAMES after IPL. DSC is the expected disconnected state.
See the [profile example](CMS/SYSPROF.EXEC) and [0.82.4 command guide](README-0.82.4.md).

## SYSTEM scheduling

A busy SYSTEM registration queues simultaneous top-level ADDRESS commands
by order of admission under the registry monitor. Each caller waits for its
own output and RC. The head caller runs in its original session. Waiting
releases the registry monitor. Other services continue independently.
A thrown handler error returns RC 24 unless it supplies its own RC.
The next ticket is then eligible. There is no queue timeout or persistent spool.
An interrupted wait, shutdown cancellation, a nested call that would block,
recursive use, DROP while busy and busy private handlers still return RC 12.
See [registration](RXENV.md) and [tests](test/esa390/services_test.clj).

## Operator startup

Back up VM state and shut down the old CP cleanly. No version stamp change
is needed from 0.82.2. Only a real CP IPL provisions the disk and runs
the profile. Opening the offline CLI does neither.

On first IPL CP creates a dedicated 2048-block FBA image in the state directory.
OPERATOR normally owns 191 (A). MAIN gets a direct RW mapping at 194 (D).
If the operator already has a disk at 191, CP preserves it and allocates
a separate address, normally 194 (D on interactive OPERATOR). During startup
the dedicated disk always appears as A in the temporary OPERATOR session.
If MAIN 194 is occupied, the first available alternative from 196 through
1FF is used as D. The selected virtual addresses are recorded as
:sysprof-owner and :sysprof-link in cp.edn. Ordinary LINK remains read only.
Keep MAIN trusted. Editing this disk changes code executed with operator authority.

After IPL, sign on as MAIN and enter XEDIT SYSPROF EXEC D. Save a reviewed
REXX profile or upload [the sample](CMS/SYSPROF.EXEC) in TEXT mode to D.
The sample is not automatically activated. Check your actual guest names first.

    /* REXX */
    address CP 'AUTOLOG VSE'
    say 'VSE RC' rc
    address CP 'AUTOLOG MVSG TSO'
    say 'MVS RC' rc
    exit rc

The next IPL reads only SYSPROF EXEC A on the dedicated disk. No fallback
search on other disks occurs. The operator console displays output and RC.
Missing profile means normal startup. Errors leave CP available for repair.
Successful guest starts are not rolled back. Rename the file to disable it.

AUTOLOG here is a local extension limited to the startup EXEC and installed
VSE and MVS users. It creates disconnected guest sessions. MVS performs
IPL from its configured address. TSO is available through the running MVS
guest, with the usual personal login and existing profiles. No automatic
TSO user login or credentials are provided. See [TSO setup](MVS/TSO.md).
The temporary operator session ends when the profile returns. Register
startup services as SYSTEM if they must survive this session.

## File directory times

    LISTFILES * * A (ALLDATES
    LISTFILE SYSPROF EXEC D (LABEL
    FILELIST * * A (ALLDATES
    EXEC FILELIST * * D (ALLDATES

Use LABEL or DATE for last change only. ALLDATES shows last change and
creation in UTC with second resolution. The optional closing parenthesis is
accepted. The dated screen uses shorter prefix fields. The default listing
still returns plain file IDs for scripts. EXEC FILELIST uses the installed
CMS FILELIST EXEC. Interactive FILELIST works without installing the EXEC.

New writes store epoch milliseconds in EDN metadata on the CPFS directory
in the same generation as the contents. Rewrites retain creation, renames
keep both dates, copies to a new name get new dates, and erase removes the
entry. Existing files show dashes for missing dates. See [HOST date migration](HOST.md).
A rewrite cannot recover an unknown creation date. A tilde marks a backfilled estimate. Metadata consumes
directory capacity. Keep backups before using older writers.

IBM CMS records the last update on minidisks. Its creation date belongs
to file pools. The minidisk creation time here is an emulator extension.
ALLDATES does not collect last-reference dates.
See [IBM CMS file information](https://www.ibm.com/docs/en/zvm/7.2.0?topic=system-what-file-information-does-cms-maintain)
and [IBM CMS Application Development Guide](https://publib.boulder.ibm.com/epubs/pdf/hcsd0c00.pdf#page=156).
