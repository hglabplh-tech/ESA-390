# MariaDB administration from authorized CMS accounts on ESA/390 0.84.5

The optional SQL administration build adds ADDRESS MARIADB to CMS REXX. The ordinary
DSNREXX, SQL and DB2 paths retain their four-statement policy. No asynchronous queue,
host approval or apply.sh step is involved in the direct interface. The server executes
each submitted SQL statement under the MariaDB privileges of the chosen admin account.

## Install

Choose the full project or overlay the patch at the root of a fresh ESA845-Full or
ESA845-Mac-Full copy. The patch also includes the previous Mac package changes for
the original baseline. Keep a backup of local edits, VM state and external volumes.
The scripts-only ZIP requires the updated runtime. The version number stays 0.84.5.
Build with JDK 21 from the project root if you have any existing target JAR.
A local target JAR takes priority over the packaged root JAR.

    sh build.sh --build

Use a stopped, disposable teaching VM first. No command here installs a VM,
formats a minidisk or performs a disk migration. Select the existing state explicitly
on macOS and check the returned location before proceeding.

    STATE=$(osascript -e 'POSIX path of (choose folder with prompt "Choose the VM state containing cp.edn")')
    test -s "$STATE/cp.edn" && printf '%s\n' "$STATE"

Run only one of the following launchers at a time. Stop the VM before changing modes.

## A. Administer an existing server from the guest

For a running MariaDB server and a TCP-capable administrative account, use the actual
account name instead of my_dba. A socket-only macOS login does not authenticate over JDBC.

    bash guestdb-direct/admin-session.sh "$STATE" jdbc:mariadb://127.0.0.1:3306/ my_dba

Enter the MariaDB password at the hidden host prompt. The launcher passes it to
this JVM in its environment. Do not put credentials in the URL or guest command.
The launcher inherits any existing ESA390_SQL_CONFIG but does not create LAB or WORK.
Use a verified server certificate for remote hosts. Do not put another host's URL
into this command unless you intend to administer that server.

Log on as MAIN and enter MARIA. Each input is one JDBC statement. Semicolons at
the end of single statements are optional. A trailing + continues on the next line.
Blank input or ;QUIT exits. For long results use LIMIT and OFFSET.

    SELECT CURRENT_USER(), VERSION()
    SHOW GRANTS
    SHOW DATABASES
    USE esawork
    SHOW TABLES
    SHOW CREATE TABLE customer
    SHOW INDEX FROM workitem
    SELECT customer_id, name, city +
    FROM customer ORDER BY customer_id LIMIT 20
    ;QUIT

Only USE esawork and the following examples require the sample schema. A user with
sufficient authority can issue arbitrary server SQL, including CREATE DATABASE,
ALTER TABLE, CREATE VIEW, CREATE INDEX, CREATE USER, GRANT, REVOKE, SHOW PROCESSLIST,
SET and DROP. Commands act on live resources. The following exercise assumes a fresh
unused lab name and creates an account that cannot sign in. Use only a scratch server.

    CREATE DATABASE class845
    CREATE USER 'student845'@'localhost' ACCOUNT LOCK
    GRANT SELECT ON class845.* TO 'student845'@'localhost'
    SHOW GRANTS FOR 'student845'@'localhost'
    REVOKE SELECT ON class845.* FROM 'student845'@'localhost'

Only after verifying ownership of the disposable objects, clean up with

    DROP USER 'student845'@'localhost'
    DROP DATABASE class845

A one-shot request also works with EXEC MARIA SHOW DATABASES. Prefer interactive
input if case or spacing matters. Do not enter secrets on a visible 3270 command
line, in EXECs, in command history or in logs. The JDBC session belongs to one EXEC.
USE, temporary objects and transactions persist between statements in that EXEC.

## B. Provision only the esawork teaching schema

With a running local MariaDB and the Homebrew client on PATH, run once on the Mac.
The bootstrap refuses pre-existing esawork, esa_ddl, esa_work or its config directory.
If the operation fails halfway, inspect the server and files before retrying. DDL
may already have committed. No earlier lab database is dropped or replaced.

    export PATH="$(brew --prefix mariadb@11.8)/bin:$PATH"
    sh guestdb-direct/bootstrap.sh --protocol=socket
    sh guestdb-direct/start.sh "$STATE"

Use the client options for your local DBA if different. The default port is 3306.
The normal lab launcher uses the project-provided WORK alias and optionally combines
it with the previous five.properties. It refuses to overwrite an existing WORK alias.
Host credentials live under ~/.esa390/esawork-direct. The dedicated esa_ddl account
has ALL PRIVILEGES with GRANT OPTION on esawork.* only. It cannot manage all server
accounts. Use mode A for server administration. The shared esa_work account has
SELECT, INSERT, UPDATE and DELETE on esawork.* for MAIN, HGLABPLH, ABBY, S48DEV and TOLL.
All five share that database account. No CMS accounts are created by these scripts.

At the MAIN CMS prompt

    EXEC DBALL
    EXEC DBTEST
    MARIA

Inside MARIA

    USE esawork
    SHOW TABLES
    SHOW INDEX FROM customer
    SHOW INDEX FROM workitem
    ;QUIT

DBALL creates the database, customer and workitem tables, their keys and the
ix_customer_city and ix_work_status indexes. The three separate steps are EXEC DBNEW,
EXEC DBTABLE and EXEC DBINDEX. Each uses IF NOT EXISTS. Repeating them does not alter
existing definitions or reconcile differences. Verify the actual schema before use.
The host equivalents are sh guestdb-direct/create-all.sh --protocol=socket and
sh guestdb-direct/verify.sh --protocol=socket. Both require the client and a suitable account.

## C. Programmatic access

The six EXECs are embedded fallbacks and also supplied as text. CMS disk copies can
shadow them. Check for older versions before you use them. A REXX example follows.

    /* REXX */
    address MARIADB
    'CONNECT'
    if rc <> 0 then exit rc
    'SHOW DATABASES'
    if rc <> 0 then exit rc
    do i = 1 to cmdresult.0
      say cmdresult.i
    end
    'DISCONNECT'
    exit rc

CMDRESULT.1 is normally a column heading. Use the stem before issuing another command.
The default display also echoes rows. SQL exceptions set RC 8 and provide SQLSTATE and
SQLCODE. Authorization failures before JDBC use the command RC and message. A successful
DISCONNECT is not proof that earlier interactive statements succeeded. Check each result.
Autocommit is the JDBC default. Use START TRANSACTION, COMMIT or ROLLBACK for DML.
DDL can cause implicit commits. This session is outside CICS synchronization.

## Security and practical limits

Administration is off by default. Launching with admin credentials enables it for
delegated MAIN and explicitly [authorized users](../ADMIN-GUIDE.md) during the lifetime of that JVM. Their scripts can use
this power, including scripts loaded from disks. Only use trusted code and disks.
Do not start a shared, untrusted teaching system with unrestricted DBA credentials.
The optional FACILITY resource ESA.MARIADB.ADMIN requires ALTER when protected.
To end this access, shut down the VM and restart without the admin environment.
The project RACF implementation is not an isolation boundary for untrusted workloads.

The interface accepts one statement per call, up to 65,536 characters, subject to
terminal and REXX limits. Output is bounded to 1,000 data rows per result and approximately
256 KiB of values. JDBC requests use a 120-second query timeout. Host shell commands,
client meta-commands like SOURCE and DELIMITER, local file import, physical backup,
server installation, configuration files and restarting a stopped server remain
host operations. There is no password masking for SQL literals typed into CMS.

## Repeat the CMS checks

Only in a disposable esawork lab with the temporary credentials exported in your
private test shell as in start.sh, run the following from the project root.
The check uses disposable CMS accounts and the configured database. It creates
missing example objects and uses a temporary table for its rollback test.

    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main guestdb-direct/check.clj
