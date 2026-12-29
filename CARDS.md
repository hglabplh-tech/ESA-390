# Fixed-column assembler input and CDABS

[OS macros and the ALGOL F compiler](OS-829.md) · [Conditional assembly](MACRO-828.md)

This update applies to ESA/390 0.81.3 with ICONV. The JAR keeps that
version number. Replace the old JAR or rebuild the updated project with
JDK 21. The startup scripts prefer an existing target JAR. Use a fresh
directory to avoid starting a stale build.

## Run the sample

Use a fresh CMS lab with writable disk A. In the host transfer console,
replace /project with the actual absolute project path.

    UPLOAD IHCCLABS ASSEMBLE A TEXT "/project/examples/cards/IHCCLABS.src"
    UPLOAD ABSTEST ASSEMBLE A TEXT "/project/examples/cards/ABSTEST.ASSEMBLE"

At the CMS prompt enter

    ASSEMBLE IHCCLABS (TEXT
    ASSEMBLE ABSTEST (TEXT FREE
    LOAD ABSTEST IHCCLABS (TEXT
    START *

Expect nine object cards for IHCCLABS and seven for ABSTEST. The caller
sets up a save area and an address list for the complex number 3 + 4i.
It calls CDABS, compares FPR 0 with five and returns zero on success or
eight on mismatch. The historical function is a subroutine. Starting it
alone would omit its parameter list and save area.

## Select the input layout

    ASSEMBLE IHCCLABS (TEXT FIXED
    ASSEMBLE IHCCLABS (TEXT AUTO OUTPUT RESULT A

- AUTO is the default. It recognizes uniformly 80-column records, an
  80-column record ending in eight digits, or a 72-column continuation
  followed by a line starting with fifteen blanks.
- FIXED selects the traditional card layout even for trimmed records.
  Column 1 begins a label or a comment. A statement without a label starts
  with a blank. Columns 1–71 contain the statement. A nonblank in column
  72 requests continuation at column 16 of the next record. Columns 73–80
  are identification fields. Records over 80 characters are rejected.
  Use spaces, not tabs. Split a quoted constant exactly at the boundary.
- FREE bypasses card handling for modern source. Use it if automatic
  detection classifies your free-form file as a deck.
- The Clojure API accepts :source-format :auto, :fixed or :free in the
  second argument to esa390.assembly/assemble.

The preprocessor joins cards before macro expansion. It keeps blanks inside
quoted constants and discards trailing remarks after an unquoted operand
separator. Keep operands together without spaces around commas. The input
file is never rewritten. The expression evaluator accepts hexadecimal
self-defining terms such as X'302'. Absolute EQU symbols can name base and
index registers in addresses such as 12(GRS) and 0(INDEX,BASE).

## Runtime scope

CMS LOAD first links supplied TEXT decks. If a strong DSQRT reference is
missing, the runtime supplies an assembler routine using the emulator's
SQDR instruction. It reads a 24-bit by-reference argument through R1,
returns a long hexadecimal floating-point result in FPR 0, preserves FPR 6
and returns through R14. A caller-supplied DSQRT definition takes precedence.
This covers the historical routine's calling convention only. It does not
link arbitrary Java FORTRAN intrinsics. Other missing symbols still fail.
Use TEXT for external references. IR requires a self-contained section.

AW, AWR, SW and SWR use long hexadecimal fractions with a guard digit.
The interpreter preserves leading zero digits through LD, LDR and STD.
The tests cover truncation, carry, zero and representative CDABS values.
They do not certify every floating-point exception, significance-mask
behavior, extreme exponent case or historical processor implementation.

## Sources and tests

The 88-card IHCCLABS.src is the unchanged supplied sample. Its original
authorship and redistribution rights have not been independently verified.
Review those before publishing the sample. ABSTEST.ASSEMBLE is a new caller.
See [regression tests](test/esa390/cards_test.clj) and [CMS assembly](ASSEMBLE.md).
The regular regression command is sh tools/test-release.sh.
