# ESA/390 0.82.4 desktop regression follow-up

**Desktop verification is still open.** The combined package updates the test launcher and rebuilds the JAR for REXX SYMBOL. The VM state version, disks and original assertions remain unchanged.

| Verification | Tests | Assertions | Failures | Errors |
| --- | ---: | ---: | ---: | ---: |
| Corrected launcher with the reviewed release JAR, headless fallback | 220 | 9,837 | 0 | 0 |
| Rebuilt final JAR, REXX namespace | 11 | 120 | 0 | 0 |
| Rebuilt final JAR, focused session, keyboard, grid and SYMBOL checks | 14 | 469 | 0 | 0 |

The runs overlap. The full suite preceded the SYMBOL change. Both focused runs used the rebuilt binary. The desktop request returned 2 as designed because the five-window Robot exercise could not run. The two 30-session assertions and both five-port assertions passed headlessly. No changes were made to the 3270 connection code.

The combined patch applies directly to ESA390-0.82.4-Full-Reviewed.zip. Replace the root JAR along with the sources. If a local target JAR exists, rebuild it with sh build.sh --offline before running the test launcher because it selects target first. The example is [SYMBOL EXEC](CMS/SYMBOL.EXEC). See [desktop instructions](BUILD.md#desktop-regression-on-jdk-21).

## Investigation of the original 19 results

| Observation | Evidence from the original graphical run |
| --- | --- |
| 2 native library errors | keyboard and five-foreground-windows could not load libawt_xawt.so on Linux. A running X server alone cannot supply this JDK library. |
| 4 initialization errors | foreground-dispatch, cms-grid, filelist-grid and parallel-guests encountered an unusable Swing or AWT class. |
| 9 transport errors | Six direct EOFs, one wrapped EOF and two broken pipes affected console, cms-tso-roundtrip, loopback, sessions, five-port-sessions, stale-logon-screen and five-local-connections. |
| 4 failed assertions | sessions observed 1 distinct port and 0 live sessions instead of 30 each. Both five-port-sessions and five-local-connections observed 2 distinct ports instead of 5. |

The old trace recorded 41 uncaught Toolkit initialization errors on ESA3270
threads. The connection cycle calls edt! and SwingUtilities.isEventDispatchThread
before normal processing. A failed Toolkit initialization can therefore kill
workers, close sockets and release assigned ports early. This explains the
pattern. Only a working graphical rerun can rule out additional timing bugs.

## Changes and checks

- The launcher respects JAVA_HOME and probes AWT and Robot in a disposable JVM.
- On a failed probe, the main suite runs headless in a fresh process. A passing fallback still returns status 2. A failing suite returns its own error.
- A separate extraction test exposed an MVS Frames class-loader conflict. The launcher now isolates AOT classes from duplicate loose sources while retaining the five source-only modules.
- Six launcher checks passed with simulated process outcomes. They exercise both modes, failure propagation and rejection of an invalid mode.
- The real Linux probe detected the missing X11 backend. The fallback exercised the network, grid and session assertions. The five-window Robot exercise requires an interactive desktop.

## Original 0.82.4 regression report

**Desktop verification remains open.** The distributed JAR passed the default release suite and separate TLS and administration runs under Linux with OpenJDK 21. The desktop run failed. No source, test or JAR changes were made to obtain these results.

| Run | Tests | Assertions | Failures | Errors |
| --- | ---: | ---: | ---: | ---: |
| Release, headless | 220 | 9,837 | 0 | 0 |
| TLS, separate coverage with overlap | 28 | 260 | 0 | 0 |
| Offline administration and migration | 3 | 53 | 0 | 0 |
| Release, virtual X display | 220 | 9,410 | 4 | 15 |

The release script discovers test namespaces in test and CICS/test. The headless run explicitly skipped the five-foreground-windows Robot exercise. Test counts include that test. Runs overlap and must not be added.

## Desktop investigation

The graphical attempt used a virtual X display. Java could not load `libawt_xawt.so`. Two native library errors and four AWT or Swing initialization errors occurred. The other nine errors involved EOF or broken connections, including one wrapped EOF. The four failed assertions occurred in sessions, five-port-sessions and five-local-connections. Their cause remains unconfirmed. Verify those cases again even if the native library issue is resolved.

The optional external Hercules comparison was unavailable because `dasdinit` was absent. The results cover the packaged JAR, not an independent clean build or a boot of a user's production state.

## Reproduce from the extracted esa390 directory

Use a clean extraction without a target JAR. Run the final command on an interactive desktop with a full graphical JDK and Java Robot permission. On macOS, grant the launching terminal accessibility permission if required. Leave the foreground windows undisturbed.

~~~sh
sh tools/test-release.sh
sh tools/test-tls.sh
java -cp 'admin:ESA390-0.82.4.jar' clojure.main -m esa390.admin.tests
python3 tools/check_docs.py
HEADLESS=false sh tools/test-release.sh
~~~

Before accepting desktop support, require zero failures and errors with five-foreground-windows actually executed. See the [operator guide](README-0.82.4.md) for manual IPL and date checks on a backed-up installation.

## Reference coverage

The reference was checked against 123 CMS handlers and 25 aliases, 33 MVS verbs, and 56 TSO handlers and 19 aliases. This is a name coverage check. It does not execute every operand combination or enumerate site-defined EXECs. The CP, editor and language sections were assembled from source handlers and project guides.
