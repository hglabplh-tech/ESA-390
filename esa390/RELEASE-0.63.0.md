# ESA/390 VM 0.63.0 — Named IPC between independent MVS jobs

2026-12-22. Based on the user's replacement 0.62.0 PANELS archive, including
its expanded PANELS.md byte for byte. The complete [0.62 feature set](RELEASE-0.62.0.md)
is retained, including private IPC, process controls, REXX result stems,
MVS/CMS/VSE/CICS and the previous 3270 focus routing. No VM disk format change.

## New

- Per-IPL named shared-memory segments, named pipes and named FIFO queues.
- Separate batch jobs open named objects and exchange real binary data; the
  job-local IPC APIs remain private and backward-compatible.
- Disk-free JCL steps no longer hold the SYSRES mount lock throughout C waits.
  Dataset DD operations remain exclusive. Named IPC is enabled in disk-free
  batch CRUN steps, not TSO or dataset-bound CRUN.
- Explicit create/open, close and unlink; per-address-space rights, resource
  quotas, automatic cleanup of process references, isolation/reset at IPL.
  Published names are available to all admitted batch jobs in the same guest;
  there are no per-name user ACLs.
- [Named IPC guide](MVS-NAMED-IPC.md), [C header](CMS/include/mvsipc.h),
  [publisher](MVS/NIPCSRV.C), [client](MVS/NIPCCLI.C) and
  [cleanup](MVS/NIPCCLR.C), with JCL decks and automated tests.

Extract into a new directory, back up your CP state, use the new JAR,
and run PANELDEMO to install missing sample JCL members without replacing
existing CMS files. See [BUILD.md](BUILD.md) and [documentation index](DOCUMENTATION.md).

## Verification

- Final offline Java/Clojure AOT build succeeded using OpenJDK 21, targeting
  Java 17 bytecode with the build's existing signature-data fallback.
- Full regression suite against the final executable: **132 tests discovered,
  8,539 assertions, 0 failures, 0 errors**. The graphical Robot test remains
  explicitly skipped in headless mode; actual five-socket and five-loopback
  terminal tests ran. The foreground routing sources and tests are
  byte-identical to the replacement 0.62 archive.
- Three focused named IPC tests: 32 assertions, 0 failures/errors. They cover
  independent CP-submitted JCL jobs (in both orders), binary pipe/queue data,
  shared storage and atomic CAS, name/handle isolation, queue unlink wakeup,
  cancellation, persistence after owner exit and cleanup at re-IPL.
- All three new C samples passed a C90 syntax-only check; all JCL records fit
  in 80 columns. The three source files, three JCL decks and header were
  verified byte-for-byte inside the final JAR.
- Text-mode POWER ON, IPL 249, STATUS and POWER OFF succeeded in a clean lab.
- Documentation audit: 158 source headers, 997 local links across 66 guides,
  1,663 functions, 0 discrepancies. JavaDoc/API reference generation
  succeeded; HTML audit checked 198 pages and 9,324 references, 0 errors.
- The replacement 0.62 archive was stored unchanged, including its original
  checksum manifest (the expanded PANELS.md had an outdated checksum there).
  The 0.63 release regenerates and verifies every SHA256SUMS entry.
