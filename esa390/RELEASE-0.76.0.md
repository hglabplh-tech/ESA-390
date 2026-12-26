# ESA390-VM 0.76.0 — COBOL-72 phase 5

Cumulative release based on 0.75.0. All preceding source, documentation,
examples and regression tests remain included.

- Compile-time nested COPY from CMS COPY members, with expansion into
  standalone TEXT decks and cycle/size checks.
- Runtime CALL of separately compiled programs by literal or field name.
- LINKAGE SECTION and PROCEDURE DIVISION USING with checked byte lengths.
- BY REFERENCE (shared actual storage) and BY CONTENT (private copy).
- Retained subprogram working storage per run unit, nested synchronous
  calls, GOBACK, EXIT PROGRAM, STOP RUN and RETURN-CODE.
- CMS example COBCALL/COBSUB plus COBARGS/COBITEM copybooks and lab setup.
- Three new COBOL regression tests, including real CMS compile/load/run.

See [COBOL-CALL.md](COBOL-CALL.md) for syntax, examples, restrictions and
Java device integration.

Scope: CMS-interpreted COBOL. Not native IBM object code; no COPY
REPLACING, CANCEL, BY VALUE, literal arguments, recursive calls,
native C/assembler linkage or MVS/VSE loader integration in this phase.

## Release verification

Clean offline Java and Clojure AOT build succeeded using OpenJDK 21
with Java 17 bytecode. The packaged COBOL suite passed all 12 tests
and 75 assertions, with zero failures and zero errors. Documentation
checks found zero discrepancies. The ZIP contains the distribution
JAR, all Java/Clojure sources and the copybooks. The Java compiler used
the existing source/target 17 fallback because release signature
data were unavailable in the build environment.

The tests run headless; physical GUI focus changes across five
terminal windows are not retested by this COBOL milestone.
