# Scheme 48 port status for 0.83.8

With the optional [CMS compatibility overlay](guest/s48unix/README.md), 36 of 38
original units compiled. The remaining two compile errors and the partial
link error are recorded in [the release log](verification/ESA838.txt).
The [host interpreter](SCHEME48-AUTO.md) remains the runnable path.

See [the fd-io build](guest/s48unix/README.md) for the corrected polling configuration. The following investigation records the original baseline without this overlay.

## Historical investigation for 0.83.7

Start with [the working host build](SCHEME48-DEVELOPMENT.md) as a reference. Keep platform support outside the upstream archive. The original native CMS experiment produced 20 of 38 objects. No IBM hardware run has been performed.

## Reproduce the first errors

From the project directory with JDK 21, run each command separately and retain its output.

    sh scheme48/compile.sh
    sh scheme48/run.sh
    java -cp 'ESA390-0.83.8.jar:test:CICS/test' clojure.main scheme48/all.clj

The first command checks individual translation units. The second runs the selected CMS build on a temporary disk. The last uses CMS to attempt every translation unit, then links the successful ones. A diagnostic command can exit successfully after reporting failed inputs. Compare the table below to [the CMS member map](scheme48/deck/S48MAP.DATA). A token number is a parser position, not a physical source line.

## Where to start

1. **Clock and events.** The six-object CORE link needs s48_current_time. The definition is in [S48O003.C](scheme48/deck/S48O003.C) at line 130. The header probe stops at UNISTD.H. Read the alarm, polling and reset logic together. A dummy global would allow a symbol lookup while leaving event delivery broken. Test with an idle wait, a timer and a wake-up during a blocking read.
2. **Integer width.** [S48V004.C](scheme48/deck/S48V004.C) uses UNSIGNED64 for Bigit at line 69. Inspect the active preprocessor branch near line 38. The code shifts a value by 52 bits. The guest 32-bit unsigned long is too narrow. Test shifts, carries and exact decimal conversions independently before relying on floating-point text output.
3. **System interfaces.** Separate clock, file descriptors, directory access, process identity, sockets and dynamic loading into platform modules. A header can expose a declaration while the implementation is still missing. Supply only services with defined semantics on the target.
4. **Linking.** The combined 20-unit CLINK reports a duplicate function near extern. Reduce the unit list until the collision reproduces, compare linkage maps and distinguish file-local definitions from external ones. This is a separate failure from the unresolved CORE data symbol.
5. **Bootstrap.** Check pointer and cell width, byte order, image records, FFI registration and collector roots. Verify IBM hexadecimal floats against the intended Scheme representation. Transfer images as binary. Translate text only at defined boundaries.

## What to keep portable

| Layer | Reuse | Target-specific work |
|---|---|---|
| Scheme | Procedure, macro, package definitions and black-box tests | Rebuild the image with a compatible VM and libraries |
| C | Source files and interface contracts | Build with a target compiler and prove structure layout, symbol naming and calling conventions |
| Assembler | Service contracts and register tests | Replace custom SVC 254, launcher exits and emulator-specific parameter lists with supported target interfaces |
| Loader | Build order and expected results | Generate the target's objects and modules. ESA-C1 COBJ and ESAMOD1 belong to this emulator |
| Console | Input and output examples | Replace ADDRESS TCPIP XFER and the host helper for a self-contained native port |
| Storage | Logical CMS names and hashes | Re-create members through the target transfer tooling. CMSHET1 requires this project's unpacker |

A useful first milestone is a small program that reads one binary record, sets a timer and returns a status code on both targets. Compare results before adding the Scheme heap. Keep Scheme 48's original source archive immutable and put new implementations under a separate platform directory.

## Individual compiler findings

The probe often identifies a header where CMS reports only File not found. Only the first error per failed unit is shown.

| CMS name | Original source | First diagnostic |
|---|---|---|
| S48V004 | free.c | Expected ; near Bigit (token 101) |
| S48E000 | srfi-27.c | C preprocessing: Error at 41:0: File not found: sys/time.h in cms |
| S48P000 | posix/user.c | C preprocessing: Error at 19:0: File not found: sys/types.h in cms |
| S48P001 | posix/regexp.c | C preprocessing: Error at 12:0: File not found: sys/types.h in cms |
| S48P002 | posix/proc-env.c | missing UNISTD.H |
| S48P003 | posix/proc.c | missing UNISTD.H |
| S48P004 | posix/io.c | C preprocessing: Error at 13:0: File not found: sys/types.h in cms |
| S48P005 | posix/dir.c | missing UNISTD.H |
| S48P008 | posix/errno.c | missing UNISTD.H |
| S48P009 | posix/syslog.c | missing SYSLOG.H |
| S48O000 | unix/misc.c | missing PWD.H |
| S48O002 | unix/fd-io.c | missing UNISTD.H |
| S48O003 | unix/event.c | missing UNISTD.H |
| S48O004 | unix/time.c | C preprocessing: Error at 6:0: File not found: sys/time.h in cms |
| S48O005 | net/socket.c | C preprocessing: Error at 30:0: File not found: sys/types.h in cms |
| S48O006 | net/address.c | C preprocessing: Error at 34:0: File not found: sys/types.h in cms |
| S48O008 | unix/socket.c | C preprocessing: Error at 12:0: File not found: sys/types.h in cms |
| S48O009 | unix/dynlink.c | missing UNISTD.H |

