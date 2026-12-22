# MVS teaching system · 0.65.0

[PANELC/PANELD in TSO](../PANEL-COMPILE.md#mvs-tso--ispf) · [TCP/IP in C and REXX](../TCPIP.md)

## Sign-on and commands

Follow [installation](README.md) and [account setup](TSO.md). On the operator console, issue TSO MVSG after the guest is online and booted. Enter an MVS account and password in the sign-on mask. This opens a TSO command environment. Enter ISPF or PDF to display the primary menu. PF3 returns to the preceding panel. X leaves the main menu. Use LOGOFF to end the TSO session.

| Option | Example | Result |
|---|---|---|
| 0 | 0 | Profile |
| 1 | 1 WELCOME | Browse the help member or an existing data set |
| 2 | 2 DEMO.DATA | Create or edit a sequential data set |
| 3 | 3 | Dataset utilities |
| 3.4 | 3.4 | Private data set list |
| 6 | 6 | TSO commands |
| S | S | Visible job status |
| V | V | Private VSAM catalog |

Results accept commands, PF7 and PF8 scroll. The directory supports B, E, I and D row actions, with a separate confirmation panel for deletion. See [ISPF](../ISPF.md). The editor uses the shared 3270 panel engine. Enter submits fields. F6 saves, F12 saves and exits, F3 checks for changes, ESC discards. Home selects the command line. The editor is a subset. It does not implement all XEDIT or IBM ISPF commands.

    ALLOC DEMO.DATA
    WRITE DEMO.DATA First line
    APPEND DEMO.DATA Second line
    LISTDS
    BROWSE DEMO.DATA
    EDIT DEMO.DATA
    VSAM DEFINE SALES
    VSAM PUT SALES 0001Sample
    VSAM GET SALES 0001
    VSAM SCAN SALES
    VSAM LISTCAT
    PRINT Report line
    QUERY PRT
    SPOOL PUN TO SYSADM
    PUNCH CARD1|CARD2
    READ RDR

Replace SYSADM with your own TSO ID. Each profile has a private DASD file and persistent RDR, PUN and PRT queues. This implementation uses 132-byte sequential records. WRITE replaces the data set contents. VSAM uses 80-byte KSDS records with four leading key bytes. Deleting a profile does not securely erase old storage. The new identity receives a different volume.

## REXX

EXEC HELLO runs [HELLO.EXEC](samples/HELLO.EXEC) and [HELLO.PANEL](HELLO.PANEL). Create your own with EDIT TEST.EXEC and EDIT TEST.PANEL, then enter EXEC TEST. ADDRESS MVS routes local TSO commands. ADDRESS CP accepts QUERY USERID, QUERY TIME and QUERY SYSTEM only. ADDRESS ISPF and ISPEXEC accept DISPLAY PANEL(name). Input field names become REXX variables and AID reports the key. ADDRESS PANEL also supports the dynamic panel builder. The menu definition is [ISPF.PANEL](ISPF.PANEL).

## Dispatch and I/O

On the MVS operator console use D CPU, SETCPU 1 through SETCPU 4, SETSLICE 64, S SHARED, D JOBS and D JOB 1. Quantum range is 1–4096 instructions. Jobs default to two workers and 64 instructions. [SHARED.ASSEMBLE](SHARED.ASSEMBLE) deliberately returns the shared counter value 2. [TASK.mac](TASK.mac) defines ATTACH, WAIT, POST, ENQ, DEQ and CHAP. SVC 44 sets this task's priority from R0 (0–255, high first). SVC 56 reserves the key in R1 and waits on contention. SVC 48 releases it. Locks are scoped to one address space. The supervisor releases outstanding locks on task completion. WAIT/POST use shared ECB addresses.

Each TCB has separate registers and PSW. Ready TCBs are ranked by priority and rotated after their quantum. Workers run concurrently in batches. A service boundary requests rescheduling at the next instruction. Conflicting memory stores are replayed under the address space monitor. SVC operations are serialized. Virtual storage uses 4096-byte demand-zero pages with immutable snapshots and coalescing FREEMAIN. The guest is limited to 16 MiB per invocation. There is no hardware DAT, swap device, real-time timer interrupt, SRM, JES2 or full IBM MVS compatibility.

ASM PANELDEMO runs the supplied assembler terminal example. PF3 returns. ASM name [cluster] runs a foreground assembly source data set and optionally opens a shared VSAM handle at DD 1 (SVC 247). COPY TASK, COPY PANEL and COPY VSAM supply local macros. SVC 248 writes a 3270 stream, 245 requests a reply, 246 exits. Local SVC 250 reads a card, 251 punches, 252 prints. R1 is the buffer address and R0 the byte count or capacity. End of input returns R15=4. Foreground TSO ASM and CRUN supply interactive terminal and personal spool services. TSO CRUN also supports [named IPC](../MVS-NAMED-IPC.md). The batch path uses SYSRES and its own JCL restrictions. The device numbers in D U are logical labels. This is a local simulator with no physical channel or TN3270 dependency.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
