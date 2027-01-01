# ESA/390 0.84.5 • Administration from the guest

Use MAIN at a CMS prompt unless a section specifies another console. Replace MVSG and VSEG with your actual CP guest names. Replace SYSADM with the actual local TSO ID. Run examples selectively. The same spelling in CP, MVS and VSE can identify three different accounts.

## Install the supplement

Start with ESA845-MariaDB-Full.zip. Extract the full replacement into a new directory or overlay the patch at the root of a clean copy containing build.sh. Keep your local edits separately. Stop the old emulator normally and back up the state directory and external disks before opening them. Do not copy a sample cp.edn into a live installation. No disk format change is needed. The JAR at the root is rebuilt. Rebuild with JDK 21 if you have an older target JAR, which takes precedence.

    sh build.sh --build
    STATE="/absolute/path/to/your/existing/state"
    sh guestdb-direct/start.sh "$STATE"

That launcher assumes the existing esawork-direct setup. For an existing TCP database account see [MariaDB setup](guestdb-direct/README.md). Use your regular launcher for operation without a database. Replace stale CICSREG EXEC copies on guest disks after backing them up, or use CICS REGISTER directly. No disk or active permission is preconfigured by this distribution.

## MAIN • Delegate MariaDB administration

Inspect first. Keep MAIN logged in. Enabling FACILITY activates all profiles in the class, so check existing rules before activation.

    RACF SETROPTS LIST
    RACF SEARCH CLASS(FACILITY)
    RACF LISTUSER HGLABPLH
    RACF RLIST FACILITY ESA.MARIADB.ADMIN AUTHUSER

For initial setup, skip ADDUSER if already enrolled and RDEFINE if the profile exists. The CP account must already exist. On an already active class, define the MAIN permit immediately after defining the resource.

    RACF ADDUSER HGLABPLH
    RACF RDEFINE FACILITY ESA.MARIADB.ADMIN UACC(NONE)
    RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(MAIN) ACCESS(ALTER)
    RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(HGLABPLH) ACCESS(ALTER)
    RACF SETROPTS CLASSACT(FACILITY)
    RACF RLIST FACILITY ESA.MARIADB.ADMIN AUTHUSER
    RACF CHECK HGLABPLH FACILITY ESA.MARIADB.ADMIN ALTER

As HGLABPLH at CMS, verify the effective database identity and privileges.

    MARIA
    SELECT CURRENT_USER(), VERSION()
    SHOW GRANTS
    ;QUIT

MAIN and HGLABPLH use the same host-configured JDBC account. All trusted EXECs running under either authorized CMS ID can exercise those privileges. MariaDB sees the shared database identity. Use a scoped database account. The legacy launcher variable ESA390_MARIA_ADMIN=MAIN enables the service. It does not enroll HGLABPLH. The ordinary SQL path stays restricted. RACF gives no new MariaDB server privileges or host shell access.

To block even an inherited grant, use NONE. To remove an individual entry and let group rules apply again, use DELETE instead. Choose one.

    RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(HGLABPLH) ACCESS(NONE)
    RACF PERMIT ESA.MARIADB.ADMIN CLASS(FACILITY) ID(HGLABPLH) DELETE

The next request checks authority again, closes the denied connection and reports RC 8, SQLSTATE 42501. A running statement is not cancelled. A committed change remains committed. Delegation needs an active exact FACILITY profile with explicit user or group access. UACC and generic profiles alone cannot delegate. RACF CHECK reports ordinary profile access, so test the real command too. MAIN keeps its existing OPERATOR delegation requirement.

## Password recovery

Use a trusted interactive console. Enter the new password twice at the protected prompts. Never put passwords in command text, REXX or a batch file. For all examples, 12–54 printable ASCII characters without spaces work.

| Account | Where | Example |
|---|---|---|
| CMS or CP user, including an MVS or VSE machine ID | MAIN, target logged off | CP MSG OPERATOR PASSWORD HGLABPLH |
| MAIN | Authenticated OPERATOR, MAIN logged off | PASSWORD MAIN |
| TSO user, even the only SPECIAL | MAIN, OPERATOR or owning MVS console | RESETTSO MVSG SYSADM |
| TSO user with another SPECIAL available | TSO SPECIAL under MVSG | ALTUSER SYSADM PASSWORD |
| VSE local user | MAIN, OPERATOR or owning VSE console | RESETVSE VSEG DEV |
| VSE local user | Owning VSE console | VSEUSER RESET DEV |
| Own TSO or local VSE credential | Inside the local session | PASSWORD |

RESETTSO and RESETVSE are emulator console commands. Enter them outside a TSO, VSELOGON or CICS sub-session. An ordinary CP PASSWORD grant does not authorize them. Active FACILITY profiles ESA.RESETTSO.MVSG and ESA.RESETVSE.VSEG can further require ALTER. Resets require an existing account, invalidate its local sessions, preserve revocation and permissions, and keep TSO disk and spool identity. Sign on again. Do not delete and recreate SYSADM or rerun TSO initialization. Revoked users also need separate review and explicit RESUME after recovery. No anonymous master reset is provided. If both MAIN and OPERATOR credentials are unavailable, these online commands require another existing authorized session.

## MVS and VSE • Separate user identities

MVS uses the existing TSO account store. On a new MVS guest only, initialize its first SPECIAL account at the MVS console after IPL with MVSINIT SYSADM. At a TSO prompt, use these individually.

    LISTUSER *
    ADDUSER DEV
    ALTUSER DEV REVOKE
    ALTUSER DEV RESUME
    ALTUSER DEV PASSWORD
    ALTUSER DEV SPECIAL
    ALTUSER DEV NOSPECIAL

SPECIAL is broad local authority. It is unnecessary for CICSREG. VSE also has users. IBM z/VSE has user profiles and a Basic Security Manager. This implementation supplies a restricted local console with its own credential store and RACF-qualified IDs. It does not implement the complete IBM Interactive Interface or BSM.

At the VSEG owner console, choose the required operation. An active ESA.VSE.USERS.VSEG FACILITY profile can require ALTER. Remove RACF references before DROP.

    VSEUSER ADD DEV
    VSEUSER LIST
    VSEUSER REVOKE DEV
    VSEUSER RESUME DEV
    VSEUSER RESET DEV
    VSEUSER DROP DEV

From an authenticated CMS session, enter VSELOGON VSEG DEV, enter the local password, then USERID. Use CICSREG, PASSWORD or LOGOFF to return to CMS. Optional FACILITY ESA.VSE READ checks apply to both the CMS and local IDs. The local ID has no general VSE operator shell.

## CICS registration and execution

On MAIN, use a separate FACILITY profile for each guest. This example assumes active FACILITY, existing accounts and a linked HIUSER module in each region. Enroll each ID once. Preserve owner and MAIN access when installing restrictive profiles.

    RACF ADDUSER MVSG
    RACF ADDUSER VSEG
    RACF ADDUSER MVSG/DEV
    RACF ADDUSER VSEG/DEV
    RACF RDEFINE FACILITY ESA.CICS.REGISTER.MVSG UACC(NONE)
    RACF PERMIT ESA.CICS.REGISTER.MVSG CLASS(FACILITY) ID(MAIN) ACCESS(UPDATE)
    RACF PERMIT ESA.CICS.REGISTER.MVSG CLASS(FACILITY) ID(MVSG) ACCESS(UPDATE)
    RACF PERMIT ESA.CICS.REGISTER.MVSG CLASS(FACILITY) ID(MVSG/DEV) ACCESS(UPDATE)
    RACF RDEFINE FACILITY ESA.CICS.REGISTER.VSEG UACC(NONE)
    RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(MAIN) ACCESS(UPDATE)
    RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(VSEG) ACCESS(UPDATE)
    RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(VSEG/DEV) ACCESS(UPDATE)
    RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(HGLABPLH) ACCESS(UPDATE)

The global ESA.CICS.REGISTER UPDATE and TCICSTRN CEDA READ checks also apply when protected. MAIN still needs sender access. The new region grant covers registration of an already linked program. It grants no job submission, region password, transaction execution or general CEDA console. IBM protects entry to CEDA. Region-specific FACILITY names and CICSREG are emulator extensions.

| Prompt | Register a new transaction in a new group |
|---|---|
| TSO DEV under MVSG | CICSREG M001 HIUSER |
| VSELOGON VSEG DEV | CICSREG V001 HIUSER |
| CMS HGLABPLH | EXEC CICSREG VSEG V002 HIUSER |
| CMS equivalent for a different ID | CICS REGISTER VSEG V003 HIUSER V003 |

Revoke registration without deleting any installed transaction. To control execution separately, use TCICSTRN for the actual four-character transaction ID. Check existing class policies before activation.

    RACF PERMIT ESA.CICS.REGISTER.VSEG CLASS(FACILITY) ID(HGLABPLH) ACCESS(NONE)
    RACF RDEFINE TCICSTRN V002 UACC(NONE)
    RACF PERMIT V002 CLASS(TCICSTRN) ID(HGLABPLH) ACCESS(READ)
    RACF SETROPTS CLASSACT(TCICSTRN)

CICS START V002 TO VSEG checks the CMS caller. A region console signed in as VSEG uses the region identity. The local registration subconsole does not provide a complete per-terminal CICS sign-on. See [RACF syntax](labs/845/RACF.md) and [build example](labs/844/admin/README.md).

## MAIN • CP privileges and HOST transfers

CP grants use a different store from RACF. Inspect rights before changing them. For example, grant one directory query and remove it again as MAIN.

    CP QUERY RIGHTS HGLABPLH
    CP MSG OPERATOR GRANT HGLABPLH QUERY DIRECTORY MVSG
    CP MSG OPERATOR REVOKE HGLABPLH QUERY DIRECTORY MVSG

Use an existing, dedicated upload and download directory under the current state. PRIVATE looks in a subdirectory matching the CP ID, for example upload/HGLABPLH. Create it first. SHARED exposes the common directory to users with the relevant operations. DEFINE can repoint an existing alias, and prior grants follow the alias.

    CP MSG OPERATOR QUERY HOST
    CP MSG OPERATOR DEFINE HOST UPLOAD SOURCES upload PRIVATE
    CP MSG OPERATOR DEFINE HOST DOWNLOAD BACKUP download PRIVATE
    CP MSG OPERATOR GRANT HGLABPLH QUERY HOST
    CP MSG OPERATOR GRANT HGLABPLH HOST UPLOAD SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST DIR SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST DOWNLOAD BACKUP
    CP MSG OPERATOR GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
    CP QUERY RIGHTS HGLABPLH

As HGLABPLH use CP QUERY HOST. An empty listing with RC 0 may mean the files are one level above the private folder. If access to the common files is intentional, MAIN can use CP MSG OPERATOR SET HOST UPLOAD SOURCES SHARED. Use PRIVATE to switch back. To withdraw one operation, use CP MSG OPERATOR REVOKE HGLABPLH HOST DIR SOURCES. Review each grant independently.

Run these examples separately. They assume an owned disk B and fresh destination names. Stop on any nonzero RC.

    /* REXX */
    address HOST
    'USE UPLOAD SOURCES'
    if rc <> 0 then exit rc
    'DIR * (STEM F.'
    if rc <> 0 then exit rc
    do i = 1 to f.0
      say f.i
    end
    'EXISTS UPLOAD DEMO.EXEC'
    if rc <> 0 then exit rc
    'UPLOAD DEMO EXEC B TEXT DEMO.EXEC'
    exit rc

    /* REXX */
    address HOST
    'USE DOWNLOAD BACKUP'
    if rc <> 0 then exit rc
    'DOWNLOAD DEMO EXEC B TEXT COPY.EXEC'
    exit rc

For many files, install [BULKXFR.EXEC](examples/host/BULKXFR.EXEC) and run EXEC BULKXFR UP * EXEC B TEXT SOURCES or EXEC BULKXFR DOWN * EXEC B TEXT BACKUP. See [directory modes](HOST-MODES.md), [permissions and offline CLI](HOST-GRANTS.md), [HOST administration](HOST-ADMIN.md), [CP privilege table](PRIVILEGES.md) and [Scheme 48 trust](SCHEME48-TRUST.md). Granting HOST SCHEME48 is independent of transfer rights.

## MAIN • Clock and code page

    CP QUERY ZONE LIST Asia/To
    CP SET ZONE Asia/Tokyo
    CP QUERY ZONE
    CP QUERY TIME
    CP QUERY CODEPAGE LIST
    CP SET CODEPAGE CP037
    CP QUERY CODEPAGE

[Clock and code-page reference](ZONE.md) covers SET/QUERY ZONE, TIMEZONE, CLOCK, CODEPAGE and restart behavior. [World identifier index](TIME-ZONES.md) lists the build JDK choices.

## IBM references

- [IBM z/VSE user profiles and BSM passwords, page 146](https://public.dhe.ibm.com/eserver/zseries/zos/vse/pdf3/Archive_Ingolf_zVSE_Blog.pdf#page=146)
- [CICS CEDA security and scope](https://www.ibm.com/docs/en/cics-ts/6.x?topic=transactions-ceda)
