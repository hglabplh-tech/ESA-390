# ESA/390 0.65.0 — Interactive CMS FILELIST

## File dates in 0.82.4

Interactive FILELIST shows the last-change date and time by default for
every filter, including `FILELIST`, `FILELIST * * A` and `FILELIST * * *`.
The two protected columns following file mode give the record format
(RECFM) and logical record length (LRECL), for example V 120 or F 80.
Members without stored attributes use the CMS FILEATTR defaults F 80.

The standard screen reserves 28 positions for prefix commands. Use
`FILELIST * * * (ALLDATES` to include creation time. This compact view
leaves seven prefix positions. Use the standard view for longer commands.
DATE and LABEL explicitly select the standard view. LISTFILE and LISTFILES
text output is unchanged.

UTC timestamps prefixed with ~ are estimates. Dashes indicate missing dates.
Preview an optional backfill with `EXEC DATEMIG A CHECK` after installing
[DATEMIG.EXEC](CMS/DATEMIG.EXEC). See the [0.82.4 command guide](README-0.82.4.md).

[CMS grid](CMS-GRID.md) · [XEDIT](XEDIT.md) · [CP commands](CP.md) ·
[Release 0.64.0](RELEASE-0.64.0.md)

## Open FILELIST

Enter the command at your CMS terminal:

```text
FILELIST
FILELIST B1
FILELIST PAY* DATA A
FILELIST * * *
```

With no operands FILELIST uses the current disk selected by CD, or all
accessed disks if no disk has been selected. FILE LIST, FL and FLST are
interactive aliases. A1/B1/C1/P1 are equivalent to A/B/C/P. Wildcards are
star (any string) and percent (one character).

The existing non-interactive CMS/REXX command API retains the vector of
file IDs for compatibility. LISTFILE and LIST FILES are also plain lists.
Use FILE LIST or FLVIEW to explicitly open a screen from a REXX command. Existing user disk members are not overwritten on upgrade; the interactive built-in uses the new defaults regardless of older FILELIST EXEC/FLINIT XEDIT members. If you explicitly invoke a previous local FILELIST EXEC, update those local members from CMS/FILELIST.EXEC and CMS/FLINIT.XEDIT as needed.

The 24x80 3270 full-screen directory has 19 scrolling file rows, a protected
filename/type/mode display, a writable prefix per file, a status line, a
command line and the current PF key bar. The selected file is highlighted.
Cursor Up/Down moves the selection and scrolls at the viewport edge.
PageUp/PageDown move a page; they do not execute PF7/PF8. Home or PF4 moves
to the command line. Tab moves to the next writable field.

## Default PF keys

| Key | Action |
|---|---|
| PF1 | HELP |
| PF3 | QUIT (return to CMS or previous editor buffer) |
| PF4 | CMDLINE |
| PF5 | XEDIT the selected FN FT FM |
| PF6 | Request deletion of the selected FN FT FM |
| PF7 | BACKWARD one 19-line page |
| PF8 | FORWARD one 19-line page |

PF6 identifies the selected file and prompts for confirmation. Verify its
name, type and mode, then type YES on the FILELIST command line and press
Enter. To cancel, enter HELP or another navigation command. The code checks
the selection and directory again. Typed ERASE commands and row prefixes
retain their existing CMS semantics and do not use this prompt.

Existing FILELIST accounts with ERASE on PF7 are repaired in memory when
the directory opens. A legacy PF5 REFRESH becomes XEDIT in that profile,
and an absent PF6 receives the confirmation action. Existing custom
non-destructive bindings remain in effect. Use QUERY PF to check them.
These changes do not rewrite the saved disk or the XEDIT editor key map.
The corrected JAR is required for older profiles.

The FILELIST key assignments are independent of XEDIT. PF5 preserves the
directory, filter, selection, drafts and key assignments in the XEDIT ring.
FILE (save and exit), QUIT (if unchanged), or QQUIT (discard) returns to
the refreshed FILELIST. Other sessions retain their own selection and PF
assignments.

## Prefix commands

Type the command at the start of the row and press Enter. FILELIST inserts
the exact displayed filename, filetype and filemode as the first operands,
then appends the remaining text. For a selected row DEMO DATA B:

| Prefix | Executed command |
|---|---|
| TYPE | TYPE DEMO DATA B |
| XEDIT | XEDIT DEMO DATA B |
| COPYFILE NEW DATA A | COPYFILE DEMO DATA B NEW DATA A |
| RENAME NEW DATA B | RENAME DEMO DATA B NEW DATA B |
| ERASE | ERASE DEMO DATA B |

Legacy prefixes X *, TYPE *, ERASE * and COPY * (NEW DATA A) continue to
work. The prefix is not an unrestricted elevated command; it uses the usual
CMS/CP dispatcher. The invoked command must accept FN FT FM as its first
operands (CC and other commands with different argument syntax can be
entered explicitly on the command line). EXEC is specially supported for
a listed EXEC file: it reads the exact selected disk member, not the
first matching filename on another disk, and passes the remaining
prefix text as arguments.

For example, prefix EXEC HELLO on DEMO EXEC B runs that exact EXEC with
argument HELLO. When a command or program completes, the list is rescanned
and control returns to FILELIST. XEDIT stays active until its exit.
The status line reports RC and the first output line; OUTPUT on the
command line displays subsequent retained output, one screen-width line
at a time (bounded to 500 lines). The normal program's own 3270 panels and
input requests are handled by the terminal while it is active.

Prefix drafts are keyed by file ID and survive cursor scrolling. Enter
executes the command line if filled; otherwise the selected prefix (or
the sole entered prefix). If multiple prefixes are pending, select the
one to execute. RESET clears pending prefixes without executing them.
The command line can run an ordinary complete CMS or CP command, or
REFRESH, TOP, BOTTOM, UP, DOWN, FORWARD, BACKWARD, HELP, OUTPUT, RESET, SET,
QUERY PF and QUIT. PFX n command selects a numbered row explicitly.

## Allocate PF keys

Use the command line:

```text
SET 'PF7' BACKWARD
SET PF8 FORWARD
SET PF6 ERASE
SET PF5 XEDIT
SET PF 9 COPYFILE COPY DATA A
SET PF10 BACKWARD
SET PF9 OFF
QUERY PF
QUERY PF 7
OUTPUT
```

SET accepts F/PF 1 through 24, including quoted names. OFF or NONE removes
the binding. The bottom legend updates immediately. If many commands or
long arguments exceed 79 characters, the bar displays compact verb labels
and directs the user to QUERY PF; OUTPUT advances through the complete
bindings. Shift+F1..F12 selects PF13..PF24. Key assignments are saved immediately in the authenticated user's directory
profile and survive logoff, CP restart and nested editor return. FILELIST
and XEDIT have independent profiles. See [PF profiles](PF-PROFILES.md).
Local navigation/exit/configuration commands execute directly; other
PF commands use the selected FN FT FM, unless explicitly prefixed by CMS,
CP or COMMAND.

## CP user directory and sessions

The project retains its established distinction:

```text
CP QUERY USERS
CP LIST USERS
CP QUERY USER DEV
CP QUERY NAMES
CP QUERY ONLINE
CP QUERY LOGGEDON
CP QUERY LOGGED ON
CP LIST ONLINE
CP FORCE USER DEV
```

QUERY USERS and LIST USERS list all directory accounts, including offline
users. QUERY NAMES, QUERY ONLINE and QUERY LOGGEDON/LOGGED ON (or LIST ONLINE)
list logged-on users with a terminal address or [DSC](DISCONNECT.md). QUERY USER id reports console status. QUERY DIRECTORY id is the ESA390 extension for persistent definitions.
Q is the QUERY abbreviation. Bare commands use automatic CP routing
when CMS IMPCP is enabled; explicit CP always selects CP.

The aliases have the same authorization as QUERY USERS and QUERY NAMES;
GRANT uses those canonical privilege names. MAIN uses its existing operator
delegation; OPERATOR can issue FORCE USER directly. Ordinary users cannot
force another account without existing scoped FORCE USER authority. FORCE
invalidates only the victim's session, stops its guest and leaves directory
accounts and unrelated sessions untouched. Local/remote 3270 connections
return to logon after the forced session disappears. The victim's unsaved
editor data is discarded. FORCE user and FORCE USER user are equivalent.

## Regression tests

See [list_test.clj](test/esa390/list_test.clj) and [windows_test.clj](test/esa390/windows_test.clj).
The former covers page-edge scrolling, preserved prefix drafts, selection
and save/exit, PF7/PF8 paging, PF6 confirmation, rebinding, exact EXEC
selection and CP authorization. The grid test exercises the terminal event
handler including PageUp/PageDown (never ERASE), the nested editor, and
program input.

### Testing a recovered profile

See [Mac recovery](MAC-RECOVERY.md). The FILELIST Robot test runs in
a disposable session with 42 members and a legacy PF7 ERASE profile.
It compares member contents across paging and cancellation, opens the
selected member with PF5 and checks that YES removes only that member.
Never test deletion on a working volume.
