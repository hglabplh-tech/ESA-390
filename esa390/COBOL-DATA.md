# COBOL-72 data layout, tables and condition names (0.74)

This release extends the CMS interpreter described in [COBOL.md](COBOL.md).
Every run has its own byte-addressed working storage. Elementary DISPLAY
items are encoded into that storage, including zero-filled numeric digits.
Signed numeric DISPLAY uses the interpreter's existing explicit leading
sign convention. The text bridge uses ISO-8859-1, not native EBCDIC.

## Group items and OCCURS

```cobol
       01 ORDER-TABLE.
          05 ROW-ITEM OCCURS 2 TIMES.
             10 PART-NAME PIC X(3).
             10 QTY PIC 99.
       77 IDX PIC 9 VALUE 2.
```

Items at levels 01 through 49 follow the hierarchy; 77 must be elementary.
Each group is the concatenation of its children. A group MOVE copies
its bytes from left to right with truncation or blank padding. Groups can
be displayed, accepted and moved; numeric arithmetic requires an
elementary numeric item. FILLER reserves storage but cannot be referenced.
A fixed OCCURS accepts 1–1024 repetitions. Subscripts are 1-based numeric
expressions; nested tables require one subscript for each dimension, from
outermost to innermost. Invalid or missing subscripts are rejected.
For example: `MOVE 12 TO QTY(IDX)`.

## REDEFINES

```cobol
       01 TABLE-VIEW REDEFINES ORDER-TABLE PIC X(10).
```

Both definitions refer to the same bytes. Writes through either view are
immediately visible in the other. The redefining item must follow a
previous sibling at the same level; it may not exceed its storage extent.
VALUE in a redefining subtree is rejected to avoid conflicting
initialization. An invalid numeric DISPLAY byte representation raises an
error when interpreted as numeric.

## Level 88

```cobol
       77 FLAG PIC X VALUE 'N'.
          88 READY-STATE VALUE 'Y'.
          88 WAIT-STATE VALUE 'N' 'W'.
```

Level 88 condition names allocate no additional bytes. Multiple values
and inclusive VALUE THRU/THROUGH ranges are accepted. IF condition-name
and IF NOT condition-name evaluate the parent's current value, including
table subscripts. SET condition-name TO TRUE stores its first value in
the parent. SET TO FALSE is not supplied in this release.

## Scope and sample

[COBTABLE.COBOL](CMS/COBTABLE.COBOL) demonstrates groups, table indexing,
a shared alphanumeric overlay, and conditions. Compile with
`COBOL COBTABLE A` and execute with `RUN COBTABLE`.
FD records may now be groups of DISPLAY fields; existing CMS sequential
record I/O remains text based.

Names are globally unique (apart from FILLER). Qualified duplicate names,
OCCURS DEPENDING ON, INDEXED BY, variable-length tables, RENAMES,
group VALUE, larger REDEFINES layouts and native EBCDIC representation
are outside this subset. The aggregate working-storage limit is 1 MiB.
