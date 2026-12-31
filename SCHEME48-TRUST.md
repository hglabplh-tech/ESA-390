# CP HOST SCHEME48

These commands are ESA390 extensions. They control the host interpreter used
by ADDRESS S48LOCAL, including the shared SCHEME48 EXEC and other EXECs.

**Only trust users who may execute code as the host operating-system account.**
A Scheme interpreter can access host files. PRIVATE transfer aliases do not
restrict Scheme expressions. Use a dedicated low-privilege host account.
Granting Scheme trust does not grant UPLOAD, DOWNLOAD, DIR or EXISTS.

## MAIN while CP is running

Replace DEV01 with an existing user ID. Issue the first line to grant access
and the second to verify it. Use the third only when withdrawing access.

    CP MSG OPERATOR GRANT DEV01 HOST SCHEME48
    CP MSG OPERATOR QUERY HOST SCHEME48 DEV01
    CP MSG OPERATOR REVOKE DEV01 HOST SCHEME48

The query returns HOST SCHEME48 DEV01 TRUSTED or HOST SCHEME48 DEV01 DENIED.
MAIN needs its configured OPERATOR delegation. An ordinary account cannot
grant itself access. Private QUERY HOST permission does not permit this query.

## OPERATOR

    CP GRANT DEV01 HOST SCHEME48
    CP QUERY HOST SCHEME48 DEV01
    CP REVOKE DEV01 HOST SCHEME48

## Offline administration

Stop the VM first. Run from the project directory against your actual state.

    STATE="$HOME/vm-state"
    sh cli.sh --batch - <<END
    HOST "$STATE" GRANT DEV01 HOST SCHEME48
    HOST "$STATE" QUERY HOST SCHEME48 DEV01
    END

Use REVOKE instead of GRANT to remove access. Offline output reflects the
environment of the CLI when an account has no explicit decision. Source
scheme48/auto-env.sh first to use the launcher's defaults.

## Effective privilege

CP stores an explicit true or false in the user's :scheme48-trusted entry
in cp.edn. An absent entry uses ESA390_S48_USERS. The supplied launchers
default to MAIN and HGLABPLH. Direct Java startup without that variable
defaults to MAIN. An explicit grant or denial overrides the launcher list.
Deleting the account removes that decision. Check the launcher list before
reusing a deleted ID. SYSLOG and EPROP cannot be targets of this command.

CP checks OPEN, FILE and EVAL. Revocation takes effect on the next request.
An evaluation already in progress can finish. CLOSE remains available.
Do not hand-edit a running VM's cp.edn. No disk conversion is required.

## Try it as DEV01

Trust and access to the EXEC are separate. Check TYPE SCHEME48 EXEC P if
MAIN C is already linked read-only as P. Follow [shared disk installation](SCHEME48-AUTO.md)
if needed. Never format an existing shared disk.

    SCHEME48
    (+ 40 2)
    ;quit

Expect 42. For a CMS text member use SCHEME48 HELLO48 S48 P. A file run
exits on completion. If access is denied the EXEC returns RC 8. If the
interpreter or image is missing, verify S48_HOME on the machine running CP.

## Reproduce the live test

From the full distribution with the host Scheme 48 build available, run

    . ./scheme48/auto-env.sh
    export S48_HOME="$PWD/s48ref"
    java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/trust838.clj

Run sh verification/trust838.sh for the offline batch check. The live test creates a disposable VM and exercises a new account. It never uses
your state directory.
