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

## Programming model and record flow

A pipeline consists of source, optional transformation stages, and a
destination. Stages are not shell programs. A source produces records,
filters operate on records and a sink consumes the result. For example,
COUNT RECORDS counts rows rather than characters; COUNT WORDS counts
non-whitespace runs. Column operands start at one and include their
last position. A pipeline without an explicit sink returns its output
to the command caller. The implementation materializes intermediate
streams so the maximum record and storage quota applies at every stage.

### Reading, transforming and writing CMS files

```text
PIPE < INPUT DATA A | TAKE FIRST 10 | STRIP TRAILING | CONSOLE
PIPE < INPUT DATA A | NLOCATE /DEBUG/ | > CLEAN DATA A
PIPE < INPUT DATA A | FIND ERROR | >> ERROR LOG A
PIPE < INPUT DATA A | SPECS 1-8 1 / / NEXT 10-* NEXT | SORT | CONSOLE
```

Use a new target for >; existing files are refused to avoid accidental
overwriting (ESA390 behavior, not a guarantee of matching IBM semantics).
Use >> to append. File protection and minidisk permissions still apply.
Nested PIPE calls are rejected.

### REXX integration and command output

```rexx
/* REXX */
address CMS 'PIPE < INPUT DATA A | LOCATE /ERROR/ | STEM errors.'
if rc <> 0 then exit rc
do i = 1 to errors.0
  say errors.i
end
address CMS 'PIPE STEM errors. | COUNT RECORDS | CONSOLE' WITH OUTPUT STEM totals.
say totals.1
```

STEM name. reads numbered elements 1 through name.0; on output replaces
the destination and sets name.0. VAR is limited to one record.
WITH OUTPUT STEM captures host command output and RC remains the host
command return code. For a terminal-only result, use CONSOLE without
output redirection. See [REXX return conventions](REXX-RETURN.md).

### TCP client stage

The 0.71.0 subset recognizes `TCPCLIENT IPv4 port [TCPIP [TCP]]`, following
the IBM address/port operand arrangement. `TCPIP IPv4:port` is the
previous ESA390 shorthand. Input records get LF delimiters, output is
split on LF or CRLF, and the sending side is closed before reading the
complete reply. The service must close its sending side. The operator
must whitelist every endpoint. See [TCP/IP](TCPIP.md).

### Compatibility and diagnostic checklist

- Check source file, mode, permissions and record length.
- Check every stage operand; stage names are case insensitive, data is not.
- Protect separators in quoted or slash-delimited string operands.
- A nonzero CP/CMS source RC is returned even if subsequent filters succeed.
- This is a linear subset. IBM's multi-stream pipelines, stage labels,
  continuation/dispatcher APIs, full stage selection syntax and general
  abbreviation rules require further implementation. Do not treat this
  document as an IBM stage reference for unimplemented options.

### IBM publications

- [CMS Pipelines User's Guide and Reference (SC24-6252), official publication index](https://www.ibm.com/support/pages/zvm/pipelines/index.html)
- [CMS Pipelines User's Guide (historical)](https://publib.boulder.ibm.com/epubs/pdf/hcsh1c00.pdf)
- [z/VM 7.4 library: CMS, REXX/VM and Pipelines manuals](https://www.ibm.com/support/pages/zvm/library/740pdfs.html)
- [IBM EXECIO reference and pipeline migration guidance](https://www.ibm.com/docs/en/zvm/7.4.0?topic=commands-execio)
- [ESA390 CMS user guide](CMS-GUIDE.md)
