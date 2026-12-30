# ESA/390 0.65.0 · C stream and memory reference

[0.83.7 installation](README-0.83.7.md) · [0.83.6 changes](README-0.83.6.md) · [C90 and assembler](C90-837.md) · [Scheme 48](SCHEME48-837.md)

[0.83.5 installation](README-0.83.5.md) · [0.83.4 changes](README-0.83.4.md) · [C90 compiler](C90-835.md) · [Scheme 48 tests](SCHEME48-835.md)

[Programmable REXX ADDRESS environments](RXENV.md)

[Named IPC between MVS jobs](MVS-NAMED-IPC.md) · [Parallel MVS C threads and guest processes](MVS-PARALLEL.md) · [REXX command result stems](REXX-RETURN.md)

[C/assembler scalar linkage and runnable examples](C-ASSEMBLER.md)

[Panel return data, command capture and MVS C examples](RETURNS.md)

[Compiler](C90.md) · [Project documentation](DOCUMENTATION.md) · [Integration tests](test/esa390/extensions_test.clj)

## First run in CMS

New lab installations provision CARDS C, HIGH C, DDFILE C and CIO JCL on MAIN's A disk. For an existing installation, transfer [CARDS.C](CMS/CARDS.C), [HIGH.C](CMS/HIGH.C), [DDFILE.C](CMS/DDFILE.C) and [CIO.JCL](MVS/CIO.JCL) as text under those names. The update does not replace existing disk members.

Run the following on an isolated MAIN test session with an empty reader. READ consumes the first eligible spool file. The commands change punch routing and restore it to OFF. Save your previous setting if different.

    SPOOL PUN TO MAIN
    PUNCH ABC|HELLO
    SPOOL PUN TO OFF
    CC CARDS A
    CRUN CARDS A
    READ PUN
    READ PRT

Expect two 80-byte cards and the line `Cards copied: 0002`. Binary input is padded with EBCDIC blanks. In a text stream the same records end in LF. Each reader open consumes one eligible deck. A failed program does not put the deck back.

Use a separate test member for this round trip. The output mode replaces its contents.

    FILEDEF OUT DISK SAMPLE DATA A
    CC DDFILE A
    CRUN DDFILE A
    TYPE SAMPLE DATA A

The expected record is `DATA 0042`. A read-only mapping causes fopen to return NULL. To test upper storage, finish other programs first. DEFINE STORAGE resets the current virtual CPU and discards its loaded program. The directory limit must permit 20 MiB.

    DEFINE STORAGE 20M
    CC HIGH A
    CRUN HIGH A

HIGH checks both sides of the line, global placement, zero initialization, reallocation, a structure passed by address, and formatted output and input. The output is `Result=42 63`. With the original 1 MiB guest it exits with RC 4.

## Device model

Each invocation receives a new [Streams](java/esa390/c/Streams.java) table. Names are case-insensitive. The optional prefix /dev/ is stripped before resolving the name. No guest filename becomes a host filesystem path. A FILE handle is valid only for its originating invocation.

| Device or filename | Meaning |
|---|---|
| RDR, READER, /dev/rdr | CMS or TSO reader. Batch maps it to SYSIN. Read only. |
| PUN, PUNCH, /dev/pun | CMS or TSO punch. Batch requires SYSPUNCH. 80 bytes per binary card. |
| PRT, PRINTER, /dev/prt | CMS or TSO printer. Batch uses SYSPRINT or job output. 132 bytes per binary line. |
| CONSOLE, TERM3270 | Line-oriented console adapter. This interface does not send raw 3270 orders. |
| stdin, stdout, stderr | C constants. CMS input uses one queued line or the bound input callback. TSO uses a supplied input callback. An unavailable callback yields EOF. Batch uses SYSIN. Output goes to the session or job log. |
| TAPE181 | CMS reads one existing mounted HET file through the next tape mark. Use rb for exact bytes. Mounting remains a host operation. No tape writes. |
| TEST DATA A | CMS filename, filetype and mode. Text is preserved. Binary files use the ESABIN1 transfer representation. Formatted members require text mode for updates. |
| DD:OUT | A CMS FILEDEF, TSO allocation, or batch DD/DLBL binding. A read-only DD rejects writes. |
| USER.DATA | Existing sequential dataset in the current TSO profile. Allocate it first. |
| VSAM:CLIENTS | TSO cluster scan or append. VSE also supports a VSAM DLBL through DD:name. Use r or a. Keyed updates by key still use the separate VSAM interface. |

TSO example after transferring DDFILE.C to a private dataset named DDFILE.C:

    ALLOC FI(OUT) DA(SAMPLE.DATA) NEW RECFM(V) LRECL(80)
    CC DDFILE.C DDFILE.ASM
    CRUN DDFILE.ASM
    BROWSE SAMPLE.DATA

For MVS batch, submit CIO JCL to an installed, active MVS guest. For example, `SUBMIT CIO JCL A TO MVSG` yields `GUEST 0042` in the job output. Under VSE, `CSOURCE STREAM int main(void){printf("VSE %d\n",42);return 0;}`, `CC STREAM` and `CRUN STREAM` exercise the linked phase.

## Library contract

The compiler recognizes virtual headers. The following files expose the declarations for reading and editor support. They are not processed as host includes.

- [stdio.h](CMS/include/stdio.h) covers FILE, fopen, fclose, fflush, feof, ferror, clearerr, perror, fseek, ftell, rewind, fread, fwrite, getc, fgetc, getchar, fgets, putc, fputc, putchar, puts, fputs, printf, fprintf, sprintf, scanf, fscanf and sscanf.
- [stdlib.h](CMS/include/stdlib.h) covers malloc, memalloc, calloc, realloc, free, atoi, abs and exit. memalloc is a project alias for malloc.
- [string.h](CMS/include/string.h) covers memset, memcpy, memmove, memcmp, strlen, strcmp, strncmp, strcpy, strncpy and strcat.
- [stddef.h](CMS/include/stddef.h) describes NULL and size_t.
- [esa390.h](CMS/include/esa390.h) describes malloc24, malloc31, getmain(size, ABOVE), getmain(size, BELOW) and freemain.

Output conversions include %d, %i, %u, %x, %X, %o, %c, %s, %p and %%. Fixed widths, precision and common padding flags are supported. Scanning supports literal matching, integer, character and string fields. Give %s a width at most one less than the destination capacity. Floating-point conversions, dynamic widths, scansets and general variadic guest functions are unsupported. Integers and pointers occupy four bytes, char occupies one. C text uses a single-byte Latin-1 view. Physical text records use Cp037.

File modes start with r, w or a and can include b or + where the device permits. fread and fwrite report complete items. Input and output are buffered snapshots, with at most 4 MiB across open streams and 64 handles including the standard streams. A seek moves within this buffer. Check both the write result and fclose. fflush publishes pending writes and normal return or exit flushes remaining output. Publication to different devices is not one transaction. A VSAM append may have inserted earlier rows before a later failure. Fixed records reject overflow. Binary record transfers require a whole number of records. DD append and VSAM append do not allow simultaneous reads. The TSO spool command bridge reserves the vertical bar as a delimiter.

## Memory and execution

[Heap.java](java/esa390/c/Heap.java) manages checked, eight-byte-aligned virtual addresses per invocation. malloc24 uses addresses below 0x01000000. malloc31 uses addresses at or above that boundary and returns NULL on exhaustion. The VM configuration still caps a guest at 64 MiB. The 31-bit address model does not provision 2 GiB. calloc checks the product before allocation. A failed realloc leaves the old allocation live. Invalid frees and out-of-bounds memory calls are rejected.

- `#pragma amode(31)` selects the supported address model.
- `#pragma rmode(any)` prefers upper storage for globals and literals. The bootstrap and object deck still reside below the line.
- `#pragma heap(above)` directs default allocations above the line. Use heap(below) for the default low region.

The [Clojure backend](src/esa390/c90.clj) retains the original direct integer instruction path. Library programs use [GuestC.java](java/esa390/c/GuestC.java). CC parses them and emits a guest assembler bootstrap with a length-prefixed UTF-8 payload. SVC 254 reparses the payload and executes it through the checked Java interpreter. Guest C bytes never run as native host instructions. The runtime supports named functions, scalar arguments, simple named structures, pointers, arrays, integer expressions and control flow. It is a C90 subset. Same-type aggregate assignment copies the complete object. See the current C90 guide for preprocessing and HFP. The native ABI and old svc intrinsic remain unavailable on this path. The checked asm_call bridge and restricted worker entry references are documented separately. Use side-effect-free sizeof operands. The interpreter limits nesting, calls, execution steps and elapsed time.

[Guest supervisor services](src/esa390/cdevices.clj) provide the local assembler convention. SVC 4 requests low storage with R0 equal to the byte count. SVC 5 releases the base address in R1. SVC 120 requests upper storage with positive R0, or releases an upper block with R0 zero and R1 equal to its base address. Allocation returns the address in R1. R15 is 0 for success, 4 for exhaustion or 8 for an invalid release. These are emulator conventions. C uses a separate invocation-local arena bounded by the same guest size. C pointers cannot be retained by assembler routines. Release supervisor allocations before entering SVC 254.

## Adding a device

1. In [cdevices.clj](src/esa390/cdevices.clj), add the logical name to the device resolver or implement a session-specific resolver. The callback receives the name, mode and an optional byte array.
2. On open, output is null. Validate access first and return initial bytes. For a write-only device return an empty array.
3. On commit, recheck access and publish the buffer. Return an empty byte array for a seekable replacement or null for a sequential batch that should be discarded after publication.
4. Bind the resolver in [CMS](src/esa390/cp.clj), [TSO](src/esa390/mvs/ispf.clj), [MVS batch](src/esa390/mvs/station.clj) or [VSE](src/esa390/vse/supervisor.clj). Keep session tokens, host paths and VM locks outside C memory.
5. Extend [the tests](test/esa390/extensions_test.clj) with success, denial, boundary and flush cases. Rebuild with `sh build.sh --offline` and generate the API reference with `lein documentation`.
