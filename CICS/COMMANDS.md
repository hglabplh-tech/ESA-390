# CICS 0.24 | Task lifecycle and storage

Recompile installed CICS phases with CICBUILD after upgrading. The assembler kernel is linked into each image. Mixing old and new phases would let old code ignore the new file state.

## File administration

    EXEC CICS SET FILE('CUSTOMER') CLOSED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') OPEN ENABLED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') DISABLED END-EXEC
    EXEC CICS SET FILE('CUSTOMER') ENABLED END-EXEC

These operations require the FILE WRITE grant and a known active FCT entry. The region starts open and enabled. CLOSED blocks acquisition, DISABLED is an independent flag. OPEN alone preserves that flag. Use CLOSED DISABLED or OPEN ENABLED to set both. These administrative changes take immediate effect across new tasks in this region and survive rollback until the region is destroyed. They control logical access. The VSAM adapter opens host handles only during load and publication.

File acquisition and SET share the region latch. RC 16 means a task owns the file. Issue SYNCPOINT before closing your own dirty file. RC 19 indicates closed or disabled, RC 22 an invalid resource and RC 8 denied access. Failed requests end the task and back out its current unit.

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
