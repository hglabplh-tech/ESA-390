# Multi-character prefixes in ListControl

In ESA/390 0.83.3, a list can collect a command and optional arguments for each marked row. The list supplies the selected column values between the verb and the arguments. **It never executes user input automatically.** Your SUBMIT handler decides which commands to permit.

## Layout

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

## Returned values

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

## Try it safely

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

[ESA/390 0.83.3 installation and release notes](README-0.83.3.md)
