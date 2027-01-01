# MAIN utilities for ESA/390 0.84.4 and 0.84.5

Use a fresh lab. These commands create real directory entries and disk images.
Choose unused IDs and serials. The EXECs are already available from the release JAR.
A disk copy with the same name takes precedence. Check for older versions before running.
For the sample put HELLOM JCL A, HELLOV JCL A and HIUSER C A on MAIN using your
normal CMS text transfer. Do not overwrite your own files. MVS has inline source.
VSE reads HIUSER C A at submission. In the 0.84.5 utilities ZIP use labs/844/admin. In the 0.84.4 utility ZIP these are at its root.

## Provision guests as MAIN

    EXEC ADMIN CMS DEV01 AB
    EXEC ADMIN MVS NEW2 NEWS02 8
    EXEC ADMIN VSE NEW3 NEWS03 8
    MSG OPERATOR INSTALL CICS NEW2
    MSG OPERATOR INSTALL CICS NEW3

ADMIN uses ADDRESS CP and MSG OPERATOR with existing MAIN delegation. It creates a
1M machine. CMS uses AB by default, or ABC for a private C. MAIN 193 is shared as P.
MVS and VSE need a new 1–6 character alphanumeric serial and optionally 1–1024 cylinders
(default 8). MAIN is the allowed job sender. No password is embedded. Complete the
initial password dialogue for CMS immediately. For MVS and VSE use the protected prompts via MSG OPERATOR PASSWORD NEW2 and MSG OPERATOR PASSWORD NEW3 from MAIN.
Log on to NEW2 and issue IPL 250. NEW3 uses IPL 150. Use separate terminals.
The script does not change an existing user. Creation and installation are separate.
If creation succeeded but installation failed, inspect the reported device and serial.
Resolve the conflict before using the reported MSG OPERATOR INSTALL command.
Do not delete the account or any existing volumes as a retry procedure.
RC 0 means success, 4 usage, 8 CP error and 12 caller other than MAIN.

## Build and register HELO from MAIN

    SUBMIT HELLOM JCL A TO NEW2
    RECEIVE MVS NEW2 jobid
    SUBMIT HELLOV JCL A TO NEW3
    RECEIVE VSE readerid

Substitute the returned IDs. Wait for completion and RC 0 before continuing.

    EXEC CICSREG NEW2 HELO HIUSER
    EXEC CICSREG NEW3 HELO HIUSER
    CICS START HELO TO NEW2
    CICS START HELO TO NEW3

Expect HELLO VM and RC 0. On either region console enter CICS, FULL, then HELO and Enter.
PF3 exits FULL. EXEC CICSREG guest txid module [newgroup] defaults the group to txid.
It uses the emulator extension CICS REGISTER guest txid module group, which requires
delegated MAIN as a permitted sender or an [explicit region permit](../../../ADMIN-GUIDE.md). Missing modules, existing groups and existing
transactions are rejected before catalog publication. CICSREG uses RC 4 for usage and 8 for registration errors.

Alternatively, on the region console use the following **instead of** CICSREG.

    CICS
    CEDA DEFINE PROGRAM(HIUSER) GROUP(HELO)
    CEDA DEFINE TRANSACTION(HELO) GROUP(HELO) PROGRAM(HIUSER)
    CEDA INSTALL GROUP(HELO)
    CEMT INQUIRE TRANSACTION(HELO)
    HELO

This is an educational CICSLIB workflow, not JCL for a production IBM installation.
