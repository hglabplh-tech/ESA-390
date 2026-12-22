# ESA/390 0.58.0 maintenance fix (2026-12-22)

This is the supplied 0.58.0 source distribution with integrated fixes, not a reconstruction of the older API-only archive. The version and existing on-disk format are retained; the bundled executable JAR is rebuilt from the corrected sources.

- [3270 windows](WINDOWS.md): restore the active Swing terminal's focus on activation, opening, restoration and click. Each client owns its socket, keyboard queue, screen snapshot and guest token. Background clients keep polling independently. CP still requires distinct user IDs for concurrent VM logons.
- [XEDIT](XEDIT.md): Insert or Alt+O (Option+O on macOS) toggles the current buffer's character insert/overwrite mode; the header indicates INS/OVR. SET INSERT ON/OFF/TOGGLE and QUERY INSERT work from the editor command field. Both normal character strokes and CP terminal insert/text operations honor the mode; prefix editing stays independent.
- [CP command lines](COMMAND-LINES.md): normalize PASSWORD with one user ID, permit CP prefix, and adapt the three-argument password prompt driver to the two-argument grid panel callback. No inline credential operand is accepted. Existing target-user logout rules, privilege checks, credential hashing and password clearing remain in force.

The regression implementation is [terminal_focus_test.clj](test/esa390/terminal_focus_test.clj). It includes five live CP sessions connected through five controller ports and a desktop-only five-Swing-window Java Robot test. See [Build instructions](BUILD.md) and [WINDOWS.md](WINDOWS.md) for reproduction.

## Verification results

- Offline Java/Clojure AOT build: successful using OpenJDK 21 (the supplied build script used its Java 17 bytecode-target fallback).
- Final complete headless regression suite: **113 tests discovered, 8,230 assertions, 0 failures, 0 errors**. The desktop-only Robot test was explicitly skipped in headless mode.
- Focused controller/XEDIT/password suite: **38 assertions, 0 failures, 0 errors**, including five live authenticated CP sessions, retained session tokens and partial input, background output, password confirmation/cancel and delegated changes, and real controller XEDIT mode changes/save.
- The separate graphical desktop test was attempted with a virtual X display, but this machine's JDK is headless-only and lacks `libawt_xawt.so`. The real five-window OS focus/Robot test is included but **not verified here**. Execute it with a full graphical JDK on the target macOS/Linux desktop as described in [WINDOWS.md](WINDOWS.md).
- Executable JAR smoke test: POWER ON, IPL 249, STATUS and POWER OFF succeeded from a disposable clean state directory.
- Documentation audit: 155 source headers, 773 local links and 1,655 functions checked; 0 discrepancies.
