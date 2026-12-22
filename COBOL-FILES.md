# COBOL-72 phase 2 — CMS sequential record I/O

This release extends the phase-1 [COBOL interpreter](COBOL.md) with
real sequential files. It implements a deliberately narrow
COBOL-style SELECT / FD / OPEN / READ / WRITE / CLOSE path using the
current CMS user's minidisks, not host paths or shell commands.
It does not claim complete IBM compiler or ANSI language conformance.

## FILEDEF and assignment

For conventional symbolic assignment, define logical names before
starting the program:

```text
FILEDEF INDD DISK INPUT DATA A
FILEDEF OUTDD DISK OUTPUT DATA A
COBOL COBFILE A
LOAD COBFILE (START
TYPE OUTPUT DATA A
```

The example requires a pre-existing INPUT DATA A file. OUTPUT DATA A
is created or replaced **on successful CLOSE**; make a backup if needed.
The interpreter also accepts a quoted CMS file identifier, such as
ASSIGN TO 'INPUT DATA A', as an ESA390 convenience. This is not a native
IBM object-file or JCL binding. Each symbolic assignment resolves through
the active session's FILEDEF table at OPEN, and the resolved guest member
remains fixed until CLOSE. Access is checked through CMS.

## Supported declarations

```cobol
       ENVIRONMENT DIVISION.
       INPUT-OUTPUT SECTION.
       FILE-CONTROL.
           SELECT IN-FILE ASSIGN TO INDD
               ORGANIZATION IS SEQUENTIAL
               ACCESS MODE IS SEQUENTIAL
               FILE STATUS IS IN-STATUS.
       DATA DIVISION.
       FILE SECTION.
       FD IN-FILE RECORD CONTAINS 12 CHARACTERS.
       01 IN-REC PIC X(12).
       WORKING-STORAGE SECTION.
       77 IN-STATUS PIC XX.
```

FILE CONTROL entries map a logical name to a FILEDEF or explicit guest
file identifier. Each SELECT needs one corresponding FD and one elementary
01 alphanumeric record. Optional RECORD CONTAINS n CHARACTERS must match
the picture width. FILE STATUS, if specified, names a two-character working
storage item. Only sequential organization and sequential access are valid.

## Procedure Division

| Statement | Purpose |
| --- | --- |
| OPEN INPUT name | Open an existing guest file for sequential read |
| OPEN OUTPUT name | Begin a new output record stream |
| READ name | Read the next input record into its FD area |
| READ name INTO field | Transfer the same record into another field |
| READ name AT END statement | Execute the sentence branch when EOF is reached |
| WRITE record | Append the current FD record to an output stream |
| WRITE record FROM field | MOVE into the FD record and write it |
| CLOSE name | Close the input stream or publish buffered output |

One file per OPEN/CLOSE statement; use separate statements for multiple
files. The period terminates the AT END sentence. Use FILE STATUS to
handle other conditions explicitly. Source file lengths shorter than the
FD width are padded with blanks; longer records are truncated into the
FD area and produce status 04. Text records follow CMS record
storage conventions. Numeric editing, multiple record descriptions,
group FD layouts, packed records, variable-length clauses, relative
and indexed organization are later work.

## File status

| Code | Meaning in this implementation |
| --- | --- |
| 00 | Successful operation |
| 04 | Input record exceeds FD length |
| 10 | End of file |
| 30 | Device, permission, binding or quota failure |
| 35 | Input member missing |
| 41 | File already open (including same resolved member) |
| 42 | CLOSE of a file not open |
| 47 | READ without OPEN INPUT |
| 48 | WRITE without OPEN OUTPUT |

If FILE STATUS is omitted, errors other than EOF are raised as guest
run-time errors. With FILE STATUS, the program is responsible for
checking it and deciding how to proceed. Ordinary STOP RUN returns
RC 0; a failed implicit output close returns RC 8. Normal STOP RUN or
fall-through closes open files. An abnormal runtime abort discards any
uncommitted output buffers. Explicit CLOSE commits immediately, even
if a later statement fails. No operating-system file handle is leaked.
The maximum is 32 file definitions, 65536 records and 4 MiB per open file,
plus normal CMS disk capacity and output record constraints.

## Complete example

[COBFILE.COBOL](CMS/COBFILE.COBOL) copies records and counts them.
Create a two-record INPUT DATA A member, assign INDD and OUTDD as above,
and compile/run. The console displays COPIED=002, and the output file
contains the two records. Test missing input, missing access mode and
repeat execution using [cobol_test.clj](test/esa390/cobol_test.clj).

## Compatibility references

These IBM references describe contemporary COBOL interfaces and provide
context for the supported common vocabulary; they are not proof of
historical COBOL-72 conformance:

- [IBM file definitions and SELECT/ASSIGN/FILE STATUS](https://www.ibm.com/docs/en/cobol-zos/6.4.0?topic=files-defining-line-sequential-records-in-cobol)
- [IBM statements used to create and write records](https://www.ibm.com/docs/en/cobol-aix/5.1.0?topic=files-statements-used-when-writing-records-file)
- [IBM reading records and file status](https://www.ibm.com/docs/en/cobol-aix/5.1.0?topic=files-reading-records-from-file)
- [ESA390 CMS guide](CMS-GUIDE.md)
