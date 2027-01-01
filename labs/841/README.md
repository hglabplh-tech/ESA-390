# ESA/390 0.84.1 • VSAM and SQL guest lab

Use disposable data. Several examples change and delete test keys. Run only on a fresh lab state and a dedicated database. The commands below are for this emulator. The complete lab is shipped under labs/841 in the project. Extract the standalone ZIP at the project root for the same layout. Transfer guest sources as text, preserving column positions and case. A host name like KEYC.C becomes KEYC C A on CMS. Put each VSE JCL file and its source dependencies together on the sender's A disk. Keep JCL for MVS and VSE separate. Do not copy test fixtures over your own members.

## 1. Create accessible VSAM storage

Choose unused addresses and serials. First inspect the target directory as MAIN. The CP guests must exist. Install their operating systems only if needed. The examples below assume MAIN sends the jobs and MVSG is the MVS guest. Replace MVSG with MVS if that is your actual guest ID.

### CMS

From MAIN, with the target user logged off, for example HGLABPLH

    CP QUERY DIRECTORY HGLABPLH
    CP MSG OPERATOR INSTALL VSAM HGLABPLH 291 LAB291 4 LAB.CAT

Log on to the target CMS user. The VSAM device has no CMS file mode. Do not CMSFORMAT it. For the standalone VCRUD EXEC and AVSAM assembler example, define LAB.TEST once

    VSAM 291 LISTCAT
    VSAM 291 DEFINE CLUSTER (NAME(LAB.TEST) INDEXED KEYS(4 0) RECORDSIZE(8 40))
    VCRUD
    ASSEMBLE AVSAM
    RUN AVSAM

AVSAM uses CMS SVC 202 to invoke VCRUD. Both should print 0001FIRST and 0001SECOND. For the four compiled languages run ACCESSV once on the new pack. It defines LAB.KEY, LAB.ALT and LAB.PATH. Verify A102AAOTHER. LAB.KEY uses a three-byte key at zero-based offset 1. The next examples insert key 103, update the payload, read A103BBNEXT and remove that key.

    ACCESSV
    VSAM 291 LISTCAT
    FILEDEF F VSAM 291 LAB.KEY
    CC KEYC A
    CRUN KEYC A
    COBOL KEYB A
    RUN KEYB
    PLI KEYP A (BOTH
    RUN KEYP
    FORTVS KEYF A
    RUN KEYF
    FILEDEF F CLEAR

For a private pack on MAIN itself, provision MAIN instead of HGLABPLH from the operator account with an unused serial. INSTALL VSAM does not grant another user access to this pack.

### DOS/VSE

On MAIN, skip the first two commands for an existing VSE guest. Check that the existing installation authorizes MAIN as a sender.

    CP MSG OPERATOR CREATE USER VSE 1M
    CP MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN
    CP QUERY DIRECTORY VSE
    CP MSG OPERATOR INSTALL VSAM VSE 151 VSAM01 4 DOS.CAT
    SUBMIT ALLOCF JCL A TO VSE
    RECEIVE VSE
    QUERY LISTCAT VSE

ALLOCF explicitly selects VSAM01 and DOS.CAT. Check for LAB.KEY before proceeding. The compiled jobs use DLBL F,'LAB.KEY',,VSAM. Transfer the CMS KEY sources, then submit KEYCV, KEYBV, KEYPV and KEYFV separately. For example

    SUBMIT KEYCV JCL A TO VSE
    RECEIVE VSE

The expected record is A103BBNEXT. For REXX, submit VSECRUD with VSECRUD.EXEC or RXORG with RXORG.EXEC. These two jobs allocate their own fresh data sets on the default VSE volume. RXORG also demonstrates REXXC, ESDS, RRDS and an alternate path. For assembler use ASMFILE.JCL with VCLIENT.ASSEMBLE once. It creates DOS.ORDERS on VSAM01, writes a record via SVC 247 and checks it with VSGET. Expect 0001HARRY GLAB.

### MVS foreground and batch

For a new guest only, as MAIN

    CP MSG OPERATOR CREATE USER MVSG 1M
    CP MSG OPERATOR INSTALL MVS MVSG 250 MVS001 8 MAIN

On the MVSG console issue IPL 250 and, only for an empty TSO user directory, MVSINIT ADMIN. On the operator console issue TSO MVSG and sign on. In TSO

    VSAM LISTCAT
    VSAM DEFINE LAB.KEY
    VSAM PUT LAB.KEY 0001HELLO
    VSAM GET LAB.KEY 0001
    VSAM SCAN LAB.KEY

The private TSO cluster has a four-byte leading key in an 80-byte record. Place MVS/TSO/RKEY.EXEC in RKEY.EXEC and MVS/TSO/AVSAM.ASM in AVSAM. Use EDIT or the ALLOC and APPEND pattern in tests/guest.clj. Run EXEC RKEY for key 0199 and ASM AVSAM LAB.KEY for key 0188. The assembler example leaves its record in place. The REXX example removes its own key.

**Batch uses a different volume.** INSTALL VSAM is available for CMS and VSE. MVS station JCL uses SYSRES and protects it against IDCAMS. This lab supplies a separate host-side allocator for LAB.BATCH. Shut down CP, back up your complete lab state, then run from the project root

    java -cp ESA390-0.84.1.jar clojure.main labs/841/MVS/allocate.clj "/absolute/path/to/lab-state" MVSG ADD-LAB

This writes a new fixed 80-byte KSDS with a four-byte key on the existing local SYSRES. It takes the CP lock, checks the label and IPL file, stages the change, creates and verifies a sibling backup before replacement and refuses an existing LAB.BATCH. It refuses external volume paths. Do not use it to create a new state. Restart CP and IPL the MVS guest. Submit KEYCM, KEYBM, KEYPM and KEYFM from MAIN. These contain inline source adapted for LAB.BATCH. Use the actual returned job number in place of 1.

    SUBMIT KEYCM JCL A TO MVSG
    RECEIVE MVS MVSG 1

Repeat RECEIVE if active. Expect 0103BBNEXT. Use the MVS jobs in this directory together with this allocator. The earlier project-root MVS/KEY*M jobs use a different preallocated 3-byte key layout for the original regression.

## 2. MariaDB over JDBC

SQL/setup.sql creates an empty lab database, two indexes and three tables. Run it once as a database administrator on a disposable MariaDB instance. From the project root open the host client

    sh mariadb.sh --url jdbc:mariadb://127.0.0.1:33919/ -u dbadmin -p

Run the setup statements. Provide a database account testapp limited to SELECT, INSERT, UPDATE and DELETE on esalab. SQL/lab.properties contains no password. Change its host, port and user allow-list for your lab. The tested identities are MAIN and MVSG/ADMIN. Add HGLABPLH to LAB.users for that CMS user. Start the VM from a shell where ESA390_DB_LAB is supplied securely.

    export ESA390_SQL_CONFIG="$PWD/labs/841/SQL/lab.properties"
    sh start.sh --state-dir "/absolute/path/to/lab-state"

The application opens alias LAB. SQLCODE reports statement status. The CRUD programs insert a row, select 42, update it to 57, select again, delete and commit. The TXLAB programs commit 42, update to 57, roll back and verify 42. Each disconnects. Check that the underlying tables use a transactional engine. Run the jobs one at a time.

| Language | CMS CRUD / rollback | VSE JCL | MVS JCL or TSO |
|---|---|---|---|
| REXX | RCRUD / RTXLAB | RCRUDV / RTXLABV | EXEC RCREATE / EXEC RTXLAB |
| C90 | CCRUD / CTXLAB | CCRUDV / CTXLABV | CCRUDM / CTXLABM |
| COBOL | BCRUD / BTXLAB | BCRUDV / BTXLABV | BCRUDM / BTXLABM |
| PL/I | PCRUD / PTXLAB | PCRUDV / PTXLABV | PCRUDM / PTXLABM |
| Fortran 77 | FCRUD / FTXLAB | FCRUDV / FTXLABV | FCRUDM / FTXLABM |

Use the same language commands as in section 1, replacing KEYC with CCRUD or CTXLAB and so on. REXX uses ADDRESS DSNREXX. C90 and PL/I end EXEC SQL with a semicolon. COBOL uses END-EXEC. Fortran uses logical source lines. MVS JCL embeds the program. VSE expects the corresponding CMS source member.

Assembler SQL examples use a REXX adapter. Under CMS assemble ASQL and RUN ASQL with RTXLAB EXEC accessible. Under TSO store ASQL.ASM as ASQL and RTXLAB.EXEC under its own name, then run ASM ASQL. These use SVC 202 and 203 respectively. For VSE submit ASQLV with ASQL.ASSEMBLE and FROMVS.EXEC. The assembler writes the ID and amount to DOS.SQLIN. A following REXX step reads that record and binds its fields in SQL. This job allocates the input cluster once. These examples do not require a native assembler SQL preprocessor.

## 3. CICS

For the cross-partition exercise see CICS/FILE-CONTROL.md. Use a fresh region and the supplied table source. Run ICVA LAB1, FCT841 in CMS, then SUBMIT FCTREAD JCL A TO VSE and RECEIVE VSE. Finish with ICVP LAB1.

For CICS SQL the supplied C90, COBOL, PL/I and Fortran programs are SQLTX, TXCOB, TXPLI and TXF77. Install CICS on the VSE guest before submitting CICS jobs. The JCL names append V for VSE and M for MVS. Each increments demo.amount by 1, commits at SYNCPOINT, adds 10 and rolls that change back. Check SELECT amount FROM demo WHERE id = 1. Each job leaves a net increase of one. No distributed atomic commit between VSAM and MariaDB is provided.

## 4. Repeat the checks

On macOS or Linux, start in the project root. Only use the optional SQL argument against the disposable schema. The tests create their own temporary VM state and write to the configured SQL lab when SQL is selected.

    export ESA390_SQL_CONFIG="$PWD/labs/841/SQL/lab.properties"
    cd labs/841
    CPATH="../../ESA390-0.84.1.jar:../../test:../../CICS/test:."
    java -cp "$CPATH" clojure.main tests/guest.clj
    java -cp "$CPATH" clojure.main tests/guest.clj sql
    java -cp "$CPATH" clojure.main tests/cics.clj

The CICS test checks the balance independently on 127.0.0.1 port 33919 with testapp and ESA390_DB_LAB. Keep these settings for automated SQL checks. See the project README for the full regression.
