# ESA390 0.23.0 | From CP to a CICS panel

Use the latest package alone. Each release includes the previous milestones.

| Version | First available |
|---|---|
| 0.19 | VSE partition, SVC, VSAM, CMS SUBMIT and RECEIVE |
| 0.20 | CMS disk installation and 3270 login |
| 0.21 | REXX FILE LIST and ADDRESS |
| 0.22 | Installed batch phases and stored jobs |
| 0.23 | VSE CICS installation, transaction directory and panel translation |

## First start

Run `java -jar ESA390-0.50.0.jar` with Java 17 or newer. Add `--text` for terminal use. The default CP directory is ~/.esa390/cp-home. Keep it private. Back up the entire stopped system before upgrading. Keep disk paths unchanged and avoid downgrading an existing directory.

Enter one line at a time. At each password prompt enter at least 12 characters. Keep passwords out of command lines and messages. The LOGIN button opens the masked 3270 dialog (up to 54 CP037 characters). LOGIN with a user ID prompts separately.

    POWER ON
    IPL 249
    PASSWORD MAIN
    LOGIN MAIN

![VM/CMS sign-on](CMS/panels/VMLOGIN.png)

On a fresh system, as MAIN, provision a CMS developer and a dedicated batch user. Skip creation for existing accounts. For earlier labs see [installation](INSTALL.md) and [disk options](VSE/README.md).

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV ABC
    MSG OPERATOR PASSWORD DEV
    MSG OPERATOR CREATE USER VSE 1M
    MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN
    MSG OPERATOR PASSWORD VSE
    MSG OPERATOR INSTALL CICS VSE

MAIN is the authorized submitter and can modify the VSE volume. AB gives private writable disks 191 and 192. ABC adds 193. MAIN maintains programs and macros on C, visible at 195/P read-only to other CMS users. Relog after changing links.

## Compile, install and run

Still as MAIN, install sample decks and submit one job at a time. Check RC 0 and inspect the reader after each job. FETCH and VSJOB specify automatic delivery. Run the cluster definition once.

    VSEDEMO
    SUBMIT COMPILE JCL A TO VSE
    RECEIVE VSE
    SUBMIT RUNV JCL A TO VSE
    RECEIVE VSE
    SUBMIT COPYJOB JCL A TO VSE
    RECEIVE VSE
    SUBMIT FETCH JCL A TO VSE
    TYPE OUTPUT DATA A
    SUBMIT VSJOB TO VSE
    TYPE VSJOB LISTING A

For an older disk lacking CLIENT use PANELDEMO. After editing CLIENT PANEL A run PANELC CLIENT A and resubmit CICBUILD. The installed phase includes a snapshot of the panel stream.

    SUBMIT CICBUILD JCL A TO VSE
    RECEIVE VSE
    CICS VSE
    CREATE CLNT CICPAN
    LIST
    CLNT

Authenticate with the VSE password when entering from CMS. Fill in the number and customer fields and press PF3. In text mode enter PF3 at the AID prompt. ENTER, PF3 and PA1 return SEARCH, EXIT and CANCEL respectively. The application decides what to do with the key.

    CHANGE CLNT CICPAN
    QUIT
    LOGOFF
    LOGIN VSE
    QUERY PHASES
    QUERY JOBS
    RUN HELLOV
    GCL RUNV
    CICS
    CLNT

After leaving the panel, optionally use DROP CLNT to remove the directory entry. QUIT leaves CICS. JCL, GCL and TCL share the job runner. Repeat the VSE login after a restart to check persistence.

## Writing a transaction

See [CICBUILD](VSE/CICBUILD.JCL) and [CICPAN](VSE/CICPAN.ASSEMBLE). The job selects translation explicitly.

    // JOB CICBUILD
    // EXEC ASSEMBLY,SOURCE=CICPAN,PHASE=CICPAN,CICS
    /&

Supply an assembler fragment with the entry label in column one, omitting CSECT and END. The compiler links the region kernel. Register a four-character transaction ID with CREATE. DISPLAY PANEL or SEND PANEL uses local SVC 237 and waits for an AID. INTO receives Read Modified bytes, R0 the byte count. EXEC CICS RETURN ends the transaction.

## Developer file list

After LOGOFF and LOGIN DEV try FILE LIST P. Enter COPY * (MYCOPY DATA B) in the prefix before a file or use the following terminal commands.

    FILE LIST P
    PFX 1 COPY * (MYCOPY DATA B)
    QUIT
    FILE LIST B

![XEDIT directory](VM-FILELIST.png)

Use X *, TYPE * or ERASE * on one row at a time. FILELIST B retains the plain listing. See [REXX and XEDIT](INSTALL.md) for ADDRESS routing.

## Scope

This lab runs trusted assembler in a synchronous VSE partition with a subset of JCL, SVC and EXEC CICS. It uses emulator-specific disk and service interfaces. It cannot IPL an original IBM DOS/VSE image. CP configuration, password verifiers, volumes, installed phases, jobs and transaction registrations survive a normal restart. Active sessions, shared working memory and uncommitted changes are outside the saved state.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
