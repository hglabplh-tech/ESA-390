# Preparing CICS and SQL programs on MVS and DOS/VSE

The lesson uses one program and one execution per job. Each example is complete for ESA/390 0.84.2. Use a disposable VM and database. Do not mix the example members with production files.

## Choose a job

Append M for MVS or V for VSE and the extension .JCL. For example, PREBM.JCL contains the complete MVS COBOL job with SQL and CICS. PREBV.JCL is its VSE counterpart.

| Language | SQL and CICS | SQL only | CICS only | MVS HOST | VSE precompiler | Translator | MVS / VSE compiler |
|---|---|---|---|---|---|---|---|
| ANSI C90 | PREC | DBC | TXC | C | ARIPRPB | DFHEDP1$ | CCNDRVR / CC |
| COBOL | PREB | DBB | TXB | IBMCOB | ARIPRPC | DFHECP1$ | IGYCRCTL / COBOL |
| PL/I | PREP | DBP | TXP | PLI | ARIPRPP | DFHEPP1$ | IBMZPLI / PLI |
| Fortran 77 | PREF | DBF | TXF | FORTRAN | ARIPRPF | CICSF77 | IEYFORT / FORTVS |

CICSF77 is a teaching extension. VSE reuses the project translator names. The aliases and simplified DDs model a small subset of host JCL. The final execution of a CICS program starts a private batch transaction. On a production system the region runs an installed program.

## First run without a database

Use an authorized CMS submitter such as MAIN. Install CICS on the VSE guest first if needed with CP MSG OPERATOR INSTALL CICS VSE. Import as text on A, preserving columns. MVS/TXCM.JCL becomes TXCM JCL A. For VSE copy VSE/TXCV.JCL and CMS/TXC.C to TXCV JCL A and TXC C A. The VSE translator-only jobs read the corresponding separate CMS member. MVS jobs and VSE SQL jobs contain their source inline.

    SUBMIT TXCM JCL A TO MVSG
    RECEIVE MVS MVSG 1
    SUBMIT TXCV JCL A TO VSE
    RECEIVE VSE

Replace MVSG and VSE with configured guest IDs where applicable. Use the actual returned MVS job number instead of 1. Retry RECEIVE when still active. Expect RC 0. These examples exercise SYNCPOINT, SYNCPOINT ROLLBACK and RETURN.

## SQL setup and execution

On an isolated MariaDB instance at 127.0.0.1 port 33919, run SQL/setup.sql once as a database administrator to create a fresh esalab schema. Use transactional tables. Give the lab account testapp SELECT, INSERT, UPDATE and DELETE on esalab only. Supply ESA390_DB_LAB securely in the launch environment. SQL/lab.properties maps LAB to the JDBC URL and limits guest identities. Change it for your installation. The automatic checker assumes the supplied loopback address, account and port.

    export ESA390_SQL_CONFIG="$PWD/labs/842/SQL/lab.properties"
    sh start.sh --state-dir "/absolute/path/to/your/lab-state"

Import MVS/PRECM.JCL and VSE/PRECV.JCL on the sender's A disk. Submit one at a time.

    SUBMIT PRECM JCL A TO MVSG
    RECEIVE MVS MVSG 2
    SUBMIT PRECV JCL A TO VSE
    RECEIVE VSE

Each PRE job adds one to demo.amount for id 1, commits through CICS, then adds ten and rolls back that second change. Check with SELECT amount FROM demo WHERE id=1 before and after each job. Starting at 42, the two runs leave 44. DB jobs use SQL COMMIT and ROLLBACK on txlab and print BEFORE 42 and AFTER 42. A printed precompiler success alone does not establish a successful transaction.

## How the steps communicate

1. MVS DSNHPC reads SYSIN with PARM='HOST(C)' or the corresponding language. SYSCIN carries translated host source. DBRMLIB carries an ordered request list. The corresponding VSE card is // EXEC PGM=ARIPRPB,SIZE=AUTO,PARM='PREP=PREC' followed by SYSIPT source and a line containing /*. The VSE alternative // EXEC PREP,SOURCE=PREC reads PREC C from the sender instead. Remove the inline source and delimiter when using this alternative.
2. The CICS translator consumes the SQL output and produces SYSPUNCH plus call sites. Omit this step for SQL-only work. For CICS-only input start at this step.
3. The compiler consumes the preceding source and writes a logical SYSLIN object. The MVS IEWL step reads SYSLIN and creates SYSLMOD. The VSE LNKEDT,PHASE=name step makes a job-local phase. Use distinct temporary names for each output. VSE work files are implicit.
4. The optional MVS IKJEFT01 step accepts BIND PACKAGE(LAB) MEMBER(PREC) in SYSTSIN and checks the DBRMLIB connection and member against the named program. This registration exists within this job. VSE uses the preparation step directly. Database access still occurs dynamically through JDBC.
5. On MVS use PGM=PREC with STEPLIB pointing at &&PREC. VSE uses EXEC PREC. The module and request list disappear when the job ends. These examples do not support arbitrary preceding utility steps, permanent PDS members or unrelated runtime file DDs. Incorrect compiler selection or disconnected work files fail job validation.

For integrated one-step CICS examples see labs/841/MVS and labs/841/VSE in the full distribution. For regression run the following from the project root with the exported database variables and an initialized test database.

    sh build.sh --build
    (cd labs/842 && java -cp "../../target/ESA390-0.84.3.jar:../../test:../../CICS/test:." clojure.main check.clj)

The checker uses scratch station volumes and verifies the database effect of each combined job. It changes lab data. The Clojure test suite also checks invalid wiring and scratch disk cleanup.

## CMS scratch VSAM

Choose an unused virtual address. The following two DEFINE forms are alternatives. Issue only one.

    CP DEFINE T3390 AS 291 CYL 4
    CP DEFINE T3390 291 4

The emulator automatically formats a private VSAM pack with catalog TEMP.CAT. This is a project convenience. CP QUERY TDISK is a project command. Use the address directly without CMS FORMAT or a CMS file mode.

    CP QUERY TDISK
    VSAM 291 LISTCAT
    VSAM 291 DEFINE CLUSTER (NAME(LAB.TEST) INDEXED KEYS(4 0) RECORDSIZE(8 40))
    VSAM 291 LISTCAT
    VCRUD

Copy CMS/VCRUD.EXEC as VCRUD EXEC A first. It writes, reads, changes and deletes its own sample key. Expect 0001FIRST and 0001SECOND. The sample assumes a new empty cluster.

The emulator allows three private temporary disks per CMS VM, each 1 to 16 cylinders. Disconnect keeps them. **CP DETACH 291 destroys the temporary pack. LOGOFF, FORCE and normal system shutdown also remove it.** A crash can leave an orphan host temporary directory. There is no recovery through cp.edn. Do not store important data on a temporary disk.

## Persistent alternative

As MAIN, with HGLABPLH logged off, check that address 291 and serial LAB291 are unused. This creates a fresh pack on the emulator, not an import of an existing OS image.

    CP QUERY DIRECTORY HGLABPLH
    CP MSG OPERATOR INSTALL VSAM HGLABPLH 291 LAB291 4 LAB.CAT

Log on as HGLABPLH and issue VSAM 291 LISTCAT. Define LAB.TEST once as above. The permanent pack survives LOGOFF. Do not issue both examples at the same address in one session.

## IBM references

- [Db2 for z/OS Application Programming and SQL Guide](https://www.ibm.com/docs/en/SSEPEK_12.0.0/pdf/db2z_12_apsgbook.pdf#page=900) describes precompilation before translation.
- [CICS-supplied translators](https://www.ibm.com/docs/en/cics-ts/5.6.0?topic=compilation-cics-supplied-translators) gives the z/OS translator names.
- [Db2 Server for VSE and VM](https://public.dhe.ibm.com/ps/products/db2/info/vr7/vmvse/HTML/db2v71p/aritmst08.HTM) lists the ARIPRP language suffixes.
- [Introduction to the New Mainframe, z/VM Basics](https://www.redbooks.ibm.com/redbooks/pdfs/sg247316.pdf#page=152), example 5-34, illustrates temporary allocation and QUERY VIRTUAL DASD on IBM z/VM. [CP Command and Utility Reference](https://publibz.boulder.ibm.com/epubs/pdf/hcse4a20.pdf#page=197) describes the extended syntax. On IBM z/VM allocation depends on the installation and does not by itself initialize a VSAM catalog.
