# ESA/390 0.65.0 · EXEC CICS in C

The full 0.65.0 source archive includes these interfaces and [the new C/assembler bridge](C-ASSEMBLER.md). The historical mailbox instructions below describe the upgrade through 0.58.0 only; a mailbox is not required for this full archive.
[Compile source directly into CICS mapsets](PANEL-COMPILE.md#cics)


[Documentation](DOCUMENTATION.md) · [C interface](RETURNS.md) · [Assembler services](CICS/COMMANDS.md) · [CMS routing](COMMAND-LINES.md) · [Regression tests](test/esa390/cics_install_test.clj)

## Which guest runs the program?

The CMS CICS command connects to **DOS/VSE**. A permitted CMS submitter can run C or start a registered C transaction without CP administrator rights or the VSE password. Catalog management uses the separate authenticated VSE CICS console. MVS has an independent batch program. The local sample region has moved to CICSDEMO.

To upgrade a clean Git checkout at 0.50.0, stop the VM, back up its state and run the following from the directory containing project.clj.

    git am --3way ~/Downloads/ESA390-0.50.0-to-0.58.0.mbox
    git log -8 --oneline
    sh build.sh --offline

The series has eight commits. On 0.57.0 use only ESA390-0.58.0.mbox. See [build instructions](BUILD.md) and [upgrade notes](EXTENSIONS.md).

## Start from CMS

An operator installs the guest and its CICS directory once. The following example assumes a new user, a free address and a free volume label. Skip steps already completed. Set the VSE password using the existing secure console flow.

    CREATE USER VSE 1M
    INSTALL VSE VSE 150 VSE001 8 MAIN
    INSTALL CICS VSE

Use PANELDEMO on an existing CMS A disk to add the packaged examples without overwriting existing names. A newly created lab includes the files. Run the following as MAIN or another configured sender.

    CICS RUN CICSC
    CMS CICS RUN CICSC TO VSE
    SUBMIT CICSVSE JCL A TO VSE
    RECEIVE VSE

Each call runs [CICSC.C](CMS/CICSC.C) on the DOS/VSE partition. The expected text is Hello from CICS with RC 0. RUN consumes only its own reply. SUBMIT leaves the result for RECEIVE. The [VSE deck](VSE/CICSVSE.JCL) uses the project extension // EXEC CICS,SOURCE=CICSC. The VSE station checks submitter authorization, the volume and the reader. A missing target fails locally. No CP fallback occurs.

## Register a transaction and a screen

From a CMS window enter CICS VSE and authenticate to the VSE account. CICS alone selects VSE by default. Import [CICFORM.C](CMS/CICFORM.C) and the existing CLIENT STREAM on disk A. Add MODE(B) to either import for disk B. Source and stream must already exist and be readable.

    CICS VSE
    CEDA DEFINE PROGRAM(HELLO) SOURCE(CICFORM)
    CEDA DEFINE MAPSET(FORM) STREAM(CLIENT)
    CEDA DEFINE TRANSACTION(TEST) PROGRAM(HELLO) MAPSET(FORM)
    CEMT INQUIRE TRANSACTION(TEST)
    START TEST
    QUIT

As a permitted CMS user, start the installed transaction directly.

    CICS START TEST
    CMS CICS START TEST TO VSE

Type 123 into the first field and press Enter. Expect Input: 123. The bound screen appears once. The C program obtains the visible nonempty fields through panel("ENTRY", fields, capacity) or the assigned mapset name. It uses the [C field order](RETURNS.md). For an assembler member the mapping replaces a matching embedded stream or the sole embedded stream. An ambiguous replacement fails. Start assembler transactions inside the authenticated CICS console.

Use the following commands inside that console to inspect, change and retire resources.

    CEMT INQUIRE PROGRAM
    CEDA VIEW MAPSET(FORM)
    CEMT INQUIRE TRANSACTION(*)
    CEMT SET TRANS(TEST) DISABLED
    CEDA ALTER PROGRAM(HELLO) SOURCE(CICFORM)
    CEDA ALTER MAPSET(FORM) STREAM(CLIENT)
    CEDA ALTER TRANSACTION(TEST) PROGRAM(HELLO) MAPSET(FORM)
    CEMT SET TRANS(TEST) ENABLED
    CEDA ALTER TRANSACTION(TEST) MAPSET(NONE)
    CEDA DELETE MAPSET(FORM)
    CEDA DELETE TRANSACTION(TEST)
    CEDA DELETE PROGRAM(HELLO)
    QUIT

The directory stores a checked copy of each resource. Deleting the CMS original leaves the installed version intact. ALTER imports a replacement. Definitions are immediately active. Duplicate definitions, unknown references and removal of referenced resources fail. Disabled transactions stay disabled across restarts. IDs have four alphanumeric characters. Resource names have one to eight characters. PANEL is accepted as an alias for MAPSET. NONE removes a binding. CREATE, CHANGE, DROP and LIST retain their short forms. CEDA DELETE PROGRAM removes an imported C member. Installed assembler phases remain under the VSE phase manager.

## MVS batch

Install and IPL the MVS guest separately. Submit [CICSMVS.JCL](MVS/CICSMVS.JCL) from CMS using the configured MVS guest ID.

    SUBMIT CICSMVS JCL A TO MVSG

The job runs //RUN EXEC PGM=CICS and reads the C program from SYSIN. Inspect D JOB followed by the returned job ID at the MVS console. The output and RC match the VSE example. The MVS batch entry does not share the VSE resource directory.

## Translation and limits

The [preprocessor](CICS/src/cics/cguest.clj) scans C outside comments and quoted literals, accepts multiline statements ending in a semicolon and generates a checked C call plus a matching assembler service site. To inspect the two halves after building, use the following command.

    java -cp target/ESA390-0.65.0.jar clojure.main -m cics.cguest CMS/CICSC.C

The listing is diagnostic. RUN, CEDA and the JCL adapters invoke preprocessing automatically. Each transaction executes the project's [assembler kernel](CICS/README.md) with a private 16 KiB region and a separate bounded C heap. Service data uses fixed-length character buffers with CP037 conversion. Reserve a separate byte for a C string terminator when reading a record.

| Service | Supported operands |
| --- | --- |
| READ, READ UPDATE, WRITE, REWRITE, DELETE | FILE("CUSTOMER"), four-byte RIDFLD, 32-byte records |
| WRITEQ TS, READQ TS | QUEUE("MESSAGE"), 32-byte records |
| WRITEQ TD, READQ TD | QUEUE("OUTPUT"), 32-byte records |
| GET and PUT | TWA, CWA or COMMAREA with constant LENGTH |
| ENQ and DEQ | RESOURCE literal |
| SEND TEXT | FROM buffer and LENGTH to the job output |
| SYNCPOINT, SYNCPOINT ROLLBACK | Commit or back out the current unit |
| RETURN, ABEND | End with success or RC 12 |

Use simple C identifiers for FROM, INTO, RIDFLD and RESP. RESP(rc) returns the service code for inspection. An unhandled failure terminates the task. The guest compiler supports up to 64 service sites within the 8 KiB kernel code window. The translator rejects unsupported syntax. The C interface implements a subset of CICS. Queue, area and file contents in these private C tasks last for one execution. The registered program sources, mapsets, bindings and enablement are persistent. The existing disk-backed assembler region remains separate. These CICS commands implement this emulator's conventions and do not load IBM binaries.
