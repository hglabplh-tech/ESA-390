# CMS list controls from assembler, C90, PL/I, Fortran and COBOL

[0.83.3 installation](README-0.83.3.md) · [Configurable list prefixes](PREFIX-833.md) · [3270 handbook](ESA833-3270-Handbook.md) · [Scheme 48](SCHEME48-833.md)

LSTGET can also read LISTVERB.j, LISTARGS.j, LISTPARM.j and LISTCMD.j by numeric ordinal. Size output fields for the composed result.

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples.

This is an ESA390 0.82.4 extension for interactive CMS programs. See the [ListControl reference](REXX-LISTS.md) and [host transfers](HOST.md). The first argument to LSTOPEN is the name of a trusted PANEL on disk A. The panel contains executable REXX running with the caller's authority. Do not execute untrusted panel or filler files.

## Try it

New starter labs contain the sample files. On an existing writable A disk, upload [LSTGUEST.PANEL](CMS/LSTGUEST.PANEL), [LSTFILL.EXEC](CMS/LSTFILL.EXEC) and the desired source files as TEXT, preferably V 120. Keep fixed-format Fortran and COBOL leading spaces. No PANELC step is required.

| Source | Compile | Execute |
|---|---|---|
| [LSTC.C](CMS/LSTC.C) | CC LSTC A | CRUN LSTC A |
| [LSTPLI.PLI](CMS/LSTPLI.PLI) | PLI LSTPLI A (BOTH | RUN LSTPLI |
| [LSTF77.FORTRAN](CMS/LSTF77.FORTRAN) | FORTVS LSTF77 A | RUN LSTF77 |
| [LSTCOB.COBOL](CMS/LSTCOB.COBOL) | COBOL LSTCOB A | RUN LSTCOB |

Press PF8 and Enter to get ENTER and Customer 16. PF3 returns PF3 and an empty selection. Use S or another one-character action to mark individual rows. Submit marks before paging.

## Data flow

1. LSTOPEN runs a small CMS REXX driver calling ListControl for the named PANEL. It waits for the dialogue and discards any prior result.
2. The panel defines the stem, columns, headings, styles and data area. Its INIT registers LSTFILL as transient environment LSTDATA. ADDRESS LSTDATA 'FILL' WITH OUTPUT STEM ROWS. collects one line per SAY. The registration ends with the driver.
3. The sample treats word one as the ID and the remainder as the customer name. Replace the sample loop in LSTFILL EXEC to read real records. A nonzero handler RC stops this example before display.
4. Inside the panel use `call ListItem i, 'CUSTOMER', value`. The current control supplies the stem and allowed column names. A one-based row from 1 to 1000000 is required. Set ITEM.0 to zero before filling a fresh list. ListItem updates the count to the highest index written. Set all required fields in each row. Unknown columns are rejected. The panel may also assign the underlying stems directly.
5. The program can query the result repeatedly until the next open or program exit. The snapshot contains displayed data before any SUBMIT handler changes. GET reads declared cells and public metadata only. It cannot evaluate REXX expressions.

## Language interfaces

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

All keys are case-insensitive. GET returns text, including numeric results. Unknown keys and absent values return empty text. The examples share one panel and one filler. The integration test in [list_guest_test.clj](test/esa390/list_guest_test.clj) compiles and executes all four against a temporary CMS disk.

## LSTPUT — fill a panel directly

Use LSTPUT before LSTOPEN. Each key is a one-based row, a dot and a declared COLUMN or ROWHEADER name. The program does not need to know the stem. [PUTLIST.PANEL](CMS/PUTLIST.PANEL) uses CLIENTS. while [LSTGUEST.PANEL](CMS/LSTGUEST.PANEL) uses ITEM. Both accept the same keys.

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
| [PUTC90.C](CMS/PUTC90.C) | CC PUTC90 A | CRUN PUTC90 A |
| [PUTPLI.PLI](CMS/PUTPLI.PLI) | PLI PUTPLI A (BOTH | RUN PUTPLI |
| [PUTF77.FORTRAN](CMS/PUTF77.FORTRAN) | FORTVS PUTF77 A | RUN PUTF77 |
| [PUTCOB.COBOL](CMS/PUTCOB.COBOL) | COBOL PUTCOB A | RUN PUTCOB |

To try a hybrid list, change PUTLIST to LSTGUEST in a sample, install LSTFILL EXEC and LSTGUEST PANEL, then recompile. Rows 1 and 2 come from the program, rows 3 through 35 from the transient REXX handler.
