# COBOL-72 for ESA390 / CMS — phase 1

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

This is a new bounded language interpreter with a checked compile/load path,
similar to [FORTRAN 77](FORTRAN.md). It targets common ANSI X3.23-1968 /
COBOL-72 era source idioms. It is not the IBM OS/VS COBOL compiler, does
not generate IBM executable object decks, and is not a complete ANSI
COBOL implementation. Unimplemented clauses should not be assumed to work.

## Compile, load and run

Store the source as FN COBOL FM, for example COBDEMO COBOL A.
Install sample members using PANELDEMO or transfer the supplied source.
Run from the CMS command line:

```text
COBOL COBDEMO A
LOAD COBDEMO
START
RUN COBDEMO
LOAD COBDEMO (START
```

COBOL72 and FCOBOL are compiler aliases in ESA390. The compiler validates
the syntax, fields and paragraph references before writing FN TEXT FM.
The loader checks the deck again. Its marker is ESA390 COBOL72 1, distinct
from assembler and FORTRAN TEXT. Only one COBOL deck is loadable at a
time; GENMOD and mixed native linking are not supported. START and RUN
allocate fresh working storage. CMS output is returned as response records,
and terminal ACCEPT uses the current session's input callback. RC=0
indicates normal completion; invalid syntax or run-time faults report errors
through the usual CMS command interface.

## Source format

Traditional fixed columns: 1–6 sequence, 7 indicator, 8–72 source,
73–80 ignored. Blank, * or / indicator supported; D debugging lines
are ignored. The hyphen literal continuation indicator is not implemented.
Split statements across lines at token boundaries instead. Unnumbered
free-format input is a convenience extension. Keywords are case insensitive,
literals preserve case. Both single and double quotes are supported; double
the matching quote character for a literal quote.

### Divisions and data items

Required IDENTIFICATION DIVISION (or ID DIVISION), PROGRAM-ID and
PROCEDURE DIVISION. Optional empty ENVIRONMENT DIVISION and DATA DIVISION
with FILE, WORKING-STORAGE and LINKAGE sections. Grouped records are supported. Multiple level-01 descriptions of one FD share one equal-width DISPLAY area.

| Supported picture | Example | Representation |
| --- | --- | --- |
| Alphanumeric DISPLAY | PIC X(12) | padded/truncated to width |
| Alphabetic picture syntax | PIC A(8) | same text storage in this phase |
| Unsigned numeric | PIC 9(4) | four digits |
| Signed decimal | PIC S9(3)V99 | signed, implied decimal point |
| VALUE | VALUE 12.50 or VALUE 'ABC' | initial receiving-field value |

Numeric items use exact BigDecimal storage with up to 31 digits. An
implied decimal point is not printed by DISPLAY; 1.25 in 9(3)V99 appears
as 00125. Signed DISPLAY uses a separate leading plus/minus in this
interpreter, rather than a native EBCDIC overpunched sign. Fractions are
truncated to the receiving scale; high-order excess digits are discarded.
Text-to-numeric MOVE accepts numeric strings; detailed COBOL category
conversion, numeric editing, SIZE ERROR and ROUNDED are not implemented.

### Procedure verbs

| Statement | Example |
| --- | --- |
| MOVE | MOVE 10 TO N |
| DISPLAY | DISPLAY 'TOTAL=' TOTAL |
| ACCEPT | ACCEPT CUSTOMER |
| ADD | ADD 1 TO N |
| SUBTRACT | SUBTRACT 1 FROM N |
| MULTIPLY | MULTIPLY PRICE BY QUANTITY GIVING TOTAL |
| DIVIDE | DIVIDE 2 INTO N |
| COMPUTE | COMPUTE TOTAL = PRICE * QTY |
| IF / ELSE | IF N = 1 DISPLAY 'YES' ELSE DISPLAY 'NO'. |
| PERFORM | PERFORM STEP-NEXT 5 TIMES. |
| GO TO | GO TO FINISH. |
| STOP RUN | STOP RUN. |

Use spaces around arithmetic operators (a hyphen can be part of a COBOL
data name). COMPUTE accepts arithmetic parentheses and +, -, *, /.
Relations accept =, <>, <, >, <=, >=, EQUAL TO, GREATER THAN, LESS THAN,
with optional IS/NOT. Period terminates a sentence and conditional scope.
PERFORM accepts a paragraph or section, an optional inclusive THRU or THROUGH range and an optional TIMES count. See [the language lab](LANGUAGE-LAB.md). Inline PERFORM and structured END-IF remain outside this subset.
Do not place GO TO across a PERFORM range; transfer semantics outside
the supported subset have not been standardized.

## Examples

[COBDEMO COBOL](CMS/COBDEMO.COBOL) illustrates a fixed-column program
that adds the integers 1 through 5, displays TOTAL=0015, and stops.
[COBREAD COBOL](CMS/COBREAD.COBOL) accepts a name and quantity, computes
a decimal price, and displays the total in cents.
For a minimal program:

```cobol
       IDENTIFICATION DIVISION.
       PROGRAM-ID. HELLO.
       PROCEDURE DIVISION.
           DISPLAY 'HELLO FROM COBOL'.
           STOP RUN.
```

## Next compatibility milestones

1. File-control, FD, sequential record I/O, file status and grouped records.
2. OCCURS and subscripted references, REDEFINES, level 88, editing and
   packed/binary data representation.
3. Sections, PERFORM THRU/UNTIL, richer conditions, STRING/UNSTRING and
   COPY support, program CALL/USING.
4. Integration with MVS DD names and VSE file mappings; CICS and
   assembler linkage, followed by wider regression and conformance testing.

Each milestone must include negative tests and actual guest device integration.
The first release is intentionally CMS-only. There is no native EXEC CICS
COBOL preprocessor or JCL program support yet.

## Tests

[COBOL regression tests](test/esa390/cobol_test.clj) cover independent
working storage, fixed source columns, decimal arithmetic, terminal
input/output, invalid fields/statements/paragraphs, compilation to a
real CMS minidisk and loading/starting its TEXT member.

Run with `sh tools/test-release.sh`. Guest quotas: 256 KiB source,
1024 elementary fields, 100000 execution steps, 64 nested statements
or paragraph calls, 4000 output records/1 MiB output in CMS.

## Phase 2 update (0.73.0)

The sequential-file portion of milestone 1 is now implemented.
See [COBOL-FILES.md](COBOL-FILES.md) for SELECT, FILEDEF, FD, sequential
OPEN/READ/WRITE/CLOSE, file-status handling and the new CMS example.
Grouped records and fixed OCCURS are described below.

## Structured data (0.74.0)

See [COBOL-DATA.md](COBOL-DATA.md) for hierarchical level numbers,
fixed OCCURS, one-based subscripts, REDEFINES shared storage and
88-level condition names.

## Computational and edited numeric items (0.75.0)

See [COBOL-NUMERIC.md](COBOL-NUMERIC.md) for COMP, COMP-3, actual binary
and packed storage layouts, mixed arithmetic and numeric editing.

## Separately compiled programs (0.76.0)

See [COBOL-CALL.md](COBOL-CALL.md) for compile-time COPY, runtime CALL,
PROCEDURE DIVISION USING, LINKAGE SECTION, argument storage and return codes.
