# Full-screen ISPF for TSO and CMS (0.65.0)

[CMS](CMS.md) · [MVS session](MVS/SESSION.md) · [FILELIST](FILELIST.md) ·
[Compile panels in TSO](PANEL-COMPILE.md#mvs-tso--ispf)

[Release](RELEASE-0.65.0.md)

Sign onto a 3270 terminal as a CMS user or a TSO user of an IPLed MVS
guest. Enter ISPF. TSO also accepts PDF. A native 24x80 panel opens on
that terminal; the menu remains active until you leave it and does not
log off or switch the underlying session. The implementation uses
standard-style ISPF workflows and option numbers with original ESA390
panels, not a complete IBM ISPF product or panel-language replica.

| Primary option | TSO | CMS |
|---|---|---|
| 0 | User profile | CMS session profile |
| 1 name | Browse data set | Browse FN FT FM |
| 2 name | Edit/create data set | Edit/create FN FT FM |
| 3 | Allocate/free/copy/rename/delete commands | Copy/rename/erase/disk commands |
| 3.4 [filter] | Data set list | CMS file list (e.g. 3.4 PAY* DATA A) |
| 6 [command] | TSO command workspace | CMS command workspace |
| S | Job status | Reader spool |
| V | VSAM catalog in private TSO DASD | Not available in CMS (use DOS/VSE or TSO) |
| X / PF3 | Exit or previous panel | Exit or previous panel |

PF7/PF8 scroll 18 rows. Tab from the command field to the writable
prefix next to a protected file/data-set name. Type B (browse), E
(edit), I (information) or D (delete with explicit YES confirmation).
Select one row action per Enter. PF3 returns from a child to the same
directory view; after edit/delete the list is refreshed. Utilities
accept ordinary guest commands, including explicit copy, rename,
allocation and deletion with normal guest authorization.

The editor uses the shared full-screen XEDIT-derived record engine.
PF6 saves, PF12 files and exits, PF3 checks for changes, ESC discards,
Home returns to the command field, Insert or Alt+O toggles input mode.
The editing callbacks compare the source records again before saving;
no volume lock is held while a user is typing. CMS file attributes and
user disk protections are preserved. The ISPF editor has its own
standard key behavior; see [PF profiles](PF-PROFILES.md) for ordinary
CMS XEDIT/FILELIST profiles.

## CMS example

```text
ISPF
3.4 * DATA A
2 TEST DATA A
6 LISTFILE
```

## TSO example

```text
ISPF
3.4
2 TEST.DATA
3
ALLOC FI(OUT) DA(TEST.OUT) NEW RECFM(V) LRECL(80)
6 TIME
```

## REXX panel member

CMS: save a PANEL member HELLO PANEL A, for example:

```text
TEXT 2 4 ESA390 input
FIELD ANSWER 4 5 20 CURSOR
```

Then run an EXEC with:

```rexx
/* REXX */
address ISPEXEC 'DISPLAY PANEL(HELLO)'
say aid answer rc
exit rc
```

In TSO save HELLO.PANEL instead. Both routes assign the input variable
by field name and the AID variable, RC 0 for Enter, RC 8 otherwise.
The dynamic panel builder ADDRESS PANEL and its return stems remain
unchanged. See [CMS ISPF example](CMS/ISPFDEMO.EXEC) and
[TSO example](MVS/samples/HELLO.EXEC).

The full-screen menu and directory actions use actual 3270 AID replies;
[release65_test.clj](test/esa390/release65_test.clj) and
[ispf_test.clj](test/esa390/ispf_test.clj) drive them programmatically.
The menu does not require the desktop operator to open an additional window.
