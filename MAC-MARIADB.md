# MariaDB on macOS with an existing ESA/390 0.84.5 state

Use a complete 0.84.5 project with JDK 21. Run the following in Terminal from the
project root. The helper files are included in this distribution. Homebrew is required.
Check for an existing MySQL or MariaDB service first. Do not initialize a second server
over existing data or run two servers on the same port.

    brew services list
    lsof -nP -iTCP:3306 -sTCP:LISTEN

For a fresh local installation use the 11.8 series tested by this lab.

    brew install mariadb@11.8
    export PATH="$(brew --prefix mariadb@11.8)/bin:$PATH"
    brew services start mariadb@11.8
    mariadb --protocol=socket -e 'SELECT VERSION(), CURRENT_USER(), @@port;'

Wait for startup. If needed, repeat the PATH export in new shells. The setup expects
the local service on port 3306 and a user authorized to create databases, users and
grants. A local socket account normally uses your macOS login. If your installation
uses a MariaDB root password, use -u root -p on the client and setup commands.
Verify the server's bind address and keep this teaching database private to your Mac.

    sh labs/845/mariadb/setup-five.sh --protocol=socket

The script provisions esaguest.labrow and the local cmslab account using setup.sh,
or reuses the existing guestlab configuration. Do not run setup.sh separately.
The original guest.properties remains unchanged. The new five.properties selects
MAIN,HGLABPLH,ABBY,S48DEV,TOLL for alias LAB. These must be existing CMS identities.
They share SELECT, INSERT, UPDATE and DELETE on one table. This grants no CP or
RACF privileges. Keep ~/.esa390/guestlab private. If another SQL configuration is
already in use, merge the LAB entries manually into a separate private configuration
and use your established launcher to preserve other aliases. The provided launcher
selects only the five-user lab configuration.

## Start the VM

Stop your VM and back up cp.edn, the rest of the state directory and every external
volume. Check the directory before launching. Do not run two VMs on the same disks.

    state=$(osascript -e 'POSIX path of (choose folder with prompt "Select your VM state containing cp.edn")') && sh start-existing-db.sh "$state"

Alternatively set ESA390_STATE_DIR to the existing folder and run sh start-existing-db.sh.
The launcher uses an explicit argument, ESA390_STATE_DIR, ~/.esa390/state-dir.txt or
a macOS folder picker. It refuses to start without a nonempty cp.edn. An ordinary
VM startup can write state, including a missing configuration version. No disk
creation, formatting or user creation commands are issued by the launcher.

## Test

For each user transfer labs/845/mariadb/GUESTDB.EXEC as GUESTDB EXEC A or make it
available on the shared program disk. Enter EXEC GUESTDB. Expect BEFORE 42, AFTER 57,
RESTORED 42 and RC 0. Run sequentially. The lab reserves id 845 and commits then
removes its own test record. Use only a disposable lab table. Never run this against
a table containing business data.

To run all five IDs plus one negative test with isolated VM accounts and the same lab database

    export ESA390_SQL_CONFIG="$HOME/.esa390/guestlab/five.properties"
    export ESA390_DB_LAB="$(cat "$HOME/.esa390/guestlab/password")"
    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/845/mariadb/check-five.clj
    unset ESA390_DB_LAB ESA390_SQL_CONFIG

The negative case OTHER must return SQLSTATE 42501. A database connection error
indicates a different problem. Check that the MariaDB service is running and that
the JVM inherited the correct variables. Repeat the setup-five command to verify
connectivity without replacing an existing configuration.

References: [Homebrew formula](https://formulae.brew.sh/formula/mariadb@11.8),
[MariaDB installation](https://mariadb.com/docs/server/server-management/install-and-upgrade-mariadb/installing-mariadb/binary-packages/installing-mariadb-on-macos-using-homebrew).
