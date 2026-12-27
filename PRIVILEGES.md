# CP privileges · ESA390 0.31.0

See [ADDRESS HOST](HOST.md) for the separate, restricted CMS REXX interface added in 0.82.0.

## Smallest complete example

MAIN via the operator service or a full operator can change rights even if the recipient is currently logged in. For the example, DEV and TEST must already exist. In a fresh installation they can be created under MAIN.

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV AB
    MSG OPERATOR PASSWORD DEV
    MSG OPERATOR CREATE USER TEST 1M
    MSG OPERATOR INSTALL CMS TEST AB
    MSG OPERATOR PASSWORD TEST

Enter the password exclusively in the separate query. Then enter the following rules as MAIN.

    MSG OPERATOR GRANT DEV MSG OPERATOR
    MSG OPERATOR GRANT DEV QUERY USERS VIA MSG
    MSG OPERATOR GRANT DEV FORCE USER TEST VIA MSG
    QUERY RIGHTS DEV

Sign up DEV in its own window. QUERY RIGHTS shows the assigned rules. Sign up TEST for the log-out test only and save unstored data beforehand.

    QUERY RIGHTS
    CP MSG OPERATOR QUERY USERS
    RECEIVE MSG
    MSG OPERATOR FORCE USER TEST

The last command separates the session TEST. A request via MSG provides a direct answer and adds it to the MSG input list. RC 0 confirms the operator task, RC 8 reports a rejection or an execution error. A normal MSG to a logged-in operator remains a text message without the corresponding command release.

## Withdrawal and testing

    REVOKE DEV FORCE USER TEST VIA MSG
    QUERY RIGHTS DEV
    REVOKE DEV MSG OPERATOR

REVOKE removes exactly the specified rule. Other appropriate rules remain effective. The withdrawal of the message path leaves the individual command rules in the directory. The withdrawal takes effect at the next authorization, even without a new LOGON. Already running orders are not reversed.

For full management, including transfer of rights, these two alternatives are available.

    GRANT DEV ALL
    REVOKE DEV ALL

GRANT ALL sets the operator role. REVOKE ALL sets the role of USER and deletes all individual rules. The older SET PRIVILEGE DEV USER only changes the role and receives individual rules. MAIN, OPERATOR and EPROP are the reserved administrators. SYSLOG remains a service account without logging in. MAIN delegates rule changes to OPERATOR. For separate responsibilities, prefer targeted releases.

## What releases are possible?

| Example | Significance |
|---|---|
| GRANT DEV MSG OPERATOR | Allow direct commands via MSG to OPERATOR |
| GRANT DEV SMSG EPROP | Approval of programme contracts to EPROP |
| GRANT DEV EXEC EPROP ONLINE | Allow the designated REXX program |
| GRANT DEV QUERY NAMES VIA EPROP | Allow query by a released EPROP program |
| GRANT DEV MSG ALL VIA DIRECT | Allow direct broadcasting |
| GRANT DEV QUERY USERS VIA DIRECT | Query user directory directly via CP |
| GRANT DEV QUERY USER TEST | Console status of TEST |
| GRANT DEV QUERY DIRECTORY TEST | Inspect only the TEST definition (ESA390 extension) |
| GRANT DEV QUERY DIRECTORY * | Inspect the entire directory (ESA390 extension) |
| GRANT DEV QUERY NAMES | List registered identifiers |
| GRANT DEV QUERY TIME | Request system time |
| GRANT DEV QUERY USERID VIA MSG | Requesting the identity of the executing operator |
| GRANT DEV CREATE USER TEST | Create a TEST account |
| GRANT DEV CHANGE USER TEST | Change memory definition of TEST |
| GRANT DEV PASSWORD TEST VIA MSG | Reset password via MSG OPERATOR PASSWORD TEST in the start console |
| GRANT DEV FORCE USER TEST | Deregister TEST |
| GRANT DEV DROP USER TEST | Delete TEST after logging off |
| GRANT DEV INSTALL CMS TEST | Installing CMS |
| GRANT DEV INSTALL VSE BATCH | Setting up VSE under BATCH |
| GRANT DEV INSTALL CICS BATCH | Setting up CICS under BATCH |
| GRANT DEV ASSIGN DISK TEST | Tested assignment of a minidisk to TEST |
| GRANT DEV LINK DISK TEST DEV2 | Set up read link from TEST to DEV2 |
| GRANT DEV DETACH DISK DEV2 | Resolve linkage at DEV2 |
| GRANT DEV DROP DISK TEST | Remove own disk assignment of TEST |
| GRANT DEV SYSLOG ALL | Request system-wide SYSLOG extracts |
| GRANT DEV CICS STATUS | Query status of the local sample region |

VIA DIRECT allows direct CP call, VIA MSG the message to OPERATOR. Rules without VIA apply directly and via a separately released MSG OPERATOR. VIA EPROP applies only to the mediated execution and must be explicitly granted. The channel rights, EXEC EPROP, SYSLOG ALL and CICS STATUS do not have a VIA addition. The [EPROP-Leitfaden](EPROP.md) explains the conversion and the three release stages.

An omitted target means all appropriate identifiers, as well as a star. Therefore, for limited responsibilities, give the exact name. With LINK DISK, both identifiers are relevant. The check includes the affected users, not individual addresses or file names. Rules are name-bound and apply even when an identifier is later reused. Before deleting an account, check the associated shares. Administrative changes to already privileged target accounts, their disks or passwords are reserved for full administrators. FORCE and read queries follow the assigned target area.

## Maintenance

[Policy](src/esa390/rights.clj) Breaks down the rules and checks destination and channel. [CP](src/esa390/cp.clj) evaluates it before the call and saves changes together with the directory in cp.edn. The award and examination are carried out under the CP ban. REXX ADDRESS CP and the CMS-SVC bridge use the same command interface. The local API cp/admin! and the separate developer console require a trusted host. No guest program may receive this host API directly.

For verification see [Rechtetests](test/esa390/rights_test.clj), [Fenstertests](test/esa390/windows_test.clj) and [I/O-Tests](test/esa390/host_io_test.clj).

## MAIN policy in 0.53.0

MAIN has the USER role. Its configured delegation requires a protected OPERATOR account with the operator role. The direct list covers directory queries, rights inspection, broadcasts, operator messages, EPROP requests, SYSLOG ALL and CICS STATUS. Ordinary session commands and disk checks still apply.

The internal operator service handles user creation, storage changes, account deletion, FORCE, system installation, disk assignment and links, disk removal, GRANT, REVOKE, SET PRIVILEGE and login screen updates. Password changes use the same MSG authorization with separate secret input. QUERY RIGHTS reports the current lists. A failed operation is never retried with more privileges. Other accounts require their own grants and receive no automatic delegation.

MAIN can effectively administer the machine, including granting full rights to another eligible account. Protect its credentials accordingly. The existing privileged CPU instruction policy remains separate.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
