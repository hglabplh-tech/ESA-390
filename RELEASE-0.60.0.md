# ESA/390 0.60.0 · Parallel C workers and REXX command results

[README](README.md) · [Documentation](DOCUMENTATION.md) · [Previous release](RELEASE-0.59.0.md) · [Build](BUILD.md)

Based on the full verified 0.59.0 source distribution. Stop the VM and back up the state directory, then replace the program files with this complete archive. No on-disk state format change is required. Run the new JAR with the original state directory.

## Changes

- [MVS parallel C APIs](MVS-PARALLEL.md): real asynchronous host workers for pthread_create, native mvs_attach and guest-process mvs_spawn. Threads share the current C address space; processes use fresh private guest memory. Join/wait, mutexes, process/task identities, poll, yield and interruptible sleep; cancellation and bounded resource cleanup.
- [REXX return stems](REXX-RETURN.md): default CMDRESULT., one-shot WITH OUTPUT STEM and persistent ADDRESS COMMAND SET RETURN DATA; error and empty output handling, independent RC, existing OUTTRAP and PIPE behavior.
- Updated POSIX, NATIVE and PROCESS sample C and JCL jobs and new CMS/TSO CMDSTEM examples.
- All existing CICS, C/assembler, 3270 focus, XEDIT and CP PASSWORD maintenance fixes retained.

## Build and launch

    sh build.sh --offline
    java -jar ESA390-0.60.0.jar --text

The archive contains sources, sample programs, documentation, tests, SHA256SUMS and the executable JAR. Existing installed sample names are never overwritten by PANELDEMO; transfer the changed samples explicitly when upgrading an existing lab.

## Test results

The final regression verification is recorded below. A graphical JDK and desktop are required for the separate real-window Robot test.

- Offline Java/Clojure AOT build succeeded using OpenJDK 21 (Java 17 bytecode-target fallback).
- Final complete headless regression test: **119 tests discovered, 8,297 assertions, 0 failures, 0 errors.**
- Concurrent Java-latch tests for POSIX threads, native tasks and guest processes each observed two distinct worker threads simultaneously reaching the barrier. MVS JCL tests also verified eager execution before wait, shared mutex-protected memory, isolated process memory, worker status and job cancellation/cleanup.
- Existing five-port CP session, password, XEDIT, CICS, C/assembler and REXX tests passed. The graphical five-window Java Robot test was explicitly skipped in the headless JDK.
- Updated REXX examples executed in CMS and TSO; default, persistent, one-shot and OUTTRAP capture, empty and nonzero returns, and XEDIT screen compatibility tested.
- Documentation audit: 156 source headers, 878 local links and 1,659 functions, 0 discrepancies; strict JavaDoc and Clojure API documentation generation succeeded.
- Executable JAR smoke test: POWER ON, IPL 249, STATUS and POWER OFF succeeded in a fresh disposable state directory.
