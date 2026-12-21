# ESA390 0.27 · Operator and guest window

[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


With a graphical Java runtime starting from version 17, the JAR starts the operator console. POWER ON and IPL 249 start a joint CP. For the initial setup, use PASSWORD MAIN and PASSWORD OPERATOR. LOGON or LOGIN opens a new window with 3270 registration. LOGON MAIN and LOGIN OPERATOR provide the identifier in the login panel. START SCREEN 5 opens five login windows. See also [screen messageen](COMMANDS.md). It remains for an active session per identifier. The terminal mode --text still uses serial input.

Each window has its own serial Java executor. Only the processing of swing events and dialogs is shared by the Event Dispatch Thread. 3270 dialogs are part of the document of the respective guest window. The operator console does not have a guest token. CMS and VSE receive their own input line. LOGOFF returns to the login panel on the same connection. Closing the window releases the port. In the case of a running command, logging-off is processed after its end. Closing the Operator console ends the CP. POWER OFF and SYSTEM RESET remove all windows from their sessions. Save open editor changes beforehand.

The CP instance, volumes and CICS regions are shared. The respective guest machine holds private tokens, its own job and the transaction dialogue. The input into CICS under a foreign VSE identifier still requires their registration. The CP serializes critical directory and file accesses. Independent sessions therefore do not guarantee parallel physical writing operations.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
