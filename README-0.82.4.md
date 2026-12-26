# ESA/390 0.82.4 | Operator and CMS command guide

This guide covers the new date migration command and the startup and
directory commands carried forward from 0.82.3. Commands in the console
examples are entered one line at a time. Lines beginning with ADDRESS
belong in a REXX EXEC. Replace VSE, MVSG and SYSADM with your local IDs.

## Choose the right interface

| Task | Where to enter it | Example |
| --- | --- | --- |
| Find the state directory | Local operator console before LOGIN | `QUERY STATE` |
| Transfer a Mac file | Trusted local console after LOGIN MAIN | `UPLOAD SYSPROF EXEC D TEXT CMS/SYSPROF.EXEC` |
| Start a guest at IPL | SYSPROF EXEC only | `ADDRESS CP 'AUTOLOG MVSG TSO'` |
| List active VMs | MAIN | `CP QUERY NAMES` |
| Inspect the running MVS guest | Reconnected MVS console | `D IPLINFO` |
| Sign on to TSO | Local text console | `TSO MVSG SYSADM` |
| Inspect file dates | CMS | `LISTFILES * * A (ALLDATES` |
| Preview date migration | CMS REXX | `ADDRESS HOST 'MIGRATE DATES A CHECK'` |
| Commit date migration | CMS REXX | `ADDRESS HOST 'MIGRATE DATES A APPLY'` |

## 1. Backfill missing CMS dates

This optional command modifies CPFS directory metadata on one accessed
writable FBA minidisk. Existing disks remain readable without backfilling.
It does not migrate the VM version, convert a disk image or change an
MVS or VSE volume. Back up the state directory with CP stopped before APPLY.

Sign on as MAIN or OPERATOR with HOST enabled and the caller listed in
the HOST policy. A HOST UPLOAD grant alone cannot authorize migration.
The command accepts an accessed mode A through Z with an optional 1 suffix.
Supply CHECK or APPLY explicitly. Wildcards are rejected.

~~~rexx
/* REXX - preview only */
address HOST 'MIGRATE DATES A CHECK' with output stem report.
code = rc
if code = 0 then say report.1
exit code
~~~

After reviewing the count, run the following in a separate EXEC.

~~~rexx
/* REXX - update only missing timestamps */
address HOST 'MIGRATE DATES A APPLY'
exit rc
~~~

Alternatively use the supplied [DATEMIG.EXEC](CMS/DATEMIG.EXEC).
Start the local text console in the project directory and log in as MAIN.
If the file already exists, inspect it before replacing it.

~~~text
UPLOAD DATEMIG EXEC A TEXT CMS/DATEMIG.EXEC
EXEC DATEMIG A CHECK
EXEC DATEMIG A APPLY
EXEC DATEMIG A CHECK
LISTFILES * * A (ALLDATES
~~~

The wrapper defaults to CHECK when the second argument is omitted.
Repeat per writable disk. For example, use EXEC DATEMIG B CHECK first.
Use the owner's writable mode for a read-only link. Avoid processing
the same physical disk through multiple aliases.

| Example summary | Interpretation |
| --- | --- |
| DISK A FILES 123 PENDING 121 | 121 files lack at least one date. CHECK writes nothing. |
| DISK A FILES 123 UPDATED 121 | APPLY rescanned the disk and wrote a new generation. |
| DISK A FILES 123 UPDATED 0 | All dates were present. No generation was written. |

Counts refer to files. CHECK does not reserve space or lock the disk
until APPLY. RC 0 includes zero updates. RC 12 indicates a policy or
disk restriction, 16 incorrect syntax, 24 another I/O failure and 28
insufficient space. See [HOST](HOST.md) for all return codes.

## 2. Read timestamps

~~~text
LISTFILE SYSPROF EXEC D (LABEL
LISTFILES * * A (DATE
LISTFILES * * A (ALLDATES
FILELIST * * A (ALLDATES
EXEC FILELIST * * D (ALLDATES
~~~

LABEL and DATE show last change. ALLDATES also shows creation.
Times are UTC. A closing parenthesis is optional. The plain form
preserves the original file IDs for scripts. EXEC FILELIST requires
[FILELIST.EXEC](CMS/FILELIST.EXEC) in the CMS search path.

Dashes mean unknown. A leading tilde marks an estimate derived from
the migration time. A known last update may precede an estimated creation
time. After SAVE the update becomes a measured time. The estimated
creation time retains its tilde. No last-reference timestamp is collected.

## 3. Install the system profile

At CP IPL the supervisor provisions a dedicated FBA disk. The temporary
OPERATOR session accesses it as A. MAIN normally sees the same disk as
194 D with write access. If OPERATOR 191 already belongs to an unrelated
disk it is preserved. In that case the interactive OPERATOR sees the
profile disk as D. The selected virtual addresses are recorded in cp.edn
under :sysprof-owner and :sysprof-link. Do not format existing disks.

Anyone who can edit this file controls startup code running as OPERATOR.
Review [SYSPROF.EXEC](CMS/SYSPROF.EXEC) and check your guest IDs first.
The supplied sample assumes installed guests VSE and MVSG. If the machine
is already running, skip POWER ON and IPL 249. For a fresh console use

~~~text
POWER ON
IPL 249
LOGIN MAIN
LISTFILES SYSPROF EXEC D
~~~

If the file is absent, use the local console from the project directory.

~~~text
UPLOAD SYSPROF EXEC D TEXT CMS/SYSPROF.EXEC
TYPE SYSPROF EXEC D
LISTFILE SYSPROF EXEC D (ALLDATES
~~~

For a file downloaded to the Mac, use
`UPLOAD SYSPROF EXEC D TEXT ~/Downloads/SYSPROF.EXEC` instead.
Edit an existing profile with `XEDIT SYSPROF EXEC D`. To deliberately
replace it after saving a copy use
`UPLOAD SYSPROF EXEC D TEXT REPLACE CMS/SYSPROF.EXEC`.

These local transfer commands accept host paths. REXX ADDRESS HOST uses
configured transfer directories instead. See [transfer details](TRANSFER.md).

## 4. SYSPROF command reference

SYSPROF is a REXX member, not an interactive CP command. The only
automatic lookup is SYSPROF EXEC A on the dedicated boot disk.
The supervisor supplies no command-line arguments. A manual EXEC
SYSPROF does not activate the boot-only AUTOLOG handler.

**AUTOLOG** is the implemented spelling. AUTOLOGON is not an alias.
The operand is an installed CP guest ID. A password, IPL address,
CMS account or individual TSO user ID is not a valid additional operand.

| SYSPROF statement | Effect |
| --- | --- |
| `ADDRESS CP 'AUTOLOG VSE'` | Attach the installed VSE guest and leave it disconnected. |
| `ADDRESS CP 'AUTOLOG MVSG'` | IPL MVS from its configured address and disconnect its console. |
| `ADDRESS CP 'AUTOLOG MVSG TSO'` | Same MVS startup. TSO is accepted only for an MVS guest. |
| `SAY 'MVS RC' rc` | Print the previous return code. Save it before the next host command. |
| `EXIT status` | Return the overall startup status to the operator console. |

The TSO keyword is optional. MVS provides TSO on a successful IPL in
either form. No TSO identity is logged in automatically. Starting an
already online guest, using an unknown ID or passing TSO to VSE fails.

~~~rexx
/* REXX - try both systems and report a failure even if the second succeeds */
status = 0
address CP 'AUTOLOG VSE'
vserc = rc
say 'VSE startup RC' vserc
if vserc <> 0 then status = vserc
address CP 'AUTOLOG MVSG TSO'
mvsrc = rc
say 'MVSG and TSO startup RC' mvsrc
if mvsrc <> 0 then status = mvsrc
exit status
~~~

Remove the block for any guest you do not operate. Successful guest
starts survive a later profile error. The temporary OPERATOR session
ends after the profile returns. Use SYSTEM for an [ADDRESS service](RXENV.md)
that must survive that session. Concurrent top-level requests to one
busy SYSTEM service wait in FIFO order. Busy nested calls can return 12.

## 5. Restart and verify

Save all guest work and arrange downtime before resetting the whole CP.
From the local operator console after uploading as MAIN use

~~~text
LOGOFF
SYSTEM RESET
IPL 249
LOGIN MAIN
CP QUERY NAMES
~~~

Look for SYSPROF EXEC A RC 0 and both guest startup codes. DSC means
the guest has no attached console. Test the actual service separately.

~~~text
LOGOFF
LOGIN MVSG
D IPLINFO
D TS
CP DISCONNECT
LOGIN VSE
QUERY USERID
CP DISCONNECT
TSO MVSG SYSADM
USERID
LOGOFF
~~~

A running guest reconnects. D TS may be empty when nobody is signed on.
Use CP DISCONNECT to keep the guest alive. The final LOGOFF ends the
personal TSO session. READY and the expected USERID confirm TSO login.
For graphical login use TSO MVSG. See [TSO setup](MVS/TSO.md).

If the profile fails, CP remains available. Check the printed RC,
the guest IDs and the file on MAIN D. To disable the next automatic
run without deleting the profile, first check that SYSPROF SAVE D is
unused and issue `RENAME SYSPROF EXEC D SYSPROF SAVE D`. Restore with
`RENAME SYSPROF SAVE D SYSPROF EXEC D`. Offline CLI opens never execute it.

[Command reference](COMMANDS.md) · [CP](CP.md) · [CMS](CMS.md) ·
[File lists](FILELIST.md) · [System services](SERVICES.md)
