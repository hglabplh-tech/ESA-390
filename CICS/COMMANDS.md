# CICS 0.34 | Task lifecycle and storage

[0.84.1 multi-file setup and compatibility](../RELEASE-0.84.1.md)

[C transactions and STREAM bindings](../CICS-C.md)

Recompile installed CICS phases with CICBUILD after upgrading. The assembler kernel is linked into each image. Mixing old and new phases would let old code ignore the new file state.

## File administration

    EXEC CICS SET FILE('CUSTOMER') CLOSED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') OPEN ENABLED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') DISABLED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') ENABLED END-EXEC

These operations require the FILE WRITE grant and a known active FCT entry. The region starts open and enabled. CLOSED blocks acquisition, DISABLED is an independent flag. OPEN alone preserves that flag. Use CLOSED DISABLED or OPEN ENABLED to set both. These changes are private until commit and are discarded on rollback. They control logical access. The VSAM adapter opens host handles only during load and publication.

File acquisition and SET share the region latch. RC 16 means a task owns the file. Issue SYNCPOINT before closing your own dirty file. RC 19 indicates closed or disabled, RC 22 an invalid resource and RC 8 denied access. Unhandled failed requests end the task and back out its current unit.

## Task handoff

    EXEC CICS RETURN TRANSID('NEXT') COMMAREA(STATE) LENGTH(32) END-EXEC
    EXEC CICS RETURN TRANSID('NEXT') IMMEDIATE COMMAREA(STATE) LENGTH(32) END-EXEC

Choose one ending. The first schedules a continuation inside the current signed-in session. Enter RESUME or NEXT in the CICS console to consume it once. The second runs NEXT immediately. Use the same ID to re-enter at the start of the program. START explicitly starts fresh. A different new transaction replaces the pending continuation. QUIT discards it. A chain stops after 32 tasks. Each task commits independently before lookup of the next installed transaction. A missing target cannot roll back its predecessor. Omitting COMMAREA passes zero bytes. This emulator uses a console resume command rather than a terminal event scheduler.

## Data paths

    EXEC CICS PUT COMMAREA FROM(STATE) LENGTH(32) END-EXEC
    EXEC CICS GET COMMAREA INTO(LOCAL) LENGTH(32) END-EXEC
    EXEC CICS PUT TWA FROM(LOCAL) LENGTH(32) END-EXEC
    EXEC CICS GET TWA INTO(STATE) LENGTH(32) END-EXEC
    EXEC CICS PUT CWA FROM(STATE) LENGTH(32) END-EXEC
    EXEC CICS GET CWA INTO(LOCAL) LENGTH(32) END-EXEC
    EXEC CICS WRITEQ TS QUEUE('MESSAGE') FROM(STATE) LENGTH(32) END-EXEC
    EXEC CICS READQ TS QUEUE('MESSAGE') INTO(LOCAL) LENGTH(32) END-EXEC
    EXEC CICS WRITEQ TD QUEUE('OUTPUT') FROM(STATE) LENGTH(32) END-EXEC
    EXEC CICS READQ TD QUEUE('OUTPUT') INTO(LOCAL) LENGTH(32) END-EXEC

WRITE and READ also work as local aliases on all five paths. PUT and GET accept TS and TD. COMMAREA holds up to 256 bytes. Check EIBCALEN before reading incoming data. TWA is private and limited by PCT (64 bytes for compiled phases). CWA is shared, up to 256 bytes. TS reads the first entry without removing it. TD consumes it in FIFO order. Each queue holds 15 records of exactly 32 bytes. SYNCPOINT publishes CWA, queues and file pages. SYNCPOINT ROLLBACK discards staged shared changes. Only the file is backed by VSAM across region restarts. EIB is system managed.

## Implementation map

The translator emits service numbers 14–19 for SET. R3 points to the padded filename. The assembler checks rights and changes shared bytes 20 and 21 under SVC 238/239. The private page holds EIB at 0, next ID at 36, handoff mode at 40 (0 stop, 1 deferred, 2 immediate), COMMAREA at 128 and TWA at 384. The session rebinds the installed phase and rechecks authorization on each hop. See kernel/resources.asm, kernel/sync.asm and test/cics/region_test.clj.

## Task-local conditions and atomic changes

    EXEC CICS HANDLE CONDITION NOTFND(MISS) DUPREC(DUP) END-EXEC
    EXEC CICS ON BUSY(RETRY) ERROR(OTHER) END-EXEC
    EXEC CICS READ FILE('CUSTOMER') RIDFLD(KEY) INTO(ROW) LENGTH(32) RESP(RCVAL) END-EXEC
    EXEC CICS SYNCPOINT COMMIT END-EXEC
    EXEC CICS SYNCPOINT ROLLBACK END-EXEC

Reserve a fullword with RCVAL DS F. RESP or RC stores the local code and suppresses handlers for that request. NOHANDLE leaves it in R15 and EIB+20. A handler receives the same values. HANDLE CONDITION NOTFND without a label removes the binding. ON is an emulator alias. Local codes are NOTAUTH 8, NOTFND/QZERO 13, DUPREC/DUPKEY 14, BUSY/LOCKED 16, NOTOPEN 19, INVREQ 22. ERROR catches unbound service errors. Translation errors and JVM exceptions are outside this table.

SYNCPOINT, SYNCPOINT COMMIT and SYNCHPOINT COMMIT publish all staged file, TS, TD, file status and CWA changes as one unit. Normal RETURN commits. ABEND and unhandled errors back out the current unit. ROLLBACK also restores private COMMAREA and TWA to their last boundary. Pure readers of a dirty page receive its last committed image. Writers, destructive TD reads and explicit clean reservations can report BUSY. Locks cover whole resources. Screen output cannot be undone. Disk regions retain CUSTOMER, file status, TS, TD, CWA and journal in the same image. Active tasks and locks end on restart. See [shutdown and recovery](../STATE.md). This is the emulator's fixed resource set, not a distributed recovery protocol.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
