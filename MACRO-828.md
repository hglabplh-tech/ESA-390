# ESA/390 assembler macros in 0.82.8

## Try a macro on CMS

Create DEMO ASSEMBLE A with these fixed-format statements. Leave columns
73–80 for card numbers. To continue a statement, put a nonblank character
in column 72 and start the next operand fragment in column 16.

```asm
         MACRO
&LABEL   PICK  &VALUE,&MODE=FULL
         AIF   ('&MODE' EQ 'HALF').SHORT
&LABEL   DC    F'&VALUE'
         MEXIT
.SHORT   ANOP
&LABEL   DC    H'&VALUE'
         MEND
DEMO     CSECT
FIRST    PICK  7,MODE=HALF
SECOND   PICK  12
         END
```

Run `ASSEMBLE DEMO (TEXT FIXED`. FIRST selects a halfword and SECOND uses
the fullword default. Alternatively place MACRO through MEND in PICK MACRO A
and leave the CSECT through END in DEMO ASSEMBLE A. COPY INC reads INC COPY
from accessible CMS disks. A registered COPY directive hook can handle a missing member.

## Expansion model

Nested calls run before the next caller statement. Use LCLA, LCLB and LCLC for
per-call variables or GBLA, GBLB and GBLC to share values within one assembly.
SETA, SETB and SETC assign numbers, conditions and text. For example, these
statements emit halfwords 1 through 3.

```asm
         LCLA  &I
.LOOP    ANOP
&I       SETA  &I+1
         DC    H'&I'
         AIF   (&I LT 3).LOOP
```

The processor supports positional and keyword operands, omitted defaults,
sublists, &SYSLIST, indexed SET variables, concatenation, substrings,
selected T', K', N' and D' attributes, AIF, AGO, ANOP, ACTR and MEXIT.
System substitutions include &SYSNDX, &SYSMAC, &SYSNEST, &SYSPARM, &SYSDATE
and &SYSTIME. ACTR limits branches. Expansion also has depth, execution
and generated-line limits. No external program is launched for SETAF
or SETCF. The embedding application must register the requested function.

For Clojure callers use esa390.assembly/assemble with :source-format :fixed
or :free, :copies and :macro-library maps of names to logical source,
and :macro-options for :sysparm, :date-time, :rent and :functions.
Supply :on-expansion with a function taking a report map. Inspect :source,
:invocations, :notes, :punch and :listing before instruction assembly.
A report can be produced even when an unknown instruction later blocks a deck.

## Compatibility boundary

This implementation covers a subset of System/360 through ESA/390 macro
facilities. AREAD and AINSERT use logical lines. Physical record handling,
listing controls, symbol lookahead, attributes, system variables and expression
functions do not cover every assembler release. It does not install OS macro
libraries. A successful expansion cannot establish binary compatibility.

The separate ALGOL-F-828.zip kit checks the supplied 28 members and recovers
FSAREA and DSTABLE from the Level 2.1 runtime library. All 14 units reach
instruction assembly. IEX21M, IEX31M and IEX51M produce decks. The first
unresolved operations for the other units are DCB, SAVE, GETMAIN, XCTL,
SPIE, CHECK and TIME. No compiler was linked or executed.

Run the focused tests from the release directory.

    java -cp 'ESA390-0.82.8.jar:test' clojure.main -e "(require 'esa390.macro828-test) (clojure.test/run-tests 'esa390.macro828-test) (shutdown-agents)"

See [installation and version selection](README-0.82.8.md).
