# ESA/390 0.82.4 regression report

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
