# Rebuilding ALGOL F on ESA/390 0.83.2

The complete compiler build runs under CMS. The installer only copies source
members. The guest REXX procedure assembles the compiler, its two drivers and
the 36 adapted runtime units, binds the phases and writes both command modules.
The emulator supplies generic assembler, file and loader services. There is no
host ALGOL compiler step. The earlier offline build is optional reference material.

## Prepare a copy of the state

Start with the [installation guide](README-0.83.2.md). Stop the VM. Back up
the entire state and every external volume before changing disk mappings.
Check that MAIN owns writable FBA 193 as C and the other users have 195
linked read-only to MAIN 193 as P. The installer follows existing links.
It does not create missing user links or change their access rights.

From the extracted Full project, set STATE to the absolute path containing
cp.edn. Use JDK 21 and shasum. Run the following in the host shell.

    # For an unmodified 0.83.1 source installation add --upgrade-831 before "$STATE".
    sh install-compiler.sh "$STATE"
    java -jar ESA390-0.83.2.jar --state-dir "$STATE"

The installer verifies guest/CMS.SHA256. It rejects a different existing
source of the same name unless --upgrade-831 permits its exact old hash. An identical install is a no-op. For new members
it saves cp-UUID.edn.backup, writes a new MAIN-193-UUID.fba and verifies the
complete file map and date metadata before switching the directory mappings.
Keep both volumes. The original disk is retained. Provision about 9 MiB free
for a standard disk, more for larger installations. If rollback is needed,
stop immediately, preserve the current state and restore the matching pre-install
directory and volumes together. Reverting a directory after subsequent work
can hide newer data.

ESA832-CMS.zip includes a standalone example volume from a clean lab after
GENMOD, with volume ID B00001, start block 2 and length 16386. It also contains
the 74 source members under sources/. The historical/ folder holds the 37
original runtime files for comparison only. Do not mix the two folders. Never overwrite your disk with this
example. Use the installer above for an existing system.

## Build as MAIN

Use a writable work disk with free space and no matching TEXT files. Check
for existing targets first. The default B of a fresh lab is sufficient.

    FILELIST BUILD EXEC C
    FILELIST * TEXT B
    FILELIST ALGOL MODULE C
    FILELIST ALGMVS MODULE C
    FILELIST IHIFSAIN TEXT C
    EXECLOAD BUILD EXEC C

**Continue only if EXECLOAD succeeds and reports C.** A separate BUILD EXEC
on A can edit DEMO DATA. Do not invoke BUILD by itself.

    EXEC BUILD C B NEW
    EXECDROP BUILD EXEC C

Expect BUILD COMPLETE ON C and RC 0. Drop the pinned procedure even after an
error. NEW stops at the first occupied output. Earlier successful writes remain.
RC 16 indicates invalid arguments. Check the last ASSEMBLE, LOAD or GENMOD
line for the failing step. REPLACE explicitly permits replacement of all
listed outputs, including intermediates. Use it only after checking every
target and taking a backup. Avoid concurrent builds and readers while publishing.
The build does not erase scratch files.

## Rebuild privately from P

    FILELIST * TEXT A
    FILELIST * TEXT B
    FILELIST BUILD EXEC P
    EXECLOAD BUILD EXEC P

Check that the reported mode is P before continuing.

    EXEC BUILD P B NEW
    EXECDROP BUILD EXEC P

This writes 36 runtime TEXT members on A, 16 compiler TEXT members on B and the three published files on B. Inspect both disks first. Private modules may take precedence over P.
To test the shared compiler first, use a user without a private module.
Place guest/algol/LOOP.ALGOL on A as LOOP ALGOL with no existing LOOP TEXT
or LOOP LISTING. Issue these CMS commands.

    ALGOL LOOP
    LOAD LOOP
    START
    RUN LOOP

Expect RC 0. The loop computes a sum and has no print statement. INVALID
should give RC 8 and IEX081I. See [runtime limits and MVS](ALGOL-830.md).
See the [runtime and dataset guide](ALGOL-832.md) for additional examples.

## Build map and command reference

The 59 ASSEMBLE, 11 MACRO, three BIND and one EXEC members come from
guest/compiler and guest/cmsbuild. COPY fragments stay on the source disk.
IHIFSA is the adapted, expanded fixed-card source. Editing an original macro
does not regenerate already expanded cards.

    ASSEMBLE name mode (LEGACY target work NEW|REPLACE [macro ...]
    LOAD name (PHASES mode work
    GENMOD name dest (NEW|REPLACE

These options are ESA/390 extensions. ASSEMBLE prepends the named MACRO
members in order and resolves COPY on the source disk. It emits target TEXT
on work. BUILD assembles OPTIONS, IEX00, IEX10, IEX11, IEX20, IEX21, IEX21M,
IEX30, IEX31, IEX31M, IEX40, IEX50, IEX51, IEX51M, ALGOL and ALGMVS there.
The 36 names in IHIFSAIN BIND also become TEXT decks. BUILD issues GENMOD IHIFSAIN with the LIBRARY option to collect them in IHIFSAIN TEXT. The first member is the guest entry module. The binary loader processes all decks before the application deck.

LOAD reads name BIND from mode. Each line contains a group entry, one or
more TEXT names from work and optional exports after a slash. A leading
asterisk marks a comment. Group-local names stay private. GENMOD requires
the matching loaded binary. The result is ALGMVS MODULE or ALGOL MODULE.
For example, after the assembly stages on B, the CMS driver is built with

    LOAD ALGOL (PHASES C B
    GENMOD ALGOL C (NEW

Run sh verification/rebuild831.sh in the project root for a disposable test.
It checks both disk layouts, duplicate protection, CMS examples and an MVS
job supplied with the CMS-built module and runtime. Both rebuilds start without any private compiler modules. The guest compiler runs before the private rebuild.
