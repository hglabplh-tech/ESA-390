# ESA/390 0.83.3 · 3270 panel definitions

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

[REXX list built-ins](REXX-LISTS.md) — ListInit, ListColumn, ListStyle, ListDisplay, ListUp, ListDown, ListCursor and ListSelect support colors, underlining, PF7/PF8, multiple selections and mixed file-based panels.
[ListControl and ListHeading](REXX-LISTS.md#file-defined-list-control-and-equivalent-exec) support an explicit REXX-enabled control or a layout built entirely by an EXEC.


[REXX stems](#rexx-panel-results) · [Global logon](#change-the-vm-logon-screen-for-all-users) · [Example](#complete-example) · [Grammar](#source-grammar) · [Attributes](#field-attributes) · [HILITE](#hilite-and-outline) · [CAPS](#caps-and-mixed-case) · [NUMERIC](#numeric-and-validation) · [Keys](#key-bindings) · [All 256 colors](#color-reference) · [Assembler](#panel-interface)
[Compile panels under CMS, VSE/CICS and MVS](PANEL-COMPILE.md)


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

`PANELC` validates the source and replaces the target STREAM. Use `PANELC DEMO A AS COPY B` to choose another target. `PANELD` creates source and refuses to overwrite an existing PANEL. The default mode is A. Reconstructed source expands styles, normalizes options and omits comments. For a working caller see [CLIENT.PANEL](CMS/CLIENT.PANEL), [CLIENT.EXEC](CMS/CLIENT.EXEC) and [PANEL and STREAM](PANEL-STREAM.md).

## Source grammar

Each line below describes one source record. Uppercase words and parentheses are literal. Lowercase names are placeholders. Brackets mean optional, braces mean repetition and a vertical bar separates alternatives. Omit these notation marks in source.

```text
* comment
TITLE row col text
TEXT row col text
OPT ACTDATE | OPT NOACTDATE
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
- `)BODY` resumes body parsing. `)END` is an optional marker. It neither stops parsing nor exits attribute mode. Runtime commands such as REXX `ADDRESS PANEL`, `SHOW` and `DISPLAY` belong in the caller. See [REXX](REXX-3270.md) and [return data](RETURNS.md).

```panel
ATTR NOTICE COLOR(EXT-ORANGE),BRIGHT
OUTPUT INFO 1 3 28 ATTR(NOTICE) Ready for input
FIELD COMMENT 3 3 40 - Mixed Case
FIELD EMPTY 5 3 20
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

For multiple selections enter S and B in the first two marks on the same page before pressing Enter. Commit marks before paging. See [ListStyle and selection details](REXX-LISTS.md).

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

Save as BINSHOW C A. Use [PAIR.PANEL](CMS/PAIR.PANEL) and an unused STREAM target.

```text
PANELC PAIR A AS BINARY A
CC BINSHOW A
CRUN BINSHOW A
```

The array starts at zero. Nonblank visible inputs are returned left to right, then top to bottom. Omitted and hidden values occupy no slots. Read return_count() before the next panel or EXEC. The guest owns the strings. RC 0 indicates a completed dialogue, not a particular AID. RC 8 indicates an unavailable panel or dialogue, RC 22 an invalid capacity, and RC 34 insufficient slots without a partial copy. See [return conventions](RETURNS.md) and [SHOWPAIR.C](CMS/SHOWPAIR.C).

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

See [GETPAIR.EXEC](CMS/GETPAIR.EXEC) and [panel returns](RETURNS.md).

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

Open a new VM guest window to verify the result. CP stores a snapshot across restarts for all subsequent VM guest windows. Existing windows keep their current screen. Repeat preview and publication after each edit. The separate second-stage TSO sign-on, password dialogs and host console are outside this setting. To restore the packaged [VMLOGIN.PANEL](CMS/panels/VMLOGIN.PANEL), issue the following command.

```text
MSG OPERATOR SET LOGIN SCREEN TO DEFAULT
```

See [CMS grid](CMS-GRID.md), [logon validation](src/esa390/login.clj) and [XEDIT keyboard controls](XEDIT.md).

## Color reference

Use the same names for foreground and background, for example `COLOR(White),BGCOLOR(EXT-MIDNIGHT)`. Names ignore case. The additional spellings **TURQUOISE**, **GRAY** and **PALETURQUOISE** mean TURQ, GREY and PALETURQ respectively. Keep the EXT- prefix for extended names. BLUE and EXT-BLUE are different colors.

Decimal indexes 0–255 select the local palette. Standard names use bytes F0–FF. Numeric indexes 0–15 select the same RGB values with a different stream encoding. RGB hex values describe the renderer and cannot be used as option arguments. See the [color preview](COLORS.html) and [color notes](COLORS.md).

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

## Implementation references

[Source parser](src/esa390/panel_stream.clj) · [Attribute parser](src/esa390/attributes3270.clj) · [Terminal](src/esa390/subsystem3270.clj) · [Extended attributes](PANEL-ATTRIBUTES.md)

## CP, CMS, 3270 and HFP · 0.12.0

From the project directory with JDK 17+ run `sh build-java.sh` then `clojure -M -m esa390.console cp-home`. This is the trusted local administration console. Do not expose it as a guest shell. Fresh directories include OPERATOR and MAIN. For older directories use INSTALL DEFAULTS once at the trusted prompt. The command refuses existing names. Both logins are disabled until provisioned. Use separate passwords of 12 to 512 characters at the hidden prompts.

```text
PASSWORD OPERATOR
PASSWORD MAIN
LOGIN MAIN
QUERY SYSTEM
CP MSG OPERATOR CREATE USER TEST 64K
MSG OPERATOR QUERY USERS
RUNASM examples/operator.asm
RECEIVE MSG
PANEL
```

The example displays the session's 24 by 80 screen. Enter a name, press Enter to redisplay and PF3 to exit. If closed prematurely, use SCREEN GUEST to reconnect to a waiting program. Use RUNASM examples/fortran.asm to calculate 1.5 × 4 + 2 × 5 − 3 × 2 in FPR0. RUNASM is synchronous and PANEL starts a worker. Both take a local path at the trusted console only. Use LOGIN with passwords, not the legacy passwordless LOGON. MAIN runs the built-in CMS command environment. The VM/370 IPL is a separate workflow.

OPERATOR holds all implemented CP administrative rights. MAIN has equivalent command authority via the built-in synchronous OPERATOR service even without an interactive OPERATOR login. Its MSG body is an administrative command. Result and RC are returned directly and queued for RECEIVE MSG. MAIN has the predefined delegation. Other users may receive explicit transport and command grants as described in [Privileges](PRIVILEGES.md). Without transport authority ordinary users send text to a logged-on OPERATOR. SMSG and NOTE do not execute. Trust MAIN programs as administrator code. SVC 202 can issue these commands via eight-byte Cp037 tokens terminated by eight FF bytes. The operator service implements QUERY USER id, QUERY DIRECTORY [id] (ESA390 extension), QUERY USERS, QUERY NAMES, QUERY TIME, CREATE USER, CHANGE USER, DROP USER, SET PRIVILEGE, ASSIGN DISK, DROP DISK, LINK DISK, DETACH DISK and FORCE id or FORCE USER id. FORCE revokes a live session and wakes blocked reads, discarding unsaved guest state. Directory data survives. It does not synchronously kill running JVM threads. This is a local subset of CP.

## Panel interface

Use cp/execute! for synchronous source or cp/launch! for a Future. Programs are single sections at address zero with a fresh CPU and storage. COPY PANEL defines the following private macros. R1 holds a byte address, R0 holds length or capacity. Reads return length in R0. R15 is zero on success. A short buffer raises an exception without consuming the reply.

| Macro | SVC | Operation |
|---|---:|---|
| PWRITE buffer,length | 248 | Write or erase/write stream |
| PPOLL buffer,length | 249 | Read modified, RC 4 if empty |
| PWAIT buffer,length | 245 | Wait for AID and consume modified data |
| PBUFFER buffer,length | 244 | Read all cells with SF attributes, preserving pending input. Allow 3843 bytes |
| SVC 246 | 246 | Stop program |

Use WCC keyboard restore and reset MDT when redisplaying. The terminal supports SBA, SF, IC, PT, RA, EUA, protected, hidden and numeric fields, Tab, arrows, backspace, Enter, Escape for Clear, F1–F12, Shift for PF13–24 and Alt+1–3 for PA. Read Modified returns AID, cursor address and SBA-delimited modified fields. PA and Clear have short replies. See terminal/parse-reply and examples/panel.asm. This is a local model 2 subset. See [field attributes](#field-attributes) for the extended options available in 0.65.3. Each blocking panel occupies a worker of the four-thread pool.

## Numerical changes

Selected normalized hexadecimal operations in execute/hfp-ops now use decimal intermediates, normalized hexadecimal fractions of 24, 56 or 112 bits, one hexadecimal alignment guard digit for addition and subtraction, and truncation or explicit rounding at result width. Division and square root use 96 decimal digits internally. ME and MER widen the product. Numeric FPRs do not preserve raw overlays, noncanonical zeros, or extended register pairs. Binary operations and unnormalized arithmetic retain the older approximations. Interrupt masks and all exceptional cases are not fully emulated. The example is a hand-written assembler equivalent of a Fortran dot product. No specific external Fortran binary was supplied.

Run `clojure -M -m esa390.core-test`. Tests exercise the panel headlessly. Swing requires a desktop.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## Host date and time

Ordinary panels opt in with `OPT ACTDATE`. The sign-on screen enables it by default.
Reserve columns 59–79 on the first row. See [login settings](LOGIN-838.md).
The clock is protected. It is never a user input or a returned password field.

    OPT ACTDATE
    TITLE 1 4 Inventory
    FIELD ITEM 4 15 12 CURSOR

A dynamic REXX panel can switch the clock on or off before DISPLAY.

    /* REXX */
    address panel
    'CLEAR'
    'OPT ACTDATE'
    'TITLE 1 4 Inventory'
    'FIELD ITEM 4 15 12 CURSOR'
    'DISPLAY'
    'OPT NOACTDATE'
    exit 0

PANEL compilation stores a protected HOSTCLOCK output template in the stream.
The controller substitutes the current host time in the outbound screen copy.
Decoding the standard template restores `OPT ACTDATE`. Keep the template
and its location unchanged to retain live updates.

Use one panel-level option per source. The compiler also accepts `)OPT ACTDATE`,
`ACTDATE`, `OPT ACTDATE(ON)` and `CLOCK ON`. Disable the clock with
`OPT NOACTDATE`, `OPT ACTDATE(OFF)`, `ACTDATE OFF` or `CLOCK OFF`.
The tag belongs on its own line outside the attribute block.
