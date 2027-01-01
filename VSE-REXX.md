# ESA/390 0.83.8 • REXX, VSAM and SQL lab

Apply the patch once at the ESA838-MariaDB-Full project root or extract the full archive in a fresh directory. Back up your VM state first. Rebuild with Java 21 and sh build.sh --build. The package installs no guest data automatically. Transfer the selected CMS and VSE files as text to a scratch CMS disk (A below). Check names first. Use a disposable lab VM for provisioning and a fresh cluster. Do not copy test state into a working VM.

## REXX on DOS/VSE

The same interpreter handles CMS, MVS and VSE. The VSE job uses the submitting user for SQL authorization. Install RXHELLO EXEC and RXHELLO JCL on the same CMS disk. As an authorized sender run

    SUBMIT RXHELLO JCL A TO VSE
    RECEIVE VSE

The deck uses // EXEC REXX=RXHELLO,PARM='WORLD'. Parameters on job cards are folded to uppercase. A successful job stores a previously absent EXEC in the VSE member library. Submitting newer source runs that source but leaves any existing local member unchanged. At the VSE console try

    REXX RXHELLO Harry
    EXEC RXHELLO Harry
    CLIST RXHELLO EXEC

The direct calls use the VSE identity and have no DLBLs. CEXEC name text sets a local member and can replace one. SAY produces spool lines in batch. EXIT supplies the step RC. VSE exposes USERID and LISTIO. Other CMS and TSO services are not implicitly available. This is a subset, without a full JCL command environment or CICS cross-partition services.

## VSE VSAMIO

Upload VSECRUD EXEC and VSECRUD JCL. The job defines a new LAB.RXDEMO KSDS on the default VSE pack. Run once only on a scratch pack with that name unused.

    SUBMIT VSECRUD JCL A TO VSE
    RECEIVE VSE

For further runs omit the IDCAMS step and use the DLBL and REXX cards. Expected output is HELLO VSE, 0001FIRST and 0001SECOND. The sample deletes only its inserted key after successful writes and reads. An interrupted job may leave the test key in place. VSAM writes are independent of SQL rollback.

    // DLBL DEMO,'LAB.RXDEMO',,VSAM
    // EXEC REXX=VSECRUD,PARM='VSE'

Use VSAMIO directly in the EXEC. Use uppercase keywords and DD names of up to seven characters. Data are Cp037 text. This example uses KSDS with a 4-byte key at offset zero and records up to 80 bytes. See [the extended access lab](ACCESS-LAB.md) for other layouts and REXXC. For fixed records supply the full length.

    'VSAMIO WRITE FILENAME DEMO RECORDS 1 STEM ROW. OPEN_UPDATE'
    'VSAMIO READ FILENAME DEMO STARTKEY 0001 STEM ROW.'
    'VSAMIO UPDATE FILENAME DEMO STEM ROW.'
    'VSAMIO DELETE FILENAME DEMO STARTKEY 0001 CLOSE'

READ fills ROW.0 and ROW.1 onward. Without STARTKEY it advances sequentially. VSE STARTKEY on READ finds the first equal or greater key, so compare the returned key before changing a record. UPDATE uses its embedded key. VSE DELETE can operate on several rows. Verify key equality before deletion. OPEN_READ and OPEN_UPDATE set the access mode. RECORDS 0 supports open or close without transferring rows. RECORDS * on input reads up to 10000 rows, on write or update set stem.0 first. PROCESSED, FILETYPE, RECLEN, KEYPOS and KEYLEN accept result variable names. RC 0 indicates success, 2 a short read, 8 an I/O failure, 9 a duplicate key. Check RC immediately. Multirow writes can partly succeed. VSE OPEN_WRITE clears the base file. See ACCESS-LAB.md for the tested return codes and limitations.

RXSEQ JCL and RXSEQ EXEC demonstrate sequential EXECIO DISKR. The supplied deck assumes scratch volume D001 at 160 and a free track 2. Adjust both EXTENTs and ASSGN for another lab. Do not run that deck on an existing data pack. DISKW is implemented for sequential DLBLs but was not separately exercised.

## CMS disk reassignment

Finish all open file work first. Confirm A maps to 191 and K is unused. Issue these individually at the CMS prompt, not from an EXEC on A. Stop on any error.

    QUERY DISK
    GETFMADR A
    RELEASE A
    ACCESS 191 K
    GETFMADR K
    RELEASE K
    ACCESS 191 A
    GETFMADR A

RELEASE removes a session file mode. It leaves the CP assignment and data intact. ACCESS can replace an existing mode. No formatting is involved. If moving to K fails, restore ACCESS 191 A.

## Permanent private CMS VSAM disk

Project extension. Check the directory and backups before provisioning. With HGLABPLH logged off, as MAIN verify device 291 and serial LAB291 are unused. Use a new address and serial. Never use your A disk. For example

    CP QUERY DIRECTORY HGLABPLH
    CP MSG OPERATOR INSTALL VSAM HGLABPLH 291 LAB291 4 LAB.CAT

This creates a persistent four-cylinder VSAM pack and initializes its catalog. Use an installed CMS account. The user signs on and issues

    VSAM 291 LISTCAT
    VSAM 291 DEFINE LAB.TEST
    VSAM 291 LISTCAT
    VCRUD

Upload VCRUD EXEC first. DEFINE creates a variable KSDS with average 40, maximum 80, key 4 at offset 0. The pack uses a device number instead of a CMS mode. Do not use CMSFORMAT or ACCESS on it. ADDRESS VSAM and DLBL DEMO 291 LAB.TEST are local CMS extensions. CMS STARTKEY is exact. The temporary IBM CP DEFINE T3390 path is not implemented.

## Portable SQL exercises

See MARIADB.md for the LAB alias and credentials. Have an administrator run examples/vse-rexx/setup.sql once in a fresh transactional database and grant the application SELECT, INSERT, UPDATE and DELETE on labrow only. Use a transactional storage engine. No Db2 installation is needed. The name DSNREXX selects the emulator adapter. SQL statements use a common standard subset, with host-specific bindings. No claim of full SQL:2023 conformance.

    RCRUD
    CC CCRUD A
    CRUN CCRUD A
    COBOL BCRUD A
    RUN BCRUD
    PLI PCRUD A (BOTH
    RUN PCRUD
    FORTVS FCRUD A
    RUN FCRUD

Each example connects, inserts a distinct primary key, reads 42, updates, reads 57, deletes its own row, commits and disconnects. Duplicate keys stop the exercise. An uncommitted transaction is rolled back at SQL scope exit. For VSE upload RCRUD EXEC and RCRUD JCL and issue SUBMIT RCRUD JCL A TO VSE followed by RECEIVE VSE.

## Reproduction

From the project root run sh sql/regression.sh. For each of disk.clj and vse.clj use

    java -cp 'target/ESA390-0.83.8.jar:test:CICS/test:.' clojure.main examples/vse-rexx/disk.clj

test.clj additionally requires the disposable sql/lab.properties environment, demo.sql and setup.sql on port 33919. It is not a production database test.

## IBM references

- [REXX/VSE Reference, chapter 10, VSAMIO](https://publibfp.dhe.ibm.com/epubs/pdf/iesrre31.pdf#page=196)
- [Introduction to the New Mainframe, z/VM Basics](https://www.redbooks.ibm.com/redbooks/pdfs/sg247316.pdf#page=152)
