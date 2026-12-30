# A disk-resident language for CMS and MVS

[0.83.2 installation](README-0.83.2.md) · [ALGOL runtime](ALGOL-832.md) · [HTTP and QUIC](HTTP.md)


[0.83.1 installation](README-0.83.1.md) · [Rebuild ALGOL F under CMS](CMS-BUILD.md)

[Release guide](README-0.83.0.md)

Start with guest/algol/ALGOL.ASSEMBLE and ALGMVS.ASSEMBLE. The CMS driver
reads the filename in the parameter list, connects SYSIN, calls IEX00000
and publishes SYSPRINT and SYSLIN. The compiler phases and the linked
runtime execute as guest machine code. The MVS driver uses the job's DDs.
There is no ALGOL parser or command registration in CP.

## Install on MAIN C

Allow about 700 KiB of free space plus directory overhead on MAIN C for
the shared files and optional sample job. Use a fresh staging directory
inside the state directory. Copy the files from guest/algol directly into
it. This example assumes a new HOST alias named STAGE and the default
administrative access for MAIN.

    mkdir "$STATE/stage"
    cp guest/algol/* "$STATE/stage/"

As MAIN, with C mapped RW to 193, define the alias. If an alias already
exists, check it first. DEFINE can change an existing definition.

    CP QUERY HOST
    CP DEFINE HOST UPLOAD STAGE stage

Run these HOST commands from a REXX EXEC, or issue the UPLOAD at the
local console with the corresponding upload directory selected.

    /* REXX */
    address HOST
    'USE UPLOAD STAGE'
    if rc <> 0 then exit rc
    'UPLOAD ALGINST EXEC A TEXT ALGINST.EXEC'
    exit rc

At the CMS prompt run the installer and check the directory.

    EXEC ALGINST STAGE
    FILELIST ALGOL MODULE C
    FILELIST IHIFSAIN TEXT C

The installer stops on the first nonzero RC. RC 4 means an existing file.
No REPLACE option is used. It is not transactional. Inspect any files
already installed before retrying. RC 28 can mean a full minidisk.
The shared files are ALGOL MODULE, IHIFSAIN TEXT, ALGMVS MODULE and
the two driver sources. Other CMS users with MAIN 193 linked as 195
read them through P. Verify with FILELIST ALGOL MODULE P. The application
ZIP alone does not write into an existing VM state.

## Compile, load and run

On a CMS user with the P link create LOOP ALGOL A with XEDIT, or upload
LOOP.ALGOL as TEXT to that user's A disk. Use a new filename with no
existing EXEC, MODULE, LISTING or TEXT of that name.

    'BEGIN'
    'INTEGER' I,S;
    S := 0;
    'FOR' I := 1 'STEP' 1 'UNTIL' 10 'DO'
    S := S + I
    'END'

    ALGOL LOOP
    TYPE LOOP LISTING A
    LOAD LOOP
    START
    RUN LOOP

START and RUN execute it twice. It has no print statement. A regression
probe reads S=55 and I=11 just before the outer block is released.
ASSIGN stores 1 and REAL stores hexadecimal floating-point 41A00000
(10.0). MINIMAL tests block entry and return. INVALID should produce
IEX081I and RC 8 without a new TEXT file. Check the RC before running.
An old TEXT, EXEC or MODULE can otherwise shadow the intended program.

Input is limited to 80 EBCDIC columns. RC 8 also signals a bad argument
count. RC 12 reports a DD transfer problem such as an existing output.
The listing is written before the object. If a TEXT file already exists,
the new listing may still have been created. Upload the supplied
IHIFSAIN.TEXT using TEXT because the binary deck already has an ESATEXT1
envelope. Do not convert the Base64 payload to uppercase.

## MVS job

The test used MAIN as the authorized sender for MTEST, an installed MVS
user. Log on to the MVS user and issue IPL 250 using its actual SYSRES
address. In a MAIN REXX EXEC use the following lines.

    /* REXX */
    address HOST
    'USE UPLOAD STAGE'
    if rc <> 0 then exit rc
    'UPLOAD ALGLOOP JCL C TEXT ALGLOOP.JCL'
    exit rc

    SUBMIT ALGLOOP JCL C TO MTEST

Use D JOBS and D JOB 1 at the MVS console, substituting the returned ID.
The BUILD step executes PGM=ALGMVS. GO runs PGM=LOADER using the preceding
successful SYSLIN and the IHIFSAIN DD. The STEPLIB and runtime are
in-stream Base64 data, a teaching extension. This does not require the
MVS user to access CMS P. Generate a different job from the project root.

    python3 tools/guest/mvs.py guest/algol/REAL.ALGOL \
      guest/algol/ALGMVS.MODULE guest/algol/IHIFSAIN.TEXT > REAL.JCL

## Historical 0.83.0 offline study path

For the current library use [the CMS build](CMS-BUILD.md). The following section and its limits describe the older offline subset only.

The guest-source package includes the original compiler ZIP from the supplied
archive and the adapted compiler members in guest/compiler. Keep that source collection off a small C disk. Only guest/algol contains installation files. The original source tape can
be obtained from [Jay Moseley's ALGOL F archive](https://www.jaymoseley.com/hercules/compilers/algol.htm).
Use Algol_F_Level_2_1_Source.zip. The recovery utility validates its SHA-256
before reading tape files 10 and 13. Use a new output directory.

    sh tools/algol-f/build.sh "New Archive.zip" Algol_F_Level_2_1_Source.zip work
    java -cp ESA390-0.83.0.jar clojure.main verification/values830.clj work

The build checks 14 assembly units and three reference decks. The recovered
FOR generator needs the base nibble restored after overwriting instruction
displacements. Its enlarged code group uses CP40 as a base, including
the return path in IEX50004. See tools/algol-f/fix_for.py.
The work/rt830 directory contains 33 runtime assembler members and four
macro members. The port script expands the storage definitions, places
the jump table in reserved slots and adapts OS initialization and cleanup.
The generated work/upload/IHIFSA.ASSEMBLE is the source of IHIFSAIN.TEXT.
The guest binder uses fixed cards and the legacy EX option. The ordinary
CMS ASSEMBLE defaults are not a substitute for this multi-phase build.

Only the ported fixed storage area and arithmetic path are linked.
Historical IHIIOR dataset I/O, full tracing, the complete mathematical
library and general procedure support are unverified or unavailable.
Unsupported I/O entries use abnormal termination. The historical compiler
can generate programs that need additional runtime members. The tests
make no general ALGOL 60 conformance claim.

## Reuse the interface for another language

1. Write a guest CSECT for the command. R1 addresses CL8 tokens beginning
   with the command name and ending in eight FF bytes. Save R14. Use a
   private save area in R13 for the compiler.
2. SVC 237 takes R1 pointing to five consecutive CL8 fields. They contain
   operation, DD name, CMS filename, filetype and filemode. READ80 reads
   source cards. PRINT creates a text listing. DECK creates an FB80 object
   in an ESATEXT1 wrapper. R15 returns 0 or 12. The DD map is local to the job.
3. Put the compiler decks and exported entry names in phases.edn. Link
   them with the driver using tools/guest/link.clj. The first entry in
   each phase descriptor is the monitor name. Each group links privately.
   Use LINK EP=name to transfer control to a phase.
4. Install the resulting MODULE under the command name. The existing CMS
   search resolves it. For one deferred-length SD deck with symbolic END,
   provide a same-named runtime TEXT whose default entry is the requested
   entry. The binder reads the final length and prepends this runtime.
   This limited convention does not implement a general library search.
5. For MVS supply an absolute STEPLIB module exporting the PGM name at
   its entry point. Keep DD record names explicit and check every RC.

The binder and image construction tools use the emulator's existing
assembler and linker offline. The supplied guest images run without Python.
