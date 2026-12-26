# ESA390 0.36.0 · Machine authority

The architecture uses the PSW problem-state bit. The local CP policy additionally checks each restricted instruction for an operator role or the configured MAIN machine exception. This exception is independent of CP command routing. GRANT DEV ALL authorizes DEV, REVOKE DEV ALL removes it. Narrow grants such as MSG OPERATOR are insufficient. No guest program can enable the host check through a PSW value. Missing operator context denies the operation. In particular batch VSE and CICS applications receive no privileged context.

The CPU checks the canonical opcode before dispatch and again for the target of EX. Both decoded MODULE instructions and direct IR follow these paths. Failure raises ExceptionInfo with interrupt :privileged-operation, code 2, mnemonic and PC. This is a guest exception reported to the caller, not a hardware interruption vector. The guest SVC path remains available under its own service checks. A privileged opcode can still require an external adapter.

The exact local set is in src/esa390/privileged.clj. It conservatively restricts some semiprivileged operations (for example SPKA) because per-key authorization is not modeled. It does not claim complete ESA/390 facilities or a hardened sandbox. Architectural reference, IBM z/Architecture Principles of Operation, SA22-7832-14, chapter 10, control instruction table and ESA/390 compatibility notes.

## Upgrade

Stop the old VM and back up the CP directory. Rebuild installed CICS phases with the current compiler, including SUBMIT CICBUILD JCL A TO VSE for the demo. Old linked images contain the previous kernel. The CMS EXEC files can be run with EXEC HETUNZIP A and EXEC NOTE even on older labs via the bundled fallback. Files on your own disks take precedence.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
