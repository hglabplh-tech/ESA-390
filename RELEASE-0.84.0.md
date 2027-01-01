# ESA/390 0.84.0 • Keyed files and CICS access

Built from ESA838-Access-Full. See [installation](README-0.84.0.md) and [VSAMIO operands and return codes](ACCESS-LAB.md).

## Duplicate alternate keys

The following example defines a primary key in bytes 1–2 and a secondary key in bytes 3–4. Offsets start at zero. Use a fresh private test pack.

    VSAM 291 DEFINE CLUSTER (NAME(DEMO.K) INDEXED KEYS(2 0) RECORDSIZE(4 4))
    VSAM 291 DEFINE AIX (NAME(DEMO.A) RELATE(DEMO.K) KEYS(2 2) NONUNIQUEKEY)
    VSAM 291 DEFINE PATH (NAME(DEMO.P) PATHENTRY(DEMO.A))

Write 01AA and 02AA to the base. Both are now visible through DEMO.P. Read STARTKEY AA and then read again without STARTKEY or CLOSE on the first request. The view sorts by alternate key and uses base order for ties. RECORDS * continues through later keys too. Use the base key for changes when a group has duplicates. An ambiguous update or delete returns 3. UNIQUEKEY remains the default. The emulator derives this view from the base on each scan. It does not allocate another B-tree. Use 0.84.0 or later for any pack with NONUNIQUE entries.

## Cross-partition VSAMIO

1. Enter the installed VSE CICS session. Issue **ICVA LAB1** to register that region within this CP instance.
2. As MAIN in a scratch CMS session, run CROSS EXEC from CMS/CROSS.EXEC once. This writes 0001HELLO to CUSTOMER. It reads through the remembered application binding and closes it.
3. Copy CMS/CROSSV.EXEC and VSE/CROSSV.JCL to the same CMS disk. Use **SUBMIT CROSSV JCL A TO VSE** and **RECEIVE VSE**. Expect 0001HELLO and RC 0.
4. Issue **ICVP LAB1** in the owning CICS session. Subsequent requests naming LAB1 return 8 until registered again.

The application name defaults to the CICS user. Use 1–8 letters or digits. An application is registered in memory until stopped or CP exits. On a new boot register it again. The submitting CP identity must be enabled in SNT and have the relevant FILE permission in RCT. UPDATE requires WRITE. The first demo FCT entry CUSTOMER has a four-byte key at offset zero, 32-byte records and 14 slots. This eight-character file name is a project extension. Local REXX file IDs have a seven-character maximum.

Requests share the active region page. A conflicting task or lock returns 7. A closed or disabled file returns 8. Unauthorized requests return 12. OPEN_WRITE maps to OPEN_UPDATE here and never empties the file. Each successful change publishes the KSDS and checkpoint together. No multi-request transaction is implied. This is a local demonstration region, without external CICS networking or general FCT routing.

## Keyed guest calls

EXEC VSAM is a project preprocessor extension. The four forms below show the C90 and PL/I delimiters.

    EXEC VSAM WRITE F FROM :row;
    EXEC VSAM READ F KEY :k INTO :row;
    EXEC VSAM UPDATE F FROM :row;
    EXEC VSAM DELETE F KEY :k;

COBOL ends each with END-EXEC followed by a period. Fortran 77 uses a logical statement starting in column 7 without a semicolon. Declare VSAMRC as an integer status variable. Use character fields and a full key. WRITE and UPDATE extract the key from the record at the catalog offset. READ and DELETE require equality. A missing key returns 3 and a duplicate insert returns 9. Use a C character array large enough for the record plus its terminating zero. This interface is for Cp037 text. Fixed character inputs in PL/I, COBOL and Fortran lose trailing whitespace. Use REXX hex keys for binary searches.

The samples insert 103, change the payload, clear the buffer, read A103BBNEXT, and remove the test row. Run only on a disposable cluster. After creating LAB.KEY with ACCESSV as in the access lab, transfer the four CMS/KEY sources and issue

    FILEDEF F VSAM 291 LAB.KEY
    CC KEYC A
    CRUN KEYC A
    PLI KEYP A (BOTH
    RUN KEYP
    COBOL KEYB A
    RUN KEYB
    FORTVS KEYF A
    RUN KEYF
    FILEDEF F CLEAR

VSE/KEY?V.JCL requires the corresponding CMS source and a fresh scratch volume for each job. MVS/KEY?M.JCL includes the source and needs an existing LAB.KEY KSDS with KEYS(3 1) RECORDSIZE(8 40). The batchkey.clj test preallocates this on a temporary image. MVS SYSRES protection stays enabled. Shared read-only DDs reject modifications. Compiled programs use DDs directly. The CICS_APPLID relay is for REXX.
