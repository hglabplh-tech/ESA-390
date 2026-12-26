# CMS 0.35.0

    EXECLOAD MYEXEC EXEC A (TRANSIENT
    EXECLIST
    EXEC MYEXEC
    EXECDROP MYEXEC

The session retains a snapshot of the EXEC source until reload, EXECDROP or logoff. Omit the mode to use the search order. EXECLOAD MYMAC XEDIT A also works for editor macros. An explicit load takes precedence over startup macros. Changes on disk take effect after reload or drop. The interpreter still parses the stored source on invocation.

    NOTE
    NOTE MAIN
    EXEC NOTE MAIN
    NOTE MAIN A short direct message
    RECEIVE NOTE

The supplied NOTE EXEC opens a 3270 panel. ENTER sends one note with up to four input lines joined by spaces. PF3 cancels without sending. Specify a single user ID or use the recipient field. The direct form with a message remains available. CP MSG bypasses editor and CICS command parsing and retains CP authorization checks.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
