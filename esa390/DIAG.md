# REXX/VM DIAG and DIAGRC — 0.65.0

[Documentation](DOCUMENTATION.md) · [Source index](SOURCES.md) ·
[Release 0.65.0](RELEASE-0.65.0.md)

The CMS REXX adapter now accepts all **17 function codes** documented for
REXX/VM DIAG/DIAGRC in the IBM z/VM 7.2 reference, including previously
unsupported 64, A0, BC and CC and all listed DIAG 14 mnemonics. This is
the ESA390 local implementation, not a direct execution of every
architectural DIAGNOSE opcode; not all hardware/control blocks exist.
Each modeled service uses only the calling session and its authorized
virtual devices. Unsupported hexadecimal codes raise an incorrect-call
exception rather than pretending to succeed.

## Call and return conventions

```rexx
reply=diagrc('08','QUERY USERID')
parse var reply ret 10 . 11 cond 12 . 17 answer
say strip(ret) cond answer
say c2d(diag('60'))
say diag('CODES') /* ESA390 discovery extension */
```

The function code is hexadecimal (quoted recommended). Leading zeros
are accepted. A question mark as the second argument requests diagnostic
messages. DIAG returns raw data. DIAGRC prepends 16 characters: position
1–9 right-aligned decimal CP return code, position 10 space, position 11
condition-code digit, positions 12–16 spaces. Payload starts at position
17. Binary bytes use Cp037 character space, so C2X/C2D can decode
fullwords without losing NULs. Function calls do not assign the REXX RC
variable. RC/CC in the returned prefix are separate from command RC.

| Hex code | Operands | Payload / implementation |
|---|---|---|
| 00 | none | 40 bytes: VM identity, user ID at offset 16; unmodeled bytes zero. |
| 08 | CP command [, size] | One uppercase CP command, up to 240 characters; default size 4096; zero skips execution; CC 1 truncation. Multiple lines separated by X'15'. Unknown commands yield RC 1, denied commands RC 8. Password prompts are not callable via DIAG. CP authorization still applies. |
| 0C | none | 32-byte date/time and two 8-byte simulated instruction counters. |
| 14 | mnemonic, operands | Reader, selection, descriptors and copies (below). |
| 24 | device hex or -1 | 13-byte virtual device information; CC 2 present, CC 3 missing; -1 console. |
| 5C | message [, header length] | Edit message using CP SET EMSG; default header 10. |
| 60 | none | Four-byte current virtual memory size. |
| 64 | subcode, name [, subfunction] | Local CMS named segment (below). |
| 8C | none | Six-byte local virtual terminal profile: flags, partitions, columns (80), rows (24). |
| A0 | none | 277-byte ESM inquiry. No external ESM installed: active flag is zero; vendor/description identify local CP. |
| BC | CHAR or BIN, spool address | Query/open a caller-owned unheld spool file (below). |
| C8 | five-character language ID | Select the session language ID, return five characters. |
| CC | language ID, hexadecimal aligned address | Operator-only: save one 4096-byte guest storage page into the durable local language repository. Empty payload. |
| F8 | four decimal spool digits | 20-byte origin data for caller-owned ID: version, ID, 8-byte node, 8-byte origin user. CC 1 success, RC 8/CC 3 missing/foreign. |
| 210 | device hex | 13-byte local virtual device profile including address. |
| 218 | none | Eight-byte virtual CPU serial (zero if unspecified). |
| 270 | none | 64-byte extended local date/time/counters. |

`DIAG('CODES')` returns the supported hex codes separated by blanks.
DIAGRC CODES includes its usual prefix. Codes absent from this list are
not supported; raw privileged assembler DIAG is a different adapter.

## Reader DIAG 14

Reader address is hexadecimal 00C. A return begins with a textual
condition-code digit, one space, a binary four-byte file identifier, two
spaces; payload follows. File reads are nondestructive and only access
the calling user's unheld reader files. The cursor is session-local.
CC 0 success, CC 1 EOF/no further descriptor, CC 2 no active file for
last-buffer query, CC 3 unavailable file. Descriptor queries may list
held files, but no read opens a held file.

| Mnemonic | Arguments after mnemonic | Local action |
|---|---|---|
| SF | 00C, file ID | Select and rewind. |
| RNSB | 00C | Next 4096-character block of 80-column card data. |
| SFPRNSB | 00C, file ID | Select and read first block. |
| RSF | 00C | Rewind and read first block. |
| BS | 00C | Backspace a block and read. |
| RLSFB | 00C | Read last block of selected file. |
| RPF | 00C, copies | Set selected owned file's copies, 1..255 (clamped). |
| RNPRSFB | 00C [, doublewords] | Read next local reader record padded/truncated to requested length. |
| RNPUSFB | 00C [, doublewords] | Same for punch-record view. |
| RSFD | starting file ID [, doublewords [, 3800]] | Get next owned reader descriptor with ID greater than operand. |
| RSFDNPR | 0 or 1 [, doublewords [, 3800]] | Enumerate descriptors once; 1 resets enumeration. |

The default length for the four descriptor/record variants is 13
doublewords (104 bytes); maximum 63 doublewords. Local descriptors
return binary ID (4), record count (4), copies (2), hold flag (1),
owner (8), origin (8), class (1), queue (8), then padding. Explicit
descriptor width or 3800 includes 40 zero bytes (no 3800 hardware),
followed by 12 reserved spaces and 136 blank tag characters. This is
a local encoding, not an IBM spool control block. Reader cards are
normalized to 80 columns, and neither printer/punch-specific spool block
structure nor true 3800 metadata is stored.

## Named segment DIAG 64

Create a CMS member named SAMPLE SEGMENT on any accessed CMS disk
(e.g. `WRITE SAMPLE SEGMENT A HELLO`). The member is encoded in Cp037,
limited to 4096 bytes, and loaded in an unused high-address 4 KiB
page in current guest storage, only if no program is loaded or busy.
It will not overwrite nonzero pages. The local adapter stores a private
copy: shared-mode S/O resolve and load the same read-only *definition*
into one's own storage, not real inter-VM shared writable DCSS pages.
F finds a loaded or prospective page, L/S/O loads, P releases it if
its bytes still match the loaded image, X accepts FINDSPACE, FINDSKEL
and FINDSEGA and returns the local query area. A modified or replaced
page is not cleared blindly. Logoff, storage redefinition and ordinary
program loading do not preserve active segments as an architectural DCSS.

```rexx
r=diagrc('64','L','SAMPLE')
say 'RC' strip(left(r,9)) 'CC' substr(r,11,1)
say 'start' c2x(substr(r,17,4)) 'end' c2x(substr(r,21,4))
say c2x(diag('64','P','SAMPLE'))
```

Payload for F/L/O/P/S is two binary 4-byte addresses plus one binary CC.
CC 0 loaded/released, CC 1 potential page, CC 2 unavailable/missing,
CC 3 CPU busy. X returns 1064 bytes: same nine-byte header, seven
reserved zero bytes, eight-character name, ten-character subfunction,
1030 zero bytes (IBM-specific map not implemented).

## ESM, spool characteristics, languages

A0 starts with 8-character ESM name, 4-character version, binary flag
at position 13, vendor (8), description length (1) and 255-character
description. It honestly reports inactive external ESM; built-in CP
privileges continue to be enforced.

BC CHAR/BIN 00C, 00D or 00E queries the first unheld caller-owned
reader/punch/printer file, retaining current eligible reader selection.
Returns the same eight-character prefix as 14 and 104 bytes formatted
as a blank-padded text summary (CHAR) or the above binary descriptor
(BIN). CC 2 for no eligible file. Neither operation removes a file.

CC saves one aligned 4096-byte page in CP's durable directory
(`:language-repositories`, up to 32 language IDs). The caller must
hold actual OPERATOR privilege, not merely MAIN's delegated authority.
It accepts a quoted hexadecimal address such as '00001000', within
the current machine, page-aligned. Bad or unauthorized calls raise
DMSREX475E with RC 20040. Data is retained as a local page snapshot,
not executed or interpreted as an IBM language repository; C8 selects
an ID but does not translate CP messages.

## Examples and tests

[DIAGDEMO.EXEC](CMS/DIAGDEMO.EXEC) is the original starter.
[DIAGALL.EXEC](CMS/DIAGALL.EXEC) exercises discovery, ordinary inquiry,
segment creation/load/release, and spool data. See
[release65_test.clj](test/esa390/release65_test.clj) and
[rexx_test.clj](test/esa390/rexx_test.clj) for positive and negative
checks, including privileged CC, binary byte layout, and all reader
mnemonics.

IBM reference for original calling conventions:
[REXX/VM DIAGRC](https://www.ibm.com/docs/en/zvm/7.2.0?topic=functions-diagrc).
