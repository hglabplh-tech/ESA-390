# REXX list built-ins for ESA390 0.83.3

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

[Panel reference](PANELS.md) · [REXX built-ins](REXX-BUILTINS.md)

These ESA390 extensions use the 24 x 80 panel driver. One running EXEC owns one list. A new ListInit replaces its layout. The source stem stays in REXX. A list does not replace the ordinary ADDRESS PANEL definition.

## Run the examples

Start the updated JAR. A new starter lab includes the examples. On existing disks use the desktop UPLOAD action to copy the text files below to A, retaining the names and types. Check for local names first. No VM migration is required.

| CMS command | Files | Try this |
|---|---|---|
| EXEC LSTDEMO | [LSTDEMO.EXEC](CMS/LSTDEMO.EXEC) | Start at record 2. Press PF8 and Enter to select 16. |
| EXEC LSTCOL | [LSTCOL.EXEC](CMS/LSTCOL.EXEC) | On page two type S and B in the first two selection cells and press Enter. |
| EXEC LSTTEST | [LSTTEST.EXEC](CMS/LSTTEST.EXEC) and [LSTTEST.PANEL](CMS/LSTTEST.PANEL) | Type ABC in Reference, press PF8 and Enter. Expect ABC and customer 16. |

## Calling convention

CALL puts the function value in RESULT. Functions return 0 on success except ListSelect. Test AID after the display. RC belongs to host commands. Invalid layouts, missing files and unavailable panel I/O raise interpreter errors.

| Format | Effect |
|---|---|
| CALL ListInit title, first, last | Inclusive screen rows 3 through 22. Page size is last minus first plus one. |
| CALL ListPrefix width [, columns] | Width 1 through 75. Example: call ListPrefix 28, 'FN FT FM'. Start data at width + 4 or later. |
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
| SELECT | Editable prefix starting in column 2 (one character by default) |
| HEADER | All column headings |
| HEADER CUSTOMER | Heading of the previously defined CUSTOMER column |
| DATA | All record values, including flat stems |
| DATA ID | Only the ID values |

Use comma-separated COLOR(name), BGCOLOR(name) and USCORE. UNDERSCORE and HILITE(USCORE) also work. See the [panel color reference](PANELS.md). Repeating a target replaces its full style. A column-specific style replaces the corresponding general style. Use `call ListStyle 'DATA ID', 'DEFAULT'` to remove that override. Presentation options cannot change field protection.

Leave at least two unused positions between adjacent columns for independent 3270 field attributes. Tightly packed legacy tables continue to use a single field across columns 5 to 79 for each row. General styles then cover that whole field. A per-column override on such a layout raises an error at display time.

In a template, an optional protected OUTPUT named LISTPAGE receives the current row range on every redraw. LSTTEST reserves column 2 of the heading row for a marker. Its column headings and editable marks come from the list engine. The static REF input retains its own panel attributes.

![First page of LSTTEST](LSTTEST-Styles.png)

On an existing A disk, replace both LSTTEST EXEC A and LSTTEST PANEL A together after upgrading the JAR. Keep a backup of local edits. No STREAM compilation is needed.

## Selection and cursor

The selection cells are in column 2. Without PREFIX, Enter accepts nonblank single-character marks, normalized to uppercase in screen order. The caller implements actions such as S or B. With no marks, Enter selects the record on the cursor row with action S. Outside the data region or on an empty page, no record is selected. Press Enter before paging to commit marks. Marks do not carry across pages.

- LISTSEL.0 is the selection count. LISTSEL.j holds the absolute index and LISTACT.j the corresponding mark.
- LISTTOP is the first index of the displayed page (1 on an empty list). LISTPOS is the cursor record or 0 outside the data.
- PANEL.ROW and PANEL.COL are physical coordinates. AID contains the key. PF3 and CLEAR return to the caller.
- Navigation stops at page boundaries. A new page starts at its first record. AUTO returns on any other key. MANUAL lets the EXEC handle every key.
- Reserve LISTSEL., LISTACT., PANEL., FIELD. and MODIFIED. for results.

## Combining a file and a generated table

The third argument reads the PANEL source directly on every call. No STREAM or separate DISPLAY command is needed. The template supplies the title and footer. Reserve columns 5 through 79 of the preceding row for headings and keep the data rows free, including attribute cells. The list owns cursor placement. Avoid field names SEL followed by a screen row number. The list supplies ENTER, PF3, PF7 and PF8 actions. Other KEY bindings remain available through PANEL.COMMAND.

Static input fields are available as FIELD.id. They survive automatic paging within the same call. A new call reads the original template again. LSTTEST prints the reference and the selected records. It performs no customer updates.

## Regression

The panel tests in [panel_test.clj](test/esa390/panel_test.clj) feed 3270 AIDs through the actual stream encoder and decoder. They also load the template from a temporary formatted 191 disk, scroll and verify the selected index. Run from the project root on Unix after building.

```sh
java -Djava.awt.headless=true -cp 'target/ESA390-0.83.3.jar:src:resources:CICS/src:test:CICS/test' clojure.main -e "(require 'esa390.panel-test) (clojure.test/run-tests 'esa390.panel-test) (shutdown-agents)"
```

## File-defined list control and equivalent EXEC

Run `EXEC LSTPANEL` with [LSTPANEL.EXEC](CMS/LSTPANEL.EXEC) and [LSTPANEL.PANEL](CMS/LSTPANEL.PANEL) on A. Run `EXEC LSTDYN` with [LSTDYN.EXEC](CMS/LSTDYN.EXEC) alone. Both display the same 35 records. Use variable-length text records with room for at least 95 characters, for example V 120. Keep both names to compare them on one disk. The original LSTTEST remains available.

**Trust boundary.** Treat a control file like an EXEC. `call ListControl 'LSTPANEL A'` explicitly executes its REXX in the caller's guest context with the caller's authority. Use a trusted disk. Ordinary PANEL loading and compilation do not run handlers. This extension reads source directly and is outside the static STREAM format.

Write the ordinary 3270 fields and KEY definitions first. Use OUTPUT LISTSTATUS for a message from the LISTSTATUS variable and OUTPUT LISTPAGE for the automatic range. Keep the table rows clear. Append one control at the end of the source.

```text
)CONTROL LIST ITEM. 5 19
ROWHEADER ID 5 8 Account
COLUMN CUSTOMER 16 36 Customer name
STYLE SELECT = COLOR(WHITE),USCORE
STYLE HEADER = COLOR(TURQ),USCORE
CURSOR 1
)REXX INIT
item.0 = 1
item.1.id = 'C1'
item.1.customer = 'Customer 1'
liststatus = 'Select a customer'
)REXX SUBMIT
say ListSelect()
)ENDCONTROL
```

- The opening directive supplies the data stem and inclusive screen rows. ROWHEADER and COLUMN take a stem tail, start column, width and optional caption. ROWHEADER is a protected row label from the indicated tail, initially pale green. A later STYLE DATA ID can replace its color.
- INIT runs once before the first display. SUBMIT runs once on Enter after selection. Both are optional and share variables with the caller. Use RETURN to finish a handler. The interpreter supplies an implicit RETURN at the end. Handlers run synchronously. PF7 and PF8 scroll internally. Other keys including PF3 return to the caller without submitting.
- For a dynamic layout issue ADDRESS PANEL and CLEAR, define the fields, then use `call ListDisplay 'ITEM.', 'AUTO', '*'` to reuse that in-memory frame. `call ListHeading 'CUSTOMER', 'Customer name'` changes the caption of a defined column without changing its stem tail. LISTSTATUS is read on entry to ListDisplay. To change it between pages, use MANUAL mode and redisplay.
- The panel-controls regression reads the examples from a formatted CMS disk, compares positions and output across pages and verifies that PF3 skips SUBMIT.
