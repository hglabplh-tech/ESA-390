# ESA390 0.83.8 maintenance update — REXX conditions

## Install and try

Use the full distribution in a fresh directory or overlay the patch on the 0.83.8 Query/Scheme48 build after backing up any local source changes. The ZIP contains no VM state. With Java 21, run `sh build.sh --build` at the project root to replace a stale target JAR. Restart using your usual state directory.

As MAIN, adapt the absolute path and upload to an unused name on the shared C disk (P for linked users). No REPLACE option is needed for new files.

    UPLOAD SIGNALS EXEC C UTF8 "/Volumes/INTENSO/all-projects/ESA-390/CMS/SIGNALS.EXEC"
    SIGNALS
    SIGNALS NOVALUE
    SIGNALS SYNTAX
    SIGNALS HALT

SIGNALS uses local procedures and read-only examples. The default runs five conditions. HALT is separate. During the bounded loop, press Ctrl+Break or Ctrl+Pause in the focused graphical CMS grid. Java must receive a Cancel or Pause key event. This shortcut may not be available on a Mac keyboard. The runtime checks requests between clauses. A blocking read or panel wait must return first.

## Choosing an action

    SIGNAL ON condition [NAME label]
    SIGNAL OFF condition
    CALL ON condition [NAME label]
    CALL OFF condition

The default label is the condition name. One trap applies per condition in a procedure. Entering an internal routine copies the current settings. Changes made inside that routine stay there.

| Condition | Trigger here | SIGNAL | CALL |
|---|---|---|---|
| ERROR | Positive command RC, also a negative RC without a FAILURE trap | Yes | Yes |
| FAILURE | Negative command RC such as unknown CP command (-3) | Yes | Yes |
| HALT | A host break request at a clause boundary | Yes | Yes |
| NOTREADY | Stream read past end, missing stream, failed stream I/O or exhausted console input | Yes | Yes |
| NOVALUE | Reading an unassigned symbol, including a resolved compound name | Yes | No |
| SYNTAX | Interpreter errors during execution, such as a divide by zero | Yes | No |

SIGNAL abandons queued branches and loops and disables the trap before jumping. Re-enable it explicitly if needed. CALL runs an internal handler with its trap delayed, then resumes at the next clause. A handler that needs the caller's RC and SIGL in a private procedure should use PROCEDURE EXPOSE RC SIGL.

    /* REXX */
    signal on novalue name missing
    say price
    exit 0
    missing:
    say condition('C') condition('D') 'at line' sigl
    say sourceline(sigl)
    exit 8

CONDITION() or CONDITION('I') gives the action. C gives the condition, D its description, S the current trap state (ON, OFF or DELAY). RC contains the command status for ERROR and FAILURE or the diagnostic number for SYNTAX. Save it before issuing more commands. SIGL is the source line that triggered the trap. An assigned empty string is a value. An unset compound tail is used literally. A stem default supplies a value for its elements.

## Compile-time inclusion

Upload these two members to a writable test disk, for example A.

    UPLOAD SIGINC EXEC A UTF8 "/Volumes/INTENSO/all-projects/ESA-390/CMS/SIGINC.EXEC"
    UPLOAD SIGBODY COPY A UTF8 "/Volumes/INTENSO/all-projects/ESA-390/CMS/SIGBODY.COPY"
    REXXC SIGINC A SIGRUN
    ASSEMBLE SIGRUN
    RUN SIGRUN

Expect NOVALUE MISSINGVAR line=4. The number refers to the expanded program. Use a fresh target name if SIGRUN already exists.

The compiler recognizes /*%INCLUDE SIGBODY */ in source. The interpreter treats it as a comment. A bare CMS name searches COPY, REXXINCL, then EXEC in the existing accessed-mode search order. A bound file can be selected with FILEDEF LIB DISK SIGBODY COPY A and /*%INCLUDE LIB(SIGBODY) */. Missing members, cycles, more than 32 levels or 512 expansions and programs above the launcher's 65536-byte limit are rejected. Only guest data can be read.

The MVS emulator represents a member as a qualified sequential data set. For DEMO.EXEC, a bare HANDLER first checks the allocated SYSLIB base plus .HANDLER, then DEMO.HANDLER. An explicit DD uses only the allocated base. Full PDS concatenation and CMS collections are outside this subset.

## Compatibility and tests

The target is classic REXX/VM. Other dialects may define additional conditions. Source loading and tokenization failures before execution cannot enter a handler. ERRORTEXT covers the mapped messages (4, 16, 34–36, 40–43). Unmapped runtime syntax failures use 35. This is a subset of IBM diagnostics. EXECIO remains a host command with an RC. Use ERROR or FAILURE for it. No hard stop or VM limit can be recovered through a REXX trap.

See test/esa390/rexx_conditions_test.clj for the isolated CMS and TSO runs and the simulated halt request. See checks838/rexx-regression.log for the focused run. From the project root after building, use sh checks838/test-rexx.sh.

IBM references

- [REXX/VM Reference, Conditions and Condition Traps](https://publibfp.boulder.ibm.com/epubs/pdf/hcse2b20.pdf)
- [IBM Compiler and Library for REXX on zSeries, control directives, pages 40–42](https://publibfp.boulder.ibm.com/epubs/pdf/h1981605.pdf)
