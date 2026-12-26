# Local 3270 logon recovery

Run java -jar ESA390-0.80.4.jar --state-dir "$HOME/vm-state" in Terminal on macOS.
In the graphical operator console enter POWER ON, IPL 249 and START SCREEN.
Wait for CP READY before START SCREEN. Use START SCREEN 5 for five windows.
NET3270 START is for separate network clients and is unnecessary for local screens.

The controller validates a saved login definition each time a session starts.
If validation fails, it reports the failure on standard error and uses the
bundled VMLOGIN.PANEL for that session. The stored definition is preserved.
Authentication is unchanged. See [panel configuration](PANELS.md) before
replacing or resetting a custom login definition.

If a window disconnects, retain the lines beginning with 3270: from Terminal.
Close the first VM before a comparison run with a fresh state directory.
On macOS use java -jar ESA390-0.80.4.jar --state-dir "$(mktemp -d)" and
repeat the same operator sequence. Keep the original state directory intact.
See [build instructions](BUILD.md) and [tests](test/esa390/terminal_focus_test.clj).
