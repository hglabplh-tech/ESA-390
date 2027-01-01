# Program control lab

Use [the MAIN utilities](admin/README.md) to create NEW2 and NEW3 and install CICS.
The HELO sample is independent. Use a disposable VM state.

| Language | Suffix | CMS source type |
|---|---|---|
| C90 | C | C |
| COBOL | B | COBOL |
| PL/I | P | PLI |
| Fortran 77 | F | FORTRAN |

For C, transfer CMS/LKC.C, XTC.C, BGC.C and DRC.C as text to MAIN A, plus
the four JCL files for each desired guest. MVS embeds its sources. Submit as MAIN.

    SUBMIT LKCM JCL A TO NEW2
    SUBMIT XTCM JCL A TO NEW2
    SUBMIT BGCM JCL A TO NEW2
    SUBMIT DRCM JCL A TO NEW2
    SUBMIT LKCV JCL A TO NEW3
    SUBMIT XTCV JCL A TO NEW3
    SUBMIT BGCV JCL A TO NEW3
    SUBMIT DRCV JCL A TO NEW3

Check each completion as described in the MAIN utilities. In each guest enter

    CICS
    CEDA DEFINE PROGRAM(LKC) GROUP(DC)
    CEDA DEFINE PROGRAM(XTC) GROUP(DC)
    CEDA DEFINE PROGRAM(BGC) GROUP(DC)
    CEDA DEFINE PROGRAM(DRC) GROUP(DC)
    CEDA DEFINE TRANSACTION(DRC1) GROUP(DC) PROGRAM(DRC)
    CEDA DEFINE TRANSACTION(BGC1) GROUP(DC) PROGRAM(BGC)
    CEDA INSTALL GROUP(DC)
    DRC1
    CEMT INQUIRE TASK(*)

Replace the language suffix C throughout member, group and transaction names with B,
P or F for the other labs. The final M or V on the job name identifies the system.
DRC links to LKC. LKC displays REQUEST1 and writes REPLIED1 to the 8-byte COMMAREA.
The caller displays the returned bytes, starts BGC1 with FROM, and transfers control
to XTC. XTC displays REPLIED1. BGC1 uses RETRIEVE INTO on its own task. Look up the
returned task number with CEMT INQUIRE TASK(1), substituting the actual number.

## Terminal diagnostics

    CECS START TRANSID('NONE')
    CECI LINK PROGRAM('LKC') COMMAREA('REQUEST1') LENGTH(8)
    CEDF ON
    DRC1
    CEDF OFF

CECS checks grammar without looking up NONE or starting it. CECI executes immediately,
including side effects. Expect DATA=REPLIED1. Type bare CECS or CECI for a command
field, omit the transaction name in the field and press PF3 to close. In FULL enter
CEDF to toggle debugging, then enter DRC1. Enter steps, PF3 continues without debugging.
Use the authenticated guest session for diagnostics. DIAL is transaction-only.
The CEDF panel shows the current program, LINK depth, EIBCALEN and buffer excerpts.
Do not use production secrets in this lab.

## Run the three independent checks from the project root (JDK 21)

    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/844/test.clj
    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/844/admin/check.clj
    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/844/editor.clj
