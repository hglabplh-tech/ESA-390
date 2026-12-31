# ESA390 0.83.8 maintenance update

## Install

Stop the emulator normally. Keep a backup of your installation and CMS members.
Unpack at the project root. Do not unpack into the VM state directory.
Use Java 21 and run **sh build.sh --build** to refresh target, since start.sh prefers a local build.
Keep the existing working S48_HOME and S48_IMAGE settings. Start via start.sh with your usual --state-dir.
No disk conversion or new grants are required. The patch contains no state files.

From MAIN, check where the members already live. For a shared C disk linked as P,
after backing up any local changes, replace the three supplied members as follows.
Adjust /path/ESA-390 and the file mode for your installation. A local A copy takes precedence over P.
Do not replace a personal PERSONS DATA file. The example is only for the test harness.

    UPLOAD SCHEME48 EXEC C UTF8 REPLACE "/path/ESA-390/scheme48/deck/SCHEME48.EXEC"
    UPLOAD CMSGUI EXEC C UTF8 REPLACE "/path/ESA-390/CMS/CMSGUI.EXEC"
    UPLOAD CMSGUI PANEL C UTF8 REPLACE "/path/ESA-390/CMS/CMSGUI.PANEL"

## Scheme 48

Use CP QUERY HOST SCHEME48 HGLABPLH as MAIN to verify access.
HGLABPLH can check CP QUERY GRANTS directly. Scheme trust is a separate account flag.
Start SCHEME48 on the CMS command line. Try (+ 20 22) and expect 42.
If an earlier form has an open list or string, continue it or enter ;abort on a line by itself.
This clears the pending text and preserves definitions. Use ;quit to leave.
The Python bridge uses a simple list and string scanner, not a full Scheme reader.
Batch execution still uses the Scheme reader. The upstream Scheme distribution is unchanged.

## Queries

CMS Q DISK [* | mode | R/W] lists accessed minidisks with label, device, file mode,
access and allocated blocks. BLOCKS is the configured length. CMS does not report IBM geometry,
file counts or free-space statistics here. CP Q DISK is a project extension listing every
defined disk. QUERY ACCESSED remains unchanged.
CMSGUI PF5, PF12 and plain Q DISK combine both views. PF11 rechecks the device and mode before ACCESS.

CP QUERY RIGHTS [userid], Q GRANT and Q GRANTS give a user summary, Scheme trust and rules.
A caller can inspect its own rules. Other accounts require the existing CP authorization.
For example MAIN can enter CP Q GRANTS HGLABPLH. CMSGUI routes these requests to CP.
GRANT and REVOKE return the resulting permission report or the HOST SCHEME48 status.
These permission commands are emulator extensions. Successful queries set REXX RC to 0.
An unavailable mode such as Z returns 8 if Z is not accessed. Preserve RC before the next command.

    /* REXX */
    address CMS 'QUERY DISK' with output stem d.
    diskrc = rc
    do i = 1 to d.0
      say d.i
    end
    say 'RC='diskrc
    address CP 'QUERY GRANTS' with output stem g.
    grc = rc
    do i = 1 to g.0
      say g.i
    end
    exit grc

## Focused tests

From the project directory with a working Scheme 48 installation set S48_HOME to the directory
containing scheme48vm and scheme48.image. Run the following in a POSIX shell.
The tests create disposable state and do not use your VM state.

    export ESA390_S48_ROOT="$PWD" ESA390_S48_USERS=MAIN
    java -Djava.awt.headless=true -cp 'ESA390-0.83.8.jar:test:.' clojure.main checks838/qscheme.clj
    java -Djava.awt.headless=true -cp 'ESA390-0.83.8.jar:test:.' clojure.main checks838/qgui.clj
