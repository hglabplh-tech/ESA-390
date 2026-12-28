# ESA390 0.82.4 cumulative regression, 27 December 2026

The input was ESA824-HOST-PANEL-LSTPUT-Full.zip. The delivered JAR SHA-256
is `be60f6231d5d80a32049496d1bc4ceda27680dc386347b8de417d630007e3a22`.
See [the register guide and examples](SVC202.md) and
[installation](INSTALL-USELISTS.md). No guest disk layout change is required.

## Verification

The full release command discovers Clojure test namespaces under test and
CICS/test. The graphical run used OpenJDK 21, Linux and an authenticated
1920 by 1080 Xvfb display with Java Robot. This exercises Swing window focus
and keyboard routing. Native macOS and Windows desktops were not exercised.

| Run | Tests | Assertions | Failures | Errors |
|---|---:|---:|---:|---:|
| Full release with graphics | 236 | 10151 | 0 | 0 |
| Headless fallback, excludes Robot | 236 | 10130 | 0 | 0 |
| Desktop and terminal focus rerun | 12 | 274 | 0 | 0 |
| TLS integration | 28 | 260 | 0 | 0 |
| SVC 202 and EOF test namespace | 2 | 14 | 0 | 0 |

Reruns overlap. Do not add these counts. Six launcher checks passed.
An initial graphical run found one regression in cross-guest-c. The new
SVC code flattened an existing CRUN response. The fix preserves the
structured REXX result under [:response :output] for CRUN. An attempted
second desktop run encountered an occupied X display and switched to
headless mode. The full graphical verification used its own display.
The warning about a rejected saved login panel comes from the deliberate
invalid-panel test in terminal_focus_test.clj.

## What was exercised

* Assemble, load and run LSTCALL. Verify R4 and R15 after EXIT 7. Check
  an unknown command and the inline AL4(1) continuation in interpreter mode.
* Populate PUTLIST using token and extended parameter lists, select the
  first row and pass its number to LSTRX.
* Additional integration checks used the LSTGUEST variant and the RXCALL
  listing in the guide. PF8 and Enter selected row 16. A transient REXX
  handler received Next and returned LABSVC MAIN 1.
* [The shutdown probe](tools/shutdown-3270.clj) opened two Swing terminals
  on loopback ports 5001 and 5002. Both reached DISCONNECTED without a
  report-failure! call. The wire tests separately checked a partial header,
  truncated screen and incomplete graphics data. An EOF before any header
  byte is handled as a disconnect. The protocol cannot distinguish an
  unexpected clean peer close at that boundary from orderly shutdown.
* The full regression measures this emulator. It does not certify complete
  IBM compatibility. See the supported call types in [SVC202.md](SVC202.md).

## Repeat from the project root

Use a desktop JDK with a working display and Robot permissions.

```sh
sh build.sh --offline
HEADLESS=false sh tools/test-release.sh
sh tools/test-tls.sh
sh tools/test-desktop-runner.sh
java -Djava.awt.headless=false -cp target/ESA390-0.82.4.jar clojure.main tools/shutdown-3270.clj
python3 tools/check_docs.py
```

The cumulative patch includes the runnable JAR. The text diffs omit the
binary JAR. One diff compares against Regression plus FILELIST Verified v2
and the other compares against HOST-PANEL-LSTPUT. Choose one for review.
