# ESA/390 0.65.0 · Panels, commands and C callbacks

[Parallel MVS C threads and guest processes](MVS-PARALLEL.md) · [REXX command result stems](REXX-RETURN.md)

The full 0.65.0 source archive includes these interfaces and [the new C/assembler bridge](C-ASSEMBLER.md). The historical mailbox instructions below describe the upgrade through 0.58.0 only; a mailbox is not required for this full archive.

[C/assembler scalar linkage and runnable examples](C-ASSEMBLER.md)

[Documentation](DOCUMENTATION.md) · [C devices](C-DEVICES.md) · [Command routing](COMMAND-LINES.md) · [3270](CMS-GRID.md) · [MVS](MVS/README.md)

## Upgrade from 0.50.0

Stop the VM and back up your state. Run the following in a clean Git checkout containing project.clj at the root. The series includes eight messages, one per release from 0.51.0 to 0.58.0. Use only the single 0.58.0 mailbox if you already have 0.57.0.

    git am --3way ~/Downloads/ESA390-0.50.0-to-0.58.0.mbox
    git log -7 --oneline
    sh build.sh --offline

If the project has local divergences, inspect git status before continuing. Use git am --abort to roll back an interrupted import. See [Build](BUILD.md) and [single-release patches](EXTENSIONS.md). The mailboxes update source files. They leave installed virtual disks alone.

## Empty VM logon

Enter with both fields empty opens a 3270 screen with a single input field on row 23. There is no prompt. Each Enter sends a single CP command. HELP, QUERY TIME, QUERY SYSTEM and QUERY USERID work before authentication. Q abbreviates QUERY. CP is optional. LOGON, LOGIN, LOGOFF or an empty command returns to the mask. No user token or operator authority exists here. Known restricted operations report RC 8 and unknown commands report RC -3. TSO keeps its own sign-on. See [login.clj](src/esa390/login.clj).

## Run the examples

New laboratories contain the samples. On an existing writable CMS A disk use PANELDEMO in the ES9000 guest console to install missing examples. Existing names are preserved.

    CC SHOWPAIR A
    CRUN SHOWPAIR A
    EXEC GETPAIR
    CC STEMCALL A
    CRUN STEMCALL A
    EXEC CAPTURE

[SHOWPAIR.C](CMS/SHOWPAIR.C) reads [PAIR.PANEL](CMS/PAIR.PANEL). [GETPAIR.EXEC](CMS/GETPAIR.EXEC) defines the same inputs inline. In TSO run EXEC GETPAIR or EXEC TRAP. For each panel type Ada, Tab, Lovelace, Tab, London, Enter.

| Consumer | Count | First | Second | Third |
| --- | --- | --- | --- | --- |
| C | return_count() = 3 | fields[0] = Ada | fields[1] = Lovelace | fields[2] = London |
| REXX | ANSWER.0 = 3 | ANSWER.1 = Lovelace | ANSWER.2 = Ada | ANSWER.3 = London |

Rows advance downward in both interfaces. C visits columns from the left and REXX from the right. Only visible nonblank input values are copied. The numbered list is compact. In REXX use FIELD.name and MODIFIED.name for specific fields and AID for the key.

    address panel 'SET RETURN DATA ANSWER.'
    address panel 'FIELD FIRST 5 3 16 CURSOR,BRIGHT'
    address panel 'SHOW'
    saved = rc
    say saved answer.0
    address panel 'SET RETURN DATA OFF'

The setting belongs to this EXEC. SHOW resets numbered entries even when the next form is shorter. Use a simple prefix distinct from FIELD., PANEL. and MODIFIED.; these three reserved prefixes are rejected with RC 8. The option is an ESA/390 extension. See [panel.clj](src/esa390/rexx/panel.clj).

## Command output

[CAPTURE.EXEC](CMS/CAPTURE.EXEC) demonstrates the CMS pipeline subset. A single CP or CMS stage sends its response to a STEM stage. The first command below replaces Q. and the second displays its response. Each command sets RC. Save it before issuing another command. Uncaptured sequential responses are displayed one line at a time.

    address cms 'PIPE CP QUERY USERID | STEM Q.'
    saved = rc
    address cp 'QUERY USERID'

[TRAP.EXEC](MVS/TRAP.EXEC) uses the one-argument TSO OUTTRAP subset. Responses accumulate until OFF. SAY remains visible. The same form is available as a CMS extension. An empty capture has count zero. The interpreter captures returned command lines and diagnostics. Independent console notifications, nested SAY and device writes keep their original destinations.

    old = outtrap('ROWS.')
    address mvs 'USERID'
    saved = rc
    old = outtrap('OFF')
    say saved rows.0 rows.1

See the [IBM REXX/VM User's Guide](https://www.ibm.com/support/pages/zvm/library/730pdfs/73631500.pdf) and [TSO/E REXX Reference](https://publibz.boulder.ibm.com/epubs/pdf/ikj4a300.pdf). Full Pipelines and extended OUTTRAP options are outside this subset.

## C calling REXX

[STEMCALL.C](CMS/STEMCALL.C) calls [RETVAL.EXEC](CMS/RETVAL.EXEC). Expect 0007 and Berlin, with RC 4. The example deliberately preserves a warning. The count is separate from the C array.

    char *items[8];
    int rc = rexx_stem("RETVAL", "ITEMS.", items, 8);

The guest copies ITEMS.1 through ITEMS.n as strings. ITEMS.0 must be a decimal count from 0 to 4096. Missing numbered entries become empty strings. The array belongs to the caller. Strings live until program exit and must not be freed. Read return_count() before the next panel or EXEC call. Invalid capacity gives 22, insufficient slots give 34 without a partial copy, and unavailable members or invalid stems give 8. Use [esa390.h](CMS/include/esa390.h) for declarations.

CMS resolves members on accessed disks. TSO uses private NAME.PANEL and NAME.EXEC datasets. MVS batch requires a DD named after the EXEC. VSE links literal uppercase EXEC names at compile time. Batch has no interactive panel. C-initiated TSO and batch EXECs have a restricted interpreter without a CP command dispatcher. MVS batch initializes ADDRESS COMMAND; use explicit ADDRESS MVS/TSO in interactive scripts. See [device adapters](src/esa390/cdevices.clj) and [guest interpreter](java/esa390/c/GuestC.java).

## MVS examples

Submit each JCL file from CMS to an installed, running guest. Replace MVSG with its user ID.

    SUBMIT CLOCK JCL A TO MVSG
    SUBMIT POSIX JCL A TO MVSG
    SUBMIT NATIVE JCL A TO MVSG
    SUBMIT PROCESS JCL A TO MVSG

| Source | Job | Check |
| --- | --- | --- |
| [CLOCK.C](MVS/CLOCK.C) | [CLOCK.JCL](MVS/CLOCK.JCL) | The integer compiler emits SVC 11 and returns R15. Use this intrinsic without virtual headers. |
| [POSIX.C](MVS/POSIX.C) | [POSIX.JCL](MVS/POSIX.JCL) | Two workers reach a barrier before join, return passed pointers and update the count to 200. |
| [NATIVE.C](MVS/NATIVE.C) | [NATIVE.JCL](MVS/NATIVE.JCL) | Two native tasks share globals and a mutex; result count 300. |
| [PROCESS.C](MVS/PROCESS.C) | [PROCESS.JCL](MVS/PROCESS.JCL) | mvs_spawn and mvs_waitpid initialize a private heap and globals. Two isolated children return 42 and 21; parent retains 100. |

Since release 0.60.0, all three C worker interfaces start real Java workers immediately. Use [the parallel C API guide](MVS-PARALLEL.md) for synchronization, process isolation, return codes, lifetime and limits. [REXX command result stems](REXX-RETURN.md) documents per-command and persistent destinations, in addition to OUTTRAP and PIPE.
