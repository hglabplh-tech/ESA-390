# MariaDB on ESA/390 0.83.8

This maintenance package is based on ESA838-REXX-Full. It bundles Connector/J 3.5.7, its source archive, Maven metadata and the LGPL license in runtime/jdbc. The server runs separately. The emulator does not start, install or modify a server on startup. No conversion of VM disks or cp.edn is required.

## Installation on macOS or Linux

Use the full ZIP in a fresh directory, or back up local changes and apply the patch at the project root. With Java 21, rebuild if there is an older target JAR. Keep runtime/jdbc alongside the other runtime libraries.

    sh build.sh --build
    sh mariadb.sh --help

The host JDBC client runs independently of the VM. It supports a password prompt, an interactive session, semicolon-delimited scripts and -e SQL. For administrative use start without a catalog. The trailing slash denotes the server.

    sh mariadb.sh --url jdbc:mariadb://127.0.0.1:3306/ -u dbadmin -p

For a fresh tutorial database type the following in that console. Choose an unused database name. Use InnoDB for transactional tables.

    CREATE DATABASE esalab;
    USE esalab;
    CREATE TABLE demo(id INT PRIMARY KEY, amount INT NOT NULL) ENGINE=InnoDB;
    INSERT INTO demo VALUES(1,42);
    SELECT * FROM demo;
    quit

For local paths, even localhost uses TCP. Use an account authorized for the client host. Keep DB administration separate. Have the administrator provision an application account such as esa_app restricted to the required tables, e.g. SELECT and UPDATE on esalab.demo for these examples. Do not give the application account administrative, FILE or schema privileges. Host SQL runs with all privileges of its MariaDB account. Use explicit START TRANSACTION, COMMIT or ROLLBACK when needed. The client starts with normal JDBC autocommit. Server DDL may commit independently. Stored-program DELIMITER commands, interactive history, backslash client commands other than backslash-q and advanced SQL modes are outside this client.

    sh mariadb.sh -h 127.0.0.1 -P 3306 -u esa_app -p esalab
    sh mariadb.sh --url jdbc:mariadb://db.example.org:3306/esalab -u esa_app -p -e 'SELECT DATABASE(), VERSION()'

For redirected input supply ESA390_SQL_PASSWORD just to the host client through a secret manager or an environment variable in a private shell. Avoid passwords on the command line. In macOS zsh, a temporary shell variable can be read without echo.

    read -rs 'secret?Database password: '
    ESA390_SQL_PASSWORD="$secret" sh mariadb.sh -h 127.0.0.1 -u esa_app esalab < report.sql
    unset secret

The remote endpoint accepts one DNS name or IPv4 address, an optional TCP port and a database name. All endpoints except 127.0.0.1 and localhost use sslMode=verify-full. Configure the JVM trust store for the server certificate and use its matching DNS name. JDBC credentials, query options, multi-host failover URLs and IPv6 literals are excluded from the URL grammar. Remote TLS has not been exercised against a separate machine. Loopback was tested over TCP.

## Define a guest connection

Create the host-owned alias outside guest file-transfer directories. This action only creates a new file, so an existing configuration is preserved. The last argument is the approved guest list. Replace it with MAIN alone if preferred.

    mkdir -p "$HOME/.esa390"
    export ESA390_SQL_CONFIG="$HOME/.esa390/sql.properties"
    sh mariadb.sh --define "$ESA390_SQL_CONFIG" LAB jdbc:mariadb://127.0.0.1:3306/esalab esa_app ESA390_DB_LAB MAIN,HGLABPLH
    read -rs 'ESA390_DB_LAB?Application password: '
    export ESA390_DB_LAB
    sh start.sh --state-dir "/absolute/path/to/your/existing/state"

For a remote host the same alias has the following definition. Add distinct blocks to the file by hand to support multiple aliases. Only the name of the credential variable is stored. Each new CONNECT reads the file again. Restart the emulator to change inherited environment variables. Already opened sessions retain their credentials until disconnected. Only trusted administrators should be able to edit this file. Keep secrets out of guest disks, repository files, EXECs, JCL, screenshots and shell history.

    LAB.url=jdbc:mariadb://db.example.org:3306/esalab
    LAB.user=esa_app
    LAB.passwordEnv=ESA390_DB_LAB
    LAB.users=MAIN,HGLABPLH,MVS/ADMIN

All users of an alias share its database privileges. Use separate aliases with separate DB accounts for different privilege levels. CMS uses its authenticated user ID. Submitted DOS/VSE jobs use the submitter. MVS station jobs use the configured authorized sender. TSO uses guest/profile. Installed CICS console programs use the signed-in transaction account. The application cannot pass arbitrary URLs or passwords via EXEC SQL. The alias allow-list is independent of HOST transfer and Scheme trust. The SQL service is in the host JVM and uses its own JDBC connection policy.

## Host API

Java code can call esa390.sql.Connections.Endpoint.parse(url).connect(user,password) inside try-with-resources. The Clojure adapter uses java.sql directly.

    (require '[esa390.jdbc :as db])
    (with-open [c (db/connect "jdbc:mariadb://127.0.0.1:3306/esalab"
                              "esa_app" (System/getenv "ESA390_DB_LAB"))]
      (db/statement! c "SELECT amount FROM demo WHERE id=?" [1]))

The Clojure function returns a vector of row maps for a query or a count map for an update. Use it for bounded queries. For larger sets, stream rows with JDBC.

## CMS

Transfer the supplied UTF8 source files to unused CMS names. For example, from MAIN with the project at its usual location on the Mac:

    UPLOAD SQLDEMO EXEC A UTF8 "/Volumes/INTENSO/all-projects/ESA-390/CMS/SQLDEMO.EXEC"
    SQLDEMO

The examples use the LAB alias and read demo.id 1. Upload each of the other members in the same manner.

| File in CMS | Compile | Execute |
|---|---|---|
| SQLDEMO.EXEC | Interpreted | SQLDEMO |
| SQLC.C | CC SQLC A | CRUN SQLC A |
| SQLPLI.PLI | PLI SQLPLI A (BOTH | RUN SQLPLI |
| SQLCOB.COBOL | COBOL SQLCOB A | RUN SQLCOB |
| SQLF77.FORTRAN | FORTVS SQLF77 A | RUN SQLF77 |

A freshly initialized example returns AMOUNT 42. The MVS folder contains the corresponding jobs with an M suffix. The VSE folder contains jobs with a V suffix. VSE compilation requires the referenced CMS source members on the submitter's accessed disks.

## SQL subset

REXX supports ADDRESS DSNREXX, ADDRESS SQL and ADDRESS DB2 with an optional EXECSQL prefix. See CMS/SQLDEMO.EXEC for a complete dynamic example. The SQL statement text is MariaDB SQL. The interface borrows the DSNREXX style. It does not install Db2 or emulate a complete SQLCA.

    /* REXX */
    address dsnrexx
    'CONNECT LAB'
    if sqlcode <> 0 then exit 8
    key = 1
    'EXECSQL SELECT amount INTO :amount FROM demo WHERE id=:key'
    if sqlcode = 0 then say amount
    else say sqlcode sqlstate sqlerrmc
    'DISCONNECT'

SQLCODE 0 means success. A fetch or singleton select without data gives 100 and SQLSTATE 02000. Negative SQLCODE indicates an error. Driver error numbers are negated, local errors use -1. REXX RC is 0, 4 or 8. SQLERRD.3 provides the affected row count. The compiled examples declare SQLCODE via EXEC SQL INCLUDE SQLCA or an explicit integer. COBOL uses END-EXEC, C90 and PL/I use a semicolon, FORTRAN uses fixed-form logical cards. The C90 SQL path uses the emulator runtime.

Supported guest operations include CONNECT [TO] alias, DISCONNECT, SELECT ... INTO, INSERT, UPDATE, DELETE, PREPARE name FROM :text, EXECUTE name [INTO :v] [USING :x], EXECUTE IMMEDIATE :text, DECLARE name CURSOR FOR statement, OPEN name [USING :x], FETCH name INTO :v, CLOSE name, COMMIT and ROLLBACK. Bind input values with colon-prefixed variables and dynamic placeholders with ?. The implementation uses prepared statements, simple scalar values and driver conversions. Use unique names for output variables. C examples support signed int and directly declared fixed char arrays. Use COALESCE for nullable results. No indicator arrays, LOB streaming, stored procedures, full SQL precompiler grammar or Db2 packages. SQL text with comments, backslashes or multiple statements is restricted. Limits include 64 prepared statements, 64 cursor declarations, 10000 fetched rows and 65536 characters per statement. Use only separately permissioned database accounts. SQL filtering is not a privilege boundary.

## Transactions

A connection belongs to a host command, job step or CICS task. Guest autocommit is off. Ordinary programs must COMMIT changes. DISCONNECT, command exit and exceptions roll back outstanding changes and release the connection. In CICS use EXEC CICS SYNCPOINT or SYNCPOINT ROLLBACK. The transaction translator also accepts COMMIT and ROLLBACK aliases. Direct SQL COMMIT or ROLLBACK inside CICS is rejected with SQLSTATE 25000. Successful task return commits pending SQL, abend rolls back changes since the last successful syncpoint. A failed SQL operation marks the CICS unit for rollback. Use a rollback syncpoint before continuing.

CICS examples are SQLTX.C, TXCOB.COBOL, TXF77.FORTRAN and TXPLI.PLI. They change the example row. Each commits +1, then rolls back +10. Job programs are CICS, CICSCBL, CICSF77 and CICSPLI respectively. The new PL/I CICS entry supports transaction boundaries, RETURN and ABEND. SQL and the existing assembler-backed resource manager have separate commit points. There is no XA, two-phase commit or crash recovery across both stores. A database failure after a local commit can leave the stores inconsistent. Avoid mixing persistent resource types when atomic recovery is essential.

## Verification

Run sh sql/regression.sh after building. For the live integration harness use a disposable MariaDB instance on 127.0.0.1 port 33919 with no esalab database. Its dedicated testapp account needs CREATE on esalab and access to the demo table. Supply ESA390_DB_LAB and run sh sql/integration.sh. This test creates and retains the lab database, refuses an existing database and exercises write transactions. The test scripts use scratch VM disks. The test fixtures grant only MAIN guest access. See sql/integration.log and sql/regression.log.

References

- https://mariadb.com/docs/connectors/mariadb-connector-j/about-mariadb-connector-j
- https://www.ibm.com/docs/en/db2-for-zos/13.0.0?topic=rpe-example-how-indicator-variable-is-used-in-rexx-program
- https://repo.maven.apache.org/maven2/org/mariadb/jdbc/mariadb-java-client/3.5.7/
