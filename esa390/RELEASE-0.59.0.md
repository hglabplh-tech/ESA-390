# ESA/390 0.59.0 · Full source release

[README](README.md) · [Build](BUILD.md) · [Documentation](DOCUMENTATION.md) · [0.58.0 maintenance fixes](FIX-0.58.0.md)

This archive is based on the corrected 0.58.0 distribution. It contains the entire source tree, guest sample files, migration notes, regression tests and a rebuilt executable JAR. Stop the VM and back up the state directory before replacing the program files; no disk reformat or password reset is required. Do not copy the source tree over the VM's state directory.

## Feature map

| Need | Use | Guide |
| --- | --- | --- |
| Empty logon | ENTER with both fields empty; CP queries only, no CMS session | [Returns](RETURNS.md) |
| Five independent terminals | Previously corrected foreground input focus and per-port sessions | [Windows](WINDOWS.md) |
| XEDIT insert/overwrite | Insert, Alt+O or SET INSERT TOGGLE | [XEDIT](XEDIT.md) |
| Password change | CP PASSWORD USERID, protected two-entry panel | [CP command lines](COMMAND-LINES.md) |
| C panel output | panel(name, fields, capacity), return_count() | [Returns](RETURNS.md) |
| REXX panel output | ADDRESS PANEL 'SET RETURN DATA ANSWER.' | [Returns](RETURNS.md) |
| C calling REXX | rexx_stem(name, stem, fields, capacity) | [Returns](RETURNS.md) |
| CP/CMS output in REXX | PIPE CP/CMS and STEM, or direct ADDRESS commands | [Returns](RETURNS.md) |
| MVS/TSO output in REXX | OUTTRAP, direct ADDRESS MVS/TSO; RC remains separate | [Returns](RETURNS.md) |
| C supervisor calls | svc(code,r0,r1) using the integer backend | [C compiler](C90.md) |
| C calling assembler | asm_call(source, args, count, &result) | [C and assembler](C-ASSEMBLER.md) |
| Assembler calling C | BASR, callable SVC 254 with copied fullwords and R15 result | [C and assembler](C-ASSEMBLER.md) |
| CICS EXEC CICS in C | preprocessing, CICS RUN, CICS START, MVS PGM=CICS and VSE EXEC CICS | [CICS C](CICS-C.md) |
| CICS resource directory | CEDA DEFINE/ALTER/DELETE, CEMT INQUIRE/SET, STREAM mapsets | [CICS C](CICS-C.md) |
| MVS C thread/process examples | POSIX-style join, native attach/wait and spawn/waitpid | [Returns](RETURNS.md) |

C panel entries are ordered left to right then top to bottom. REXX entries are ordered right to left within each row, then top to bottom; stem.0 contains the number of returned values. Both lists omit empty and hidden fields. The REXX stem count and C return_count are separate from RC. The REXX panel destination rejects reserved PANEL., FIELD. and MODIFIED. prefixes. Multiline sequential command replies are sent as individual lines when not captured. The MVS batch C-to-REXX adapter now initializes the COMMAND environment like the MVS command interface.

The new assembler bridge rejects supervisor/I/O instructions inside the isolated C-to-assembler helper. Use the existing direct C compiler's svc intrinsic or the assembler-to-C bridge for supported supervisor services. The scalar linkage is a teaching-emulator convention, not a full native LE or z/OS ABI. C worker calls simulate cooperative work; the MVS assembly supervisor separately offers concurrent task dispatch. The existing CICS translator and directory are a documented subset, not a full IBM CICS distribution.

## Build and run

    sh build.sh --offline
    java -jar ESA390-0.59.0.jar --text

For the GUI use a full graphical JDK. See [the build guide](BUILD.md). Install missing guest examples with PANELDEMO on an existing lab; existing sample names are preserved. For five independent sessions assign distinct user IDs.

## Verification

Run the full regression suite using the command in [BUILD.md](BUILD.md). The five graphical Robot windows test requires a desktop and runs separately from the headless five-port session test. The regression results for this distribution are recorded below.

- Offline Java/Clojure AOT build succeeded using OpenJDK 21 (Java 17 bytecode-target fallback).
- Final complete headless regression suite: **115 tests discovered, 8,250 assertions, 0 failures, 0 errors.**
- Five simultaneous authenticated sessions over five real controller sockets are covered (background output, pending input, retained tokens, XEDIT and CP PASSWORD). The separate graphical desktop Java Robot test was explicitly skipped because the available JDK is headless-only. Run it on the target graphical desktop as documented in [Windows](WINDOWS.md).
- C-to-assembler linkage tested in CMS, MVS and DOS/VSE; assembler-to-C tested in CMS and the MVS supervisor, including the CMS REXX SVC example, copied negative arguments, result 42, malformed/privileged helper rejection and signed C returns.
- MVS C thread/process jobs and CICS VSE/MVS execution and transaction registry tests completed successfully.
- Disposable VM smoke test: POWER ON, IPL 249, STATUS and POWER OFF succeeded.
- Documentation audit: 155 Clojure/Java file headers, 834 local links and 1,657 functions; 0 discrepancies.
