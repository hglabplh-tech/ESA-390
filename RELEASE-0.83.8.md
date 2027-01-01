# ESA/390 0.83.8 — Guest I/O, host clocks and Scheme 48 administration

[Access lab for this maintenance build](ACCESS-LAB.md) covers VSE REXXC and RXRUN, VSAMIO, alternate keys, CMS FILEDEF VSAM and transaction examples on CMS, MVS and DOS/VSE.

The cumulative package includes the Retro login panels, HostClock changes, guest libraries and live Scheme 48 authorization. The project version remains 0.83.8. The patch baseline is ESA390-0.83.8-Retro-Full.zip.

## Installation and verification

Verify the installation checksums, then use an isolated state for write tests. No disk conversion is required.

[Version README](README-0.83.8.md) · [Technical guide](SCHEME48-TRUST.md) · [Release history](RELEASES.md)

## Included stages

* Retro uses VMLOGIN by default. VMRETRO is an identical copy in both PANEL and PNG form.
* HostClock adds ACTDATE and the host clock to CMS, XEDIT, FILELIST and ISPF. See [login and display](LOGIN-838.md).
* GuestIO adds [guest descriptors and ALGOL](UNIX-ALGOL-838.md), [32 logical file ports](guest/io/README.md) and [Scheme compatibility headers](guest/s48unix/README.md).
* CP HOST SCHEME48 gives MAIN through OPERATOR and the privileged operator a persistent per-account decision. An explicit denial overrides launcher defaults. Trust grants access to the operating-system account running Scheme.
* The Scheme command continues to use the host interpreter. The native C build is experimental. See [test logs and remaining diagnostics](verification/ESA838.txt).

## Rollback

Stop the new instance before reverting. Retain the previous application and offline state backup together. Older releases can ignore Scheme trust overrides. Restrict ESA390_S48_USERS before starting an older launcher. Never run two instances against the same disks.

## Test summary

The full run recorded 260 tests and 10,929 assertions with one failure and
two errors in the 30-session and five-socket tests. Both passed on targeted
reruns with normal JVM compilation. The five-socket test passed again with
peer polling during login. A clean single full run of the final package is
unconfirmed. The five-window Robot test passed all 21 assertions. Controller
socket-close diagnostics are retained in the log.

The CMS object check produced 36 of 38 Scheme 48 objects, including
unix/fd-io.c. See [the header guide](guest/s48unix/README.md) for the two
remaining failures and the unresolved partial link.
