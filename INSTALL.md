# 0.20.0 — CP users and CMS disks
For a fresh lab use POWER ON, IPL 249, PASSWORD MAIN and LOGIN. The LOGIN button opens a 3270 dialog. LOGIN MAIN uses the password prompt. The panel supports CP037 passwords up to 54 columns. Use the named login for longer passwords. Never type secrets in the command line.

After login as MAIN enter

    MSG OPERATOR CREATE USER DEV 1M
    MSG OPERATOR INSTALL CMS DEV ABC
    MSG OPERATOR PASSWORD DEV
    LOGOFF
    LOGIN DEV

The password command invokes a separate prompt on the ES/9000 console. Use at least 12 characters. Password verifiers, CP installation data and disk images persist in the CP directory. Starting with 0.23 all logins require assigned passwords, including the low-level CP console. Keep the directory private and back it up while powered off.

Use AB for private 191/A and 192/B or ABC to add 193/C. MAIN always has C. Existing 0.18/0.19 labs can use MSG OPERATOR INSTALL CMS MAIN ABC then log off and back on. Installation reuses owned, formatted FBA disks and refuses conflicts. CMS installation links MAIN 193 to CMS users at 195/P read-only. XEDIT EXEC calls the built-in editor. Its profile and STAMP macro reside on the program disk. The shared disk is managed by MAIN. New mappings are picked up at login.

For VSE use VSE/README.md and MSG OPERATOR PASSWORD VSE. Never send a password as a message operand.

## 0.21.0 — FILE LIST and REXX host environments

Use FILE LIST A, FILE LIST B, FILE LIST C or FILE LIST P in CMS. FILELIST A remains the plain CMS listing used by existing scripts. The new FILELIST EXEC opens a transient XEDIT directory, runs FLINIT XEDIT, and dispatches each submitted row through FLACT XEDIT. In the 40-column prefix before the file name, enter one action per Enter.

    COPY * (NEWNAME NEWTYPE B)
    TYPE *
    X *
    ERASE *

COPY preserves stored EBCDIC and binary formats and refuses an existing target. ERASE removes the selected file. TYPE previews its first line. X opens the editor. Quit the editor to return to the list. Use PF5 to refresh, PF7/8 to page, PF3 to quit. The text equivalent is PFX 1 COPY * (NEWNAME NEWTYPE B). The number is the one-based list index.

ADDRESS CP sends commands to CP, ADDRESS CMS dispatches CMS commands, ADDRESS XEDIT operates on the active editor. ADDRESS COMMAND accepts a CP or CMS prefix and defaults to CMS command processing. While editing, ADDRESS COMMAND 'XEDIT TOP' explicitly routes to the editor. Use ADDRESS CMS 'XEDIT name type mode' to open a second file. RC is returned to the calling script. Re-run INSTALL CMS MAIN ABC to populate missing shared macros after upgrading.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
