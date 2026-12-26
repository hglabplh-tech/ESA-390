# ESA/390 VM 0.62.0 — MVS interprocess communication

2026-12-22. Based on the complete verified [0.61.0 distribution](RELEASE-0.61.0.md).
The prior 3270 foreground keyboard dispatch, MVS process control, synchronization,
REXX return stems, CICS, CMS, XEDIT and CP features are retained. The VM state
format remains unchanged.

## New C IPC services

- Shared memory: mvs_shm_create, mvs_shm_attach, mvs_shm_detach,
  mvs_shm_destroy, mvs_shm_cas. Real shared backing bytes are mapped into
  independent checked heaps; CAS is atomic across address spaces.
- Pipes: mvs_pipe_create, mvs_pipe_read, mvs_pipe_write, mvs_pipe_close.
  Bounded circular byte stream, inherited endpoints, blocking/nonblocking
  operations, EOF after final writer and broken-pipe detection.
- Message queues: mvs_mq_create, mvs_mq_send, mvs_mq_receive, mvs_mq_destroy.
  Bounded FIFO of binary messages, independent lengths, backpressure,
  nonblocking option and removal notification.
- IPC is job-local, not host OS IPC. Removal, process exit, kill, failed
  startup and job shutdown reclaim resources. IPC waits acknowledge
  cooperative process suspension/resumption and cancellation.

See [MVS IPC reference](MVS-IPC.md), [C header](CMS/include/mvsipc.h) and
the runnable [SHMEM](MVS/SHMEM.C), [PIPEIPC](MVS/PIPEIPC.C) and
[MSGQUE](MVS/MSGQUE.C) programs with matching
[SHMEM JCL](MVS/SHMEM.JCL), [PIPEIPC JCL](MVS/PIPEIPC.JCL) and
[MSGQUE JCL](MVS/MSGQUE.JCL) members.

Extract the release into a new directory, back up your existing CP state,
and start the new JAR. Use PANELDEMO to install missing JCL examples; it
preserves existing CMS files. See [build instructions](BUILD.md) and
[documentation index](DOCUMENTATION.md).

## Verification results

- Offline Java/Clojure AOT build succeeded using OpenJDK 21 with the
  existing Java 17 bytecode-target compiler fallback.
- Full headless regression suite on the final executable JAR:
  **129 tests discovered, 8,507 assertions, 0 failures, 0 errors**.
  The graphical 3270 Robot test is explicitly skipped in headless mode;
  the real TCP loopback/broker session tests ran and the 0.61.0 focus
  controller and desktop sources are byte-identical.
- Final targeted IPC and C sample test run: 6 tests, 38 assertions,
  0 failures and 0 errors. All three new JCL samples also execute through
  the guest MVS supervisor and the CMS-to-MVS job submission route.
  Shared bytes, CAS, binary pipe ring wrap/backpressure, EOF, broken
  pipe, FIFO boundaries, queue deletion, bounds, ownership, job-local
  namespace, process exit, suspend, resume and kill were exercised.
- All three new C examples passed a C90 syntax-only compiler check; their
  JCL decks fit in 80-column records. All three C files, three JCL members
  and the IPC header were verified byte-for-byte inside the final JAR.
- POWER ON, IPL 249, STATUS and POWER OFF succeeded from a fresh,
  disposable lab with the final executable.
- Documentation audit: 157 source headers, 938 local guide links across
  64 guides and 1,662 functions, zero discrepancies. API reference and
  strict JavaDoc generation succeeded.
- The previous graphical Java Robot verification limitation remains:
  actual OS focus activation requires a complete graphical Java runtime.
