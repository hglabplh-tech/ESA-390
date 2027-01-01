# Basic RACF administration for ESA/390 0.84.5

See [delegation and password recovery](../../ADMIN-GUIDE.md) for MariaDB, CICS registration and VSE local profiles.

Run these commands at the MAIN **CMS** prompt with the standard OPERATOR delegation.
RACF is an emulator command prefix. A CMS EXEC can issue the same strings with ADDRESS CMS.
Only HELP and the caller's own LISTUSER are public. Use the existing CP or TSO secure
password dialogue. No password is accepted on a RACF command line.

The policies in cp.edn apply online and survive restart. All classes start inactive.
Existing CP, CMS and guest checks still apply. RACF can further restrict a request but
cannot bypass existing denials. Use an isolated copy for experiments. Back up your VM
state and every referenced disk before upgrading. An attempt to block MAIN from ESA.LOGON
is rejected before publication. Keep the MAIN session open while testing a second login.

## Command reference

Uppercase words are literals. Replace lowercase operands. Square brackets denote
optional input. Supply each option once and put no spaces inside parentheses.

| Command after RACF | Purpose |
|---|---|
| HELP | List the command names |
| ADDUSER id [DFLTGRP(group)] [REVOKE] | Enroll an existing CP ID or guest/TSO or guest/VSE ID. Default SYS1 |
| ALTUSER id [DFLTGRP(group)] [REVOKE or RESUME] | Change group or block/restore checked access. Previous membership remains |
| LISTUSER [id or *] | View one profile or all profiles |
| DELUSER id | Remove only the security profile. First resume and remove ownership and permits |
| ADDGROUP group [OWNER(id)] | Create a flat group |
| ALTGROUP group OWNER(id) | Change ownership metadata |
| LISTGRP group or LISTGRP * | View membership or all groups |
| DELGROUP group | Remove an unused group other than SYS1 |
| CONNECT id GROUP(group) | Add membership |
| REMOVE id GROUP(group) | Remove a non-default membership |
| ADDSD name [UACC(level)] [OWNER(id)] | Define a data-set profile |
| ALTDSD name [UACC(level)] [OWNER(id)] | Change a data-set profile |
| LISTDSD DATASET(name) [ALL] | Show a data-set profile and access list |
| DELDSD name | Delete only the profile, never the data set |
| RDEFINE class name [UACC(level)] [OWNER(id)] | Define a resource, default NONE |
| RALTER class name [UACC(level)] [OWNER(id)] | Change the profile |
| RLIST class name [AUTHUSER] | Show its access list |
| RDELETE class name | Remove a resource profile |
| PERMIT name [CLASS(class)] ID(id) ACCESS(level) | Set a user or group entry. Default class DATASET |
| PERMIT name [CLASS(class)] ID(id) DELETE | Remove that entry, restoring fallback rules |
| SEARCH [CLASS(class)] | List profile names, default DATASET |
| SETROPTS LIST | Show active classes |
| SETROPTS CLASSACT(class) | Activate checks immediately |
| SETROPTS NOCLASSACT(class) | Disable the class without removing profiles |
| CHECK id class resource level | Emulator-only policy probe, independent of other system rights |

Access levels ascend from NONE through READ, UPDATE, CONTROL and ALTER.
Exact resource profiles precede the longest matching qualifier prefix such as TEST.**,
then **. A specific ID entry, including NONE, overrides all group entries. Otherwise
the strongest applicable group wins, then UACC. An inactive class or missing matching
profile leaves the previous system checks in force. A revoked user is denied at the
implemented checks, even for inactive classes. REVOKE does not terminate active sessions.
Deleting profiles or disabling a class may reopen access.

## What is actually checked

| Class | Resource and required access |
|---|---|
| TCICSTRN | Four-character transaction, READ. Applies to console starts, CMS CICS START, DIAL dispatch, CECI/CECS entry and enabling CEDF |
| ACICSPCT | EXEC CICS START target, READ at scheduling and dispatch |
| DATASET | TSO/ISPF private volume data via the editor's disk service. READ for metadata and records, UPDATE for store, ALTER for creation and deletion |
| FACILITY | ESA.LOGON READ for CP logon and guest AUTOLOG, ESA.TSO READ for TSO, ESA.CICS.REGISTER UPDATE for registration. [Delegation](../../ADMIN-GUIDE.md) also uses ESA.CICS.REGISTER.guest UPDATE and ESA.MARIADB.ADMIN ALTER |

Profiles are system-wide. HELO matches both regions. TSO and local VSE identities are qualified
by guest, for example MVSG/ADMIN. DATASET names are the actual guest names, without
an automatic user prefix. Enrolling a user creates no new login. Existing TSO SPECIAL
commands and CP privileges remain separate. ADMIN creates guests and CICSREG registers programs.
Unenrolled users are subject to matching UACC for ordinary checks. Delegation needs explicit enrollment and an access entry. MAIN can be named directly in PERMIT.

## Worked example

First run the [administration lab](../844/admin/README.md). With NEW2 online and HELO installed,
use MAIN. Start with new profile names and an inactive class.

    RACF ADDGROUP LABOPS
    RACF ADDUSER NEW2 DFLTGRP(LABOPS)
    RACF RDEFINE TCICSTRN HELO UACC(NONE)
    RACF PERMIT HELO CLASS(TCICSTRN) ID(LABOPS) ACCESS(READ)
    RACF SETROPTS CLASSACT(TCICSTRN)
    RACF CHECK NEW2 TCICSTRN HELO READ
    RACF RLIST TCICSTRN HELO AUTHUSER
    CICS START HELO TO NEW2

The last command is denied because CMS is using MAIN. Now grant MAIN access.

    RACF PERMIT HELO CLASS(TCICSTRN) ID(MAIN) ACCESS(READ)
    CICS START HELO TO NEW2

Expect HELLO VM. Remove the lab policy only if it was created exclusively for this exercise.

    RACF RDELETE TCICSTRN HELO
    RACF DELUSER NEW2
    RACF DELGROUP LABOPS

For an existing TSO account ADMIN on MVSG with a private TEST.DATA member, try

    RACF ADDUSER MVSG/ADMIN
    RACF ADDSD TEST.** UACC(NONE)
    RACF PERMIT TEST.** ID(MVSG/ADMIN) ACCESS(READ)
    RACF SETROPTS CLASSACT(DATASET)
    RACF LISTDSD DATASET(TEST.**) ALL

BROWSE should work. WRITE requires UPDATE. The tests in check.clj exercise this path.

## Boundaries

This educational subset is not a security boundary for untrusted workloads. It does
not mediate all batch jobs, direct volume I/O, CMS files, directory enumeration, SQL,
all CICS resources or other host APIs. No SAF, RACROUTE, full IBM generic syntax,
group hierarchy, password policy management, SMF reports or RACLIST cache. Owner is
metadata only. Never edit cp.edn while running. Keep state files and host paths private.

IBM references
- [RACF command functions](https://www.ibm.com/docs/en/zos/3.2.0?topic=authorities-summary-commands-their-functions)
- [CICS resource classes](https://www.ibm.com/docs/en/cics-ts/5.6.0?topic=facilities-racf-classes-cics-resources)
