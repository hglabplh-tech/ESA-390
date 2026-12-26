# XEDIT for ESA/390 0.66.1

[CP code pages and UTF-8 file storage](CODEPAGE.md)
Read [PANEL and STREAM](PANEL-STREAM.md) for the panel compiler, decoder and examples.
[Swing terminal, sign-on, commands and full-screen editing](CMS-GRID.md)

[Full-screen FILELIST and CP user commands](FILELIST.md)

See [Launcher and REXX panels](REXX-3270.md) for java -jar startup and A-disk macros.

A CMS record editor for the local CPFS minidisk and 3278-2 display. It uses Clojure and the existing REXX interpreter. This independent implementation follows classic XEDIT conventions. It has no certified VM/ESA 1992 compatibility.

![A pending CC block on the emulator](XEDIT.png)

## First session

From the extracted esa390 folder with JDK 17+ and Clojure CLI, create a **new** directory with the lab script. For an existing installation, skip creation and pass its directory to start.sh. Existing disks are never populated automatically.

~~~sh
sh build-java.sh
clojure -M examples/cms_lab.clj cms-lab
sh start.sh cms-lab
~~~

Enter these commands in the local ES/9000 console. PASSWORD is only for the initial setup.

~~~text
POWER ON
IPL 249
PASSWORD MAIN
LOGIN MAIN
XEDIT DEMO DATA A
~~~

The Swing guest switches to XEDIT in place. See CMS-GRID.md. Use PFX in text mode.

XEDIT fn ft fm or X fn ft fm opens a file or creates a new buffer. File type defaults to DATA and mode to A. Mode is an accessed single letter. Use ACCESS 191 A if necessary. Names and types are limited to eight CMS characters. Avoid editing binary TEXT and MODULE files. XEDIT fn ft fm (NOPROF skips PROFILE XEDIT. Only open trusted profiles and macros as they can run CMS commands with your session privileges.

### IBM-style invocation

Use `XEDIT NOTES DATA A (WIDTH 120` followed by `SET RECFM V` and `SET LRECL 120`. WIDTH sets the editing limit independently of the stored record attributes. QUERY WIDTH reports it. An explicit width smaller than an existing record is rejected to avoid truncation. An oversized draft cannot be saved. This emulator supports F and V, keeps unpadded CMS text and defaults new files to F 80. Packed files and IBM file-type-specific defaults are outside this implementation.

### Create a CMS file with record attributes

Starting in ESA390 0.65.2, use either spelling below for a new variable-format file with a maximum record length of 120. Choose one command.

```text
XEDIT NOTES DATA A (RECFM=V120
XEDIT NOTES DATA A (RECFM V LRECL 120)
```

For fixed-format records use `XEDIT REPORT DATA A (RECFM=F132`. Both X and XEDIT accept case-insensitive options. The closing parenthesis is optional. Separate options with spaces. Use RECFM F or RECFM V and LRECL 1–65535 in either order. An equals sign can replace the separator between a keyword and its value. Omitted values default to F and 80. Do not repeat a setting. PROFILE XEDIT runs after initialization and may change these settings. Add NOPROF to bypass the profile.

The header shows the selected format and length. SAVE or FILE persists both attributes on the CMS disk. An oversized line blocks saving. The editor keeps text records without padding the displayed text. To change an existing file, open it without creation options and use the following editor commands.

```text
SET RECFM V
SET LRECL 120
QUERY RECFM
QUERY LRECL
SAVE
```

The creation options are ESA390 extensions. IBM documents [XEDIT WIDTH](https://www.ibm.com/docs/en/zvm/7.3.0?topic=commands-xedit) for editing width and separate [SET RECFM and SET LRECL subcommands](https://www.ibm.com/docs/en/zvm/7.4.0?topic=reference-summary-by-function-xedit-subcommands-macros) for record attributes.

## Example

In DEMO DATA A type CC in the leftmost editable field of Alpha and Gamma. Type A beside Omega. Press Enter. The first three lines are appended. You can submit the two CC marks first, scroll, and specify the destination later. On the text console the equivalent sequence is

~~~text
PFX 1 CC 3 CC
PFX 5 A
:1
MACRO STAMP
SAVE
QUIT
TYPE DEMO DATA A
~~~

STAMP changes the first record to "1: Alpha". TYPE runs in CMS after QUIT. An alternative for a new file is

~~~text
XEDIT NOTES DATA A
I first line
I second line
FILE
~~~

## Keyboard and prefixes

Rows 3 through 21 provide editable records. See CMS-GRID.md for current keyboard controls.

| Prefix | Action |
|---|---|
| C, C3, CC…CC | Copy one, three or an inclusive range |
| M, M3, MM…MM | Move one, three or an inclusive range |
| A or F, B or P | Destination after or before |
| D, D3, DD…DD | Delete one, three or an inclusive range |
| I, I3 | Insert blank records below |
| R, R3, RR…RR | Repeat a line or block |
| U, L, UU…UU, LL…LL | Uppercase or lowercase |
| >3, <3 | Shift the line right or left three cells |

CCCC at each endpoint is an alias for CC at each endpoint. DDDD and MMMM work the same way. A single block marker waits for its partner. Resolve one block operation at a time. RESET clears pending marks. Invalid combinations keep the fields available for correction. PFX 2 DDDD 4 DDDD deletes records 2 through 4. Prefix counts and block endpoints are different operations.

PF2 Edit, PF3 Quit, PF4 Command, PF6 Save, PF7 and PF8 scroll, PF12 File.

### Keyboard modes and PF footer

The mode strip immediately above the command line shows the active settings. The last row shows your actual PF assignments. Use QUERY PF for the complete list.

| Keyboard | Mac alternative | Initial display | Action |
|---|---|---|---|
| Insert or Alt+O | Option+O | INS | Switch between insert and overwrite |
| Caps Lock or Alt+U | Option+U | OFF | Switch between mixed and uppercase data entry |
| Alt+P | Option+P | ===== | Switch between a marker and five-digit line numbers |

Caps Lock toggles SET CASE UPPER and SET CASE MIXED for the current editor buffer while preserving the search setting. QUERY CAPS returns ON or OFF. QUERY CASE also shows RESPECT or IGNORE. A toggle leaves the cursor, existing text, unsaved input and pending prefixes in place. It applies to subsequent text typed in the record area. The shortcut leaves the operating system lock state alone. If the desktop intercepts Caps Lock, use Alt+U. OFF preserves the characters delivered by the keyboard.

For a new XEDIT buffer, QUERY INSERT reports ON unless a profile changes it. Use SET INSERT ON to restore insert mode. ISPF keeps its own initial overwrite setting. The prefix commands F (after), P (before), I (insert) and LOAD remain available.

### Prefix display

Press **Alt+P** (Mac **Option+P**) to switch between `=====` and five-digit record numbers such as `00001`. The shortcut changes SET NUMBER for this buffer. Pending commands and typed prefixes stay visible. Line 100000 uses `#####` in the five-cell area. SET PREFIX OFF hides both styles.

Numbered mode labels blank input rows as well as existing records. In a short CMS file, Page Down (PF8) and Page Up (PF7) let you browse 00001 through 00100 without extending the file. Entering data on a later row creates the intervening records. Longer files continue past 00100. Prefixes are recalculated after insertions, deletions, paging and commands.

### Insert and overwrite mode

XEDIT starts each new buffer in **INS** (insert). Press **Insert** to toggle between OVR and **INS** (insert). On a Mac or any keyboard without Insert, use **Option+O / Alt+O** instead. The mode is shown in the XEDIT header immediately; toggling does not change the document, consume a data cell or submit the screen. In OVR, each typed character replaces the character at the cursor. In INS, the text to the right shifts without truncating the underlying record. The selected mode survives Enter, SAVE, paging and switching terminal windows, and belongs to the individual editor buffer. Prefix marks retain their normal independent interpretation.

A keyboard-independent alternative: press F4 (or Home), enter one of the following commands, press Enter, then F2 to return to the record.

    SET INSERT ON
    SET INSERT OFF
    SET INSERT TOGGLE
    QUERY INSERT

For example, on `ABCD` with the cursor on B, typing X in INS produces `AXBCD`; in OVR it produces `AXCD`. Insert does not override LRECL: if the complete record exceeds its limit, the editor reports an overflow and refuses to save until corrected. These mode commands are emulator extensions and are not a claim of IBM XEDIT compatibility.


## Persistent PF assignments

Since 0.65.0, `SET PF 7 TOP`, `SET 'PF7' TOP`, `SET F7 TOP`
and `SET PF7 OFF` persist separately for each authenticated CMS user.
`QUERY PF 7` shows the exact command; `QUERY PF` and repeated `OUTPUT`
cycle through bindings. `EXTRACT /PF/` places the 24 displayed assignments
in the usual REXX PF stem. The footer reflects effective bindings.
See [PF profiles](PF-PROFILES.md).

## Command field

| Commands | Behavior |
|---|---|
| TOP, BOTTOM, NEXT n, UP n, DOWN n, FORWARD, BACKWARD | Line 0 is top, BOTTOM selects the last record, size+1 is end |
| :12, +3, -2, /word/, -/word/, LOCATE, FIND, RLOCATE | Absolute, relative and literal search targets starting beyond the current line |
| SET POINT .here, .here | Named position |
| INPUT text, REPLACE text, ADD n, DELETE n, DUPLICATE n | I, R, A, D and DUP are short forms. I without text inserts one empty record |
| CHANGE /old/new/ * G | Replace all occurrences from current line to end. Omit G for first occurrence per record. Use a count instead of * to limit the range |
| RCHANGE, UPPERCASE n, LOWERCASE n, SORT n | Repeat change, convert case, sort ascending |
| JOIN, SPLIT 12, LEFT n, RIGHT n | Join with next line, split before column 12, horizontal scroll |
| UNDO, REDO | Up to 64 edit snapshots per buffer |
| SET CASE MIXED IGNORE, SET CASE UPPER RESPECT | Input conversion and search sensitivity |
| SET PREFIX ON, SET NUMBER ON, SET WRAP ON | Toggle using ON or OFF |
| SET INSERT ON, SET INSERT OFF, SET INSERT TOGGLE, QUERY INSERT | Select or inspect character editing mode |
| SET PF 9 MACRO STAMP, PRESERVE, RESTORE | PF assignment and settings stack |
| GET fn ft fm, XEDIT fn ft fm, NEXTFILE | Insert a file, open another buffer, cycle the ring |
| SAVE, FILE, QUIT, QQUIT | Write, write and close, close if unchanged, discard |
| SAVE fn ft fm, FILE fn ft fm | Write to a new name. Existing unrelated targets are refused |
| CMS command, MACRO name args, MSG text, QUERY item | CMS dispatch, macro, status and inspection |

The editor checks the original data before saving and refuses an unexpected disk change. This check is serialized for one CP instance. It is not a distributed file lock. Empty final records and trailing line feeds are retained on unmodified files. Modified screen fields trim trailing padding. CP037 limits the display character set. Buffers are capped at 100000 lines and 4194304 characters on edits. CPFS disk limits also apply.

## Programming from REXX

CMS files with type XEDIT are REXX macros searched in accessed mode order. Invoke MACRO STAMP or just STAMP. PROFILE XEDIT runs on open. The macro starts in XEDIT and sees its arguments through PARSE ARG. Ordinary EXEC files start in CMS. ADDRESS COMMAND sends a command to the CMS dispatcher. ADDRESS XEDIT uses the active buffer for this login. A single quoted command following the environment name leaves the prior environment active. A standalone ADDRESS swaps environments.

~~~rexx
/* REXX */
address command 'XEDIT DEMO DATA A (NOPROF'
if rc <> 0 then exit rc
address xedit
':1'
'extract /fname/ftype/fmode/line/curline/size/'
say fname.1 ftype.1 fmode.1 size.1
'replace ' || line.1 || ': ' || curline.3
if rc <> 0 then exit rc
'file'
exit rc
~~~

EXTRACT sets ITEM.0 to the value count, followed by ITEM.1 and subsequent values. Supported items are FNAME, FTYPE, FMODE, SIZE, LINE, CURLINE, COLUMN, INSERT, LENGTH, TOF, EOF, ALTER, CASE, PREFIX, NUMBER, WRAP, RING and POINT. CURLINE.3 returns the complete current record. CURLINE.4 is a buffer-level change flag. RING reports the buffer count. COLUMN reports the left display column. RC values include 0 success, 1 unknown command, 2 missing target, 5 invalid operand, 8 execution error, 12 unsaved changes or write conflict, 28 missing GET file and -3 inactive environment.

The lab contains PROFILE XEDIT, STAMP XEDIT, BUILD EXEC and DEMO DATA A. EXEC BUILD appends a record and prints the new count. See src/esa390/xedit for editor state, host adapter and terminal implementation. The regression suite is test/esa390/xedit_test.clj.

## Scope

The original IBM target grammar, all SET and EXTRACT operands, automatic recovery, split screens, EXEC 2 editor macros, arbitrary prefix macros, binary record formats and the entire IBM PF layout are outside this release. The interpreter supports a subset of classic REXX. The lab sample demonstrates the supported interface.

Reference for comparison: [IBM REXX/VM User's Guide](https://www.ibm.com/support/pages/zvm/library/710pdfs/71631500.pdf) and [IBM XEDIT Command and Macro Reference](https://publibz.boulder.ibm.com/epubs/pdf/hcse0a20.pdf).

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
