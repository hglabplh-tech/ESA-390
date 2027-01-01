# ESA/390 0.83.8 • VSAMIO, VSE REXXC and SQL transaction lab

This update applies to ESA838-VSE-REXX-Full. Keep a backup of your state. Extract the full distribution to a clean directory, or apply the patch at the project root after saving local changes. Use Java 21 and run **sh build.sh --build**. Existing packs require no conversion. New AIX and PATH definitions and compiled VSE members require this build. Do not mount a pack containing these new entries with an older release. Keep a separate test state. The examples are supplied as source files, without an automatic installation onto your disks.

## CMS private VSAM pack

Check disk assignments first. Use a new address and unique serial. With the installed CMS target logged off, MAIN can issue this project-specific command once.

    CP QUERY DIRECTORY HGLABPLH
    CP MSG OPERATOR INSTALL VSAM HGLABPLH 291 LAB291 4 LAB.CAT

This creates a persistent volume and catalog. Do not CMSFORMAT a VSAM pack. Transfer the ACCESSV.EXEC, ACCESSP.PLI, ACCESSB.COBOL and ACCESSC.C files from CMS to unused names on the target's A disk. Log on to that CMS user. Run ACCESSV only on a fresh lab pack. It defines a KSDS, a unique alternate index and a path. It writes two rows and reads by alternate key.

    VSAM 291 LISTCAT
    ACCESSV
    VSAM 291 LISTCAT
    FILEDEF F VSAM 291 LAB.KEY
    PLI ACCESSP A (BOTH
    RUN ACCESSP
    COBOL ACCESSB A
    RUN ACCESSB
    CC ACCESSC A
    CRUN ACCESSC A
    FILEDEF F CLEAR

The alternate key AA yields A102AAOTHER. Sequential FILEDEF reads start at the lowest primary key and yield A101ZZFIRST. FILEDEF VSAM is a project-specific text input snapshot of a base cluster. The PL/I, COBOL and C90 examples read it. Use VSAMIO for keyed changes. No COBOL indexed-file syntax is implied.

Additional new clusters can be defined at the CMS prompt as follows.

    VSAM 291 DEFINE CLUSTER (NAME(LAB.EVENTS) NONINDEXED RECORDSIZE(20 100))
    VSAM 291 DEFINE CLUSTER (NAME(LAB.SLOTS) NUMBERED RECORDSIZE(40 40))
    VSAM 291 DEFINE CLUSTER (NAME(LAB.PEOPLE) INDEXED KEYS(6 2) RECORDSIZE(30 120))

A CMS EXEC uses ADDRESS VSAM followed by 'DLBL EVENTS 291 LAB.EVENTS'. This binding is local to the EXEC. Then use 'WRITE FILENAME EVENTS STEM ROW. RECORDS 1 CLOSE'. Use uppercase commands and DD names. CMS deliberately requires exact keys or record numbers for DELETE, one record per request. OPEN_WRITE clearing is disabled in this CMS environment. CMS STARTKEY is exact. The VSE rules below differ.

## DOS/VSE

The ordinary VSE path uses a DLBL card per cluster and the VSAMIO command directly. Copy CMS/RXORG.EXEC and VSE/RXORG.JCL to the same CMS disk. On a fresh disposable VSE pack run the following as an authorized sender.

    SUBMIT RXORG JCL A TO VSE
    RECEIVE VSE

The job contains IDCAMS creation cards followed by REXXC and RXRUN. It uses LAB.B, LAB.R, LAB.E, LAB.A and LAB.P. After successful creation, omit IDCAMS if reusing the files. Inserts with existing keys can fail. The ESDS appends on each run. Expected lines include ALT A102AAOTHER 2, BASE A101ZZFIRST 3, ESDS A102AAOTHER and the RRDS slot 7.

### REXXC and RXRUN

These project extensions reuse the common REXX compiler. They expand guest includes, generate assembler with the source in its data area, assemble and link the VSE image and invoke the interpreter by guest SVC 239. They do not generate native instructions for each REXX statement. RXRUN uses the stored image even if the EXEC changes. Recompile explicitly to replace that image.

    // JOB RXCDEMO
    // EXEC REXXC=RXHELLO
    // EXEC RXRUN=RXHELLO,PARM='COMPILED'
    /&

The matching files are CMS/RXHELLO.EXEC and VSE/RXCDEMO.JCL. When running at the VSE console with a local EXEC member, type the following.

    REXXC RXHELLO
    RXRUN RXHELLO Harry

Use the original RXHELLO JCL first if the interpreted source is absent locally. Job members are read from the submitting disk. Console calls have no job DLBLs. Job PARM text is uppercased. The source loader uses the EXEC member name for includes, without a separate DD search order.

### VSAMIO profile

    VSAMIO READ FILENAME dd STEM r. RECORDS 1 STARTKEY AA CLOSE
    VSAMIO READ FILENAME dd STEM r. RECORDS * STARTREC 2 CLOSE
    VSAMIO WRITE FILENAME dd STEM r. RECORDS 1 OPEN_UPDATE CLOSE
    VSAMIO UPDATE FILENAME dd STEM r. RECORDS 1 CLOSE
    VSAMIO DELETE FILENAME dd STARTKEY 101 RECORDS 1 CLOSE

* KSDS accepts a key length of 1 through 255 and a zero-based offset within the record. A cluster has a fixed key layout. Different clusters can have different layouts. VSE READ uses equal-or-greater positioning with optional prefix keys. Hexadecimal keys use X'F1F0F1'. The comparison uses unsigned Cp037 bytes.
* ESDS uses insertion order and one-based STARTREC. Updates preserve the original length. ESDS deletion is rejected.
* RRDS uses a 12-character prefix, one space followed by ten decimal digits and a space. The prefix is not part of the stored data. STARTREC skips empty slots. NUMBERED with unequal average and maximum selects the emulator's variable relative organization.
* AIX requires UNIQUEKEY, RELATE and KEYS. PATH names an AIX through PATHENTRY. The emulator persists the definitions, validates alternate uniqueness on base writes and derives the sorted view when accessed. BLDINDEX verifies an active relationship. It does not construct an independent on-disk B-tree. Both KSDS and ESDS may have unique alternate keys. Nonunique indexes and chaining paths are unsupported.
* READ fills the numbered stem and count. WRITE and UPDATE use the explicit number or stem.0, otherwise one record. With RECORDS * and absent stem.0 the first missing or empty input ends processing. A request is capped at 10,000 rows. Use smaller requests and check PROCESSED. Separate calls retain logical position until CLOSE. Cursor positions are not transaction locks. Concurrent writers can change the order.
* KEYLEN, KEYPOS, FILETYPE, RECLEN and PROCESSED take output variable names. RECORDS 0 can open or close without transferring rows. Use OPEN_READ or OPEN_UPDATE. **VSE OPEN_WRITE clears the base file**, including with RECORDS 0. Never use it to append. A failed operation may have already written earlier records. SQL rollback cannot restore VSAM records.
* For VSE DELETE, verify an exact key by reading and comparing it before deleting. STARTKEY is a lower bound. Never issue RECORDS * on a production DELETE. Use the disposable lab only.

### Tested return codes

| RC | Meaning in this release |
|---:|---|
|0|Successful request|
|1|Data truncated to record width|
|2|Short sequential read or delete|
|3|Key or slot missing, or search beyond last key|
|4|Read-only open on empty cluster|
|7|Overlapping file lock reported to the adapter|
|8|I/O failure, unavailable file or unsupported facility|
|9|Duplicate primary or alternate key|
|12|Write operation on read-only access or unsupported destructive mode|
|16|Request exceeds the bounded record budget|
|20|Syntax, unknown keyword, duplicate or invalid count|
|21|Missing or invalid operation|
|22|Invalid stem or absent numbered input|
|23|Invalid file identifier|
|24|Invalid password or CICS application operand|
|25|Invalid STARTKEY|
|26|Invalid STARTREC|

This table describes tested emulator behavior. RC 7 uses a simulated lock exception. RC 16 uses the lab resource bound. The adapter does not provide password authentication, cross-partition CICS access, full native VSAM feedback, or certified compatibility with all IBM return codes. Valid PASSWORD and CICS_APPLID requests fail closed. For the reference see [IBM REXX/VSE Reference, chapter 10](https://publibfp.dhe.ibm.com/epubs/pdf/iesrre31.pdf#page=195).

## SQL exercises

Use an isolated MariaDB instance. Open a host administration session with sh mariadb.sh --url jdbc:mariadb://127.0.0.1:3306/ -u dbadmin -p. Run the contents of examples/access/schema.sql once. It creates a new database esalab, table txlab, index tx_amount and five rows. Stop if the database exists. Choose a new database name in both the SQL and LAB connection instead. Ensure the server default engine supports transactions. Grant the LAB application user only SELECT and UPDATE on the lab table. Use MARIADB.md to define the LAB alias and password environment. Permit the submitting CMS IDs and the actual TSO guest/profile. No guest administrative privileges are needed.

All programs update their assigned row to 42 and commit. Then they read it, update it to 57, roll back and read 42 again. They finish the read transaction and disconnect. The first statement starts a transaction on the guest connection with autocommit disabled. The JDBC tests reset just the disposable row between platforms and check it independently. Do not use the test runner with production credentials.

| Language | CMS source | MVS | VSE |
|---|---|---|---|
|REXX|RTXLAB.EXEC|TSO/RTXLAB.EXEC under TSO|RTXLABV.JCL|
|C90|CTXLAB.C|CTXLABM.JCL|CTXLABV.JCL|
|COBOL|BTXLAB.COBOL|BTXLABM.JCL|BTXLABV.JCL|
|PL/I|PTXLAB.PLI|PTXLABM.JCL|PTXLABV.JCL|
|Fortran 77|FTXLAB.FORTRAN|FTXLABM.JCL|FTXLABV.JCL|

    RTXLAB
    CC CTXLAB A
    CRUN CTXLAB A
    COBOL BTXLAB A
    RUN BTXLAB
    PLI PTXLAB A (BOTH
    RUN PTXLAB
    FORTVS FTXLAB A
    RUN FTXLAB

Submit each VSE job with its corresponding CMS source on the same disk. For example, SUBMIT PTXLABV JCL A TO VSE followed by RECEIVE VSE. MVS JCL contains inline source. Place the MVS REXX source in RTXLAB.EXEC and issue EXEC RTXLAB under TSO. The executable TSO staging example is in examples/access/sql.clj.

The existing C90 and PL/I front ends preprocess EXEC SQL ending with a semicolon. COBOL uses END-EXEC and Fortran 77 uses logical source statements. Keep fixed-format code in columns 7 through 72 for COBOL statements and Fortran. REXX uses dynamic ADDRESS DSNREXX on the same MariaDB connection service. The examples demonstrate a subset of embedded SQL. Administrative DDL stays in the host SQL client. For insert, select, update and delete see the earlier CRUD members. For CICS, use SYNCPOINT and SYNCPOINT ROLLBACK instead of SQL transaction commands.

## Repeat the checks

Use a fresh extraction of the complete project and a dedicated desktop. Robot sends real key events. Never open production VM state for this check.

    sh build.sh --build
    sh examples/access/check.sh
    sh regression837.sh all

The existing regression runner still carries the name regression837.sh. It selects ESA390-0.83.8.jar at the project root. To test a local code change, copy the freshly built target JAR over the root JAR in the scratch extraction first.

The optional SQL runner is only for a freshly initialized local test instance on TCP 33919. It uses testapp, alias LAB and the guest IDs MAIN and MVSG/ADMIN. It resets amounts for keys 2 through 6. Set ESA390_DB_LAB in the environment. Initialize schema.sql on this scratch server, then run

    sh examples/access/check.sh sql

The older sql/integration.sh initializes a database of the same name. Use another clean test instance for that suite. To test the separately built host Scheme 48 interpreter run sh regression837.sh scheme48 with its absolute build directory as the second argument.
