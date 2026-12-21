# ESA390 0.30 · EPROP and operator messages

## Registration and migration

Save the CP directory that has been turned off before the update. The identifier EPROP is reserved from this version. CP rejects an existing third-party identifier of the same name so that it does not inherit any administrator rights. In this case, data and assignments are first transferred to a new identifier in the old system. Old rules for SMSG to OPERATOR and VIA SMSG are removed when loading. There is no automatic conversion into MSG rights.

EPROP is a fully privileged CMS user. Give only a trusted administrator the password. The disks and sample programs have already been set up for a new laboratory setup. For an existing CP directory as MAIN, first execute the installation command. It adds missing examples, existing programs are preserved.

    MSG OPERATOR INSTALL CMS EPROP AB
    MSG OPERATOR PASSWORD EPROP

Enter the password only in a separate dialog. Sign in to EPROP in its own window and unlock for reception.

    LOGON EPROP
    SET SMSG ON
    QUERY SMSG
    FILELIST A

EPROP remains logged in for the service. In text mode with only one session, EPROP and another sender cannot be logged in at the same time. For multiple text sessions, the trusted local CP console with LOGIN and SWITCH is suitable. The graphical JAR manages the windows on the same CP.

## Release of a non-hazardous order

Set up the following shares as MAIN for an existing DEV account. For EPROP, **three separate tests** are planned. The first one opens the entrance. The second one is called the EXEC. The third allows the actually generated operation.

    MSG OPERATOR GRANT DEV SMSG EPROP
    MSG OPERATOR GRANT DEV EXEC EPROP ONLINE
    MSG OPERATOR GRANT DEV QUERY NAMES VIA EPROP
    QUERY RIGHTS DEV

As a DEV.

    SET SMSG ON
    SMSG EPROP ONLINE
    RECEIVE SMSG

The same is SMSG EPROP EXEC ONLINE. The result of the call contains the name and RC. When the reception is switched on, the output is additionally in the SMSG queue. The sender does not need a release for MSG OPERATOR and no direct QUERY-NAMES permission. Direct rights already granted will remain separate. For a strictly mediated role, check them with QUERY RIGHTS and explicitly withdraw them if necessary.

## Own REXX-EXEC

As an EPROP with XEDIT WHO EXEC A create a file on your own 191. The first example returns the operator identity.

```rexx
/* REXX */
address CP 'MSG OPERATOR QUERY USERID'
exit rc
```

Released as MAIN.

    GRANT DEV EXEC EPROP WHO
    GRANT DEV QUERY USERID VIA EPROP

After that, DEV can send SMSG EPROP WHO when the input is activated. The source file is read anew by EPROPs private 191/A each time it is requested. Neither the applicant’s P disk nor the applicant’s A disk provides the code. The EXEC is executed synchronously with its own variable environment. It can process arguments with PARSE ARG. It does not receive an interactive input channel and does not receive CMS file or panel services. The allowed host command is ADDRESS CP 'MSG OPERATOR ...'. The original user is re-checked for each job created. Return code 8 signals a rejected operator order. Only use trustworthy, short EXECs, as their execution is under the CP lock.

The second example OFFUSER EXEC A ends a registered test session. Unstored inputs can be lost. The two releases limit the order to TEST.

    GRANT DEV EXEC EPROP OFFUSER
    GRANT DEV FORCE USER TEST VIA EPROP

Call as DEV with SMSG EPROP OFFUSER TEST. Another goal fails as long as no other suitable rule is present. REVOKE DEV EXEC EPROP OFFUSER immediately withdraws the program. A star instead of the program name also captures future EXECs. VIA EPROP must be explicitly indicated for the approved operation. Password changes are excluded via the EXEC service.

## Messages and reception

| Entry | Effects |
|---|---|
| SET SMSG ON or Z SMSG ON or Z ON | Activate reception for the current session |
| SET SMSG OFF or Z SMSG OFF or Z OFF | Turn off new SMSG inputs, shipping remains possible |
| QUERY SMSG | true with active reception, otherwise false |
| RECEIVE SMSG | Pick up already saved SMSG and empty the queue |
| MSG OPERATOR QUERY USERS | Direct operator request with appropriate approval |
| SMSG SYSLOG LOG 50 | Place the log extract in the L-class reader |
| MSG ALL maintenance at 10 pm | Message to all currently registered sessions including sender |
| MSG OPERATOR MSG ALL Maintenance at 10 pm | Calling from OPERATOR |
| RECEIVE MSG | Retrieve operator responses, operator post and broadcasts |

Each new session starts with SMSG OFF. A PROFILE EXEC may then activate the reception. CP recognizes the unchanged old MAIN laboratory profile and replaces its automatic ON with OFF when executed. User files are retained. Also at OFF MSG and the virtual reader remain available. Operator rejects SMSG as a command path independently of the receiving switch. An SMSG request to EPROP requires its active reception.

A broadcast is pure text and does not shut down the system. The graphic session windows show new broadcasts immediately in addition to the normal MSG queue. Use RECEIVE MSG in text mode. For the limited release of a direct broadcast, GRANT DEV MSG ALL VIA DIRECT is sufficient. Full administrators already own them.

## Entry into the Sources

- [EPROP](src/esa390/eprop.clj) checks the program call and restricts the REXX environment.
- [CP](src/esa390/cp.clj) Checks the session, reads the source code and delivers messages.
- [Privileges](src/esa390/rights.clj) separates direct, mediated and MSG incoming orders.
- [ONLINE.EXEC](CMS/ONLINE.EXEC) and [OFFUSER.EXEC](CMS/OFFUSER.EXEC) are the included examples.
- [Tests](test/esa390/eprop_test.clj) also cover denied calls, profile requirements and migration.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
