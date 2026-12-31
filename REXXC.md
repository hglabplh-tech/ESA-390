# REXXC for ESA/390 0.82.7

REXXC generates a guest assembler program with its own copy of an EXEC.
The machine instructions enter the existing REXX interpreter once. The
interpreter parses the embedded clauses at run time. Recompile to pick
up edits. Other files the script requests, including panels and external
procedures, must still be available. The source remains readable in the
object deck. Keep secrets out of it.

## CMS

Format `REXXC source mode target`. The input is source EXEC mode.
The output is target ASSEMBLE on the same mode. REXXC refuses an
existing output. Choose a fresh target across all accessed disks.
The ordinary ASSEMBLE command writes TEXT on A by default and can
replace an existing TEXT member. RUN searches for EXEC before MODULE
and TEXT, so choose a target distinct from your EXEC.

Upload [DEMO.EXEC](examples/rexxc/DEMO.EXEC) in TEXT mode to A.
Check LISTFILE results before assembling. If HELLOB is taken, substitute
another unused name in all three commands.

```text
LISTFILE HELLOB * *
REXXC DEMO A HELLOB
ASSEMBLE HELLOB
RUN HELLOB Alice Bob
```

The example prints Hello, Alice Bob and deliberately returns 7.
To inspect the generated code use TYPE HELLOB ASSEMBLE A.
The [assembler example](examples/rexxc/HELLOB.ASSEMBLE) is an alternative
input for ASSEMBLE. Avoid uploading it before running REXXC.
CMS binary START arguments retain the eight-character limit per word.

## MVS TSO

Format `REXXC input.dataset output.dataset` followed by
`RXRUN output.dataset [arguments]`. Use fresh data set names.
The first command below allocates a new data set. Skip the allocation,
APPEND and FREE commands when using an existing EXEC.

```text
ALLOC FI(SRC) DA(DEMO.EXEC) NEW RECFM(V) LRECL(80)
APPEND DEMO.EXEC /* REXX */
APPEND DEMO.EXEC parse arg who
APPEND DEMO.EXEC say 'Hello,' who
APPEND DEMO.EXEC exit 7
FREE FI(SRC)
REXXC DEMO.EXEC DEMO.ASM
RXRUN DEMO.ASM Alice Bob
```

RXRUN assembles the saved 80-column records in the MVS supervisor
and binds the TSO interpreter before dispatch. It does not create a
persistent MVS load module. Use RXRUN for this service. Ordinary ASM,
batch JCL and native IBM systems are outside this implementation.
RXRUN preserves signed interpreter return codes independently of the
supervisor task maximum.

## Guest interface

| Item | Meaning |
|---|---|
| R0 | Source byte count from RXLEN, 1 through 65536 |
| R1 | Guest address of RXDATA |
| SVC 239 | ESA/390 private terminating service in CMS and TSO RXRUN |
| R15 | Interpreter return code |
| SAY | Collected as output for the caller |

Each hex DC holds up to 24 bytes. UTF-8 is internal to this payload.
Guest screen and disk code pages stay unchanged. Invalid bounds and
malformed UTF-8 fail before invoking the interpreter. Normal guest
storage and disk capacity limits apply. The service ends the program,
so execution never falls through into the constants.

The tests in test/esa390/rexx_compiler_test.clj use temporary volumes.
They remove the source after compilation and verify the resulting output
and RC. See [commands](COMMANDS.md) and [project overview](README.md).

## Verification

Run the additional long-source test from the project directory on macOS
or Linux with JDK 21.

```sh
java -cp 'ESA390-0.82.9.jar:test:CICS/test' clojure.main verification/rexxc-long.clj
```

This checks repeated runs with different arguments and ADDRESS CMS LISTFILE.
The totals are 55 and 15. See verification/REXXC.txt for the extension
test report. Earlier regression reports describe the input release.

See [REXX condition handling and compiler inclusion](REXX-CONDITIONS.md).
