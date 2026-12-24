# ESA/390 features

Teaching Edition · 0.81.2

ESA/390 is an educational mainframe emulator written in Clojure and Java. It implements selected features of historical systems. Start with the [teaching labs](LESSONS.md) to trace a command from a terminal to a regression test.

## Processor and assembler

- Assemble HLASM-style programs with labels, directives and base registers.
- Follow instructions through the interpreter and inspect registers, condition codes and branches.
- Work with object decks and supervisor calls.
- Call assembler routines from C and pass integer parameters from assembler to C.

## VM, CMS and terminals

- Create virtual machines, assign minidisks and manage guest sessions through CP.
- Format and access CMS disks, list files and edit records with [XEDIT](XEDIT.md).
- Use 3270 panels, protected fields, function keys and session reconnection.
- Exchange messages and route records through reader, punch and printer queues.

## Programming inside the guest

- Automate commands with REXX procedures, stems, data stacks and explicit host environments.
- Read and write records with [EXECIO](EXECIO.md) and capture CP replies.
- Pass arguments to C programs with foreground CMS and TSO CRUN. Compare an empty argument with the null pointer at the end of argv.
- Call REXX from C and inspect the exit status separately from returned data. See [C90 arguments](ARGUMENTS.md).
- Explore [FORTRAN 77](FORTRAN.md) arrays, subroutines and formatted I/O.
- Explore [COBOL](COBOL.md) record layouts, decimal arithmetic, sequential files and calls.

## Batch jobs, files and transactions

- Submit sample MVS and DOS/VSE jobs and inspect their output.
- Allocate MVS data sets and use DD names to separate program logic from file selection.
- Explore [VSAM](VSAM.md) records and keys.
- Use [CICS examples](CICS-C.md) to follow a transaction through queue operations, a syncpoint or rollback.

## Build and study

- Run the portable JAR with Java 21 or [build from source](BUILD.md).
- Compare expected output with automated tests and browse the offline [API reference](api/index.html).
- Consult the [documentation index](DOCUMENTATION.md) for individual command and language limits. The guest languages and operating systems implement subsets.

## Planned companion project

A separate project is planned for additional examples and work on ALGOL. ALGOL is not included in this release.

[Support the project](SPONSORING.md) · [Community guidelines](CODE-OF-CONDUCT.md) · [EPL-2.0](LICENSE)
