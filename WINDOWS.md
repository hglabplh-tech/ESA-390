# ESA390 0.27 · Operator and guest window

**0.82.4 correction** — [FILELIST keys and deletion confirmation](FILELIST.md) · [Local first login and password confirmation](INSTALL.md)

[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


With a graphical Java runtime starting from version 17, the JAR starts the operator console. POWER ON and IPL 249 start a joint CP. For the initial setup, use PASSWORD MAIN and PASSWORD OPERATOR. LOGON or LOGIN opens a new window with 3270 registration. LOGON MAIN and LOGIN OPERATOR provide the identifier in the login panel. START SCREEN 5 opens five login windows. See also [screen messageen](COMMANDS.md). It remains for an active session per identifier. The terminal mode --text still uses serial input.

Each window has its own serial Java executor. Only the processing of swing events and dialogs is shared by the Event Dispatch Thread. 3270 dialogs are part of the document of the respective guest window. The operator console does not have a guest token. CMS and VSE receive their own input line. LOGOFF returns to the login panel on the same connection. Closing the window releases the port. In the case of a running command, logging-off is processed after its end. Closing the Operator console ends the CP. POWER OFF and SYSTEM RESET remove all windows from their sessions. Save open editor changes beforehand.

The CP instance, volumes and CICS regions are shared. The respective guest machine holds private tokens, its own job and the transaction dialogue. The input into CICS under a foreign VSE identifier still requires their registration. The CP serializes critical directory and file accesses. Independent sessions therefore do not guarantee parallel physical writing operations.

## Switching between connected 3270 terminals (0.61.0 focus routing)

After POWER ON and IPL 249, issue START SCREEN 5. Sign on using five distinct provisioned user IDs; CP intentionally permits only one active VM session per user ID. Click a terminal (or switch to it using your operating system's window selector). Its grid takes focus automatically. Typing, cursor movement, Enter, PF and PA keys go only to that window's own port. Background windows stay connected and continue receiving and displaying host output. Switching back resumes the same cursor, input line or XEDIT draft; it does not send an AID, log off, reset, or reconnect. Closing a terminal, LOGOFF, operator FORCE and POWER OFF retain their existing lifecycle meanings. Minimized windows retain their dedicated connection.

The 0.58.0-corrected window and desktop sources were retained byte-for-byte through 0.60.0. In 0.61.0 the port-backed terminal registers a per-window keyboard dispatcher with the Swing focus manager. It does not depend on the terminal panel already being the focus owner. It accepts events only when both the event's source window and the focus manager's focused window identify that frame, never broadcasts keystrokes, and unregisters on disposal. Activation, open, restore and clicks also request grid focus. Ordinary characters are sent on KEY_TYPED, terminal control keys on KEY_PRESSED; OS shortcuts such as Command/Alt+Tab are not forwarded. A full input queue beeps instead of silently consuming an overflow.

The terminal header contains its assigned port. For a remote client, use `sh terminal.sh 127.0.0.1 3270` after NET3270 START 3270. Launch additional clients through the broker, not by sharing an already assigned session port.

### Regression tests

The [terminal regression tests](test/esa390/terminal_focus_test.clj) open five independent actual TCP connections through the broker, and five more using the local START SCREEN loopback transport, authenticate distinct CP users, alternate command input, verify unchanged tokens and screens, receive background output, test XEDIT and CP PASSWORD over the controller, and close only one session. The same file provides a separate Java Robot test of five real Swing windows. Run it on an unlocked desktop with a full graphical JDK and Robot permissions (not a headless-only JRE). On macOS, grant Accessibility permission to the terminal or Java process if required by the operating system.

From the extracted project directory, after building:

    java -cp 'ESA390-0.65.0.jar:test:src:CICS/src:CICS/test' clojure.main -e "(require 'esa390.terminal-focus-test)(let [r (clojure.test/run-tests 'esa390.terminal-focus-test)] (shutdown-agents) (System/exit (if (zero? (+ (:fail r) (:error r))) 0 1)))"

The headless routing matrix verifies all active/source/target combinations across five frame identities, even without panel-focus ownership, plus typed vs pressed and OS shortcuts. The standard headless suite skips only the Robot test; the actual socket and CP tests still execute.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
