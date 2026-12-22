# CMS FORTRAN 77 guest runtime · 0.66.0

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
- READ, PRINT and WRITE with list-directed transfers, arrays and implied DO lists. FORMAT supports groups, repetition, literal text, X, slash and basic A, I, F, D, E, G and L descriptors. Scalar character variables support single-record internal transfers.
- Sequential formatted CMS members with OPEN, REWIND, BACKSPACE, ENDFILE, CLOSE and basic INQUIRE. Unit 5 reads terminal input and unit 6 writes output. Use `FILE='NAME DATA A'` or `FILE='NAME.DATA.A'`. Other units require OPEN. The active CMS mappings and write permissions apply. Writes are buffered until CLOSE or program termination. END= and IOSTAT handle end of input.

## Compatibility limits

This is an interpreter with bounded operations, arrays, call depth, records and output. It does not claim ANSI X3.9-1978 conformance or emulate a particular IBM compiler. Unsupported or incomplete areas include ENTRY and alternate returns, procedure arguments, general storage association, Hollerith and blank-insensitive lexical rules, direct-access and unformatted I/O, full FORMAT editing, complete I/O exception semantics and IBM hexadecimal floating-point behavior. Some unsupported forms can be rejected late or give different results. Arithmetic uses JVM integer and floating-point representations.

See [tests](test/esa390/fortran_test.clj), [XEDIT](XEDIT.md), [build](BUILD.md), [documentation](DOCUMENTATION.md) and the [historical IBM VS FORTRAN reference](https://bitsavers.trailing-edge.com/pdf/ibm/370/OS_VS/fortran/SC26-3988-0_VS_FORTRAN_Application_Programming_System_Services_Ref_Supplement_Feb81.pdf).
