# ALGOL F runtime on ESA/390 0.83.2

[Install the release](README-0.83.2.md) · [Build under CMS](CMS-BUILD.md)

## Study the code

The recovered input contains 33 assembler members and four macros. The
recovery procedure in tools/algol-f/runtime.py verifies the source tape
hash and decodes fixed 80-byte EBCDIC cards. The earlier offline port.py
and build.sh preserve the old 0.83.0 experiment. Use the guest BUILD EXEC
for the current port. Keep the historical originals separate from guest
upload files, since several filenames coincide.

guest/cmsbuild contains the adapted runtime. Three tape members each held
two separately terminated assemblies. IHILEX follows IHILAT, IHIOAR follows
IHILLO and IHIOBO follows IHIOBA on the original tape. They now have
separate files, giving 36 runtime assemblies. IHIFSAIN.BIND specifies
their order. The first deck supplies the initial entry. The compiler
supplies IHIDSTAB and IHIENTIF in the compiled application.

| Members | Purpose |
|---|---|
| IHIFSA, IHIERR, IHIERM | Storage, activation records, return stack, error paths and messages |
| IHIFDD, IHIFDI, IHIFII, IHIFRI, IHIFRR | Power routines |
| IHISAT, IHISEX, IHISLO, IHISSC, IHISSQ | Short arctangent, exponential, log, sine/cosine, square root |
| IHILAT, IHILEX, IHILLO, IHILSC, IHILSQ | Long precision functions |
| IHIIOR, IHIGPR, IHISYS | Dataset operations, positioning and system services |
| IHIIAR, IHIIBA, IHIIBO, IHIIDE, IHIISY | Array, Boolean, number and symbol input |
| IHIOAR, IHIOBA, IHIOBO, IHIOIN, IHIOST, IHIOSY, IHIOTA, IHISOR, IHILOR, IHIPTT | Formatting, conversion tables and output |

The guest assembler contains the numerical routines, parameter handling
and record processing. Generic emulator changes collect TEXT decks into
ESALIB1, bind them with the application and bridge text DDs to CMS FILEDEF.
No guest mathematical routine calls a host math function. The Java Math
calls in verification scripts are test oracles.

## How to run

Use an unused A-disk filename for every example. Upload the .ALGOL text
sources under guest/algol as CMS filetype ALGOL. Check that the corresponding
TEXT and LISTING targets do not exist. Compile before setting FILEDEF.

    ALGOL REC
    FILEDEF ALGLDD01 DISK FACTOR DATA A
    RUN REC
    FINIS ALGLDD01
    TYPE FACTOR DATA A

REC computes factorial recursively. Expect +120. PROC is a simpler
call-by-value example. It assigns DOUBLE(7) to a local variable.

For INPUT, create NUMBER DATA A with one record containing 123 followed by
a semicolon. Use the semicolon as an explicit numeric delimiter. A bare
number followed only by blanks can provoke another read and RC 16 at EOF.

    ALGOL INPUT
    FILEDEF SYSIN DISK NUMBER DATA A
    FILEDEF ALGLDD01 DISK RESULT DATA A
    RUN INPUT
    FINIS SYSIN
    FINIS ALGLDD01
    TYPE RESULT DATA A

Expect +123. For TWO give the input record two delimited numbers, for
example 123 followed by a semicolon, a space, 21 and a semicolon. The
result is +144. REALIO reads and formats a real number. Use a fresh output
filename each time. FINIS removes a mapping and leaves its file intact.

SYSIN supplies EBCDIC FB80 input. On RC 0 each nonempty mapped output DD
other than SYSIN is written as text, trimming trailing blanks. An existing
target is rejected. Publication of multiple DDs is sequential. A failure
does not undo earlier output. FINIS the bindings before running unrelated
binary programs. For MVS the example ALGLOOP.JCL contains the CMS-built
ALGMVS module and IHIFSAIN library as base64 card data. Regenerate it with
tools/guest/mvs.py after changing the guest modules.

## Tests and limits

Run these commands in the project root using JDK 21.

    sh verification/rebuild831.sh
    java -cp 'ESA390-0.83.2.jar:test:CICS/test' clojure.main verification/extra832.clj
    java -cp ESA390-0.83.2.jar clojure.main verification/long832.clj

The first run creates a private state, installs source only and exercises
both disk layouts. Expect two duplicate-target errors on the deliberate
second NEW builds. The second runs the packaged CMS binaries. The third
calls long precision entries through a small assembler driver. The test
arguments cover selected values and do not establish numerical accuracy
over all inputs.

The port retains limitations. System-specific JFCB metadata, DCB exits,
asynchronous channel completion and all OS/360 positioning modes are not
reproduced. The I/O port uses a synchronous monitor, a static event area
per module and a simplified job file control block. The verified input path
uses SYSIN and the primary output test uses ALGLDD01. Arbitrary binary or
blocked data, concurrent reentry, other DD layouts and every array or
Boolean routine have not been verified. IHIFSA still terminates on some
errors instead of running the full historical tracing and diagnostic paths.
Treat this as a working guest port with the recovered member set, not a
claim of complete historical behavior.

Run `sh verification/mvs832.sh` to compile INPUT under MVS and check the
ALGLDD01 spool record for +123. The script uses a temporary JCL file.
