# MVS guest 0.46.0

[Named IPC between MVS jobs](../MVS-NAMED-IPC.md) · [Private MVS IPC](../MVS-IPC.md) · [Parallel MVS C threads and guest processes](../MVS-PARALLEL.md) · [REXX command result stems](../REXX-RETURN.md)

[C/assembler interoperation](../C-ASSEMBLER.md) · [CICS C programs](../CICS-C.md) · [C/REXX and panel data](../RETURNS.md)

[Guest C library, devices and storage services](../C-DEVICES.md)

[ISPF, storage, devices and REXX](SESSION.md)

[TSO logon and user administration](TSO.md)

This educational guest runs inside the local CP. It implements a small supervisor, job control and a private IPL format. It cannot boot an IBM distribution or load an IBM nucleus. The installation uses the emulated ESADASD volume format. There is no JES2, paging or IBM macro library.

## Install once

Run sh start.sh --text, POWER ON, IPL 249, then PASSWORD MAIN on a new installation if needed. LOGIN MAIN prompts for the password. From MAIN issue the following commands. Use an unused account name, address and serial.

    MSG OPERATOR CREATE USER MVSG 1M
    MSG OPERATOR INSTALL MVS MVSG 250 MVS001 4 MAIN
    MSG OPERATOR PASSWORD MVSG
    LOGOFF

The operands identify the guest, device address, volume serial, cylinders and authorized CMS sender. The password is prompted separately. The CP directory and volume persist in the CP home. For simultaneous CMS and MVS use separate login windows on the same graphical CP.

## Start after any login

    LOGIN MVSG
    IPL 250
    D IPLINFO
    D U
    S DEMO
    D A,L
    D JOBS
    D JOB 1

IPL validates the serial, volume type and SYS1.IPL record. The first eight bytes contain the initial PSW. The decoder runs the following code at zero and checks the register signature on SVC 3. See [MVSBOOT.asm](MVSBOOT.asm). Changing the bootstrap requires reinstalling the guest on a fresh volume.

S DEMO runs [MVSDEMO.JCL](MVSDEMO.JCL). S IEFBR14 runs a no-op step. S MULTI assembles [MULTI.ASSEMBLE](MULTI.ASSEMBLE). Expect CHILD POST followed by PARENT READY and RC 0. An empty D A,L after a short job is normal. D JOBS displays history. D JOB id includes output and errors. IDs start at 1 per login. S and D also accept START and DISPLAY.

C id, CANCEL id, P id and STOP id request cancellation at the next scheduling or step boundary. Completed I/O remains committed. Z EOD stops an idle guest. Logoff discards job history and requests shutdown. Wait for jobs to finish before logging off.

## Submit from CMS

While MVSG is logged on and booted, MAIN can issue the following commands with the corresponding files on an accessed A disk. Use the returned ID in RECEIVE. Repeat the query while active is true. RECEIVE reads the report without deleting it.

    SUBMIT MYJOB JCL A TO MVSG
    SUBMIT TEST ASSEMBLE A TO MVSG
    RECEIVE MVS MVSG 2

A minimal MYJOB JCL file follows.

    //MYJOB JOB
    //FIRST EXEC PGM=IEFBR14
    //NEXT EXEC PGM=MULTI

The guest uses the project's MVS JOB, EXEC PGM and DD subset. Programs include IEFBR14, IEBGENER, VMALLOC, VMPRINT, VMCOPY and MULTI. Only SYSRES is mounted. SYS1.* DD names and IDCAMS are excluded from this path. Steps using SYSRES dataset DDs run serially. Disk-free JCL steps and direct assembler jobs run concurrently in the CP worker pool; independent batch C jobs can communicate with named IPC in disk-free CRUN steps. Submit only trusted decks. This emulator is not a security sandbox.

## Local SVC register conventions

Numbers are decimal. The guest uses simplified register operands instead of IBM parameter lists. R15 receives zero on successful calls that return. The following table describes this implementation.

| SVC | Name | Input and outcome |
|---|---|---|
| 1 | WAIT | R1 points at an aligned four-byte ECB. Suspend until mask X'40000000' is set. |
| 2 | POST | R1 points at the ECB. Store the posted mask plus the low 30 bits of R0. |
| 3 | EXIT | End this task with the low 12 bits of R15. The job reports the highest task RC. |
| 4 | GETMAIN | R0 byte count, rounded to 8. R1 receives the address. RC 4 on failure. |
| 5 | FREEMAIN | R1 allocation base. RC 8 for an unknown block. Adjacent blocks are coalesced. |
| 11 | TIME | R0 hundredths since UTC midnight, R1 days since Unix epoch. |
| 13 | ABEND | R0 reason. Abort the job with RC 16. |
| 35 | WTO | R1 points to 1–126 bytes in Cp037. R0 specifies length. |
| 42 | ATTACH | R1 instruction address. Return task ID in R1. Child inherits registers at entry. |
| 62 | DETACH | R1 completed task ID. Release its completion record or return RC 8. |

Each single-section assembler job has separate memory capped at 16 MiB. Its tasks share memory and have private registers and PSWs. Priority dispatch defaults to 64 instructions per quantum. Limits include 16 outstanding jobs per login, 256 tasks per job, approximately one million instructions per assembler invocation and 500 output lines per report. An all-waiting group fails with WAIT deadlock. Jobs and reports are session-local.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
