# ESA/390 0.83.3 | 3270 panel programming handbook

**CMS • REXX • Assembler • VSE/CICS • MVS/TSO**

Use this guide to build a 24 × 80 form, turn a stem into a scrolling table and run an action against the correct row. All filenames and commands refer to the ESA/390 teaching system. Its PANEL language, control hooks and STREAM envelope are project extensions. Paths in backticks are relative to the project root.

## Contents

- [Choose a display mechanism](#choose-a-display-mechanism)
- [Build a static form](#build-a-static-form)
- [Complete example](#complete-example)
- [Source grammar](#source-grammar)
- [Field attributes](#field-attributes)
- [HILITE and OUTLINE](#hilite-and-outline)
- [CAPS and mixed case](#caps-and-mixed-case)
- [NUMERIC and validation](#numeric-and-validation)
- [Key bindings](#key-bindings)
- [REXX panel results](#rexx-panel-results)
- [Compile and decode across systems](#compile-and-decode-across-systems)
- [STREAM round trip](#stream-round-trip)
- [REXX](#rexx)
- [On-disk format and decoder scope](#on-disk-format-and-decoder-scope)
- [Program a list view](#program-a-list-view)
- [Calling convention](#calling-convention)
- [ListStyle and 3270 attributes](#liststyle-and-3270-attributes)
- [Selection and cursor](#selection-and-cursor)
- [Combining a file and a generated table](#combining-a-file-and-a-generated-table)
- [List control syntax and complete examples](#list-control-syntax-and-complete-examples)
- [Control lifecycle](#control-lifecycle)
- [Multi-character prefixes in ListControl](#multi-character-prefixes-in-listcontrol)
- [Row commands](#row-commands)
- [Prefix commands](#prefix-commands)
- [Populate a list from another REXX environment](#populate-a-list-from-another-rexx-environment)
- [Guest language interfaces](#guest-language-interfaces)
- [Display a panel from CMS C](#display-a-panel-from-cms-c)
- [Panel interface](#panel-interface)
- [Assembler ABI](#assembler-abi)
- [Calling ListControl from assembler](#calling-listcontrol-from-assembler)
- [Change the VM logon screen for all users](#change-the-vm-logon-screen-for-all-users)
- [Verification and diagnosis](#verification-and-diagnosis)
- [Color reference](#color-reference)

## Choose a display mechanism

| What you need | Define | Run |
|---|---|---|
| A reusable form | Static PANEL source | PANELC, then DISPLAY of the STREAM |
| Calculated fields and positions | ADDRESS PANEL commands in an EXEC | DISPLAY without a filename |
| An entirely generated list view | ListInit and ListColumn | ListDisplay without a template |
| A fixed frame with generated rows | Ordinary PANEL plus an EXEC | ListDisplay with a template name |
| A list with code inside its source | PANEL ending in )CONTROL LIST | ListControl |
| A word such as TYPE on each row | PREFIX on a ListControl or a separate FIELD per row | SUBMIT or DISPLAY, then dispatch by row |
| The existing CMS file manager | Native FILELIST | FILELIST * * A |

**List view** means the screen produced by the list engine. There is no separate `ListView()` built-in in 0.83.3. The supported names are `ListDisplay` and `ListControl`. One EXEC owns one active list layout. Opening another list replaces that layout.

### Five-minute start

1. On a disposable writable A disk, check for existing members with `LISTFILE ROWCMD * A`. Keep your originals. Save the two listings under [Row commands](#row-commands) as ROWCMD PANEL A and ROWCMD EXEC A. Use variable-length text, for example V 160. Keep each statement on one record.
2. Enter `EXEC ROWCMD`. Press PF8 and then Enter. You should see `Selected DEMO16 DATA A`. The unmarked cursor row defaults to S.
3. Run it again. Type X in the first prefix and press Enter. Expect `Unknown prefix X`. PF3 closes the panel without running SUBMIT.
4. To try T, use a harmless test file called DEMO1 DATA A. Only use a file whose contents may be displayed. The demo generates sample names and creates no files.

The companion ZIP also includes WIDECMD and the distribution examples. Upload only the desired CMS members. No VM configuration change is needed.

## Build a static form

Use A as the file mode for the following examples. Keep a backup of any STREAM with the same name before compiling.

## Complete example

Save this source as `DEMO PANEL A`. The name accepts mixed case, the code converts keyboard input to uppercase and the account number takes six digits. The warning uses a blinking highlight and a separate bottom border.

```panel
* Customer entry
)ATTR
LABEL TYPE(OUTPUT) COLOR(TURQ)
ENTRYBOX TYPE(INPUT) COLOR(WHITE) BGCOLOR(EXT-NAVY) OUTLINE(UNDER)
)BODY
TITLE 1 4 Customer details
OUTPUT LNAME 3 4 14 ATTR(LABEL) Name
FIELD NAME 3 22 32 ATTR(ENTRYBOX),CAPS(OFF),CURSOR Anne-Marie
OUTPUT LCODE 5 4 14 ATTR(LABEL) Code
FIELD CODE 5 22 8 ATTR(ENTRYBOX),CAPS(IN) Ab12
OUTPUT LACCT 7 4 14 ATTR(LABEL) Account
FIELD ACCOUNT 7 22 6 ATTR(ENTRYBOX),NUMERIC,REQUIRED,FILL
OUTPUT WARN 9 4 42 HILITE(BLINK),OUTLINE(UNDER),COLOR(YELLOW) Enter all six digits.
TEXT 23 4 Enter = Save    PF3 = Exit
KEY ENTER SAVE
KEY PF3 EXIT
)END
```

Run these commands in CMS. The application must implement the actions `SAVE` and `EXIT`.

```text
PANELC DEMO A
PANELD DEMO A AS REBUILD A
XEDIT REBUILD PANEL A
```

`PANELC` validates the source and replaces the target STREAM. Use `PANELC DEMO A AS COPY B` to choose another target. `PANELD` creates source and refuses to overwrite an existing PANEL. The default mode is A. Reconstructed source expands styles, normalizes options and omits comments. For a working caller see `CMS/CLIENT.PANEL`, `CMS/CLIENT.EXEC` and `PANEL-STREAM.md`.

## Source grammar

Each line below describes one source record. Uppercase words and parentheses are literal. Lowercase names are placeholders. Brackets mean optional, braces mean repetition and a vertical bar separates alternatives. Omit these notation marks in source.

```text
* comment
TITLE row col text
TEXT row col text
FIELD id row col width [options [text]]
OUTPUT id row col width [options [text]]
ATTR name style-options
)ATTR
name style-options
)BODY
KEY aid action
)END

options       = - | option {,option} | ATTR(name) {,option}
style-options = option {,option} | option { space option }
option        = flag | keyword(value)
```

- Write one statement per line without continuation. Leading whitespace and blank lines are ignored. A first nonblank `*` comments out the whole line. There is no inline comment syntax.
- Start in body mode. Include at least one TITLE, TEXT, FIELD or OUTPUT. Positions determine layout. Keywords, identifiers, style names, AIDs and symbolic values ignore case. Text and action strings retain case subject to field conversion.
- Use decimal row 1–24 and column 1–80. Width runs from 1 through `81 - col`. Text must fit after case conversion. Each item reserves the cells immediately before and after its data for attributes, wrapping around the 1,920-cell screen. No reserved or data cells may overlap. At column 5 with width 8, data occupy 5–12 and attributes occupy 4 and 13. The next item may start at 15.
- TITLE is bright and protected. TEXT is protected with normal intensity. Both are anonymous, use the length of the literal text and take no options. Use OUTPUT for a styled label.
- FIELD defaults to editable. OUTPUT is always protected. Both require a unique ID matching `[A-Z][A-Z0-9_]{0,30}` after uppercasing. Omit everything after width for an empty default field. Use `-` before literal text when no attributes are needed.
- Text is the rest of the line, without delimiters. Quotes are displayed literally. Use printable CP037 characters and a single separator after the column and before text. Spaces within text count toward width.
- Use commas **without spaces** between field options. Additional single `WORD(value)` tokens separated by one space are also parsed before text. A space before a bare flag starts the text instead. In `CAPS(OFF) REQUIRED`, REQUIRED becomes field content. Use `CAPS(OFF),REQUIRED`. Use TEXT if a literal label starts with an option-shaped token.
- Define styles before use with `ATTR name style-options` or put one definition per line between `)ATTR` and `)BODY`. Inside the block omit the ATTR keyword. Choose spaces or commas without following spaces. Names match `[A-Z][A-Z0-9_]*` and are local to the panel. Redefinition affects subsequent uses. `ATTR(name)` must come first and expands once. Append compatible options with commas. Styles cannot inherit or override conflicting attributes.
- `)BODY` resumes body parsing. `)END` is an optional marker. It neither stops parsing nor exits attribute mode. Runtime commands such as REXX `ADDRESS PANEL`, `SHOW` and `DISPLAY` belong in the caller. See `REXX-3270.md` and `RETURNS.md`.

```panel
ATTR NOTICE COLOR(EXT-ORANGE),BRIGHT
OUTPUT INFO 1 3 28 ATTR(NOTICE) Ready for input
FIELD COMMENT 3 3 40 - Mixed Case
FIELD EMPTY 5 3 20
```

## Field attributes

| Spelling | Effect and restrictions |
|---|---|
| `-` | Default options placeholder. |
| `UNPROT`, `TYPE(INPUT)` | Explicitly editable FIELD. Incompatible with protection. |
| `PROTECTED`, `TYPE(OUTPUT)` | Protect a FIELD against keyboard input. |
| `SKIP` | Protect the field and request skip behavior. |
| `CURSOR` | Initial cursor position. Use on at most one editable field. |
| `MDT` | Preset the modified data tag for Read Modified. |
| `INTENS(LOW)` | Normal intensity, the default. |
| `INTENS(HIGH)`, `BRIGHT` | Increased intensity. |
| `INTENS(NON)`, `HIDDEN` | Display one `*` per occupied cell on the 3270 screen. Empty cells stay blank. The mask reveals input length. Text-only console password prompts retain no-echo input. Omit initial text. Incompatible with bright intensity. Input remains readable by the program. |
| `SELECTABLE` | Selector metadata at normal intensity. No selector pen emulation. |
| `HILITE(value)`, `BLINK`, `REVERSE`, `USCORE`, `UNDERSCORE` | Choose one highlight below. |
| `OUTLINE(value)` | Choose a border name or mask 0–15. |
| `COLOR(value)`, `BGCOLOR(value)` | Foreground and background respectively. Each accepts any name or decimal index in the [palette](#color-reference). |
| `TRANSPARENCY(OR)`, `TRANSPARENCY(XOR)`, `TRANSPARENCY(OPAQUE)` | Stored transparency mode. Rendering depends on the client. |
| `CHARSET(n)` | Character set attribute 0–254. Source encoding remains CP037. |
| `CAPS(OFF)`, `CAPS(ON)`, `CAPS(IN)`, `CAPS(OUT)` | Select case conversion by direction. |
| `NUMERIC` | Digits only. |
| `REQUIRED`, `ENTRY`, `FILL`, `TRIGGER`, `VALIDATE(n)` | Validation flags or a mask 0–7. |

Choose one intensity. Specify each extended attribute once, including options inherited from styles. A named and a numeric color cannot both set the same channel. Protected fields cannot use CURSOR, NUMERIC or validation options.

## HILITE and OUTLINE

**HILITE takes exactly one value.** The comma separates attributes, never values inside HILITE.

| Value | Bare spelling | Effect |
|---|---|---|
| `HILITE(NORMAL)` | Omit highlight | Normal presentation |
| `HILITE(BLINK)` | `BLINK` | Blink |
| `HILITE(REVERSE)` | `REVERSE` | Reverse video |
| `HILITE(USCORE)` or `HILITE(UNDERSCORE)` | `USCORE` or `UNDERSCORE` | Underline characters |

For a blinking field with a line underneath, combine BLINK with an independent bottom border. The border spans the field. Blink and reverse video cannot be combined. The compiler rejects `HILITE(BLINK,USCORE)`, `HILITE(BLINK),HILITE(USCORE)` and `BLINK,REVERSE`.

```panel
OUTPUT ALERT 2 4 24 HILITE(BLINK),OUTLINE(UNDER),COLOR(YELLOW),BRIGHT Check account
FIELD VALUE 4 4 18 HILITE(REVERSE),OUTLINE(5),CAPS(OFF)
OUTPUT LINK 6 4 18 UNDERSCORE,COLOR(BLUE) Details
```

Use one OUTLINE name or add the desired edge bits and supply the decimal sum. For example, `OUTLINE(5)` draws top and bottom, and `OUTLINE(10)` draws both sides.

| Name | NONE | UNDER | RIGHT | OVER | LEFT | BOX |
|---|---:|---:|---:|---:|---:|---:|
| Mask | 0 | 1 | 2 | 4 | 8 | 15 |

## CAPS and mixed case

Use **CAPS(OFF)** for mixed case. The columns show independent examples of initial text and newly typed characters.

| Setting | Initial or output text `AbCd` | Keyboard input `xYz` |
|---|---|---|
| Omitted or `CAPS(OFF)` | AbCd | xYz |
| `CAPS(ON)` | ABCD | XYZ |
| `CAPS(IN)` | AbCd | XYZ |
| `CAPS(OUT)` | ABCD | xYz |

Keyboard conversion applies as characters are entered. It does not recase the entire returned field. Bare `CAPS`, `MIXED`, `MIXEDCASE` and `CAPS(MIXED)` are invalid.

## NUMERIC and validation

`NUMERIC` allows an empty initial value or digits 0–9 only. The keyboard accepts CP037 bytes F0–F9. Leading zeros survive. Signs, spaces and decimal separators are rejected. Use a text field and application validation for signed or fractional numbers.

```panel
FIELD ZIP 2 4 5 NUMERIC 00123
FIELD PIN 4 4 4 NUMERIC,HIDDEN,REQUIRED,FILL
FIELD SERIAL 6 4 6 NUMERIC,VALIDATE(6)
```

| Bit | Flag | Meaning |
|---:|---|---|
| 1 | `TRIGGER` | Trigger metadata. No automatic application action. |
| 2 | `ENTRY` or `REQUIRED` | Enter checks that MDT is set. Presetting MDT satisfies this check. |
| 4 | `FILL` | Enter checks that a modified field contains no null cells. A typed space counts in a text field. |

Sum the bits for `VALIDATE(0)` through `VALIDATE(7)`. Zero disables these checks. Use either flags or a mask. `NUMERIC,REQUIRED,FILL` and `NUMERIC,VALIDATE(6)` both require a modified, full digit field on Enter. FILL alone permits an untouched field. PF3 bypasses Enter validation. The digit restriction applies during typing.

## Key bindings

`KEY aid action` associates an attention identifier with a nonblank printable CP037 action of at most 255 characters. The last binding for a key wins. The caller interprets the action. PA and CLEAR return short replies.

```text
ENTER CLEAR PA1 PA2 PA3
PF1 PF2 PF3 PF4 PF5 PF6 PF7 PF8 PF9 PF10 PF11 PF12
PF13 PF14 PF15 PF16 PF17 PF18 PF19 PF20 PF21 PF22 PF23 PF24
```

### Physical keys, AIDs and actions

An AID is the attention identifier sent by the terminal. The action is the text bound to that AID. The numeric return code reports whether the operation completed. A successful PF3 can therefore have RC 0. A footer label is just text.

| Physical input | AID name in REXX | Hexadecimal byte |
|---|---|---|
| Enter | ENTER | 7D |
| Escape | CLEAR | 6D |
| Alt+1, Alt+2, Alt+3 | PA1, PA2, PA3 | 6C, 6E, 6B |
| F1 through F9 | PF1 through PF9 | F1 through F9 |
| F10 through F12 | PF10 through PF12 | 7A, 7B, 7C |
| Shift+F1 through Shift+F9 | PF13 through PF21 | C1 through C9 |
| Shift+F10 through Shift+F12 | PF22 through PF24 | 4A, 4B, 4C |

On a keyboard that reserves F keys for media controls you may need Fn. Check the returned AID on your terminal. Page Up and Page Down are separate physical keys. The raw bytes above are for assembler and stream analysis.

```rexx
/* REXX - Build and display a key probe */
address PANEL
'CLEAR'
'FIELD TEST 4 5 12 CURSOR,USCORE'
'KEY PF3 EXIT'
'KEY PF5 REFRESH'
'KEY ENTER ACCEPT'
'DISPLAY'
savedrc = rc
if savedrc <> 0 then exit savedrc
say aid panel.command panel.row panel.col
if aid = 'PF3' then exit 0
if aid = 'ENTER' then say field.'TEST'
exit 0
```

Check RC after each declaration in production. PA and CLEAR have short replies. Avoid interpreting them as a submitted form. If the reply has no cursor, the REXX interface reports row and column zero.

### ADDRESS PANEL commands

| Command | Purpose |
|---|---|
| CLEAR or RESET | Clear field definitions, styles and bindings. Set numbered return collection separately. |
| ATTR, FIELD, OUTPUT, TEXT, TITLE, KEY | Add declarations with the source syntax above. |
| COMPILE or DECODE | Convert source and STREAM using the file rules below. |
| LOAD or STREAM | Load a compiled STREAM and bindings. |
| SET id text | Replace a named protected output in the current definition. Check the width. |
| SAVE name mode | Write the current layout to a STREAM. May replace an existing target. |
| DISPLAY or SHOW | Show the current layout and wait. A filename reloads the STREAM first. |
| SET RETURN DATA stem. or OFF | Enable or disable additional numbered results. |

Use `ADDRESS '3270'` as an alias. A persistent `ADDRESS PANEL` changes the default destination of later quoted commands. Use explicit `ADDRESS CMS` for file commands. Do not feed PANEL.COMMAND directly to the command processor.

## REXX panel results

Every successful `SHOW` or `DISPLAY` refreshes **FIELD.** and **MODIFIED.** for all editable fields. No SET command is required. Use `FIELD.'NAME'` to read the literal field ID even when NAME is itself a REXX variable. This quoted spelling is an ESA390 extension. Ordinary `FIELD.NAME` follows REXX compound-variable substitution. For a dynamic lookup use `id = 'NAME'` followed by `say field.id`.

```rexx
/* REXX */
address panel
'CLEAR'
'FIELD NAME 3 3 20 CURSOR,CAPS(OFF) Ada'
'FIELD CITY 3 30 20 CAPS(OFF) Berlin'
'SET RETURN DATA ANSWER.'
'SHOW'
saved = rc
say field.'NAME'
say field.'CITY'
say modified.'NAME'
do i = 1 to answer.0
  say answer.i
end
'SET RETURN DATA OFF'
exit saved
```

- `FIELD.'NAME'` returns the submitted value or the initial value for an unmodified input. An empty field has an empty value. Hidden inputs are available to the caller. Never print or log a password.
- `MODIFIED.'NAME'` is 1 when the reply contains the field and 0 otherwise. `AID`, `PANEL.KEY`, `PANEL.COMMAND`, `PANEL.ROW` and `PANEL.COL` describe the submission. Check the key separately from RC.
- `SET RETURN DATA ANSWER.` adds a second, numbered stem. `ANSWER.0` counts nonblank, visible input values. Rows run from top to bottom and fields within each row from right to left. With the defaults above, ANSWER.1 is Berlin and ANSWER.2 is Ada. Hidden fields and protected labels are excluded.
- Choose a simple stem name other than FIELD., MODIFIED. or PANEL. A new setting selects another numbered stem. OFF stops future numbered collection and leaves named access active. Copy values needed after the next display.

See `CMS/GETPAIR.EXEC` and `RETURNS.md`.

## Compile and decode across systems

Use these commands for ordinary static forms. An embedded control must stay in PANEL source. A STREAM has no place to store a REXX handler.

The shared compiler validates an ESA390 PANEL source and produces a reversible ESA3270 1 STREAM consisting of 3270 data records, field names and PF bindings. No host paths are accepted. Invalid source is rejected before the existing target is replaced.

### CMS

The already existing PANELC and PANELD commands remain unchanged.

```text
PANELC CLIENT A
PANELC CLIENT A AS FORM B
PANELD FORM B AS READBACK A
```

Source CLIENT PANEL A becomes CLIENT STREAM A or the indicated target. PANELD refuses to overwrite a PANEL. Normal CMS mode permissions apply. See `PANELS.md`.

### DOS/VSE

The logged-in VSE owner's private persistent member library supports:

```text
PANELSRC SCREEN TITLE 2 5 Customer screen
PANELC SCREEN
PANELGET SCREEN STREAM
PANELD SCREEN AS CHECK
PANELLIST
```

PANELSRC name source accepts the complete multiline source as its command payload; for example, use the lines in `VSE/PANELSRC.txt`. PANELC name [AS target] validates and stores the STREAM. PANELGET name [PANEL or STREAM] retrieves a member. PANELD reverses the compiled representation but will not overwrite source. PANELLIST lists name/type pairs. Storage is in the existing authenticated VSE member library, not the CMS minidisk or the catalog of native IBM BMS binary mapsets.

### CICS

From a linked CMS terminal enter CICS and authenticate to the installed VSE account. Compile a readable CMS source directly into a mapset and associate it with a transaction:

```text
CICS VSE
CEDA DEFINE PROGRAM(HELLO) SOURCE(CICFORM)
PANELC CLIENT A AS FORM
CEDA DEFINE TRANSACTION(TEST) PROGRAM(HELLO) MAPSET(FORM)
START TEST
```

The equivalent definition is `CEDA DEFINE MAPSET(FORM) PANEL(CLIENT) MODE(A)`. Use `CEDA ALTER MAPSET(FORM) PANEL(CLIENT) MODE(A)` to replace an existing mapset after validation. The original `STREAM(CLIENT)` import still works.

From the VSE owner console, compile using PANELSRC/PANELC first, then enter CICS. Inside CICS use `PANELC SCREEN AS FORM` or `CEDA DEFINE MAPSET(FORM) STREAM(SCREEN)`. Omit MODE for VSE local library members. CICS PANELC creates a mapset and refuses replacement; use CEDA ALTER for replacement. Only the authenticated region owner can change resources, and normal binding/deletion checks apply.

### MVS TSO / ISPF

```text
PANELC HELLO
PANELC HELLO.PANEL AS COPY.STREAM
PANELD COPY AS READBACK
TYPE COPY.STREAM
```

HELLO.PANEL is provided as a starter example; a private file of the same name takes precedence for panel compilation and display. Other sources are private sequential data sets named NAME.PANEL. Output is NAME.STREAM or the named AS target. New output is RECFM V, LRECL 264, two allocated tracks. Existing output allocation is preserved; insufficient capacity fails. PANELD refuses to overwrite existing source. All access uses the signed-in TSO user's volume and normal write protections.

Use an EXEC:

```rexx
/* REXX */
address ISPEXEC 'DISPLAY PANEL(COPY)'
if rc=0 then say NAME
exit rc
```

The display reads COPY.PANEL first if present; if absent it uses COPY.STREAM. Invalid source never silently falls back to a stale stream. The TSO C panel() function likewise accepts compiled-only panel members.

The syntax and binary representation are ESA390 conventions, not a fully compatible implementation of native ISPF panel languages or CICS BMS macros.

## STREAM round trip

Use the supplied CLIENT samples on a test disk. PANELDEMO installs missing samples in supported demo labs. Choose an unused decode target.

```text
XEDIT CLIENT PANEL A
QUIT
PANELC CLIENT A
EXEC CLIENT
PANELD CLIENT A AS REBUILD A
XEDIT REBUILD PANEL A
QUIT
```

PANELC reads CLIENT PANEL A and **replaces** CLIENT STREAM A after validation. PANELD reads CLIENT STREAM A and creates CLIENT PANEL A by default. It refuses to overwrite an existing source. Use AS with an unused name and optional mode for a separate result. The mode defaults to A. Use PANELC CLIENT A AS COPY B for a different output disk. File names use the existing CPFS rules.

On the graphical console, PANEL CLIENT starts CLIENT ASSEMBLE A asynchronously in a guest 3270 window. Press PF3 and enter RESULT in the console. Register 5 should contain 3. The sample handles one AID. The blocking PWAIT requires an independent guest keyboard or a test driver. Use EXEC CLIENT for the text console.

```text
* comment
TITLE 2 5 Customer search
TEXT 5 5 Customer ID
FIELD NUMBER 5 24 8 NUMERIC,CURSOR,BRIGHT
TEXT 7 5 Name
FIELD CUSTOMER 7 24 32 -
OUTPUT STATUS 10 24 46 BRIGHT Ready
KEY ENTER SEARCH
KEY PF3 EXIT
KEY PF5 REFRESH
KEY PA1 CANCEL
```

## REXX

```rexx
/* REXX */
address PANEL
'COMPILE CLIENT A'
if rc <> 0 then exit rc
'LOAD CLIENT STREAM A'
if rc <> 0 then exit rc
'SET STATUS Enter customer details'
if rc <> 0 then exit rc
'DISPLAY'
if rc <> 0 then exit rc
say aid panel.command
if panel.command = 'SEARCH' then say field.number field.customer
exit 0
```

DISPLAY CLIENT A, DISPLAY CLIENT.STREAM and DISPLAY CLIENT STREAM A load and show in one step. LOAD followed by SET and DISPLAY allows runtime output replacement without modifying the disk file. A subsequent DISPLAY with a name reloads from disk. SAVE NAME A replaces a STREAM file from the current definitions. KEY works for dynamic definitions too. DECODE CLIENT A AS NEW A writes NEW PANEL A. The existing ADDRESS '3270' alias is equivalent. Check RC after each call. PANEL.COMMAND is empty for an unbound key. PANEL.KEY, AID, PANEL.ROW, PANEL.COL, FIELD.id and MODIFIED.id remain available. REXX compound tails use normal variable substitution. Avoid assigning the names used as tails.

## On-disk format and decoder scope

CPFS stores strings. ESA3270 1 is a versioned text envelope. DATA records hold the hexadecimal 3270 bytes beginning F5 C3. ID records associate zero-based field ordinals with names. KEY records preserve application bindings. No copy of the PANEL source is embedded. The decoder reads SBA positions, SF attributes, IC and CP037 bytes, infers widths from the closing SBA, then regenerates the data stream and checks it byte for byte.

Plain hex without the envelope is accepted for the same canonical stream layout. Missing field names are synthesized when necessary. Raw 3270 bytes cannot recover command bindings. Source comments, original capitalization of keywords and formatting are not preserved. The current codec also handles canonical compiler-generated extended fields. Arbitrary external streams, graphics and general terminal captures are outside its scope.

The emulator accepts SFE (29 hex), MF (2C) and SA (28) in raw output. PANELD reconstructs the canonical panel compiler stream only. Standard types include C0 basic attribute, C1 validation, C2 outline, 41 highlighting, 42 foreground, 43 charset, 45 background, 46 transparency. Private E1, E2 and E3 encode palette indexes and CAPS. These private types are local to the emulator. Rendering uses the Swing 24 by 80 view. Text mode shows plain text.

For a round-trip test, compile the decoded PANEL under a fresh name and compare the resulting data and actions. Compare behaviour and encoded fields. Comments, style names and source spacing need not survive. Keep the editable source under version control.

## Program a list view

## Calling convention

CALL puts the function value in RESULT. Functions return 0 on success except ListSelect. Test AID after the display. RC belongs to host commands. Invalid layouts, missing files and unavailable panel I/O raise interpreter errors.

| Format | Effect |
|---|---|
| CALL ListInit title, first, last | Inclusive screen rows 3 through 22. Page size is last minus first plus one. |
| CALL ListPrefix width [, columns] | Set the prefix width and optional operand names after ListInit. |
| CALL ListColumn name, col, width | Add a nonoverlapping column in positions 5 through 79. Use a unique uppercase identifier starting with a letter. |
| CALL ListStyle target, attributes | Set colors and underlining for the generated fields. |
| CALL ListCursor index | Focus the absolute record on the next display. The nearest available row is used if the list shrinks. |
| CALL ListDisplay 'ITEM.' [, mode [, template]] | Display a page and wait for input. MANUAL is the default. AUTO processes PF7 and PF8 internally. The optional template is a CMS PANEL name with optional file mode, default A. |
| CALL ListUp | Move up one page before the next display. |
| CALL ListDown | Move down one page before the next display. |
| n = ListSelect() | Return the first selected absolute index or 0. CALL ListSelect puts it in RESULT. |

Set ITEM.0 to the record count, including zero. Without columns set ITEM.1 through ITEM.n to text. With columns, set ITEM.i.USERID and similar compound variables. Keep column tail names unassigned in REXX to avoid variable substitution. Missing values appear blank. Text is clipped at the right boundary. Use printable characters in the guest code page.

## ListStyle and 3270 attributes

Call ListStyle after ListInit and before ListDisplay. A new ListInit clears the settings. ListStyle returns 0 on success. Use the same attributes in manual or automatic mode.

```rexx
call ListInit 'Customers', 5, 19
call ListColumn 'ID', 5, 8
call ListColumn 'CUSTOMER', 16, 36
call ListStyle 'SELECT', 'COLOR(WHITE),USCORE'
call ListStyle 'HEADER', 'COLOR(TURQ),USCORE'
call ListStyle 'DATA ID', 'COLOR(PALEGREEN)'
call ListCursor 3
call ListDisplay 'ITEM.', 'AUTO', 'LSTTEST A'
```

| Target | Cells |
|---|---|
| SELECT | Editable prefix starting at column 2 (one character by default) |
| HEADER | All column headings |
| HEADER CUSTOMER | Heading of the previously defined CUSTOMER column |
| DATA | All record values, including flat stems |
| DATA ID | Only the ID values |

Use comma-separated COLOR(name), BGCOLOR(name) and USCORE. UNDERSCORE and HILITE(USCORE) also work. See the `PANELS.md`. Repeating a target replaces its full style. A column-specific style replaces the corresponding general style. Use `call ListStyle 'DATA ID', 'DEFAULT'` to remove that override. Presentation options cannot change field protection.

Leave at least two unused positions between adjacent columns for independent 3270 field attributes. Tightly packed legacy tables continue to use a single field across columns 5 to 79 for each row. General styles then cover that whole field. A per-column override on such a layout raises an error at display time.

In a template, an optional protected OUTPUT named LISTPAGE receives the current row range on every redraw. LSTTEST reserves column 2 of the heading row for a marker. Its column headings and editable marks come from the list engine. The static REF input retains its own panel attributes.

## Selection and cursor

The selection cells are in column 2. Without PREFIX, Enter accepts nonblank single-character marks, normalized to uppercase in screen order. The caller implements actions such as S or B. With no marks, Enter selects the record on the cursor row with action S. Outside the data region or on an empty page, no record is selected. Press Enter before paging to commit marks. Marks do not carry across pages.

- LISTSEL.0 is the selection count. LISTSEL.j holds the absolute index and LISTACT.j the corresponding mark.
- LISTTOP is the first index of the displayed page (1 on an empty list). LISTPOS is the cursor record or 0 outside the data.
- PANEL.ROW and PANEL.COL are physical coordinates. AID contains the key. PF3 and CLEAR return to the caller.
- Navigation stops at page boundaries. A new page starts at its first record. AUTO returns on any other key. MANUAL lets the EXEC handle every key.
- Reserve LISTSEL., LISTACT., PANEL., FIELD. and MODIFIED. for results.

## Combining a file and a generated table

The third argument reads the PANEL source directly on every call. No STREAM or separate DISPLAY command is needed. The template supplies the title and footer. Reserve columns 5 through 79 for a default prefix (width + 4 through 79 otherwise) of the preceding row for headings and keep the data rows free, including attribute cells. The list owns cursor placement. Avoid field names SEL followed by a screen row number. The list supplies ENTER, PF3, PF7 and PF8 actions. Other KEY bindings remain available through PANEL.COMMAND.

Static input fields are available as FIELD.id. They survive automatic paging within the same call. A new call reads the original template again. LSTTEST prints the reference and the selected records. It performs no customer updates.

### Manual navigation

AUTO processes PF7 and PF8 before your EXEC gets control. MANUAL returns after each AID. In either mode the list installs ENTER → SELECT, PF3 → EXIT, PF7 → UP and PF8 → DOWN over any conflicting template bindings. Additional keys are available through PANEL.COMMAND. A custom PF5 binding still requires application code.

```rexx
/* REXX - A flat list with manual paging */
item.0 = 42
do i = 1 to item.0
  item.i = 'Record' i
end
call ListInit 'Records', 5, 19
do forever
  call ListDisplay 'ITEM.', 'MANUAL'
  if aid = 'PF3' then leave
  if aid = 'CLEAR' then leave
  if aid = 'PF7' then call ListUp
  if aid = 'PF8' then call ListDown
  if aid = 'ENTER' then do
    n = ListSelect()
    if n > 0 then say item.n
    leave
  end
end
exit 0
```

Call ListInit once before the loop. Reinitializing inside it resets paging. ListCursor takes an absolute one-based index. With rows 5–19 each page holds 15 records. Index 16 is on row 5 of page two. For a populated row the absolute index is LISTTOP + PANEL.ROW − firstRow. Use LISTSEL.j when processing marks. LISTPOS identifies the cursor, which can differ from every marked row.

### Mixed static and dynamic layout

Save these two members as LSTTEST PANEL A and LSTTEST EXEC A. The frame supplies the Reference field. The EXEC supplies all rows and columns. Run EXEC LSTTEST. Type ABC, page down and submit. The reference should survive the internal page change.


```text
OUTPUT HEAD 1 2 78 COLOR(YELLOW),BGCOLOR(EXT-NAVY)  ESA390    /    Customer selection
OUTPUT LABEL 2 3 11 COLOR(WHITE) Reference
FIELD REF 2 16 16 COLOR(WHITE),HILITE(USCORE)
OUTPUT LISTPAGE 2 54 24 COLOR(TURQ)
OUTPUT HELP 3 3 74 COLOR(PALEGREEN) Mark rows with S or B, or place the cursor on a customer.
OUTPUT MARK 4 2 1 COLOR(TURQ) >
OUTPUT UP 22 3 10 COLOR(PINK) PF7 Up
OUTPUT DOWN 22 16 11 COLOR(PINK) PF8 Down
OUTPUT ACCEPT 22 30 14 COLOR(PINK) Enter Select
OUTPUT EXIT 22 47 10 COLOR(PINK) PF3 Exit
KEY PF7 UP
KEY PF8 DOWN
KEY ENTER SELECT
KEY PF3 EXIT
```



```rexx
/* REXX - Combine LSTTEST PANEL A with a dynamic table. */
item.0 = 35
do i = 1 to item.0
  item.i.id = 'C' || i
  item.i.customer = 'Customer' i
end
call ListInit 'Customers', 5, 19
call ListColumn 'ID', 5, 8
call ListColumn 'CUSTOMER', 16, 36
call ListStyle 'SELECT', 'COLOR(WHITE),USCORE'
call ListStyle 'HEADER', 'COLOR(TURQ),USCORE'
call ListStyle 'DATA ID', 'COLOR(PALEGREEN)'
call ListCursor 3
call ListDisplay 'ITEM.', 'AUTO', 'LSTTEST A'
if aid = 'ENTER' then do
  say 'Reference:' field.ref
  do j = 1 to listsel.0
    n = listsel.j
    say listact.j n item.n.customer
  end
end
exit 0
```


## List control syntax and complete examples

After the static body, a trusted CMS PANEL may end with one list control. Invoke it with ListControl. PANELC and ordinary LOAD handle static panels only. The handler runs synchronously with the authority and variables of the calling EXEC. Only call trusted files.

```text
)CONTROL LIST stem first-row last-row
[PREFIX width [column ...]]
{ROWHEADER tail column width [caption] | COLUMN tail column width [caption]}
{STYLE target = attributes}
[CURSOR record-index]
[)REXX INIT
  REXX instructions]
[)REXX SUBMIT
  REXX instructions]
)ENDCONTROL
```

The first and last data rows are inclusive. Reserve the preceding row for headings. ROWHEADER identifies a protected row label, COLUMN identifies a value. Both use a stem tail as the data key. Set the record count in stem.0. A caption may contain spaces. Keep two spare cells between independently styled columns. OUTPUT LISTSTATUS shows the message assigned in INIT. OUTPUT LISTPAGE tracks the visible record range.

### Example 1. Customer list defined in a PANEL

Put both files on A as variable-length text, for example V 120. Run `EXEC LSTPANEL`. Initialization runs once. PF7 and PF8 change pages. Enter runs SUBMIT with the current fields and selections. PF3 returns without running SUBMIT.

**LSTPANEL.EXEC**

```rexx
/* REXX - Only invoke a trusted panel containing executable REXX. */
call ListControl 'LSTPANEL A'
exit 0
```

**LSTPANEL.PANEL**

```text
OUTPUT HEAD 1 2 78 COLOR(YELLOW),BGCOLOR(EXT-NAVY)  ESA390    /    Customer selection
OUTPUT LABEL 2 3 11 COLOR(WHITE) Reference
FIELD REF 2 16 16 COLOR(WHITE),HILITE(USCORE)
OUTPUT LISTPAGE 2 54 24 COLOR(TURQ)
OUTPUT HELP 3 3 74 COLOR(PALEGREEN) Mark rows with S or B, or place the cursor on a customer.
OUTPUT MARK 4 2 1 COLOR(TURQ) >
OUTPUT UP 22 3 10 COLOR(PINK) PF7 Up
OUTPUT DOWN 22 16 11 COLOR(PINK) PF8 Down
OUTPUT ACCEPT 22 30 14 COLOR(PINK) Enter Select
OUTPUT EXIT 22 47 10 COLOR(PINK) PF3 Exit
KEY PF7 UP
KEY PF8 DOWN
KEY ENTER SELECT
KEY PF3 EXIT
OUTPUT LISTSTATUS 20 3 72 COLOR(YELLOW)
)CONTROL LIST ITEM. 5 19
ROWHEADER ID 5 8 Account
COLUMN CUSTOMER 16 36 Customer name
STYLE SELECT = COLOR(WHITE),USCORE
STYLE HEADER = COLOR(TURQ),USCORE
STYLE DATA ID = COLOR(PALEGREEN)
CURSOR 3
)REXX INIT
item.0 = 35
do i = 1 to item.0
  item.i.id = 'C' || i
  item.i.customer = 'Customer' i
end
liststatus = item.0 'customers available. Press Enter to confirm.'
)REXX SUBMIT
say 'Reference:' field.ref
do j = 1 to listsel.0
  n = listsel.j
  say listact.j n item.n.customer
end
)ENDCONTROL
```

### Example 2. The same screen built entirely in REXX

Run `EXEC LSTDYN` with this single file on A. The asterisk requests the current in-memory ADDRESS PANEL definition. ListHeading assigns captions separately from the stem tails. No external PANEL or STREAM is needed.

**LSTDYN.EXEC**

```rexx
/* REXX - The entire layout lives in this EXEC. */
address PANEL
'CLEAR'
'OUTPUT HEAD 1 2 78 COLOR(YELLOW),BGCOLOR(EXT-NAVY)  ESA390    /    Customer selection'
if rc <> 0 then exit rc
'OUTPUT LABEL 2 3 11 COLOR(WHITE) Reference'
if rc <> 0 then exit rc
'FIELD REF 2 16 16 COLOR(WHITE),HILITE(USCORE)'
if rc <> 0 then exit rc
'OUTPUT LISTPAGE 2 54 24 COLOR(TURQ)'
if rc <> 0 then exit rc
'OUTPUT HELP 3 3 74 COLOR(PALEGREEN) Mark rows with S or B, or place the cursor on a customer.'
if rc <> 0 then exit rc
'OUTPUT MARK 4 2 1 COLOR(TURQ) >'
if rc <> 0 then exit rc
'OUTPUT UP 22 3 10 COLOR(PINK) PF7 Up'
if rc <> 0 then exit rc
'OUTPUT DOWN 22 16 11 COLOR(PINK) PF8 Down'
if rc <> 0 then exit rc
'OUTPUT ACCEPT 22 30 14 COLOR(PINK) Enter Select'
if rc <> 0 then exit rc
'OUTPUT EXIT 22 47 10 COLOR(PINK) PF3 Exit'
if rc <> 0 then exit rc
'KEY PF7 UP'
if rc <> 0 then exit rc
'KEY PF8 DOWN'
if rc <> 0 then exit rc
'KEY ENTER SELECT'
if rc <> 0 then exit rc
'KEY PF3 EXIT'
if rc <> 0 then exit rc
'OUTPUT LISTSTATUS 20 3 72 COLOR(YELLOW)'
if rc <> 0 then exit rc
item.0 = 35
do i = 1 to item.0
  item.i.id = 'C' || i
  item.i.customer = 'Customer' i
end
call ListInit 'Customers', 5, 19
call ListColumn 'ID', 5, 8
call ListColumn 'CUSTOMER', 16, 36
call ListStyle 'SELECT', 'COLOR(WHITE),USCORE'
call ListStyle 'HEADER', 'COLOR(TURQ),USCORE'
call ListStyle 'DATA ID', 'COLOR(PALEGREEN)'
call ListHeading 'ID', 'Account'
call ListHeading 'CUSTOMER', 'Customer name'
liststatus = item.0 'customers available. Press Enter to confirm.'
call ListCursor 3
call ListDisplay 'ITEM.', 'AUTO', '*'
if aid = 'ENTER' then do
  say 'Reference:' field.ref
  do j = 1 to listsel.0
    n = listsel.j
    say listact.j n item.n.customer
  end
end
exit 0
```

### Check both examples

Type ABC in Reference, press PF8 and then Enter. The selection refers to the first record on page two. Both programs print the following lines.

```text
Reference: ABC
S 16 Customer 16
```

For multiple selections enter S and B in the first two marks on the same page before pressing Enter. Commit marks before paging. See `REXX-LISTS.md`.

## Control lifecycle

Start `)CONTROL LIST` at column 1 after the static frame. Put each directive on a separate line. Leave only blank lines after `)ENDCONTROL`. Do not put `)END` inside a control.

| Stage | What runs | What the application owns |
|---|---|---|
| Open | ListControl reads the trusted PANEL on the requested disk and parses the frame and list | Choose a trusted member and an unused stem |
| Layout | ROWHEADER, COLUMN, STYLE, CURSOR | Captions and positions. CURSOR is an absolute record number |
| )REXX INIT | Once per open, before displaying the list | Set the count, fill cells, set LISTSTATUS and initialize shared variables |
| Guest overlay | Pending LSTPUT cells replace matching values after INIT | Use declared column names |
| Display | PF7 and PF8 scroll internally without calling INIT again | Preserve source data until submission |
| Enter | Build LISTSEL. and LISTACT., then run )REXX SUBMIT once | Check the count, collect results or dispatch actions |
| Other returning AID | Skip SUBMIT, return to the calling EXEC | Check AID even when RESULT is zero |
| Close | Control returns after the submission or returning key | Reopen explicitly if another dialogue is needed |

Both REXX sections are optional. Each may occur once. They share the caller's variables and end with an implicit RETURN. Use RETURN to finish a handler. Avoid EXIT unless you mean to leave the EXEC. There is no generic `)REXX`, per-PF handler section or separate `)REXX VALIDATE` phase. Use ordinary field validation and code the application checks in SUBMIT. Use a manual ListDisplay loop when every key must reach your code.

LISTSTATUS is read when display starts. Changing it in SUBMIT cannot update a screen that has already returned. Save a message for the next INIT or print it to the caller. Copy fields and selections before opening a second panel. A second list replaces the first layout. To resume, retain the absolute index in your own variable and call ListCursor with that value when rebuilding.

## Multi-character prefixes in ListControl

In ESA/390 0.83.3, a list can collect a command and optional arguments for each marked row. The list supplies the selected column values between the verb and the arguments. **It never executes user input automatically.** Your SUBMIT handler decides which commands to permit.

### Layout

Add one optional directive inside the control layout, before the REXX sections.

```text
)CONTROL LIST ITEM. 5 19
PREFIX 28 FN FT FM
ROWHEADER FN 32 8 Filename
COLUMN FT 43 8 Filetype
COLUMN FM 54 3 Fm
STYLE SELECT = COLOR(WHITE),USCORE
```

The general form is `PREFIX width [column ...]`. List the declared tail names in the order required by the command. Captions are display labels. They cannot serve as keys. Names are case insensitive. ROWHEADER is eligible. A column can be used even if its value is clipped on screen. Without column names the command contains only the typed verb and arguments.

The dynamic equivalent is `call ListPrefix 28, 'FN FT FM'`. Issue it after ListInit and before ListDisplay. To omit operands, use `call ListPrefix 8`. A new ListInit restores single-character selection. ListStyle SELECT controls the entire editable field. A protected OUTPUT on the header row can label it.

| Width | Editable columns | Earliest data column |
|---:|---|---:|
| 1 (default) | 2 | 5 |
| 7 | 2 to 8 | 11 |
| 16 | 2 to 17 | 20 |
| 28 | 2 to 29 | 32 |
| 75 | 2 to 76 | 79 |

The width must be 1 through 75. Start the first data column at width + 4 or later. Two cells separate the prefix from the data for 3270 attributes. A flat list automatically adjusts its text width. Explicit columns keep their coordinates. The display rejects overlapping columns and unknown operand names. Keep the table rows clear of static fields.

### Returned values

Suppose the second page starts at record 16 and its first row contains DEMO16, DATA and A. Type `show New Label` there and press Enter. The following assumes mixed-case input reaches the panel.

| Variable | Value | Use |
|---|---|---|
| LISTSEL.0 | 1 | Number of commands |
| LISTSEL.1 | 16 | Absolute record index |
| LISTACT.1 | show New Label | Trimmed input in explicit prefix mode |
| LISTVERB.1 | SHOW | Uppercase dispatch key |
| LISTPARM.1 | DEMO16 DATA A | Original source values in declared order |
| LISTARGS.1 | New Label | Typed tail after the verb |
| LISTCMD.1 | SHOW DEMO16 DATA A New Label | Composed command for preview |

Every result stem above has a .0 count. The same names are available as LSTGET keys, for example LISTCMD.1. Use a sufficiently large buffer. Treat these names as reserved. Each display replaces the numbered results. If there are multiple marks, loop from 1 to LISTSEL.0. Use the same ordinal for all result stems. Use LISTSEL.j to look up original fields in ITEM.n.tail.

The first whitespace-delimited token is the verb. The list leaves the argument tail as text. It performs no quoting, escaping, substitution inside arguments or permission checks for a command. Missing cells contribute empty text. For values with blanks, sensitive data or commands with required fields, read the individual original cells and validate them. Never execute LISTCMD.j directly as an unrestricted CMS command.

With no PREFIX directive the original one-character mark is uppercased. On Enter without marks, the cursor record still yields S. No valid row gives zero selections. AUTO paging consumes PF7 and PF8, discarding unsubmitted edits. PF3 skips SUBMIT. In MANUAL mode process each AID yourself. After a successful display check AID before acting on entries. The feature makes no changes to native FILELIST or XEDIT mappings.

### Try it safely

Upload PFXFILES PANEL A and PFXFILES EXEC A as text on a trusted test disk. Do not compile the control into a STREAM. Use an existing harmless DEMO1 DATA A with one record containing Hello. Run EXEC PFXFILES. The panel queries DEMO* DATA A.

| Input | Result |
|---|---|
| SHOW Sample | Prints SHOW DEMO1 DATA A Sample |
| TYPE | Reads DEMO1 DATA A and reports the CMS return code |
| TYPE EXTRA | Rejects extra operands |
| DELETE | Rejects the verb |
| PF3 | Exits without submission |

Run EXEC PFXDYN for an 18-record simulated table. PF8 followed by SHOW EXTRA on the first visible row prints SHOW DEMO16 DATA A EXTRA. This example only previews commands. Test both examples under JDK 21 from the project root with the following command.

    java -cp 'ESA390-0.83.3.jar:test:CICS/test' clojure.main verification/prefix833.clj

### PFXFILES.PANEL

```text
OUTPUT HEAD 1 2 76 COLOR(YELLOW),BGCOLOR(EXT-NAVY) CMS file viewer
OUTPUT HELP 2 3 74 COLOR(WHITE) SHOW [label] previews a command. TYPE displays the file.
OUTPUT LISTPAGE 3 47 30 COLOR(TURQ)
OUTPUT MARK 4 2 28 COLOR(TURQ),USCORE Command
OUTPUT LISTSTATUS 20 3 74 COLOR(PALEGREEN)
OUTPUT KEYS 22 3 74 COLOR(PINK) Enter Submit   PF3 Exit   PF7 Up   PF8 Down
KEY PF3 EXIT
KEY PF7 UP
KEY PF8 DOWN
KEY ENTER SELECT
)CONTROL LIST ITEM. 5 19
PREFIX 28 FN FT FM
ROWHEADER FN 32 8 Filename
COLUMN FT 43 8 Filetype
COLUMN FM 54 3 Fm
STYLE SELECT = COLOR(WHITE),USCORE
STYLE HEADER = COLOR(TURQ),USCORE
CURSOR 1
)REXX INIT
address CMS 'LISTFILE DEMO* DATA A' with output stem ids.
if rc <> 0 then exit rc
item.0 = ids.0
do i = 1 to ids.0
  item.i.fn = word(ids.i,1)
  item.i.ft = word(ids.i,2)
  item.i.fm = word(ids.i,3)
end
liststatus = item.0 'matching files on A'
)REXX SUBMIT
do j = 1 to listsel.0
  op = listverb.j
  if op = 'S' then say 'Selected' listparm.j
  if op = 'SHOW' then say listcmd.j
  if op = 'TYPE' then do
    if listargs.j = '' then do
      address CMS 'TYPE' listparm.j
      savedrc = rc
      say 'TYPE' listparm.j 'RC' savedrc
    end
    if listargs.j <> '' then say 'TYPE takes no options'
  end
  if op <> 'S' & op <> 'SHOW' & op <> 'TYPE' then say 'Rejected' op
end
)ENDCONTROL
```

### PFXFILES.EXEC

```rexx
/* REXX */
call ListControl 'PFXFILES A'
exit 0
```

### PFXDYN.EXEC

```rexx
/* REXX - Build the same kind of prefix dynamically. Preview only. */
item.0 = 18
do i = 1 to item.0
  item.i.fn = 'DEMO' || i
  item.i.ft = 'DATA'
  item.i.fm = 'A'
end
call ListInit 'Command preview', 5, 19
call ListPrefix 16, 'FN FT FM'
call ListColumn 'FN', 20, 8
call ListColumn 'FT', 31, 8
call ListColumn 'FM', 42, 3
call ListStyle 'SELECT', 'COLOR(WHITE),USCORE'
call ListDisplay 'ITEM.', 'AUTO'
if aid = 'ENTER' then do
  do j = 1 to listsel.0
    say listcmd.j
  end
end
exit 0
```

### Read a submitted command in C90

Install PFXFILES PANEL A and PFXC C A. Use CC PFXC A followed by CRUN PFXC A. The trusted panel handles SUBMIT. The C program reads the saved result and must not run the same command a second time. With DEMO1 DATA A selected, entering show Demo returns ENTER and SHOW DEMO1 DATA A Demo. PF3 returns only PF3. The snapshot is captured before SUBMIT.

```c
/* Compile with CC PFXC A. The panel owns command dispatch. */
#include <stdio.h>
#include <esa390.h>
int main(void) {
    char value[128];
    int rc;
    rc = lstopen("PFXFILES");
    if (rc != 0) return rc;
    if (lstget("AID", value, 128)) return 8;
    printf("%s\n", value);
    if (lstget("LISTCMD.1", value, 128)) return 8;
    if (value[0]) printf("%s\n", value);
    return 0;
}
```

    java -cp 'ESA390-0.83.3.jar:test:CICS/test' clojure.main verification/prefix-c833.clj

## Row commands

### ROWCMD PANEL A

This program uses one prefix character in column 2. Columns 5, 16 and 27 contain the protected file identity. The format, length and description are display metadata. The CMS TYPE command receives only FN FT FM. The program resolves the absolute record against the original stem, so clipped display text never becomes a command operand.


```text
OUTPUT HEAD 1 2 76 COLOR(YELLOW),BGCOLOR(EXT-NAVY) CMS file actions
OUTPUT HELP 2 3 74 COLOR(WHITE) S Show identity   T Type file   Enter Submit
OUTPUT LISTPAGE 3 47 30 COLOR(TURQ)
OUTPUT MARK 4 2 1 COLOR(YELLOW) >
OUTPUT LISTSTATUS 20 3 74 COLOR(PALEGREEN)
OUTPUT KEYS 22 3 74 COLOR(PINK) PF3 Exit   PF7 Up   PF8 Down
KEY PF3 EXIT
KEY PF7 UP
KEY PF8 DOWN
KEY ENTER SELECT
)CONTROL LIST ITEM. 5 19
ROWHEADER FN 5 8 Filename
COLUMN FT 16 8 Filetype
COLUMN FM 27 3 Fm
COLUMN FMT 33 5 RECFM
COLUMN LEN 41 5 LRECL
COLUMN NOTE 49 28 Description
STYLE SELECT = COLOR(WHITE),USCORE
STYLE HEADER = COLOR(TURQ),USCORE
STYLE DATA FN = COLOR(PALEGREEN)
STYLE DATA NOTE = COLOR(YELLOW)
CURSOR 1
)REXX INIT
item.0 = 18
do i = 1 to item.0
  item.i.fn = 'DEMO' || i
  item.i.ft = 'DATA'
  item.i.fm = 'A'
  item.i.fmt = 'V'
  item.i.len = 80
  item.i.note = 'Training record' i
end
liststatus = 'Sample rows. T requires a matching file on A.'
)REXX SUBMIT
do j = 1 to listsel.0
  n = listsel.j
  op = listact.j
  spec = item.n.fn item.n.ft item.n.fm
    if op = 'S' then say 'Selected' spec
    if op = 'T' then do
      address CMS 'TYPE' spec
      savedrc = rc
      say 'TYPE' spec 'RC' savedrc
    end
    if op <> 'S' & op <> 'T' then say 'Unknown prefix' op
end
)ENDCONTROL
```


### ROWCMD EXEC A


```rexx
/* REXX */
call ListControl 'ROWCMD A'
exit 0
```


The panel defines 18 training records. Their RECFM and LRECL are illustrative. T calls CMS TYPE, S prints the identity, and other marks are rejected. There is no delete action. Enter without a mark can generate S automatically, so keep S harmless. Test two marks together and check the output follows screen order.

### Replace the sample data with a directory query

Replace the entire INIT body, keeping its section marker and the following SUBMIT marker. This version limits the search to DEMO* DATA A. The query returns file IDs. Leave FMT, LEN and NOTE blank or remove those columns unless you retrieve their actual metadata. Use a new stem or clear old values when reusing one.

```rexx
address CMS 'LISTFILE DEMO* DATA A' with output stem ids.
if rc <> 0 then exit rc
item.0 = ids.0
do i = 1 to ids.0
  item.i.fn = word(ids.i,1)
  item.i.ft = word(ids.i,2)
  item.i.fm = word(ids.i,3)
end
liststatus = item.0 'files'
```

A successful query with zero rows should set ITEM.0 to zero. A failed query must not display stale rows. Check each TYPE return code because a file may disappear or change between listing and submission. For a live list, validate any externally supplied identifier against the selected disk and the grammar of the target command.

### WIDECMD EXEC A

For a custom form without ListControl, you can also build the rows with ordinary fields. Prefer PREFIX for scrolling lists. The following complete EXEC creates four eight-character command fields. CMD1 maps to FILES.1, CMD2 to FILES.2 and so on. The identifier stored in KEYID selects the corresponding returned field. The loop executes only explicitly allowed words. Blank rows do nothing.


```rexx
/* REXX - Four full-word prefix fields on one screen */
address PANEL
'CLEAR'
'OUTPUT HEAD 1 3 74 COLOR(YELLOW) Command    Filename   Filetype   Mode'
if rc <> 0 then exit rc
do i = 1 to 4
  r = i + 2
  files.i.fn = 'DEMO' || i
  files.i.ft = 'DATA'
  files.i.fm = 'A'
  opt = 'COLOR(WHITE),USCORE,CAPS(IN)'
  if i = 1 then opt = opt || ',CURSOR'
  'FIELD CMD'i r 3 8 opt
  if rc <> 0 then exit rc
  'OUTPUT FN'i r '14 8 COLOR(PALEGREEN)' files.i.fn
  if rc <> 0 then exit rc
  'OUTPUT FT'i r '25 8 COLOR(TURQ)' files.i.ft
  if rc <> 0 then exit rc
  'OUTPUT FM'i r '36 2 COLOR(WHITE)' files.i.fm
  if rc <> 0 then exit rc
end
'TEXT 21 3 SHOW or TYPE in one or more rows. PF3 exits.'
'KEY PF3 EXIT'
'KEY ENTER APPLY'
'DISPLAY'
if rc <> 0 then exit rc
if aid <> 'ENTER' then exit 0
do i = 1 to 4
  keyid = 'CMD' || i
  op = translate(strip(field.keyid))
  spec = files.i.fn files.i.ft files.i.fm
  if op = 'SHOW' then say 'Selected' spec
  if op = 'TYPE' then do
    address CMS 'TYPE' spec
    savedrc = rc
    say 'TYPE' spec 'RC' savedrc
  end
  if op <> '' & op <> 'TYPE' & op <> 'SHOW' then say 'Rejected' op
end
exit 0
```


### Add paging to a wide prefix panel

1. Keep TOP and the data stem outside the display loop. Initialize TOP to 1. Set SIZE to the number of visible rows.
2. Before rendering each page, CLEAR the frame. For each visible slot I compute N = TOP + I − 1. Stop when N exceeds the record count. Save ROWMAP.I = N. Generate CMDi and protected values from FILES.N.
3. On PF7 subtract SIZE only if TOP is greater than SIZE. On PF8 add SIZE only if TOP + SIZE does not exceed the count. Rebuild the panel. Decide explicitly whether unsent commands are discarded or stored by absolute index.
4. Only on ENTER read CMDi and resolve N from ROWMAP.I. If you allow command arguments, split the verb from the rest and validate each argument separately. Never issue an arbitrary prefix with INTERPRET or a raw ADDRESS CMS.
5. On PF3 leave without processing pending rows. For any destructive extension use a second confirmation screen showing the complete identity and recheck it before execution.

### Native FILELIST conventions

The built-in FILELIST has its own wider prefix implementation. Its standard view reserves 28 positions and ALLDATES reserves seven. Custom panels do not inherit that implementation. The following describes the existing file manager. Treat modifying commands as reference examples only.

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

Use QUERY PF to check the current FILELIST profile. FILELIST and XEDIT have independent key maps. Do not bind erase to navigation keys. A custom list can handle PF5 after return using LISTPOS. Reject index zero and check the identity first. PF5 does not populate LISTSEL. automatically.

## Populate a list from another REXX environment

LSTGUEST PANEL A opens a transient handler. Install LSTFILL EXEC A on the same trusted disk. A caller can issue `call ListControl 'LSTGUEST A'`. Use ListItem inside the initialized control. Its three operands are the row number, declared column name and value.


```text
OUTPUT HEAD 1 2 78 COLOR(YELLOW),BGCOLOR(EXT-NAVY)  ESA390 / Guest list
OUTPUT LISTPAGE 2 50 28 COLOR(TURQ)
TEXT 3 3 Enter on a row or mark S. PF3 cancels.
OUTPUT LISTSTATUS 20 3 70 COLOR(YELLOW)
OUTPUT KEYS 22 3 74 COLOR(PINK) PF7 Up    PF8 Down    Enter Select    PF3 Exit
)CONTROL LIST ITEM. 5 19
ROWHEADER ID 5 8 Account
COLUMN CUSTOMER 16 36 Customer name
STYLE SELECT = COLOR(WHITE),USCORE
STYLE HEADER = COLOR(TURQ),USCORE
)REXX INIT
register environment LSTDATA REXX LSTFILL TRANSIENT
if rc <> 0 then exit rc
address LSTDATA 'FILL' with output stem rows.
if rc <> 0 then exit rc
item.0 = 0
do i = 1 to rows.0
  call ListItem i, 'ID', word(rows.i,1)
  call ListItem i, 'CUSTOMER', subword(rows.i,2)
end
liststatus = item.0 'records from ADDRESS LSTDATA'
)ENDCONTROL
```



```rexx
/* REXX - Transient ADDRESS handler. Return one row per SAY. */
parse upper arg request
if request <> 'FILL' then exit 16
do rec = 1 to 35
  say 'C' || rec 'Customer' rec
end
exit 0
```


## Guest language interfaces

This is an ESA390 extension for interactive CMS programs. See the `REXX-LISTS.md` and `HOST.md`. The first argument to LSTOPEN is the name of a trusted PANEL on disk A. The panel contains executable REXX running with the caller's authority. Do not execute untrusted panel or filler files.

### Try it

New starter labs contain the sample files. On an existing writable A disk, upload `CMS/LSTGUEST.PANEL`, `CMS/LSTFILL.EXEC` and the desired source files as TEXT, preferably V 120. Keep fixed-format Fortran and COBOL leading spaces. No PANELC step is required.

| Source | Compile | Execute |
|---|---|---|
| `CMS/LSTC.C` | CC LSTC A | CRUN LSTC A |
| `CMS/LSTPLI.PLI` | PLI LSTPLI A (BOTH | RUN LSTPLI |
| `CMS/LSTF77.FORTRAN` | FORTVS LSTF77 A | RUN LSTF77 |
| `CMS/LSTCOB.COBOL` | COBOL LSTCOB A | RUN LSTCOB |

Press PF8 and Enter to get ENTER and Customer 16. PF3 returns PF3 and an empty selection. Use S or another one-character action to mark individual rows. Submit marks before paging.

### Data flow

1. LSTOPEN runs a small CMS REXX driver calling ListControl for the named PANEL. It waits for the dialogue and discards any prior result.
2. The panel defines the stem, columns, headings, styles and data area. Its INIT registers LSTFILL as transient environment LSTDATA. ADDRESS LSTDATA 'FILL' WITH OUTPUT STEM ROWS. collects one line per SAY. The registration ends with the driver.
3. The sample treats word one as the ID and the remainder as the customer name. Replace the sample loop in LSTFILL EXEC to read real records. A nonzero handler RC stops this example before display.
4. Inside the panel use `call ListItem i, 'CUSTOMER', value`. The current control supplies the stem and allowed column names. A one-based row from 1 to 1000000 is required. Set ITEM.0 to zero before filling a fresh list. ListItem updates the count to the highest index written. Set all required fields in each row. Unknown columns are rejected. The panel may also assign the underlying stems directly.
5. The program can query the result repeatedly until the next open or program exit. The snapshot contains displayed data before any SUBMIT handler changes. GET reads declared cells and public metadata only. It cannot evaluate REXX expressions.

### Language interfaces

| Language | Open | Read |
|---|---|---|
| C90 | int rc = lstopen("LSTGUEST") | int rc = lstget("SELECTED.ID", buffer, capacity) |
| PL/I | RC = LSTOPEN('LSTGUEST') | VAL = LSTGET('SELECTED.ID') |
| Fortran 77 | CALL LSTOPEN('LSTGUEST',IRC) | CALL LSTGET('SELECTED.ID',VAL) |
| COBOL | CALL 'LSTOPEN' USING PNAME | CALL 'LSTGET' USING LKEY LVALUE |

Open returns zero for a completed dialogue, including cancellation. Check AID separately. A failed open clears prior data and returns a nonzero code, typically 8. COBOL uses RETURN-CODE. In Fortran use INTEGER for IRC and CHARACTER for text. In COBOL use PIC X fields passed by reference. Fixed-length text destinations follow normal padding and truncation rules. C requires a writable buffer and its true byte capacity including NUL. Insufficient capacity returns 34 without copying. Include esa390.h. This API is designed for the foreground CMS guest interpreter. No batch terminal is provided for MVS or VSE.

| GET key | Result |
|---|---|
| AID, STATUS | Submission key and LISTSTATUS text |
| COUNT, STEM, COLCOUNT | Record count, panel stem and number of columns |
| COLUMN.1 | First declared column name, ID in the example |
| 0.CUSTOMER | Column heading |
| 16.CUSTOMER | Full underlying value of row 16 |
| SELECTED | First selected absolute row number or zero |
| SELECTED.ID | ID of the first selection or empty text |
| LISTSEL.0 | Number of selected rows |
| LISTSEL.1, LISTACT.1 | First selected record number and action |

All keys are case-insensitive. GET returns text, including numeric results. Unknown keys and absent values return empty text. The examples share one panel and one filler. The integration test in `test/esa390/list_guest_test.clj` compiles and executes all four against a temporary CMS disk.

### LSTPUT — fill a panel directly

Use LSTPUT before LSTOPEN. Each key is a one-based row, a dot and a declared COLUMN or ROWHEADER name. The program does not need to know the stem. `CMS/PUTLIST.PANEL` uses CLIENTS. while `CMS/LSTGUEST.PANEL` uses ITEM. Both accept the same keys.

| Language | Example | Return code |
|---|---|---|
| C90 | `rc = lstput("1.ID", "A01");` | int result |
| PL/I | `RC = LSTPUT('1.ID', 'A01');` | numeric result |
| Fortran 77 | `CALL LSTPUT('1.ID','A01',IRC)` | INTEGER IRC |
| COBOL | `CALL 'LSTPUT' USING LKEY LVALUE.` | RETURN-CODE |

For COBOL, move the key and value into PIC X fields before the call. Fortran and COBOL discard trailing padding. Values retain mixed case. C uses NUL-terminated strings. Pass plain display text, never control characters.

1. Stage cells in any order. A later write to the same cell replaces the earlier value. This does not change the previous LSTGET result.
2. LSTOPEN consumes the staged values once, even on cancellation or failure. It checks column names before running INIT. The REXX filler may still populate other cells. Guest values override matching cells after INIT, before display. The final count is the higher of the filler count and the largest supplied row. Gaps appear as empty rows. No filler is required.
3. Read AID and SELECTED after opening. LSTGET('SELECTED.CUSTOMER') returns the selected text. Display width affects rendering only. Closing the guest program discards its pending data and previous result.

LSTPUT returns 0 when staged, 16 for malformed keys or control characters and 28 for capacity limits. Use rows 1 through 1000000, at most 4096 distinct cells, column names up to 80 characters and values up to 1024 characters. A valid key for an undeclared column is rejected at LSTOPEN because the panel is chosen there. Check both return codes. A failed open clears prior results.

### Direct input examples

Use PANELDEMO LIST on the local ES/9000 console after logging into CMS to add missing examples to A. It preserves existing members. Alternatively upload PUTLIST.PANEL and the desired source as TEXT. Press Tab once and Enter to select Grace Hopper.

| Sample | Compile | Run |
|---|---|---|
| `CMS/PUTC90.C` | CC PUTC90 A | CRUN PUTC90 A |
| `CMS/PUTPLI.PLI` | PLI PUTPLI A (BOTH | RUN PUTPLI |
| `CMS/PUTF77.FORTRAN` | FORTVS PUTF77 A | RUN PUTF77 |
| `CMS/PUTCOB.COBOL` | COBOL PUTCOB A | RUN PUTCOB |

To try a hybrid list, change PUTLIST to LSTGUEST in a sample, install LSTFILL EXEC and LSTGUEST PANEL, then recompile. Rows 1 and 2 come from the program, rows 3 through 35 from the transient REXX handler.

## Display a panel from CMS C

Use the foreground guest C runtime. The name is a CMS member name of up to eight characters. The runtime searches the accessed disks for PANEL source first. If no source exists, it looks for a compiled STREAM of the same name. Invalid source returns an error so that a stale stream cannot hide a source error.

```c
#include <esa390.h>
#include <stdio.h>
int main(void) {
    char *values[3];
    int i, rc = panel("BINARY", values, 3);
    if (rc != 0) return rc;
    for (i = 0; i < return_count(); ++i)
        printf("%s\n", values[i]);
    return 0;
}
```

Save as BINSHOW C A. Use `CMS/PAIR.PANEL` and an unused STREAM target.

```text
PANELC PAIR A AS BINARY A
CC BINSHOW A
CRUN BINSHOW A
```

The array starts at zero. Nonblank visible inputs are returned left to right, then top to bottom. Omitted and hidden values occupy no slots. Read return_count() before the next panel or EXEC. The guest owns the strings. RC 0 indicates a completed dialogue, not a particular AID. RC 8 indicates an unavailable panel or dialogue, RC 22 an invalid capacity, and RC 34 insufficient slots without a partial copy. See `RETURNS.md` and `CMS/SHOWPAIR.C`.

## Panel interface

Use cp/execute! for synchronous source or cp/launch! for a Future. Programs are single sections at address zero with a fresh CPU and storage. COPY PANEL defines the following private macros. R1 holds a byte address, R0 holds length or capacity. Reads return length in R0. R15 is zero on success. A short buffer raises an exception without consuming the reply.

| Macro | SVC | Operation |
|---|---:|---|
| PWRITE buffer,length | 248 | Write or erase/write stream |
| PPOLL buffer,length | 249 | Read modified, RC 4 if empty |
| PWAIT buffer,length | 245 | Wait for AID and consume modified data |
| PBUFFER buffer,length | 244 | Read all cells with SF attributes, preserving pending input. Allow 3843 bytes |
| SVC 246 | 246 | Stop program |

Use WCC keyboard restore and reset MDT when redisplaying. The terminal supports SBA, SF, IC, PT, RA, EUA, protected, hidden and numeric fields, Tab, arrows, backspace, Enter, Escape for Clear, F1–F12, Shift for PF13–24 and Alt+1–3 for PA. Read Modified returns AID, cursor address and SBA-delimited modified fields. PA and Clear have short replies. See terminal/parse-reply and examples/panel.asm. This is a local model 2 subset. See [field attributes](#field-attributes) for the extended options available in this release. Each blocking panel occupies a worker of the four-thread pool.

## Assembler ABI

COPY PANEL provides these emulator macros. Use the complete examples/client.asm for data declarations and branches.

```asm
         PLOAD FID,BUFFER,4096
         LTR 15,15
         BNZ DONE
         LA 1,BUFFER
         SVC 248
         PWAIT REPLY,256
         PKEY REPLY,ACTION,255
```

* PLOAD uses local SVC 247. R1 points at a nine-byte CP037 identifier, eight name bytes padded with blanks followed by one mode byte. For example DC CL9'CLIENT  A'. R2 points at the output buffer, R0 holds capacity. On success R0 returns the exact byte count for SVC 248. Application metadata stays out of the 3270 buffer. The key map belongs to this guest run.
* PWAIT uses SVC 245 and returns raw Read Modified data including the AID byte. Reserve enough space for all modified fields and addresses. A 4096-byte buffer covers the model 2 panel. The sample uses a smaller buffer for its two short fields.
* PKEY uses local SVC 252. R1 points to the AID byte, R2 to the action buffer and R0 holds capacity. It returns CP037 text of exactly R0 bytes without padding or terminator.
* PLOAD and PKEY set R15 to 0 on success, 4 for an unbound key, 8 for insufficient space with required length in R0, or 12 for a bad file or invalid input. Check return codes before using data. For a full application compare the command length and all bytes before dispatch.

## Calling ListControl from assembler

SVC 202 invokes guest CMS services. The raw panel macros above use different service numbers. Keep these conventions separate. See CMS/LSTASM.ASSEMBLE for the complete calling program.

### Registers at SVC 202

| Register | Caller supplies | On return |
|---|---|---|
| R0 | Address of the extended list for types 01, 03 and 0B. Use zero for ordinary type 00 calls if convenient. | Preserved |
| R1 | High byte is the hexadecimal call type. Low 24 bits address the PLIST. | Preserved |
| R2 | LSTGET destination byte address. WEBREQ also uses this register. | Preserved |
| R3 | LSTGET destination capacity in bytes, 1 through 65536. WEBREQ also uses this register. | Preserved |
| R4–R11 | Caller data | Preserved |
| R12 | The examples use it as an assembler base register. | Preserved |
| R13 | No caller save area required by the command bridge. | Preserved |
| R14 | The instruction following SVC determines continuation. | Preserved |
| R15 | No input required. | Signed return code |

Keep the SVC instruction and PLIST below 16 MiB. For example, X'01000100'
selects type 01 with a PLIST at X'100'. The high byte is a flag, separate
from the address. To set it, load the address into R1, then OR the register
with a fullword containing X'01000000'.

The IBM **callee** frame has a different purpose. A linked program can
receive the EPLIST in R0, PLIST in R1, an applicable SCBLOCK in R2,
entry address in R12 and R15, USERSAVE in R13 and return linkage in R14.
R3–R11 have no general input contract. See `CMS.md`.
The emulator can inspect an existing frame. The command bridge does not
build a CMS nucleus save area for a Java or Clojure service.

### Parameters and return

Use EBCDIC in guest storage. Each command token occupies exactly eight
bytes, padded on the right with blanks. Terminate the list with eight FF
bytes. The default scan limit is 256 slots including the fence. A simple
request is shown below.

```asm
         LA 1,PLIST
         SVC 202
         DC AL4(ERROR)
         SVC 246
ERROR    LR 4,15
         SVC 246
PLIST    DC CL8'EXEC'
         DC CL8'LSTCODE'
         DC CL8'7'
         DC X'FFFFFFFFFFFFFFFF'
```

The optional inline fullword has a zero high byte. Success skips it.
An error branches to its address. AL4(1) continues after the word for
either result. Without an inline word the next instruction runs.
Test R15 explicitly if needed. A malformed address, missing fence or
illegal immediate call can raise a guest error before dispatch.

For longer data use an EPLIST. Each entry is one big-endian fullword.

| Offset | IBM field | Meaning |
|---:|---|---|
| 0 | EPLCMD | Address of the command text |
| 4 | EPLARGBG | Address of the first argument byte |
| 8 | EPLARGND | Address immediately after the last argument byte |
| 12 | EPLUWORD | User word, zero in this example |

The command name comes from the first PLIST token. The argument span
overrides the remaining tokens. This preserves long field names and case
at the interface. Each called command can still parse or trim its operands.
A single span is limited to 65536 bytes. Do not include an FF fence in
the argument span. LSTASM shows both representations in one program.

### List extensions

| Operation | Operand text | Effect |
|---|---|---|
| LSTPUT | `1.ID A01` | Stage a row and column. The first space separates the key from the value. |
| LSTPUT | `1.CUSTOMER Ada Lovelace` | Use an EPLIST for the long key. |
| LSTOPEN | `PUTLIST` | Consume pending cells and run the panel control with the user's permissions. |
| LSTOPEN | `LSTGUEST` | Run the `CMS/LSTFILL.EXEC` through the `CMS/LSTGUEST.PANEL`. |
| LSTGET | `AID`, `COUNT`, `SELECTED`, `SELECTED.CUSTOMER` | Copy the latest value into R2's buffer. Use an EPLIST for keys longer than eight characters. |

LSTGET pads to R3 bytes with EBCDIC blanks. No NUL is appended.
An unavailable key gives blanks. An invalid or short buffer gives RC 28
and leaves storage unchanged. Keep it separate from executable code and
the current parameter lists. An open consumes all cells and clears
previous results even when it fails. Each RUN owns its list state.
Only run trusted panels, since their embedded REXX executes with your
authority. See `LIST-GUEST.md`.

## Change the VM logon screen for all users

Sign on as MAIN with operator delegation. Keep this session open while testing. Create a working copy on a writable CMS disk using an unused name.

```text
LOGINPANEL NEW SITE A1
```

Edit the template in XEDIT and issue `FILE` to save and close it. For later changes use `LOGINPANEL EDIT SITE A1`. A minimal complete replacement is shown below.

```panel
TITLE 2 4 ESA/390 VM Logon
TEXT 6 4 User ID
FIELD USER 6 18 8 CURSOR,COLOR(TURQ),OUTLINE(BOX)
TEXT 9 4 Password
FIELD PASS 9 18 54 HIDDEN,COLOR(WHITE),OUTLINE(BOX)
TEXT 13 4 Press Enter to sign on
```

Keep exactly two editable fields. USER must be visible, eight cells wide and have CURSOR. PASS must be HIDDEN, 12–54 cells wide and have no CAPS attribute, even CAPS(OFF). Both inputs must start empty and cannot be NUMERIC. Omit all KEY bindings. Use protected labels for additional content.

Preview with dummy input. After checking the layout, publish the validated source to CP.

```text
LOGINPANEL PREVIEW SITE A1
MSG OPERATOR SET LOGIN SCREEN TO SITE PANEL A1
```

Open a new VM guest window to verify the result. CP stores a snapshot across restarts for all subsequent VM guest windows. Existing windows keep their current screen. Repeat preview and publication after each edit. The separate second-stage TSO sign-on, password dialogs and host console are outside this setting. To restore the packaged `CMS/panels/VMLOGIN.PANEL`, issue the following command.

```text
MSG OPERATOR SET LOGIN SCREEN TO DEFAULT
```

See `CMS-GRID.md`, `src/esa390/login.clj` and `XEDIT.md`.

## Verification and diagnosis

Run on a temporary test disk. The supplied examples need foreground 3270 input. A plain terminal cannot demonstrate the Swing color and outline rendering.

| Test | Expected result |
|---|---|
| NUMERIC,REQUIRED,FILL with width 6 | Reject letters, block Enter on a short entry, accept 001234 with leading zeros |
| Cancel an incomplete numeric form | PF3 returns without Enter validation |
| Unbound key | AID identifies the key and PANEL.COMMAND is empty |
| COL 5 width 8 followed by COL 14 | Attribute collision. Move the second independent field to 15 |
| 0 rows, Enter | LISTSEL.0 is 0. SUBMIT must tolerate it |
| 15 rows on lines 5–19 | PF8 stays on the page |
| 16 rows, PF8, Enter | LISTTOP 16, selected absolute index 16 |
| Marks on two rows | Two index/action pairs in screen order |
| Mark, then PF8 before Enter | Previous marks do not carry to the next page |
| PF3 from a list control | No SUBMIT |
| Static STREAM reload | Replaces unsaved in-memory changes |
| WIDECMD with unknown input | Reject without issuing a CMS command |

### Checks run for this handbook

In 0.83.3 the dedicated prefix regression tests two submitted commands, CMS TYPE, unknown verbs, disallowed arguments, PF3, page navigation, reordered full-length operands despite clipped screen fields, invalid widths, collisions and unknown operand names.

On ESA/390 0.83.2 a disposable CMS 191 disk and scripted 3270 driver exercised ROWCMD. PF8 and Enter selected DEMO16 DATA A. T printed Hello from DEMO1 DATA A with RC 0. X produced Unknown prefix X. PF3 produced no output. The live directory variant matched DEMO1 DATA A and TYPE returned RC 0. WIDECMD passed SHOW, TYPE, unknown-command and PF3 checks. The panel and STREAM test namespaces passed 11 tests with 474 assertions and no failures or errors. The wide paging extension is a design exercise. The cross-system examples are reference material and were not all rerun for this handbook.

Run the two test namespaces from the extracted project root with JDK 21.

```sh
java -Djava.awt.headless=true -cp 'ESA390-0.83.3.jar:test:CICS/test' clojure.main -e "(require 'esa390.panel-test 'esa390.stream-test) (clojure.test/run-tests 'esa390.panel-test 'esa390.stream-test) (shutdown-agents)"
```

### Troubleshooting

| Symptom | Check first |
|---|---|
| A section marker is rejected | Use ListControl with PANEL source. Start )CONTROL at column one and close it with )ENDCONTROL |
| Empty column | Check stem.0, tail spelling and accidental assignment to a tail name |
| Unexpected record | Use LISTSEL.j for marks and LISTPOS for cursor-only keys. Never use screen row as absolute index |
| Old label after SET | DISPLAY without a filename. Reloading fetches the saved version |
| Missing heading or style | Reserve the heading row, allow two blank columns and check for a tight combined field |
| PF7 appears to do nothing | Check first-page boundary and AUTO versus MANUAL |
| Terminal waits indefinitely | Supply a terminal driver or foreground session. PWAIT is blocking |
| Broken statement | Check record length and accidental wrapping on upload |
| Password appears in output | Do not print FIELD. values indiscriminately. HIDDEN only masks the display |

### Project sources

This edition integrates PANELS.md, PANEL-COMPILE.md, PANEL-STREAM.md, PANEL-ATTRIBUTES.md, REXX-LISTS.md, LIST-GUEST.md and relevant sections of SVC202.md and FILELIST.md. The implementation is in src/esa390/panel_stream.clj, attributes3270.clj, subsystem3270.clj, rexx/panel.clj and rexx/lists.clj. Additional tests cover CICS and ISPF in test/esa390/cics_install_test.clj and test/esa390/ispf_test.clj.

## Color reference

Use the same names for foreground and background, for example `COLOR(White),BGCOLOR(EXT-MIDNIGHT)`. Names ignore case. The additional spellings **TURQUOISE**, **GRAY** and **PALETURQUOISE** mean TURQ, GREY and PALETURQ respectively. Keep the EXT- prefix for extended names. BLUE and EXT-BLUE are different colors.

Decimal indexes 0–255 select the local palette. Standard names use bytes F0–FF. Numeric indexes 0–15 select the same RGB values with a different stream encoding. RGB hex values describe the renderer and cannot be used as option arguments. See the `COLORS.html` and `COLORS.md`.

| Index | Symbol | RGB | 3270 byte |
|---:|---|---|---|
| 0 | NEUTRALBLACK | #061312 | F0 |
| 1 | BLUE | #508AFF | F1 |
| 2 | RED | #FF5353 | F2 |
| 3 | PINK | #FF78CC | F3 |
| 4 | GREEN | #51E588 | F4 |
| 5 | TURQ | #49E5E9 | F5 |
| 6 | YELLOW | #FFDF55 | F6 |
| 7 | NEUTRAL | #F2F7FA | F7 |
| 8 | BLACK | #000000 | F8 |
| 9 | DEEPBLUE | #1648C0 | F9 |
| 10 | ORANGE | #FF9430 | FA |
| 11 | PURPLE | #AC60EB | FB |
| 12 | PALEGREEN | #ABFFC0 | FC |
| 13 | PALETURQ | #B9FFFF | FD |
| 14 | GREY | #969DA4 | FE |
| 15 | WHITE | #FFFFFF | FF |
| 16 | EXT-BLACK | #000000 | EXT |
| 17 | EXT-MIDNIGHT | #00005F | EXT |
| 18 | EXT-NAVY | #000087 | EXT |
| 19 | EXT-COBALT | #0000AF | EXT |
| 20 | EXT-ROYALBLUE | #0000D7 | EXT |
| 21 | EXT-BLUE | #0000FF | EXT |
| 22 | EXT-DARKGREEN | #005F00 | EXT |
| 23 | EXT-TEAL | #005F5F | EXT |
| 24 | EXT-OCEAN | #005F87 | EXT |
| 25 | EXT-SEABLUE | #005FAF | EXT |
| 26 | EXT-AZURE | #005FD7 | EXT |
| 27 | EXT-DEEPSKY | #005FFF | EXT |
| 28 | EXT-PINE | #008700 | EXT |
| 29 | EXT-SEAGREEN | #00875F | EXT |
| 30 | EXT-DARKCYAN | #008787 | EXT |
| 31 | EXT-LAGOON | #0087AF | EXT |
| 32 | EXT-CERULEAN | #0087D7 | EXT |
| 33 | EXT-SKYBLUE | #0087FF | EXT |
| 34 | EXT-EMERALD | #00AF00 | EXT |
| 35 | EXT-JADE | #00AF5F | EXT |
| 36 | EXT-MARINE | #00AF87 | EXT |
| 37 | EXT-TURQUOISE | #00AFAF | EXT |
| 38 | EXT-PACIFIC | #00AFD7 | EXT |
| 39 | EXT-DODGERBLUE | #00AFFF | EXT |
| 40 | EXT-LIMEGREEN | #00D700 | EXT |
| 41 | EXT-SPRINGGREEN | #00D75F | EXT |
| 42 | EXT-MINTGREEN | #00D787 | EXT |
| 43 | EXT-AQUAMARINE | #00D7AF | EXT |
| 44 | EXT-DARKTURQ | #00D7D7 | EXT |
| 45 | EXT-SKY | #00D7FF | EXT |
| 46 | EXT-LIME | #00FF00 | EXT |
| 47 | EXT-NEONSPRING | #00FF5F | EXT |
| 48 | EXT-SPRING | #00FF87 | EXT |
| 49 | EXT-MINT | #00FFAF | EXT |
| 50 | EXT-AQUA | #00FFD7 | EXT |
| 51 | EXT-CYAN | #00FFFF | EXT |
| 52 | EXT-MAROON | #5F0000 | EXT |
| 53 | EXT-INDIGO | #5F005F | EXT |
| 54 | EXT-GRAPE | #5F0087 | EXT |
| 55 | EXT-PURPLE | #5F00AF | EXT |
| 56 | EXT-VIOLET | #5F00D7 | EXT |
| 57 | EXT-ELECTRICVIOLET | #5F00FF | EXT |
| 58 | EXT-MOSS | #5F5F00 | EXT |
| 59 | EXT-CHARCOAL | #5F5F5F | EXT |
| 60 | EXT-SLATE | #5F5F87 | EXT |
| 61 | EXT-SLATEBLUE | #5F5FAF | EXT |
| 62 | EXT-IRIS | #5F5FD7 | EXT |
| 63 | EXT-CORNFLOWER | #5F5FFF | EXT |
| 64 | EXT-FERN | #5F8700 | EXT |
| 65 | EXT-EUCALYPTUS | #5F875F | EXT |
| 66 | EXT-STEEL | #5F8787 | EXT |
| 67 | EXT-STEELBLUE | #5F87AF | EXT |
| 68 | EXT-AIRBLUE | #5F87D7 | EXT |
| 69 | EXT-LIGHTSKY | #5F87FF | EXT |
| 70 | EXT-MEADOW | #5FAF00 | EXT |
| 71 | EXT-SEAWEED | #5FAF5F | EXT |
| 72 | EXT-CADET | #5FAF87 | EXT |
| 73 | EXT-CADETBLUE | #5FAFAF | EXT |
| 74 | EXT-GLACIER | #5FAFD7 | EXT |
| 75 | EXT-MAYABLUE | #5FAFFF | EXT |
| 76 | EXT-LEAF | #5FD700 | EXT |
| 77 | EXT-LIGHTSEA | #5FD75F | EXT |
| 78 | EXT-MEDIUMSEA | #5FD787 | EXT |
| 79 | EXT-PALETURQ | #5FD7AF | EXT |
| 80 | EXT-TURQ | #5FD7D7 | EXT |
| 81 | EXT-LIGHTCYAN | #5FD7FF | EXT |
| 82 | EXT-CHARTREUSE | #5FFF00 | EXT |
| 83 | EXT-LIGHTGREEN | #5FFF5F | EXT |
| 84 | EXT-PALESPRING | #5FFF87 | EXT |
| 85 | EXT-LIGHTMINT | #5FFFAF | EXT |
| 86 | EXT-PALEAQUA | #5FFFD7 | EXT |
| 87 | EXT-ICE | #5FFFFF | EXT |
| 88 | EXT-DARKRED | #870000 | EXT |
| 89 | EXT-PLUM | #87005F | EXT |
| 90 | EXT-DARKMAGENTA | #870087 | EXT |
| 91 | EXT-DARKVIOLET | #8700AF | EXT |
| 92 | EXT-DEEPPURPLE | #8700D7 | EXT |
| 93 | EXT-BLUEVIOLET | #8700FF | EXT |
| 94 | EXT-BROWN | #875F00 | EXT |
| 95 | EXT-ROSEWOOD | #875F5F | EXT |
| 96 | EXT-MAUVE | #875F87 | EXT |
| 97 | EXT-AMETHYST | #875FAF | EXT |
| 98 | EXT-LAVENDERBLUE | #875FD7 | EXT |
| 99 | EXT-MEDIUMPURPLE | #875FFF | EXT |
| 100 | EXT-OLIVE | #878700 | EXT |
| 101 | EXT-KHAKI | #87875F | EXT |
| 102 | EXT-DIMGREY | #878787 | EXT |
| 103 | EXT-BLUEGREY | #8787AF | EXT |
| 104 | EXT-PERIWINKLE | #8787D7 | EXT |
| 105 | EXT-LIGHTSTEEL | #8787FF | EXT |
| 106 | EXT-APPLE | #87AF00 | EXT |
| 107 | EXT-SAGE | #87AF5F | EXT |
| 108 | EXT-CELADON | #87AF87 | EXT |
| 109 | EXT-PEWTER | #87AFAF | EXT |
| 110 | EXT-FOG | #87AFD7 | EXT |
| 111 | EXT-BABYBLUE | #87AFFF | EXT |
| 112 | EXT-GRASS | #87D700 | EXT |
| 113 | EXT-PALEGREEN | #87D75F | EXT |
| 114 | EXT-LIGHTSAGE | #87D787 | EXT |
| 115 | EXT-SEAFOAM | #87D7AF | EXT |
| 116 | EXT-POWDERBLUE | #87D7D7 | EXT |
| 117 | EXT-LIGHTSKYBLUE | #87D7FF | EXT |
| 118 | EXT-GREENYELLOW | #87FF00 | EXT |
| 119 | EXT-TEAGREEN | #87FF5F | EXT |
| 120 | EXT-HONEYDEW | #87FF87 | EXT |
| 121 | EXT-PALEMINT | #87FFAF | EXT |
| 122 | EXT-MINTCREAM | #87FFD7 | EXT |
| 123 | EXT-PALECYAN | #87FFFF | EXT |
| 124 | EXT-FIREBRICK | #AF0000 | EXT |
| 125 | EXT-BURGUNDY | #AF005F | EXT |
| 126 | EXT-BERRY | #AF0087 | EXT |
| 127 | EXT-MAGENTA | #AF00AF | EXT |
| 128 | EXT-PURPLEHEART | #AF00D7 | EXT |
| 129 | EXT-ELECTRICPURPLE | #AF00FF | EXT |
| 130 | EXT-RUST | #AF5F00 | EXT |
| 131 | EXT-INDIANRED | #AF5F5F | EXT |
| 132 | EXT-RASPBERRY | #AF5F87 | EXT |
| 133 | EXT-ORCHID | #AF5FAF | EXT |
| 134 | EXT-MEDIUMORCHID | #AF5FD7 | EXT |
| 135 | EXT-LILAC | #AF5FFF | EXT |
| 136 | EXT-OCHRE | #AF8700 | EXT |
| 137 | EXT-CAMEL | #AF875F | EXT |
| 138 | EXT-DUSTYROSE | #AF8787 | EXT |
| 139 | EXT-HEATHER | #AF87AF | EXT |
| 140 | EXT-WISTERIA | #AF87D7 | EXT |
| 141 | EXT-LAVENDER | #AF87FF | EXT |
| 142 | EXT-OLIVEGREEN | #AFAF00 | EXT |
| 143 | EXT-DARKKHAKI | #AFAF5F | EXT |
| 144 | EXT-SANDSTONE | #AFAF87 | EXT |
| 145 | EXT-SILVER | #AFAFAF | EXT |
| 146 | EXT-LAVENDERGREY | #AFAFD7 | EXT |
| 147 | EXT-LIGHTLAVENDER | #AFAFFF | EXT |
| 148 | EXT-YELLOWGREEN | #AFD700 | EXT |
| 149 | EXT-PISTACHIO | #AFD75F | EXT |
| 150 | EXT-LIGHTMOSS | #AFD787 | EXT |
| 151 | EXT-AQUAMIST | #AFD7AF | EXT |
| 152 | EXT-POWDER | #AFD7D7 | EXT |
| 153 | EXT-ICEBLUE | #AFD7FF | EXT |
| 154 | EXT-PEAR | #AFFF00 | EXT |
| 155 | EXT-LIGHTLIME | #AFFF5F | EXT |
| 156 | EXT-LIGHTPISTACHIO | #AFFF87 | EXT |
| 157 | EXT-PALEJADE | #AFFFAF | EXT |
| 158 | EXT-CELADONMIST | #AFFFD7 | EXT |
| 159 | EXT-LIGHTAQUA | #AFFFFF | EXT |
| 160 | EXT-CRIMSON | #D70000 | EXT |
| 161 | EXT-RUBY | #D7005F | EXT |
| 162 | EXT-DEEPPINK | #D70087 | EXT |
| 163 | EXT-FUCHSIAROSE | #D700AF | EXT |
| 164 | EXT-DARKFUCHSIA | #D700D7 | EXT |
| 165 | EXT-FUCHSIA | #D700FF | EXT |
| 166 | EXT-CHOCOLATE | #D75F00 | EXT |
| 167 | EXT-TOMATO | #D75F5F | EXT |
| 168 | EXT-ROSE | #D75F87 | EXT |
| 169 | EXT-HOTPINK | #D75FAF | EXT |
| 170 | EXT-ORCHIDPINK | #D75FD7 | EXT |
| 171 | EXT-HELIOTROPE | #D75FFF | EXT |
| 172 | EXT-AMBER | #D78700 | EXT |
| 173 | EXT-TERRACOTTA | #D7875F | EXT |
| 174 | EXT-SALMON | #D78787 | EXT |
| 175 | EXT-BLUSH | #D787AF | EXT |
| 176 | EXT-PLUMPINK | #D787D7 | EXT |
| 177 | EXT-LIGHTORCHID | #D787FF | EXT |
| 178 | EXT-GOLDENROD | #D7AF00 | EXT |
| 179 | EXT-TAN | #D7AF5F | EXT |
| 180 | EXT-PEACH | #D7AF87 | EXT |
| 181 | EXT-DUSTYPINK | #D7AFAF | EXT |
| 182 | EXT-THISTLE | #D7AFD7 | EXT |
| 183 | EXT-PALERLILAC | #D7AFFF | EXT |
| 184 | EXT-MUSTARD | #D7D700 | EXT |
| 185 | EXT-KHAKILIGHT | #D7D75F | EXT |
| 186 | EXT-WHEAT | #D7D787 | EXT |
| 187 | EXT-LINEN | #D7D7AF | EXT |
| 188 | EXT-LIGHTGREY | #D7D7D7 | EXT |
| 189 | EXT-ALICEBLUE | #D7D7FF | EXT |
| 190 | EXT-CITRON | #D7FF00 | EXT |
| 191 | EXT-PALELIME | #D7FF5F | EXT |
| 192 | EXT-PALEYELLOWGREEN | #D7FF87 | EXT |
| 193 | EXT-VANILLAMINT | #D7FFAF | EXT |
| 194 | EXT-HONEY | #D7FFD7 | EXT |
| 195 | EXT-FROST | #D7FFFF | EXT |
| 196 | EXT-RED | #FF0000 | EXT |
| 197 | EXT-CHERRY | #FF005F | EXT |
| 198 | EXT-ROSEPINK | #FF0087 | EXT |
| 199 | EXT-SHOCKINGPINK | #FF00AF | EXT |
| 200 | EXT-NEONPINK | #FF00D7 | EXT |
| 201 | EXT-MAGENTABRIGHT | #FF00FF | EXT |
| 202 | EXT-ORANGERED | #FF5F00 | EXT |
| 203 | EXT-CORALRED | #FF5F5F | EXT |
| 204 | EXT-WATERMELON | #FF5F87 | EXT |
| 205 | EXT-HOTROSE | #FF5FAF | EXT |
| 206 | EXT-NEONROSE | #FF5FD7 | EXT |
| 207 | EXT-PINKVIOLET | #FF5FFF | EXT |
| 208 | EXT-DARKORANGE | #FF8700 | EXT |
| 209 | EXT-CORAL | #FF875F | EXT |
| 210 | EXT-LIGHTCORAL | #FF8787 | EXT |
| 211 | EXT-CANDY | #FF87AF | EXT |
| 212 | EXT-PINKORCHID | #FF87D7 | EXT |
| 213 | EXT-LILACPINK | #FF87FF | EXT |
| 214 | EXT-ORANGE | #FFAF00 | EXT |
| 215 | EXT-APRICOT | #FFAF5F | EXT |
| 216 | EXT-LIGHTSALMON | #FFAF87 | EXT |
| 217 | EXT-LIGHTROSE | #FFAFAF | EXT |
| 218 | EXT-PINK | #FFAFD7 | EXT |
| 219 | EXT-PALEPINK | #FFAFFF | EXT |
| 220 | EXT-GOLD | #FFD700 | EXT |
| 221 | EXT-LIGHTGOLD | #FFD75F | EXT |
| 222 | EXT-SAND | #FFD787 | EXT |
| 223 | EXT-PEACHPUFF | #FFD7AF | EXT |
| 224 | EXT-MISTYROSE | #FFD7D7 | EXT |
| 225 | EXT-LAVENDERBLUSH | #FFD7FF | EXT |
| 226 | EXT-YELLOW | #FFFF00 | EXT |
| 227 | EXT-LEMON | #FFFF5F | EXT |
| 228 | EXT-CANARY | #FFFF87 | EXT |
| 229 | EXT-PALEYELLOW | #FFFFAF | EXT |
| 230 | EXT-CREAM | #FFFFD7 | EXT |
| 231 | EXT-WHITE | #FFFFFF | EXT |
| 232 | EXT-GREY-01 | #080808 | EXT |
| 233 | EXT-GREY-02 | #121212 | EXT |
| 234 | EXT-GREY-03 | #1C1C1C | EXT |
| 235 | EXT-GREY-04 | #262626 | EXT |
| 236 | EXT-GREY-05 | #303030 | EXT |
| 237 | EXT-GREY-06 | #3A3A3A | EXT |
| 238 | EXT-GREY-07 | #444444 | EXT |
| 239 | EXT-GREY-08 | #4E4E4E | EXT |
| 240 | EXT-GREY-09 | #585858 | EXT |
| 241 | EXT-GREY-10 | #626262 | EXT |
| 242 | EXT-GREY-11 | #6C6C6C | EXT |
| 243 | EXT-GREY-12 | #767676 | EXT |
| 244 | EXT-GREY-13 | #808080 | EXT |
| 245 | EXT-GREY-14 | #8A8A8A | EXT |
| 246 | EXT-GREY-15 | #949494 | EXT |
| 247 | EXT-GREY-16 | #9E9E9E | EXT |
| 248 | EXT-GREY-17 | #A8A8A8 | EXT |
| 249 | EXT-GREY-18 | #B2B2B2 | EXT |
| 250 | EXT-GREY-19 | #BCBCBC | EXT |
| 251 | EXT-GREY-20 | #C6C6C6 | EXT |
| 252 | EXT-GREY-21 | #D0D0D0 | EXT |
| 253 | EXT-GREY-22 | #DADADA | EXT |
| 254 | EXT-GREY-23 | #E4E4E4 | EXT |
| 255 | EXT-GREY-24 | #EEEEEE | EXT |

[ESA/390 0.83.3 installation and release notes](README-0.83.3.md)
