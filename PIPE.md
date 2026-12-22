# CMS Pipelines (ESA/390 0.68.0)

[CMS command lines](COMMAND-LINES.md)

`PIPE source | filter | sink` runs in the current CMS user session. Each stage receives logical records. The default separator is `|`; `(SEP !)` selects a different separator. Quoted operands and slash-delimited filter operands may contain the separator. Stage keywords are case-insensitive; records and search strings retain case.

## Commands

| Stage | Operands / purpose |
| --- | --- |
| `<`, `DISK` | Read FN FT [FM] |
| `LITERAL` | One record: text or quoted text |
| `CONSOLE`, `CONS` | Input from current REXX input callback until EOF, otherwise the queued input; final output to terminal |
| `STACK` | Drain input stack, or append output records |
| `STEM` | Read or replace a REXX stem with .0 count |
| `VAR` | One REXX scalar record |
| `CP`, `CMS` | Execute a command as the requesting user; preserve RC |
| `SORT` | [ASCENDING or DESCENDING] [start-end] |
| `REVERSE`, `UNIQUE` | Reverse record order; discard duplicate records globally |
| `UPPER`, `LOWER`, `XLATE`, `TRANSLATE` | Case conversion; XLATE UPPER or LOWER |
| `LOCATE`, `NLOCATE` | Select or reject records containing /text/ |
| `FIND`, `NFIND` | Select or reject record prefixes |
| `TAKE`, `DROP` | [FIRST or LAST] count |
| `COUNT` | LINES (default), BYTES/CHARS, WORDS |
| `CHOP` | Column count or /delimiter/ |
| `STRIP` | BOTH, LEADING or TRAILING |
| `CHANGE` | /old/new/ (all occurrences) |
| `SPLIT`, `JOIN` | /delimiter/ |
| `DUPLICATE` | Number of additional copies of each record |
| `SPEC`, `SPECS` | Pairs: column range, NUMBER or /literal/; position or NEXT |
| `>`, `DISK` | Create FN FT [FM] (refuse overwrite) |
| `>>` | Append FN FT [FM] |
| `QUEUE`, `HOLE` | Append stack, or discard |

## Samples

```text
PIPE < INPUT DATA A | LOCATE /ERROR/ | SORT | UNIQUE | CONSOLE
PIPE (SEP !) LITERAL 'a!b' ! UPPER ! CONSOLE
PIPE < INPUT DATA A | SPECS 1-8 1 /: / NEXT 10-* NEXT | > REPORT DATA A
PIPE CP QUERY USERID | UPPER | CONSOLE
```

From REXX:

```rexx
address CMS 'PIPE CP QUERY USERID | UPPER | STEM who.'
if rc = 0 then say who.1
address CMS 'PIPE STEM who. | COUNT LINES | CONSOLE' WITH OUTPUT STEM result.
say result.1
```

The STEM sink replaces stale numeric tails and sets the count, independently of command RC. Normal REXX command output capture is retained. Commands use normal guest authorization, including CP privileges and CMS read/write access. `PANELDEMO` installs PIPEDEMO EXEC.

## Limits

This implements a linear, in-memory subset; not the complete IBM multi-stream dispatcher. Stage labels, FANIN/FANOUT, ENDCHAR multi-stream graphs, arbitrary REXX stages, asynchronous push/pull flow, and full SPECS/XLATE sublanguages are not implemented. Some short aliases and operations (e.g. global UNIQUE and REVERSE) retain ESA390 conventions. BYTES counts the guest text characters, not host UTF-8 bytes. 64 stages, 65,536 records, 4 MiB text maximum. Commands are never sent to a host shell. Syntax references: [IBM CMS Pipelines concepts](https://www.ibm.com/docs/en/zvm/7.2.0?topic=pipelines-basic-concepts-functions-cms) and [Introduction to the New Mainframe: z/VM Basics](https://www.redbooks.ibm.com/redbooks/pdfs/sg247316.pdf).
