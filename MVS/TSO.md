# MVS / TSO guest access · 0.46.0

## Automatic MVS IPL in 0.82.4

If SYSPROF already issued `ADDRESS CP 'AUTOLOG MVSG TSO'` successfully,
skip manual IPL. TSO is available with or without the optional TSO keyword.
Use an existing TSO profile or complete the one-time setup below.
See the [0.82.4 command guide](../README-0.82.4.md).

[ISPF, storage, devices and REXX](SESSION.md)

This release adds an emulator-specific subset of RACF-style user administration and a TSO-like line interface. See [ISPF and TSO](SESSION.md). This is a local educational emulator. Its CP and filesystem administrators control the entire installation.

## Bootstrap

Follow [MVS installation](README.md) to create the CP guest MVSG. Keep its window open. On the guest console, after LOGIN MVSG, issue the following commands.

    IPL 250
    MVSINIT SYSADM

The second command is allowed only on the owning CP guest console when its MVS profile directory is empty. Choose a fresh password when prompted. There is no default password. This first account has SPECIAL. For recovery create a second SPECIAL account and protect the CP home directory. Do not put passwords on the command line.

## Graphical logon

Start with sh start.sh. After the guest IPL, type TSO MVSG on the operator console, or just TSO in the MVSG window. Each command opens a new window with a 3270 logon panel. Enter the MVS user ID, press Tab, type the password in the non-display field and press Enter. Escape cancels. Use LOGOFF to close that TSO session. Multiple users may log on to one running guest. CP LOGOFF, FORCE, shutdown or another IPL invalidates the dependent TSO sessions. Close stale windows or use LOGOFF.

## Terminal

Use sh start.sh --text in a real terminal. After the guest IPL type TSO MVSG SYSADM and respond to the password prompt. READY indicates the TSO command environment. LOGOFF returns to the previous console. The terminal is intended for a trusted local operator. Do not share an unlocked operator terminal.

## User administration

| Command | Effect |
|---|---|
| ADDUSER DEV | Create a normal account. A separate dialog requests the password. |
| ADDUSER BACKUP SPECIAL | Create another administrator. |
| LISTUSER | Inspect the current profile. |
| LISTUSER DEV | Inspect a specific profile. |
| LISTUSER * | List all profiles as administrator. |
| ALTUSER DEV REVOKE | Block access and invalidate active sessions. |
| ALTUSER DEV RESUME | Permit new logons. Previous tokens remain invalid. |
| ALTUSER DEV SPECIAL | Grant guest administration only. |
| ALTUSER DEV NOSPECIAL | Remove guest administration. |
| ALTUSER DEV PASSWORD | Reset a user's password through a separate prompt. |
| DELUSER DEV | Delete the profile and invalidate sessions. |
| PASSWORD | Change the current password and log on again. |

Administrative changes require SPECIAL and invalidate sessions of the changed user. The last active SPECIAL account cannot be deleted, revoked or demoted. SPECIAL grants no CP privileges. Profiles are scoped to one guest and persisted in cp.edn under :mvs-accounts. Passwords are stored as salted PBKDF2 verification values. User IDs contain 1–8 letters, digits or @ $ # and cannot begin with a digit. Local passwords are case sensitive and contain 12–54 printable ASCII characters excluding spaces. These are emulator conventions.

## TSO command line

Use HELP, TIME, PROFILE and LOGOFF. SUBMIT MULTI, SUBMIT DEMO and SUBMIT IEFBR14 run the supplied jobs. STATUS lists visible jobs, OUTPUT 1 retrieves a report and CANCEL 1 requests cancellation. Replace 1 with the returned ID. Normal users can access their own jobs. SPECIAL can inspect and cancel all jobs in the guest. Job ownership is tied to a profile identity so a newly created account cannot inherit an old account's reports by reusing the name. Custom source submission remains on the authorized CMS path.

The implementation does not include RACF groups, resource classes, dataset access profiles, real IBM security databases, TN3270 network service or full IBM ISPF compatibility.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
