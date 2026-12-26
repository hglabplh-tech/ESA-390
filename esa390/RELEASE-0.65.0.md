# ESA/390 0.65.0 release

[Documentation index](DOCUMENTATION.md) · [Previous release](RELEASE-0.64.0.md)

This complete source release builds on the verified 0.64.0 tree.
It preserves the 3270 foreground/session corrections, CP commands,
command return stems, C and assembler interfaces, CICS, and MVS process
management and IPC from preceding releases.

## Changes

- [Persistent PF profiles](PF-PROFILES.md): per authenticated CMS user
  and separately for FILELIST and XEDIT. Persisted in the CP directory,
  immediately reflected in the active terminal, restored on open,
  returning from the editor ring and relogin. No disk migration needed.
- [Named IPC](MVS-NAMED-IPC.md): TSO CRUN now shares the current MVS
  IPL namespace with ordinary disk-free batch CRUN and independent TSO
  sessions. TSO private data-set access takes short operation-level
  locks. Guest IPL and session termination invalidate the appropriate
  address spaces. Use the existing mvsipc.h functions and C examples.
- [DIAG and DIAGRC](DIAG.md): all 17 documented REXX/VM function codes,
  all documented DIAG 14 reader mnemonics, catalog discovery, local
  named-segment, spool, ESM inquiry and protected language page storage.
  Real IBM hardware-specific formats and raw DIAG opcodes are not
  supplied by this adapter.
- [ISPF](ISPF.md): original standard-style 3270 CMS and TSO option
  menus, full-screen command workspace, row actions, paged browsing,
  utilities, modal record editor and CMS ISPEXEC DISPLAY PANEL.
- [DOS VSAM](DOS-VSAM.md): operator INSTALL VSAM provisions a separate
  DOS/VSE ESADASD volume, its catalog and virtual address; batch jobs
  can select it using IDCAMS VOLUMES and use normal DLBL bindings.
  Uses the existing Volume and Vsam Java drivers; not physical IBM
  disk binary compatibility.

## Build and regression

```sh
sh build.sh --offline
java -Djava.awt.headless=true -cp 'target/ESA390-0.65.0.jar:test:src:CICS/src:CICS/test' clojure.main -m esa390.core-test
python3 tools/source_index.py
python3 tools/check_docs.py
```

[New integration tests](test/esa390/release65_test.clj) exercise the
running guests through CP and TSO command paths and simulated 3270
AID input. The original controller/focus tests remain in the full
suite. See the [build guide](BUILD.md) and [maintenance](MAINTENANCE.md).

Validation on the release build: the headless test suite contains 140
cases, including five independent port sessions, the CMS and TSO ISPF
paths, and DOS VSAM persistence. The Java Robot five-foreground-window
case requires a real graphical desktop and is skipped in headless mode;
run it as described in [WINDOWS.md](WINDOWS.md). The startup smoke test
uses POWER ON, IPL 249, STATUS and POWER OFF on an isolated lab.
