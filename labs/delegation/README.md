# Delegation and clock checks

From the project root with JDK 21, run these against the rebuilt root JAR. The first four tests create isolated VM state. They need no passwords from a real VM.

    for name in clock world reset cics
    do
      java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main "labs/delegation/$name.clj" || exit 1
    done

The world check accepts a new output file as an optional last operand to generate the zone index. The test clock never changes the operating system.

The MariaDB check is separate. Use only a disposable MariaDB instance, an isolated HOME and the test accounts from guestdb-direct/bootstrap.sh. It creates esawork, tables and indexes. Export the environment used by guestdb-direct/start.sh with ESA390_SQL_CONFIG pointing to the generated work.properties, then run

    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/delegation/maria.clj

Expected results include an initial denial, successful DBALL after PERMIT, and SQLSTATE 42501 on the next statement after removal of the HGLABPLH permit. The original guestdb-direct/check.clj checks the ungranted configuration.
