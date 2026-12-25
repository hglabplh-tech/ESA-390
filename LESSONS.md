# ESA/390 lab • following a value from the console to a test

This chapter covers the teaching edition of 0.81.2. The 0.81.1 edition
with comments only supports lessons 1 and 2. Use a disposable CMS disk.
Copy the named examples from CMS/ to that disk before compiling them.
Installing a JAR leaves a previously created user's minidisk unchanged.
The file CMS/DOT77.FORTRAN becomes DOT77 FORTRAN A on disk A.

## 1. Predict a result before running a program

A regression test repeats a known case after a change. It compares an
observed result with a value that you can justify independently.

| Source and commands | Prediction | How to derive it | Test under test/esa390 |
|---|---|---|---|
| DOT77.FORTRAN • FORTVS DOT77 A then RUN DOT77 | `DOT =  10.00` | Multiply matching entries, then add 6 + 10 − 6. The output field includes padding. | fortran_test.clj • cms-fortran |
| DEMO77.FORTRAN • FORTVS DEMO77 A then RUN DEMO77 | `SUM 55` | Sum the first five squares. REWIND moves the file position back before reading. Use a clean disk because the file is opened as NEW. | fortran_test.clj • cms-fortran |
| COBDEMO.COBOL • COBOL COBDEMO A then RUN COBDEMO | `TOTAL=0015` | Each iteration increments CNT before adding it. The four-digit picture preserves leading zeroes. | cobol_test.clj • cms-cobol |

In fixed-format COBOL, a star in column 7 marks a comment. A sequence
number protects that position when a command strips leading spaces.
In these fixed-format FORTRAN examples a C in column 1 marks a comment.
Keep these columns when editing. A misplaced comment can change the program.

## 2. Distinguish an exit status from a list of results

Install STEMCALL C A and RETVAL EXEC A. Run CC STEMCALL A followed by
CRUN STEMCALL A. Expect 0007 and Berlin on separate lines, with status 4.
The EXEC intentionally signals a warning. A status is one integer, while a
stem is a family of REXX variables with a shared prefix.

| Meaning | REXX | C |
|---|---|---|
| Number of items | ITEMS.0 = 2 | return_count() returns 2 |
| First item | ITEMS.1 | items[0] |
| Second item | ITEMS.2 | items[1] |
| Status | EXIT 4 | rexx_stem returns 4 |

Store the count before calling another command, panel or stem function.
A capacity of two means two pointers. The count takes no pointer slot.
Treat 0007 as text to preserve the leading zeroes.

## 3. Follow the argument vector • 0.81.2

Compile ARGSHOW C A using CC ARGSHOW A. Run this command.

    CRUN ARGSHOW A "New York" "" 0007

| Index | Value | Reason |
|---|---|---|
| 0 | ARGSHOW | The launcher supplies the program name. |
| 1 | New York | Double quotes group two words. |
| 2 | Empty string | A valid pointer addresses a zero-length string. |
| 3 | 0007 | No numeric conversion takes place. |
| 4 | Null pointer | argv[argc] marks the end of the array. Never print it with %s. |

Here argc equals 4. CMS consumes the disk mode A. Trace the implementation
from CRUN in src/esa390/cp.clj through command-words and service in
src/esa390/cdevices.clj to commandArguments in java/esa390/c/GuestC.java.
A guest pointer occupies four bytes. Five pointers therefore require 20
bytes before allocating the strings. The guest addresses belong to the
emulated machine. A Java reference cannot be passed directly to guest C.

## 4. Trace a round trip • 0.81.2

Install RXCALL C A and RXPAIR EXEC A. Run CC RXCALL A, then
CRUN RXCALL A 0007 "New York". Expect these three lines.

    RC=0 COUNT=2
    0007
    New York

RXCALL joins two arguments into one REXX input line. PARSE ARG extracts a
single word and the remainder. Quoting groups the second C argument, but
the original boundaries are lost once the text is joined. For this example
keep the first field to one word. Try CRUN RXCALL A one. Missing input
returns 8 in C before calling the EXEC.

Compare EXEC RXSUM 7 5. The outer EXEC receives a single string. Inside
the EXEC a comma passes two values to CALL. RETURN supplies 12 through
RESULT. The outer EXIT 0 reports successful completion.

## 5. Read the integration test • 0.81.2

Open test/esa390/extensions_test.clj and find guest-command-c. The test
creates temporary guests, copies the examples, compiles them, and checks
the result. Read (is (= expected actual)) from left to right. A failed
comparison prints both values. An exception indicates the comparison
could not finish. Use the first failure to investigate later errors.

| Experiment | Expected observation | Boundary being checked |
|---|---|---|
| CRUN ARGSHOW A | Only 0=[ARGSHOW] | No user arguments |
| CRUN READCMD A -cp then QUERY USERID | Prompt and MAIN in the test session | Console input via fgets |
| CRUN READCMD A -unknown | Status 8 | Invalid option |
| CRUN ARGCMD A -cp -n "QUERY USERID" | 1: MAIN in the test session | One command argument and numbered output |
| EXEC IOQUERY | MAIN in the test session | CMS EXECIO captures CP text in a stem |
| CRUN IOQUERY A | MAIN in the C response | The companion EXEC performs the I/O |
| CRUN ARGS.ASM Hello in the TSO test | ARG=Hello | The TSO launcher forwards the argument |

Compile each C source first. ARGS.C is created inside the TSO test.
MAIN depends on the login. A different user should see their own ID.
In system_test.clj, operator-panel also checks terminal addresses. Names
are sorted alphabetically while addresses follow logon order. This explains
why OPERATOR can appear before TEST with a larger address.

For a new exercise, add a test with two adjacent empty arguments. Predict
argc and the index of the null pointer before running it.

See the [build guide](BUILD.md) and [documentation index](DOCUMENTATION.md).
