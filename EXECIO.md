# EXECIO in ESA/390 0.81.1

Use the REXX interpreter and ADDRESS CMS. This describes the emulator subset.
See also [IBM z/VM EXECIO](https://www.ibm.com/docs/en/zvm/7.4.0?topic=commands-execio)
and [C commands](C-COMMANDS.md).

    EXECIO n|* DISKR fn ft [fm] [first] (options
    EXECIO n|* DISKW fn ft [fm] [first [F|V [length]]] (options
    EXECIO n|* DISKR|DISKW ddname [first] (options
    EXECIO n|* CARD|PUNCH|PRINT (options
    EXECIO n|* CP (options STRING command

A CMS FILEDEF resolves a DD name. MVS REXX uses allocated DD names for disk I/O.
File mode defaults to A. Positions and columns start at 1. Reads resume after the
last record consumed. FINIS resets the position. Writes append unless given an
explicit position, then overwrite without dropping the remaining records.
Zero transfers no records. EXECIO 0 CP executes the command without capturing output.

| Option | Effect |
|---|---|
| STEM r. | r.0 is the count, r.1 through r.n hold the lines. A star write uses r.0. |
| VAR v | Transfer a single record with count 1. |
| STRING text | Use the rest of the command as one literal output record or CP command. Put it last. A final parenthesis belongs to the data. |
| FIFO, LIFO | Append to the stack or push each line to the front. Regular reads default to FIFO. Output consumes the stack from the front. |
| SKIP | Consume without delivering any lines. |
| FIND /text/, LOCATE /text/, AVOID /text/ | Stop on a case-sensitive prefix, substring or absent substring. Use another delimiter if needed. |
| ZONE a b | Restrict the search to inclusive columns. Use * for the last column. |
| MARGINS a b | Select columns for transfer after searching. |
| RECFM F or V, LRECL n | New CMS disk files only. Fixed records default to 80 and are padded. Existing attributes are protected. |
| TRUNC n | Emulator extension. Clip transferred text to n characters. Bare TRUNC on output uses the record or device width. |
| FINIS | Reset disk position or discard the unread remainder of the current reader file. |

Search returns the matching record and a second line containing the relative
count and, for DISKR, the absolute record number. Stack searches default to LIFO,
so the numbers come off first. STEM always receives the matching text first.
CARD reads one eligible spool file at a time and retains unused cards in the
current session. PUNCH and PRINT publish a job per nonempty call, respecting
routing, class, hold and copies. Their widths are 80 and 132. CP uses the
active session's authorization and reads the command from the queue if STRING is omitted.

~~~rexx
/* REXX */
address CMS
'EXECIO 1 DISKW LIST DATA A 1 F 20 (FINIS STRING One'
'EXECIO 1 DISKW LIST DATA A (FINIS STRING Two'
'EXECIO * DISKR LIST DATA A (STEM r. ZONE 1 3 LOCATE /wo/ FINIS'
if rc = 0 then say r.1 r.2
'EXECIO * CP (STEM reply. STRING QUERY USERID'
if rc = 0 then say reply.1
~~~

RC 0 means success, 2 means a short transfer, 3 means no match.
Invalid options normally return 8. CP may return its own status.
The transfer limit is 65,536 records. Spool jobs allow 10,000 rows.
Explicit LRECL is limited to 65,535 and fixed output to 16 MiB per call.
The backing store uses text lines. Embedded newlines cannot represent a single record.
Use full option names. IBM abbreviations and general IBM device compatibility are outside this subset.
