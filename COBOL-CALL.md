# COBOL-72: copybooks and separately compiled programs

ESA390-VM 0.76.0 adds a CMS-oriented implementation of these language
features. This is a compatibility subset, not a certified IBM compiler.

## COPY

Store reusable declarations or statements as CMS files with filetype COPY.
For example, COBITEM COPY contains a field declaration. COBARGS COPY may
include another copybook. The compiler looks on the source file's CMS mode
first, then on accessible CMS disks. COPY expands before parsing and the
resulting TEXT deck contains the expanded source.

```cobol
       01 ARGUMENTS.
           COPY COBITEM.
```

Member names are 1–8 CMS filename characters; use quotes for special
characters. COPY must end in a period. Nesting is limited to 16 levels;
cycles, missing members and expanded source above 256 KiB are errors.
No host filesystem path is accepted. COPY REPLACING, OF/IN library
qualifiers and SUPPRESS are not implemented.

## CALL and LINKAGE SECTION

Compile the caller and callee independently. The called name identifies a
COBOL TEXT member on an accessible CMS disk; the PROGRAM-ID must match.
A literal or alphanumeric field may be used for the target.

```cobol
       IDENTIFICATION DIVISION.
       PROGRAM-ID. CALLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 AMOUNT PIC S9(5)V99 COMP-3 VALUE 12.50.
       PROCEDURE DIVISION.
           CALL 'SUBPROG' USING BY REFERENCE AMOUNT.
           DISPLAY AMOUNT.
           DISPLAY RETURN-CODE.
           STOP RUN.
```

```cobol
       IDENTIFICATION DIVISION.
       PROGRAM-ID. SUBPROG.
       DATA DIVISION.
       LINKAGE SECTION.
       01 ARG-AMOUNT PIC S9(5)V99 COMP-3.
       PROCEDURE DIVISION USING ARG-AMOUNT.
           ADD 1.25 TO ARG-AMOUNT.
           MOVE 7 TO RETURN-CODE.
           GOBACK.
```

BY REFERENCE is the default. Each argument must be an addressable
field, including a group or a subscripted element. Its actual bytes
are shared with the callee; group members, binary and packed decimal
data therefore retain their storage layout. Passing the same field
twice preserves aliasing. BY CONTENT makes a private byte copy for
that argument. The qualifier remains effective for following arguments
until another qualifier occurs.

The callee declares one 01 or 77 LINKAGE root per parameter. The count
and byte length must match exactly. The linkage roots must all appear
in the PROCEDURE DIVISION USING list, with no VALUE on linkage fields.
Record layouts must agree between programs; an equal byte length alone
does not ensure compatible PICTUREs. These are checked interpreter
addresses, not native S/390 registers or real machine addresses.

## Lifetime and return convention

Each program has its own working storage. Within one run unit it is
retained between calls, while new top-level RUN or START invocations
start with fresh storage. GOBACK and EXIT PROGRAM return to the caller.
STOP RUN ends the entire run unit. The special register RETURN-CODE
is signed COMP with nine decimal digits; it is reset at a call boundary
for the callee, and the callee's value becomes the caller's RETURN-CODE
on return. The main program's value is returned as the command RC.
These rules describe this implementation.

Calls are synchronous. There are limits of 64 distinct programs, 32
nested calls, 16 MiB of program working storage, and 100000 shared
execution steps per run unit. Recursive re-entry is rejected, as are
missing decks, invalid linkage and a direct RUN of a subprogram requiring
arguments. BY VALUE, literal arguments, CANCEL, dynamic linking to native
assembler/C, and MVS load modules are not implemented.

## Complete CMS example

The lab installs the four source members:

- [COBARGS COPY](CMS/COBARGS.COPY)
- [COBITEM COPY](CMS/COBITEM.COPY)
- [COBCALL COBOL](CMS/COBCALL.COBOL)
- [COBSUB COBOL](CMS/COBSUB.COBOL)

On CMS with the files accessible:

```text
COBOL COBSUB
COBOL COBCALL
RUN COBCALL
```

Expected output:

```text
CALL=1
RC=7
REF=+0001375/+0002
CALL=2
CONTENT=+0001375/+0002
```

The first call changes the caller's packed record; the second call
changes only a private copy. The call counter demonstrates retained
callee working storage. A new RUN resets both programs.

## Java integration and tests

The overloaded Cobol72.compile(source, resolver) accepts a
java.util.function.Function<String,String> for copybook lookup (null
means the member is absent). Implement Cobol72.Devices.program(name)
to return the called program's compiled TEXT deck or null if unavailable.
Existing device implementations default to no program resolution.
The CMS adapters resolve both files through the accessing user's disks.

See [COBOL regression tests](test/esa390/cobol_test.clj) for nested
copybooks, missing/cyclic members, independent compilation, LOAD/START,
repeated RUN, reference/content storage, aliasing, nested forwarding,
invalid arguments and STOP RUN semantics.

## Reference

For the general COBOL language concepts see IBM's Enterprise COBOL
for z/OS documentation: https://www.ibm.com/docs/en/cobol-zos
(modern IBM documentation, not a claim of full ANSI-1974 compatibility).

See also [COBOL overview](COBOL.md), [structured data](COBOL-DATA.md),
and [computational fields](COBOL-NUMERIC.md).
