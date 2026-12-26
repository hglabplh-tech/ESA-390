# ESA/390 0.70.0 — Panel compiler across guests

Cumulative release, derived from the supplied 0.66.1 archive through 0.67.0, 0.68.0 and 0.69.0.

* CMS keeps its existing PANELC/PANELD source-to-stream compiler.
* VSE adds persistent PANEL and STREAM members, PANELSRC/PANELGET/PANELLIST and PANELC/PANELD.
* Linked CICS adds PANELC and CEDA DEFINE/ALTER MAPSET(... ) PANEL(...) so source can compile directly into an authorized mapset. Native VSE CICS may read its own local PANEL/STREAM library.
* TSO adds PANELC and PANELD on the private MVS volume. ISPF DISPLAY and TSO C panel calls resolve source first, then compiled STREAM.
* Tests cover actual compilation, mapset registration, decompilation, invalid source, user volume isolation and compiled-only display.
* See [PANELS.md](PANELS.md), [PANEL-COMPILE.md](PANEL-COMPILE.md), [CICS-C.md](CICS-C.md) and [ISPF.md](ISPF.md).

This compiles ESA390 PANEL syntax, not native IBM ISPF )BODY source or BMS macro decks. The output uses the existing ESA3270 STREAM representation and preserves the 3270 attributes and field names supported by that compiler.

Build with `sh build.sh --offline`. A rebuilt JAR and SHA256SUMS are included.

## Reproducible checks

Run `sh tools/test-release.sh` against the release JAR. Set `HEADLESS=false` on a graphical desktop with Java Robot access to run the real Swing foreground-window scenario as well. The other five-session socket and simulated foreground-routing scenarios run headless. Documentation audit: `python3 tools/check_docs.py`.

The old desktop regression expected OVR on entry and toggled once to insert. The 0.66.1 archive already defaults to INS, so those two old expectations fail on the original JAR too. The regression now checks INS, toggles to OVR, toggles back to INS and verifies the inserted record; runtime behavior is unchanged.

The source archive SHA-256 is `947611b02e3401a7b0e066b5d977e3b0b58f6ca3b6505d73628d710a3086ec90` (ESA390-CMS-661.zip). Its original ZIP CRC is valid, but its SHA256SUMS describes an older release. The released checksum file is generated from the actual new archive contents, not copied from the old list.

The original 0.66.1 hidden-field implementation renders asterisks; the test expecting blank display now expects the mask instead. The real five-socket regression waits for the PF4 command field to become unlocked and ready before sending a command, as the terminal intentionally ignores input during a host operation.

## Verification results

* FORTRAN suite in 0.67.0: 47 assertions, zero failures/errors.
* CMS command suite in 0.68.0: 127 assertions, zero failures/errors.
* Actual TCP loopback in 0.69.0: 11 assertions, zero failures/errors.
* CICS and ISPF panel compilation in 0.70.0: 85 assertions, zero failures/errors.
* Initial cumulative suite: 151 tests, 8,887 assertions, three obsolete expectations (two desktop INS expectations and one hidden-field mask expectation), zero runtime errors. Corrected expectations and socket test readiness were rerun against the rebuilt JAR plus source/test tree: 14 tests, 298 assertions, zero failures/errors.
* The documentation audit reported 0 discrepancies. The real graphical five-Swing-window test is conditional on a display server and was skipped in this headless run. The two five-session controller socket scenarios were exercised.

No modification of the original archive or user session data was necessary.
