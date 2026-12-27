# CMS FORTRAN 77 guest runtime · 0.67.0

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

This release implements a FORTRAN 77 subset inside the CMS guest environment. It uses Java in the existing VM process and requires no native compiler. The [interpreter](java/esa390/fortran/Fortran77.java) receives terminal and file services from [the CMS session](src/esa390/cp.clj).

## First run

New labs include [DOT77](CMS/DOT77.FORTRAN) and [DEMO77](CMS/DEMO77.FORTRAN). For an existing lab, sign in with a writable A disk and run `PANELDEMO` at the ES9000 guest console to install missing samples. Existing examples are retained.

```text
FORTVS DOT77 A
LOAD DOT77
START
```

The main program passes two arrays to a subroutine. The expected output is `DOT =  10.00`. Try the second example on a disk with no existing SQUARES DATA A.

```text
FORTVS DEMO77 A
RUN DEMO77
TYPE SQUARES DATA A
```

Expect `SUM 55` and five records with 1, 4, 9, 16 and 25. The example uses STATUS='NEW' so it refuses to replace an existing file.

## Write a program

Use `XEDIT HELLO FORTRAN A (RECFM=F80`. Enter the program with six spaces before each statement.

```fortran
      PROGRAM HELLO
      INTEGER I
      PRINT *, 'Enter a number'
      READ *, I
      WRITE(6,100) I**2
  100 FORMAT('Square = ',I8)
      END
```

Issue FILE in XEDIT and then run the following CMS commands.

```text
FORTVS HELLO
LOAD HELLO (START
```

Columns 1–5 hold an optional numeric statement label. A nonblank character other than zero in column 6 continues a statement. Use columns 7–72 for text. Columns 73–80 are ignored on fixed-format cards. C or * in column 1 starts a comment. Keywords ignore case. Quoted text retains case.

## Commands and program representation

| Command | Behavior |
|---|---|
| `FORTVS name [mode]` | Reads name FORTRAN and writes or replaces name TEXT on the same CMS mode. Mode defaults to A. FORT77 and FORTRAN are aliases. |
| `LOAD name` | Selects one TEXT deck for the current session. |
| `LOAD main sub1 sub2` | Combines separately translated FORTRAN units with one main program. |
| `START` | Runs the loaded program with fresh storage. |
| `LOAD name (START` | Loads and immediately starts. |
| `RUN name` | Uses normal CMS search order. EXEC and MODULE take priority over TEXT. |

FORTVS normalizes source records, checks tokens, statement structure and labels, and records line numbers. TEXT begins with `ESA390 F77 1` and contains normalized source. Some syntax, type and linkage errors are diagnosed only during execution. Treat TEXT as readable source. This local format cannot be linked with native IBM object decks or converted with GENMOD. Use separate names for assembler and FORTRAN output.

## Implemented language features

- PROGRAM, SUBROUTINE, CALL, FUNCTION, simple statement functions, RETURN, STOP and PAUSE.
- INTEGER, REAL, DOUBLE PRECISION, COMPLEX, LOGICAL, CHARACTER, IMPLICIT, PARAMETER, DIMENSION and DATA. Arrays use column-major order and support explicit lower bounds. Named variables and individual array elements can be passed by reference.
- Basic COMMON blocks, BLOCK DATA, SAVE and same-cell EQUIVALENCE. Complex arithmetic includes CMPLX, AIMAG, CONJG and complex math functions. Numeric intrinsics include ABS, MOD, SIGN, DIM, MIN, MAX, SQRT, logarithms, exponentials and trigonometric functions.
- Counted DO, shared termination labels, CONTINUE, logical and arithmetic IF, block IF, ELSE IF, ELSE, END IF, direct, computed and assigned GO TO.
- READ, PRINT and WRITE with list-directed transfers, arrays and implied DO lists. FORMAT supports groups, repetition, reversion, H and quoted literals, X, T/TL/TR, slash, colon, P, S/SP/SS, BN/BZ, A, Iw.m, F, D, E, G and L descriptors. Scalar character variables support single-record internal transfers.
- Sequential formatted CMS members with OPEN, REWIND, BACKSPACE, ENDFILE, CLOSE and basic INQUIRE. Unit 5 reads terminal input and unit 6 writes output. Use `FILE='NAME DATA A'` or `FILE='NAME.DATA.A'`. Other units require OPEN. The active CMS mappings and write permissions apply. Writes are buffered until CLOSE or program termination. END= and IOSTAT handle end of input.

## New in 0.67.0

Try these installed members:

```text
FORTVS ENTRY77
RUN ENTRY77
FORTVS IO77
RUN IO77
FORTVS FMT77
RUN FMT77
```

ENTRY77 calls both normal and alternate subroutine/function entrances. A call to an alternate name executes the specification statements, then starts after that ENTRY. Do not reference dummy arguments not in the active entry list. The result is the variable named after the active function.

IO77 writes two INTEGER values to direct record 3 with RECL=8, closes it, reopens it, reads the values and handles an absent record using IOSTAT. It also writes and rereads a sequential unformatted record. For direct formatted records RECL is the number of characters. For direct unformatted RECL is bytes; records are padded, REC starts at 1. IOSTAT is 0 for success, -1 for EOF and 1 for other I/O errors; END and ERR branch to statement labels. Direct access does not permit list-directed transfers, REWIND or BACKSPACE.

Unformatted values are stored in big-endian INTEGER/REAL/LOGICAL (4 bytes), DOUBLE PRECISION (8), COMPLEX (two 4-byte values), and single-byte CHARACTER fields. CMS storage uses an ESA390 F77U 1 envelope with Base64 record chunks. Do not edit that envelope as text or use native IBM binary files with it. Reads require matching types and record layout; sparse unwritten unformatted records report an error. File-level persistence occurs on CLOSE or program termination, and real CMS write errors can occur at that point.

FMT77 demonstrates Hollerith literals, Iw.m, sign control, slash and group reversion. A FORMAT may be a statement label or character expression in an I/O control list. Scalar internal files and direct records may only transfer a single logical record.

## Compatibility limits

This is an interpreter with bounded operations, arrays, call depth, records and output. It does not claim ANSI X3.9-1978 conformance or emulate a particular IBM compiler. Unsupported or incomplete areas include alternate returns, procedure arguments, general storage association, Hollerith constants outside FORMAT and blank-insensitive lexical rules, array internal files, full list-directed syntax, exact numerical FORMAT rounding and edge cases, complete I/O exception semantics and IBM hexadecimal floating-point behavior. Some unsupported forms can be rejected late or give different results. Arithmetic uses JVM integer and floating-point representations.

See [tests](test/esa390/fortran_test.clj), [XEDIT](XEDIT.md), [build](BUILD.md), [documentation](DOCUMENTATION.md) and the [historical IBM VS FORTRAN reference](https://bitsavers.trailing-edge.com/pdf/ibm/370/OS_VS/fortran/SC26-3988-0_VS_FORTRAN_Application_Programming_System_Services_Ref_Supplement_Feb81.pdf).
