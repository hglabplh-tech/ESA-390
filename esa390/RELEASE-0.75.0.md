# ESA/390 0.75.0 — COBOL numeric representation

Adds COMP/BINARY and COMP-3/PACKED-DECIMAL storage, exact decimal
arithmetic across representations, and a bounded subset of numeric
editing and de-editing. REDEFINES exposes real binary/packed bytes.
Existing text sequential files and structured data remain supported.

- [Numeric guide](COBOL-NUMERIC.md)
- [COBNUM example](CMS/COBNUM.COBOL)
- [COBOL regression tests](test/esa390/cobol_test.clj)

The interpreter remains a CMS-oriented subset; see the numeric guide
for encoding and editing restrictions.

Validation: full offline Java/AOT build; 15 tests, 114 assertions,
zero failures and errors (COBOL, FORTRAN, TCP).
