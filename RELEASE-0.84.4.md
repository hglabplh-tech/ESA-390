# ESA/390 0.84.4

Built on 0.84.3. See [installation](README-0.84.4.md), [program control](labs/844/README.md)
and [MAIN administration](labs/844/admin/README.md). No guest disk format change.

## CICS scope

The persistent CICSLIB path for MVS and VSE lowers the supported statements to portable
instructions. It does not interpret arbitrary native load modules or extend all integrated
run-in-job paths. Use the supplied fixed character declarations, literal moves and numeric
byte lengths (1–32763). LINK shares the SQL task and copies back the passed area on normal
return. XCTL replaces the current level. START TRANSID FROM with RETRIEVE INTO creates an
independent asynchronous task. START with COMMAREA is an emulator extension that supplies
DFHCOMMAREA directly. No timed scheduling, terminal routing, variable length expressions
or general RESP handling. Limits per task are 32 LINK levels and 8192 instructions.
A task family can start 64 descendants. The last 128 task entries are kept in memory per guest.

CECI executes LINK, XCTL, START, SEND TEXT, SYNCPOINT, SYNCPOINT ROLLBACK and RETURN.
Use uppercase commands and single-quoted data with LENGTH. Terminal input folds to uppercase.
CECS validates that grammar only. CEDF stops at supported program-control, SEND, RETRIEVE
and sync requests. Transfers without return have no AFTER screen. No background stepping,
live variable editing, other-terminal debugging or full IBM command coverage.

## XEDIT

In CMS as MAIN with writable 193 accessed as C, enter XMACROS INSTALL C. Existing files
are kept. Other CMS users see MAIN C as read-only P when linked. The release includes
19 original REXX wrappers and built-in fallbacks, not IBM-distributed source. Use MACRO
CAPPEND text in XEDIT or CAPPEND text directly. ISPF Edit starts in INS and accepts the
shared operations with optional MACRO prefix. It does not load arbitrary CMS REXX files.

- ALL /text/ selects a read-only view. ALL restores all lines. PREFIXX n hides lines.
  PRFSHOW restores the view. Prefix X, paired XX and S operate on the view.
- ALTER old new replaces characters on one record, accepting two-digit EBCDIC hex.
  CAPPEND text appends. HEXTYPE [text] displays hex. SI text inserts with indentation.
- JOIN, SPLIT [column], SPLTJOIN, PRFSHIFT < or > (one space) and RGTLEFT navigate or edit.
- SORT * D 1 8 sorts descending on columns 1–8. Use A for ascending. One key range.
- SCHANGE /old/new/ * G stages a replacement. SCHANGE CONFIRM applies it if unchanged.
- STATUS, HELP, MODIFY (previous command), PARSE (word display and WORD. for REXX callers).
- CANCEL protects unsaved changes. CANCEL CONFIRM discards the current buffer.

This is partial compatibility. No full IBM target grammar, ring-wide cancel, multiple
sort keys or per-hit selective confirmation. Existing FILELIST key bindings are unchanged.
