# ESA/390 VM 0.61.0 — process control, synchronization and 3270 focus

2026-12-22. Based on the complete 0.60.0 distribution. The on-disk VM format,
CICS, REXX command output stems and previous XEDIT and CP PASSWORD fixes are
retained. See [0.60.0](RELEASE-0.60.0.md) and [0.58.0 maintenance](FIX-0.58.0.md).

## New features

- Guest MVS mvs_kill, mvs_suspend, mvs_resume and mvs_status. Status includes
  acknowledged suspension, pending termination and final result. All
  threads in a spawned guest process cooperate at safe points. Kill is
  guest-runtime control, not a host OS process API.
- POSIX-style unnamed semaphores (direct error return codes) and
  pthread condition variables with atomic mutex release and waiter
  registration, signal, broadcast and mutex reacquisition on success.
- New headers and complete [PROCCTL.C](MVS/PROCCTL.C),
  [PROCCTL.JCL](MVS/PROCCTL.JCL), [SYNC.C](MVS/SYNC.C),
  [SYNC.JCL](MVS/SYNC.JCL) examples, installed by PANELDEMO when missing.
- [3270 foreground dispatch](WINDOWS.md): comparison of corrected 0.58.0
  and 0.60.0 confirmed byte-identical controller3270.clj and es9000.clj.
  The old panel focus owner guard could discard events during activation.
  A per-frame keyboard dispatcher now checks the focused frame and event
  source window, independently of panel focus; OS shortcuts are filtered.
  Each background port retains its connection, output polling and session.
  Closing a window unregisters its dispatcher.

See [MVS parallel C API](MVS-PARALLEL.md) for all contracts, state values,
return codes, cooperative scheduling limits and code examples.
See [Build and launch](BUILD.md) and [Documentation](DOCUMENTATION.md).

## Upgrade and verification

Extract into a new directory. Back up the existing CP state and use the new
JAR, not an earlier JAR from the old application directory. Keep five
different VM logons, since CP allows only one active session per userid.
No database conversion is required. The graphical Java Robot regression
requires a full graphical JDK and a real or virtual desktop with Robot
permissions. The controller/TCP and logical routing tests are headless.

## Verification results

- Offline Java/Clojure AOT build succeeded using OpenJDK 21 with the
  existing Java 17 bytecode-target fallback.
- Full headless suite: **124 tests discovered, 8,473 assertions,
  zero failures and zero errors**. The GUI-only Robot test is explicitly
  skipped in the headless run.
- Two independent five-session scenarios exercise the real broker and
  START SCREEN loopback controller transports, including session tokens,
  foreground routing combinations, command input and background output.
- C tests run both new complete JCL sample jobs through the guest,
  check actual concurrent workers, suspension of a process with its
  child task, stable progress while suspended, resumption, kill,
  status and wait, blocked synchronization safe points, signal/broadcast,
  mutex reacquisition and semaphore count/overflow errors.
- Executable JAR smoke test: POWER ON, IPL 249, STATUS, POWER OFF from a
  fresh disposable lab succeeded.
- Documentation audit: 156 source headers, 901 local documentation
  links and 1,662 functions, zero discrepancies. API and strict JavaDoc
  generation succeeded.
- The separate graphical Robot regression was attempted with headless
  mode disabled, but the installed JDK lacks libawt_xawt.so.
  Actual operating-system window activation is **not verified** here;
  use the reproduction instructions in [WINDOWS.md](WINDOWS.md) with
  a graphical JDK on macOS/Linux.
