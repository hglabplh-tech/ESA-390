# VM image and configuration identifiers

Use the [offline administration guide](MIGRATION.md) for all configuration
changes. Starting with 0.81.5 the VM cannot launch a migration executable.

| Identifier | Meaning |
|---|---|
| 0.82.7 | Software release |
| :configuration-version | CP configuration compatibility, from native/vm-config.version |
| :vm-version | Physical format, VM-VER-0208b3fb-ec51-4a31-94ce-3d8e288217f0 |
| :version 1 | Original CP directory layout number |

The physical identifier remains in cp.edn, state.edn, registered volume
metadata and cylinder 0, head 0, record 3 of cp249.ckd. The record key
is VMVER in CP037. :vm-version-utc is the image format adoption time.
The state.edn checkpoint counter is independent of configuration migration.
A 0.81.4 state with no configuration ID receives the packaged ID once.
A missing physical format stamp still requires separate handling.

## Historical 0.81.3 image conversion

This optional operation is outside the data-only migration workflow.
It may alter the boot track. Shut down the old VM cleanly. Work on a copy
with local volumes and keep the original and the matching old JAR.
For a known stock unversioned 0.81.3 lab on macOS or Linux, run

    chmod +x vm-admin tools/migrate-0813
    ./vm-admin MIGRATE EXTERNAL "/VM Lab" "$PWD/tools/migrate-0813"

The original converter checks the exact stock image digest, directory
format and stopped marker. The offline tool makes a full sibling backup
before invoking a trusted program. It passes the canonical directory
as its sole argument and working directory and supplies ESA390_VM_FROM,
ESA390_VM_TO and ESA390_VM_BACKUP. Scripts run with operator permissions.
No guest can request this action. The 30-minute limit applies to the
direct process. Do not spawn background workers. The converter must honor
directory.lock and .migration-pending. If conversion fails, keep the failed
copy and restore the whole backup into a clean directory. Do not clear the
pending marker to force startup. This procedure never starts the VM.
