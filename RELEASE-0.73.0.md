# ESA390 0.73.0 — COBOL-72 sequential CMS files

- Adds ENVIRONMENT INPUT-OUTPUT SECTION, FILE-CONTROL, SELECT ASSIGN,
  sequential organization/access and FILE STATUS.
- Adds FILE SECTION and elementary fixed-length text FD records.
- OPEN INPUT/OUTPUT, READ [INTO] [AT END], WRITE [FROM] and CLOSE operate
  against real authorized CMS disk members via FILEDEF or explicit assignment.
- Adds COBFILE.COBOL, [English file guide](COBOL-FILES.md) and tests
  for actual disk transfers, restart, invalid declarations and status codes.
- Retains all 0.72.0 language features and earlier packaging/TCP fixes.
  Grouped records, OCCURS, binary/packed formats, indexed files and MVS/VSE
  COBOL execution remain future work.

Validation: successful full offline Java/AOT build. COBOL, FORTRAN and
TCP test group: 10 tests, 87 assertions, zero failures or errors, including
actual CMS FILEDEF record transfer, repeat execution, missing files and
output binding/protection errors. Command and source documentation indexes
were regenerated for this release.
