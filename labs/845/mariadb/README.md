# MariaDB from a CMS guest

The host JVM opens JDBC connections. The CMS program selects an alias using
ADDRESS DSNREXX. No guest TCP/IP configuration or password in the EXEC is needed.

## Create the host database once

Start an existing local MariaDB server. You need the mariadb client, openssl,
JDK 21, the complete ESA release, and a MariaDB administrator authorized to create
a database, table, index and account and grant table privileges. From the project root

    sh labs/845/mariadb/setup.sh -u root -p

Use your own MariaDB administration account or socket options if different.
The administrator password prompt belongs to the MariaDB client. The setup creates
a private $HOME/.esa390/guestlab directory, a random guest password, a new esaguest
database and a loopback-only cmslab account. The script refuses to reuse that directory.
It does not drop existing resources. If interrupted, inspect the server and directory
before retrying. The DDL is not transactional. Do not copy the password into the project.

The equivalent SQL is shown below for orientation. The script substitutes a random
password. Never use the placeholder literally.

    CREATE DATABASE esaguest;
    USE esaguest;
    CREATE TABLE labrow (id INTEGER PRIMARY KEY, amount INTEGER NOT NULL) ENGINE=InnoDB;
    CREATE INDEX labrow_amount ON labrow(amount);
    CREATE USER 'cmslab'@'127.0.0.1' IDENTIFIED BY '<random-password>';
    GRANT SELECT, INSERT, UPDATE, DELETE ON esaguest.labrow TO 'cmslab'@'127.0.0.1';

The script uses the project's host command to write a new file once

    sh mariadb.sh --define "$HOME/.esa390/guestlab/guest.properties" LAB \
      jdbc:mariadb://127.0.0.1:3306/esaguest cmslab ESA390_DB_LAB MAIN

For a nonstandard port, set ESA390_LAB_PORT and pass the same port to the client,
for example ESA390_LAB_PORT=33920 sh labs/845/mariadb/setup.sh -h127.0.0.1 -P33920 -u admin -p.
The endpoint and client must address the same server.

## Start the emulator

    sh labs/845/mariadb/launch.sh

Without an argument this creates a disposable VM state path. For a stopped, backed-up
installation explicitly supply its directory instead.

    sh labs/845/mariadb/launch.sh "/absolute/path/to/your/vm-state"

The launcher exports ESA390_SQL_CONFIG pointing to the properties file and ESA390_DB_LAB
from the private password file, then calls start.sh. It does not initialize users or
attach a production disk to a new lab. Use an initialized MAIN CMS installation.
Never start two emulators with the same writable disks. An already-running JVM cannot
inherit exported variables from a different shell. Restart it with the launcher.

## Test as MAIN

Put GUESTDB.EXEC in MAIN's configured host upload directory. In a CMS REXX EXEC use

    /* REXX */
    address HOST
    'UPLOAD GUESTDB EXEC A TEXT GUESTDB.EXEC'
    exit rc

Check for an older file first. Then at the CMS prompt

    EXEC GUESTDB

Expect BEFORE 42, AFTER 57, RESTORED 42 and RC 0. The EXEC commits a row, updates it,
rolls back, verifies the restored amount and deletes only its own test row. Reserve
id 845 for this example and run a single copy at a time. If interrupted after the
commit, inspect that row before retrying. The table should be empty at the end.

## Other users

The generated file contains LAB.users=MAIN. Add only the intended guest identities,
for example LAB.users=MAIN,HGLABPLH,MVSG/ADMIN. They share the same database privileges.
Use separate aliases and database accounts for isolation. The JDBC layer rereads the
file on CONNECT. Guest RACF permits do not grant database access. A guest absent from
the list should receive 42501. For 08001 check the config path, server and URL. For
28000 check the environment variable and server account. The built-in endpoint
requires verified TLS for non-loopback hosts. This example grants only local access.

## Independent scratch test from the project root

    export ESA390_SQL_CONFIG="$HOME/.esa390/guestlab/guest.properties"
    export ESA390_DB_LAB="$(cat "$HOME/.esa390/guestlab/password")"
    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/845/mariadb/check.clj
    unset ESA390_DB_LAB

This uses temporary VM accounts MAIN and OTHER against the configured lab database.
The allowed and denied cases are both asserted. For the other SQL labs use their
own table definitions, aliases and account lists.
