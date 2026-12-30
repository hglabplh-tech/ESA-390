# Rebuilding ALGOL F on ESA/390 0.83.1

The complete compiler build runs under CMS. The installer only copies source
members. The guest REXX procedure assembles the compiler, its two drivers and
the adapted storage runtime, binds the phases and writes both command modules.
The emulator supplies generic assembler, file and loader services. There is no
host ALGOL compiler step. The earlier offline build is optional reference material.

## Prepare a copy of the state

Start with the [installation guide](README-0.83.1.md). Stop the VM. Back up
the entire state and every external volume before changing disk mappings.
Check that MAIN owns writable FBA 193 as C and the other users have 195
linked read-only to MAIN 193 as P. The installer follows existing links.
It does not create missing user links or change their access rights.

From the extracted Full project, set STATE to the absolute path containing
cp.edn. Use JDK 21 and shasum. Run the following in the host shell.

    sh install-compiler.sh "$STATE"
    java -jar ESA390-0.83.1.jar --state-dir "$STATE"

The installer verifies guest/CMS.SHA256. It rejects a different existing
source of the same name. An identical install is a no-op. For new members
it saves cp-UUID.edn.backup, writes a new MAIN-193-UUID.fba and verifies the
complete file map and date metadata before switching the directory mappings.
Keep both volumes. The original disk is retained. Provision about 9 MiB free
for a standard disk, more for larger installations. If rollback is needed,
stop immediately, preserve the current state and restore the matching pre-install
directory and volumes together. Reverting a directory after subsequent work
can hide newer data.

ESA831-CMS.zip includes a standalone example volume from a clean lab after
GENMOD, with volume ID B00001, start block 2 and length 16386. It also contains
the 38 source members under sources/. Never overwrite your disk with this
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

    FILELIST BUILD EXEC P
    EXECLOAD BUILD EXEC P

Check that the reported mode is P before continuing.

    EXEC BUILD P B NEW
    EXECDROP BUILD EXEC P

This puts all 19 outputs on B. Private modules may take precedence over P.
To test the shared compiler first, use a user without a private module.
Place guest/algol/LOOP.ALGOL on A as LOOP ALGOL with no existing LOOP TEXT
or LOOP LISTING. Issue these CMS commands.

    ALGOL LOOP
    LOAD LOOP
    START
    RUN LOOP

Expect RC 0. The loop computes a sum and has no print statement. INVALID
should give RC 8 and IEX081I. See [runtime limits and MVS](ALGOL-830.md).
The adapted IHIFSA includes the storage and arithmetic path. Full historical
dataset I/O, tracing, procedure support and the entire math library are outside
this build. Rebuilding the compiler does not supply those runtime routines.

## Build map and command reference

The 24 ASSEMBLE, 11 MACRO, two BIND and one EXEC members come from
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
IHIFSA becomes IHIFSAIN TEXT on the destination disk.

LOAD reads name BIND from mode. Each line contains a group entry, one or
more TEXT names from work and optional exports after a slash. A leading
asterisk marks a comment. Group-local names stay private. GENMOD requires
the matching loaded binary. The result is ALGMVS MODULE or ALGOL MODULE.
For example, after the assembly stages on B, the CMS driver is built with

    LOAD ALGOL (PHASES C B
    GENMOD ALGOL C (NEW

Run sh verification/rebuild831.sh in the project root for a disposable test.
It checks both disk layouts, duplicate protection, CMS examples and an MVS
job supplied with the CMS-built module and runtime. The 0.83.0 binaries are
read as comparison data only. Eight phase timestamps and the runtime ESD
name (IHIFSARA instead of IHIFSA) are accounted for in the comparison.
