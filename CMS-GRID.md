# Swing 3270 terminal · Harald Glab-Plhak

Run sh start.sh or open the application JAR. Use POWER ON and IPL 249. For a fresh installation use PASSWORD MAIN at the trusted operator console. The operator window controls the local system. Type START SCREEN, START SCREEN 5 or SCREEN 5 to open independent sign-on windows. LOGIN MAIN opens one with the user ID already filled. Authenticate with Tab and Enter. ESC cancels a login. Close a CMS session using LOGOFF. Sessions are independent and an account may only be signed on once. Switching to a connected window restores its keyboard focus without changing its session, cursor or screen. Other windows continue polling for output; see [WINDOWS.md](WINDOWS.md).

Guest screens use Swing with a 24×80 3270 presentation space. The input field accepts keyboard commands, Up and Down recall commands, F7/F8 scroll output. Enter transmits modified fields and the command runs on the session worker. Panel input uses Enter, Tab, arrows, F1–F12, Shift+F1–F12, Alt+1–3 and Escape. The GUI is a local emulator, not a network TN3270 server. CP037 limits the character set. Guest sign-on supports up to 54 displayable password characters. Keep longer credentials on the trusted operator path or reset them there.

## Site sign-on

As MAIN use the following sequence. NEW creates a copy and opens XEDIT. Change static output, then press F12 to save and close. PREVIEW is local, so enter dummy values only.

    LOGINPANEL NEW SITE A1
    LOGINPANEL PREVIEW SITE A1
    MSG OPERATOR SET LOGIN SCREEN TO SITE PANEL A1

LOGINPANEL EDIT SITE A1 reopens the source. Publish again after editing. Only MAIN with its operator delegation can publish. CP persists a validated snapshot for future CP guest windows across restarts. Already opened windows are unchanged. MSG OPERATOR SET LOGIN SCREEN TO DEFAULT restores the packaged source. Keep a working MAIN session until a new panel has been checked. The second-stage TSO logon has its own identity and panel.

See [VMLOGIN.PANEL](CMS/panels/VMLOGIN.PANEL). Keep exactly two editable fields. USER is eight cells with CURSOR. PASS is HIDDEN with 12–54 cells, no preset, no case conversion. Key bindings are disallowed. Reserve an attribute cell on either side of every field. Screen coordinates begin at 1.

## CMS

    QUERY DISKS
    LIST FILES A1
    LIST FILE B1
    LISTFILES C1
    LISTFILE * EXEC P1
    LISTFILE D%M* DATA *
    FILELIST * * *
    FILE LIST *
    FILE LIST P1

A1, B1, C1 and P1 alias the corresponding mounted letters. The emulator has no separate file mode number storage. Before CD the unqualified lists cover all accessed disks. CD B1 changes the default disk for this session. PWD shows it. Use * for all disks. Interactive FILELIST and FILE LIST open the full-screen directory. Programmatic FILELIST and LISTFILE return plain data. See [FILELIST](FILELIST.md) for scrolling, commands and configurable PF keys. Use X *, TYPE *, COPY * (MYCOPY EXEC B) or ERASE * before a file. P is read-only for linked users. Files on it may be listed, opened and copied. Local REXX macros on A should be trusted.

    CD B1
    WRITE EXAMPLE TEXT B1 Hello World
    TYPE EXAMPLE TEXT
    STATE EXAMPLE TEXT
    COPYFILE EXAMPLE TEXT B1 = = C1
    RENAME EXAMPLE TEXT C1 NEWNAME = C1
    XEDIT NEWNAME TEXT C1
    ERASE EXAMPLE TEXT B1
    RELEASE C1
    ACCESS 193 C1

COPYFILE and RENAME refuse existing destinations. RENAME stays on the same disk. Always specify the disk on WRITE when the first word of the data resembles a mode. Use the trusted console for UPLOAD and DOWNLOAD or the restricted [REXX HOST environment](HOST.md).

## Full-screen XEDIT

Open XEDIT NOTES DATA A1. Type directly on the 19 visible rows. Empty rows become records when changed. Arrow keys move the cursor. Insert or Alt+O (Option+O on macOS) switches INS/OVR without altering the buffer; use SET INSERT ON/OFF/TOGGLE in the command field if needed. The XEDIT header shows the selected mode. Delete and Backspace shift text. Tab advances between fields, Shift+Tab from text selects the prefix. Home or F4 moves to the command field. F2 returns to text. F6 saves, F12 files and exits, F3 quits if clean. Page Up/Down act like F7/F8. Unsaved changes remain in the screen buffer until submitted. Use SAVE before leaving the window. LOAD fn ft fm opens another file on the ring. NEXTFILE switches buffers.

Overwrite the five equals signs with C for one line or CC at both ends of a block. F inserts after the marked destination and P before it. This emulator also accepts I as an after-target with a copy source. I alone inserts blank lines. DD at both ends deletes a block. Use RESET to cancel pending prefixes. Equivalent command-field examples follow.

    PFX 1 C 3 F
    PFX 2 CC 4 CC 7 P
    PFX 1 CC 2 CC 5 I
    PFX 3 DD 5 DD
    UNDO
    SAVE

For a custom REXX macro, save the following as HELLO XEDIT A and issue RELOAD, QUERY MACROS and MACRO HELLO in the command field.

    /* REXX */
    address XEDIT 'MSG Hello from the A disk'
    exit 0

The prefix commands are built in. An explicit MACRO C or MACRO CC invokes a user macro. Bare C or CC in the command field tries the macro first. C/old/new/ still invokes CHANGE.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## Keyboard input in 0.82.4

Use esa390.keyboard/key-code for AWT key presses and character-key for
typed text. A press cannot distinguish upper and lower case. Keep AID
codes separate from the byte used to represent a character on disk.

| Source | Input | Clojure result |
|---|---|---|
| AWT | 10 | :ENTER |
| AWT | 112 through 123 | :PF1 through :PF12 |
| AWT with Shift | F1 through F12 | :PF13 through :PF24 |
| Typed text | 0 through 9 | :0 through :9 |
| Typed text | A through Z or a through z | :A through :Z or :a through :z |
| ebcdic-key | Cp037 byte 193 | :A |

Pass the selected code page to ebcdic-key. Punctuation and national
characters can differ between pages. Typed punctuation remains a character.
The 3270 protocol still uses its existing AID names. See [FILELIST](FILELIST.md).

## Host clock on the terminal status line

After logon, the right end of the status line shows the VM host's local date
and time in reverse green. CMS, FILELIST, XEDIT and the ISPF menu and editor
use the same display. The date belongs to the terminal, outside the 24 by 80
guest cells. It does not change PF bindings, file timestamps, the cursor or
Read Modified data. The times in FILELIST columns marked UTC remain UTC.
Use the bundled 0.83.8 controller and display together. The server sends the
formatted time in the existing terminal metadata envelope. The login panel
uses OPT ACTDATE in its first row instead.

For a disposable MAIN session that captures all four examples in a fresh
working directory, run the following from the extracted project root. This
writes the four example PNGs in the project directory.

    java -Djava.awt.headless=true -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/status838.clj
