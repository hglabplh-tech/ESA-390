# ESA390 0.72.0 — initial COBOL-72 interpreter

- Adds checked Java COBOL source compiler and interpreter with independent
  working storage, elementary DISPLAY pictures and exact decimal arithmetic.
- Supports fixed source cards, MOVE, DISPLAY, ACCEPT, arithmetic,
  IF/ELSE, GO TO, paragraph PERFORM [TIMES], STOP RUN.
- Adds CMS COBOL/COBOL72/FCOBOL compilation and TEXT load/start/run dispatch.
- Adds COBDEMO and COBREAD source members, regression tests and an English
  [COBOL guide](COBOL.md).
- Maintains FORTRAN, TCPIP, CMS Pipelines, prior panels and the corrected
  recursive Java packaging path.

This is phase 1, not a fully compliant IBM COBOL compiler.

Validation: full offline Java/AOT build; COBOL, FORTRAN and TCP regression
group: 8 tests, 75 assertions, zero failures or errors. The COBOL tests
exercise an actual CMS disk and repeat LOAD/START/RUN.
