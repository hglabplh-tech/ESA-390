# REXX/VM · DIAG and DIAGRC · 0.37.0

Run EXEC DIAGDEMO. The CMS function adapter is available in REXX EXEC files and XEDIT macros. It never grants supervisor state or calls the raw DIAG opcode.

    answer = diagrc('08','QUERY USERID')
    parse var answer ret 10 . 11 cond 12 . 17 text
    say strip(ret) cond text
    say c2x(diag(60))

Codes are hexadecimal, with optional leading zeros. Supply ? as a second argument to display invocation errors. DIAG returns just the payload. DIAGRC adds nine right-aligned decimal positions, a space, one condition code digit and five spaces. Inspect via SUBSTR before stripping. RC is not implicitly assigned by a function call.

| Code | Local behavior |
|---|---|
| 00 | 40 bytes. VM/ESA identity and user ID at position 17. Unmodeled fields zero. |
| 08 | CP console, up to 240 characters. Optional buffer size defaults to 4096. Zero skips execution. CC 1 on truncation. Multiple reply lines use EBCDIC X'15'. Unknown commands return RC 1. Local access failures return RC 8. |
| 0C, 270 | Date and time in 32 or 64 bytes. CPU fields use simulated last-program instruction counts, not measured microseconds. |
| 14 | Reader 00C, SF, SFPRNSB, RNSB, RSF and BS. Session cursor over owned unheld files. 4096-character blocks of padded cards, local file ID in the register field. No destructive read or IBM-specific spool control blocks. |
| 24, 210 | 13-byte synthetic device profile, CC 2 for virtual devices, 3 for missing devices. Class only. Use -1 with 24 for the console. |
| 5C | Message editing per SET EMSG ON, OFF, CODE or TEXT. |
| 60 | Four-byte current virtual memory size. |
| 8C | Six-byte base 3270 profile, 80 columns, 24 rows. |
| C8 | Store a five-character language ID for the session. No new message translations. |
| F8 | Origin of an owned four-digit spool ID. |
| 218 | Eight-byte virtual serial, zero if unset. |

The virtual console uses the existing CP session. Supported verbs are in src/esa390/rexx/diag.clj. Use uppercase commands. Output formatting and authorization messages are local to the emulator. No direct CMS file commands. Unsupported codes and subfunctions, including 64, A0, BC and CC, raise an incorrect-call exception.

References: [IBM REXX/VM DIAGRC](https://www.ibm.com/docs/en/zvm/7.2.0?topic=functions-diagrc), [REXX/VM Reference](https://www.ibm.com/support/pages/zvm/library/720pdfs/72631401.pdf), [CP Programming Services](https://www.ibm.com/support/pages/zvm/library/740pdfs/74627203.pdf).

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
