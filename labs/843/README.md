# BLIP on a 3270

BLIP is a transaction. BLIPPGM is its compiled program. LAB is the CEDA resource group. The same names can be used independently on two guests. Start with the three C examples. No database is required for them.

## 1. Prepare the guest

Use MAIN as the authorized CMS submitter. The examples assume an existing MVS guest named MVSG with IPL address 250 and a DOS/VSE guest named VSE. Replace guest names as needed. If CICS is absent, issue the corresponding installation command as MAIN once per target.

    CP MSG OPERATOR INSTALL CICS MVSG
    CP MSG OPERATOR INSTALL CICS VSE

For MVS log on as MVSG in another window and run IPL 250 before submitting jobs. Leave this session open. VSE submission uses the installed partition. The two guests have independent catalogs. You can perform the exercise on just one.

## 2. Transfer the files to the sender's A disk

Transfer as text, preserving columns and case. A file named BLIPPGM.C becomes BLIPPGM C A. Use an empty lab disk so no existing files are overwritten. Files are relative to labs/843.

| Guest | Required CMS members |
|---|---|
| Both | CMS/BLIPJOB.EXEC for the REXX shortcut |
| MVS | MVS/BLIPM.JCL, NEXTM.JCL, FASTM.JCL with inline source |
| VSE | VSE/BLIPV.JCL, NEXTV.JCL, FASTV.JCL and CMS/BLIPPGM.C, NEXTPGM.C, FASTPGM.C |

## 3. Submit the build once

From CMS choose the REXX shortcut or the manual method. Do not build the same member twice. The sample EXEC recognizes MVSG and VSE.

    BLIPJOB MVSG
    BLIPJOB VSE

The EXEC submits the requested BLIP job. For MVS it prints the RECEIVE command. For VSE it receives just that job's reader file. The following manual commands also build the two continuation examples. Skip BLIPM or BLIPV if the EXEC already submitted it.

    SUBMIT BLIPM JCL A TO MVSG
    RECEIVE MVS MVSG 1
    SUBMIT NEXTM JCL A TO MVSG
    RECEIVE MVS MVSG 2
    SUBMIT FASTM JCL A TO MVSG
    RECEIVE MVS MVSG 3

Use the actual returned IDs. MVS submissions are asynchronous. Receiving an active job does not establish success. Repeat RECEIVE until the job finishes and check RC 0 and CICSLIB STORED.

    SUBMIT BLIPV JCL A TO VSE
    RECEIVE VSE 2
    SUBMIT NEXTV JCL A TO VSE
    RECEIVE VSE 4
    SUBMIT FASTV JCL A TO VSE
    RECEIVE VSE 6

Replace 2, 4 and 6 with the actual reader IDs. RECEIVE VSE without a number consumes the oldest eligible VSE result. The VSE job ID and the output reader ID are different.

The MVS JCL connects the CICS translator to CCNDRVR using SYSPUNCH and SYSIN. IEWL takes SYSLIN and creates SYSLMOD named &&BLIPPGM. The final SAVE step publishes BLIPPGM. Under VSE the name comes from LNKEDT,PHASE=BLIPPGM. The step after link-edit is EXEC CICSLIB. Publication does not execute the program. A transaction ID is assigned separately.

## 4. Register the transactions

On the target guest's own 3270 session type CICS. From CMS you can also use CICS VSE with the guest password when that guest is logged off. Avoid a second login to a guest already online. Type each command on a separate line.

    CEMT INQUIRE LOADLIB
    CEDA DEFINE PROGRAM(BLIPPGM) GROUP(LAB)
    CEDA DEFINE TRANSACTION(BLIP) GROUP(LAB) PROGRAM(BLIPPGM)
    CEDA DEFINE PROGRAM(NEXTPGM) GROUP(LAB)
    CEDA DEFINE TRANSACTION(NEXT) GROUP(LAB) PROGRAM(NEXTPGM)
    CEDA DEFINE PROGRAM(FASTPGM) GROUP(LAB)
    CEDA DEFINE TRANSACTION(FAST) GROUP(LAB) PROGRAM(FASTPGM)
    CEDA INSTALL GROUP(LAB)
    CEMT INQUIRE PROGRAM(BLIPPGM)
    CEMT INQUIRE TRANSACTION(BLIP)

If you only built BLIP, omit the four DEFINE commands for NEXT and FAST. One INSTALL activates all validated definitions. After restarting, sign on and enter CICS again. You do not need to submit JCL or define the resources again.

## 5. Use full-screen mode

At the CICS command line enter FULL. From the guest operating system use CICS FULL instead. Enter BLIP in the underlined field and press Enter. The expected message is BLIP - Hello from CICS on ESA/390.

| Input | Result |
|---|---|
| BLIP | The program sends text and returns to transaction entry |
| NEXT | The transaction ends with RETURN TRANSID("BLIP"). Press Enter again with a blank field to start BLIP |
| FAST | RETURN TRANSID("BLIP") IMMEDIATE starts BLIP without another keystroke |
| PF12 | Clear output and cancel the pending continuation |
| PF3 | Return to CICS command mode |
| QUIT in command mode | Leave CICS |

The command mode also accepts BLIP or START BLIP. Use RESUME there for a pending transaction. For a direct CMS smoke check an authorized sender can issue CICS START BLIP TO MVSG or CICS START BLIP TO VSE. This shortcut runs one member under the CMS identity. Use the full CICS session for continuation handling.

    CEMT SET TRANSACTION(BLIP) DISABLED
    CEMT INQUIRE TRANSACTION(BLIP)
    CEMT SET TRANSACTION(BLIP) ENABLED

Use versioned names for replacement programs. Define and install the new program under a fresh group, then use CEDA ALTER TRANSACTION(BLIP) PROGRAM(newname) to change the active mapping. Replace newname with the actual member. The original staged group retains its definition. A conflicting group installation is rejected.

## Enter CICS from an existing CMS session

After the owner has installed the group, leave the guest online. For MVSG complete IPL 250 first. In a separate CMS terminal under MAIN or another authorized sender, enter **one** of these lines.

    CP DIAL MVSG
    CP DIAL VSE

The emulator also accepts DIAL without the CP prefix at the CMS terminal. Type BLIP in the four-character field and press Enter. Press PF3 to return directly to your original CMS session. You do not need to type the guest password or take over its console. The target must have CICS installed. Use the actual VM user ID, which may be MVS instead of MVSG.

This implementation is a limited CP DIAL adapter for installed load members. It runs under the CMS sender's SQL identity and checks the configured MVS sender or VSE sender list on each dispatch. SQL users additionally need access to the selected alias. DIAL does not grant CEDA, access to the operator console, or the ability to execute arbitrary programs. Use the target guest console to manage resources. DIAL here is an interactive terminal command, not a REXX batch service.

IBM documents [CP DIAL](https://www.ibm.com/docs/en/zvm/7.3.0?topic=commands-dial) as a terminal connection to a VM. The [z/VSE Operation guide](https://publibfp.dhe.ibm.com/epubs/pdf/iesore61.pdf#page=121) describes access under VM. On IBM z/VM, DIAL userid is issued at the logon screen in place of LOGON. IBM discusses disconnecting CMS or using [VM/Pass-Through](https://publibz.boulder.ibm.com/epubs/pdf/hcse7a20.pdf#page=77). Using CP DIAL inside an already signed-on CMS session is specific to this teaching system. A real guest needs a suitable free virtual terminal and may require separate application sign-on. Direct entry to the CICS transaction field and PF3 back to CMS are emulator conveniences. No VTAM session or real line allocation is simulated.

## 6. SQL transactions

Use a disposable MariaDB database. See labs/842/README.md for server setup. Run SQL/setup.sql only once on an empty test server. Export ESA390_DB_LAB securely. Set ESA390_SQL_CONFIG to the absolute path of labs/843/SQL/lab.properties before VM startup. It allows MVSG and VSE, the CICS owners used here. Do not embed credentials in JCL. The optional CMS shortcut uses the sender's database identity, which is deliberately absent from this example allow-list.

| Program | Language | MVS | VSE |
|---|---|---|---|
| PREC | C90 | PRECM.JCL | PRECV.JCL |
| PREB | COBOL | PREBM.JCL | PREBV.JCL |
| PREP | PL/I | PREPM.JCL | PREPV.JCL |
| PREF | Fortran 77 | PREFM.JCL | PREFV.JCL |

Each job has inline source. Submit the chosen job as above. MVS runs DSNHPC, CICS translation, compilation, IEWL, IKJEFT01 BIND PACKAGE and CICSLIB. VSE uses ARIPRPx, translation, compilation, LNKEDT and CICSLIB. Each program stores a private ordered SQL package with its executable. For example, after submitting PRECM or PRECV enter the following in the target CICS session.

    CEDA DEFINE PROGRAM(PREC) GROUP(SQLLAB)
    CEDA DEFINE TRANSACTION(Q001) GROUP(SQLLAB) PROGRAM(PREC)
    CEDA INSTALL GROUP(SQLLAB)
    FULL

Type Q001 and press Enter. SELECT amount FROM demo WHERE id=1 should increase by exactly one. The second update is rolled back. This illustrates two units of work. Running again increments the same row again.

## 7. Automated test

From the full distribution root use JDK 21. The test creates a temporary VM state and removes only its own example source members. It then reopens the state and checks real controller socket input, including PF3.

    java -cp 'ESA390-0.84.3.jar:test:CICS/test:.' clojure.main labs/843/test.clj

Set ESA843_SQL_TEST=1 as well as the two database variables above to include the database tests against the isolated loopback lab on port 33919. This updates demo. Never point the checker at production.

## IBM references

- [CEDA resource definition online](https://www.ibm.com/docs/en/cics-ts/6.x?topic=transactions-ceda)
- [RETURN IMMEDIATE](https://www.ibm.com/docs/en/cics-ts/5.5.0?topic=applications-exec-cics-return-immediate-command)
- [LINK](https://www.ibm.com/docs/en/cics-ts/5.6.0?topic=summary-link) and [XCTL](https://www.ibm.com/docs/en/cics-ts/5.5.0?topic=summary-xctl) transfer control between programs within a task. LINK expects control to come back. XCTL replaces the current program at its logical level.
- [START](https://www.ibm.com/docs/en/cics-ts/6.x?topic=summary-start) schedules a separate task. PERFORM is not the successor transaction command. See RELEASE-0.84.3.md for the implemented subset.
