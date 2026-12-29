# PL/I regression guide for ESA390 0.82.4

Run the following examples on a fresh teaching disk. On an existing
installation copy the example members from CMS to disk A first. Use a
test directory so the generated TEXT and ASSEMBLE files cannot replace
your work. See [the language guide](PLI.md) for declaration syntax.

## A short programming session

    PLI PLLOOP A (BOTH
    RUN PLLOOP
    PLI PLPROC A (BOTH
    RUN PLPROC

The first program sums three prices in reverse order. Multiplication by
1.25 gives 1.25, 2.50 and 3.75. The edited result is TOTAL 007.50.
Change the upper bound to 3 to exercise OTHERWISE. Change the subscript
to an out-of-range value to observe a bounds error.

The second prints INT DEC F24 F53 VAR8 OTHER followed by 5 120 25.
A BYADDR call increments 4 to 5. The recursive factorial consumes a
new activation per call. The final result comes from passing SQUARE to
APPLY as an ENTRY value. Removing RECURSIVE should fail on re-entry.

## What was checked

| Area | Observed behaviour or test oracle |
| --- | --- |
| Control flow | Counted loops in both directions, WHILE, UNTIL, IF, SELECT, ITERATE, LEAVE, zero step rejected |
| Arrays | Lower bound zero or one, upper bound, count, assignment, range errors and sums of squares for 30 sizes |
| Procedures | Nested visibility, STATIC counter, BYVALUE, writable BYADDR, secondary ENTRY, callback, factorial 0 through 12, depth guard |
| Concurrency | Four invocations of one compiled PLPROC object with separate output buffers |
| GENERIC | Exact and wildcard matches, arity, decimal scale, binary float precision, character width, VARYING, pointers, ambiguous and missing matches |
| RETURNS | Numeric overflow, missing result, invalid pointer, character truncation and signed fullword results |
| Numbers | Packed precision 1 through 31 with both signs, adjustable scale, decimal, binary and hexadecimal float rounding, small exponents, domain errors |
| Strings | Concatenation, trimming, translation, substring, search, case conversion, reverse, repeat and one-based indexes |
| PICTURE | Decimal editing, credit suffix, repetition, mixed fields, exponent, overpunch input and insufficient width |
| Storage | Controlled and based allocation, borrowed storage, dangling references, double release, heap limit |
| Guest I/O | CMS files, MVS and VSE batch, TCP loopback, simulated panel input, hidden fields and VSAM KSDS, ESDS, RRDS and VRRDS |
| Integration | ASSEMBLE, LOAD, START, RUN, PLILINK, C and assembler calls in both directions, zero-argument COBOL and FORTRAN calls |

Run sh tools/test-release.sh from the project root for the project suite.
For just PL/I use JDK 21 from the extracted full archive.

    java -cp 'ESA390-0.82.8.jar:test' clojure.main -e "(require 'esa390.pli-test 'esa390.pli18-test 'esa390.pli19-test) (clojure.test/run-tests 'esa390.pli-test 'esa390.pli18-test 'esa390.pli19-test) (shutdown-agents)"

The three namespaces passed 16 tests with 95 assertions. The separate
numeric and practical scripts in the review archive add 87 and 66 cases.
The historical HELLO and bottle-counting programs produced 1 and 297
lines respectively. Check the review logs for exact command output.

## Scope of the results

These are targeted regression checks. They do not certify every PL/I
construct, picture mask or combination of options. No physical 3270 or
interactive window was used. Arrays are one-dimensional. CHAR storage
remains dynamic. A computed expression can lose declaration attributes
before overload selection. Arithmetic models real values without complex
numbers or native floating-point images. PLIOBJ and foreign calls use
the teaching runtime. Rebuild and retest old decks that rely on recursion
without RECURSIVE or on results outside their declared RETURNS range.
