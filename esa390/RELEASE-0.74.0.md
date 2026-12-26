# ESA/390 0.74.0 — COBOL-72 structured data

Based on 0.73.0. Adds group records and hierarchical byte-addressed
working storage, fixed OCCURS arrays (including nested dimensions),
same-level REDEFINES overlays, and level-88 conditions with multiple
values, ranges and SET TO TRUE. Preserves CMS sequential file support.

- [Data layout and limitations](COBOL-DATA.md)
- [Sample COBTABLE](CMS/COBTABLE.COBOL)
- [COBOL regression tests](test/esa390/cobol_test.clj)

This is the ESA390-supported subset, not a fully conforming IBM compiler.

Validation: full offline Java/AOT build; 12 COBOL, FORTRAN and TCP
tests with 99 assertions passed, including execution on CMS minidisks.
