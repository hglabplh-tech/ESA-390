# ESA/390 0.18.0 — PANEL and STREAM

One CMS text source drives REXX and assembler. The emulator compiles a 3278-2 erase/write stream with application metadata and can reconstruct editable source from the stream. See CMS/CLIENT.PANEL, CMS/CLIENT.STREAM, CMS/CLIENT.EXEC and examples/client.asm.

## Try it

Run java -jar ESA390-0.50.0.jar with Java 17 or newer. Use POWER ON, IPL 249, PASSWORD MAIN (first time only) and LOGIN MAIN. New demo labs include all four CLIENT files. On an existing writable A disk, run PANELDEMO in the ES/9000 console to install missing examples. It leaves existing files alone.

~~~text
XEDIT CLIENT PANEL A
QUIT
PANELC CLIENT A
EXEC CLIENT
PANELD CLIENT A AS REBUILD A
XEDIT REBUILD PANEL A
QUIT
~~~

PANELC reads CLIENT PANEL A and **replaces** CLIENT STREAM A after validation. PANELD reads CLIENT STREAM A and creates CLIENT PANEL A by default. It refuses to overwrite an existing source. Use AS with an unused name and optional mode for a separate result. The mode defaults to A. Use PANELC CLIENT A AS COPY B for a different output disk. File names use the existing CPFS rules.

On the graphical console, PANEL CLIENT starts CLIENT ASSEMBLE A asynchronously in a guest 3270 window. Press PF3 and enter RESULT in the console. Register 5 should contain 3. The sample handles one AID. The blocking PWAIT requires an independent guest keyboard or a test driver. Use EXEC CLIENT for the text console.

## Source language

~~~text
* comment
TITLE 2 5 Customer search
TEXT 5 5 Customer ID
FIELD NUMBER 5 24 8 NUMERIC,CURSOR,BRIGHT
TEXT 7 5 Name
FIELD CUSTOMER 7 24 32 -
OUTPUT STATUS 10 24 46 BRIGHT Ready
KEY ENTER SEARCH
KEY PF3 EXIT
KEY PF5 REFRESH
KEY PA1 CANCEL
~~~

Rows 1–24, columns 1–80. Coordinates designate the first data character. Reserve one attribute cell immediately before and after each field. No overlap or line overflow. Text must round-trip through CP037. TITLE is bright protected text and TEXT is normal protected text. FIELD and OUTPUT take a unique identifier, row, column, width, flags and optional initial text. OUTPUT is protected. A dash means no extra flags. Separate flags by commas. NUMERIC accepts digits, CURSOR selects the single initial input position, BRIGHT intensifies the field and HIDDEN suppresses display. A hidden input cannot have initial data or BRIGHT. Masking does not encrypt data. KEY supports ENTER, CLEAR, PF1–PF24 and PA1–PA3. The last definition for an AID wins. A command string is data for the caller to dispatch, never automatically executed as CMS or CP code.

## REXX

~~~rexx
/* REXX */
address PANEL
'COMPILE CLIENT A'
if rc <> 0 then exit rc
'LOAD CLIENT STREAM A'
if rc <> 0 then exit rc
'SET STATUS Enter customer details'
if rc <> 0 then exit rc
'DISPLAY'
if rc <> 0 then exit rc
say aid panel.command
if panel.command = 'SEARCH' then say field.number field.customer
exit 0
~~~

DISPLAY CLIENT A, DISPLAY CLIENT.STREAM and DISPLAY CLIENT STREAM A load and show in one step. LOAD followed by SET and DISPLAY allows runtime output replacement without modifying the disk file. A subsequent DISPLAY with a name reloads from disk. SAVE NAME A replaces a STREAM file from the current definitions. KEY works for dynamic definitions too. DECODE CLIENT A AS NEW A writes NEW PANEL A. The existing ADDRESS '3270' alias is equivalent. Check RC after each call. PANEL.COMMAND is empty for an unbound key. PANEL.KEY, AID, PANEL.ROW, PANEL.COL, FIELD.id and MODIFIED.id remain available. REXX compound tails use normal variable substitution. Avoid assigning the names used as tails.

## Assembler ABI

COPY PANEL provides these emulator macros. Use the complete examples/client.asm for data declarations and branches.

~~~asm
         PLOAD FID,BUFFER,4096
         LTR 15,15
         BNZ DONE
         LA 1,BUFFER
         SVC 248
         PWAIT REPLY,256
         PKEY REPLY,ACTION,255
~~~

* PLOAD uses local SVC 247. R1 points at a nine-byte CP037 identifier, eight name bytes padded with blanks followed by one mode byte. For example DC CL9'CLIENT  A'. R2 points at the output buffer, R0 holds capacity. On success R0 returns the exact byte count for SVC 248. Application metadata stays out of the 3270 buffer. The key map belongs to this guest run.
* PWAIT uses SVC 245 and returns raw Read Modified data including the AID byte. Reserve enough space for all modified fields and addresses. A 4096-byte buffer covers the model 2 panel. The sample uses a smaller buffer for its two short fields.
* PKEY uses local SVC 252. R1 points to the AID byte, R2 to the action buffer and R0 holds capacity. It returns CP037 text of exactly R0 bytes without padding or terminator.
* PLOAD and PKEY set R15 to 0 on success, 4 for an unbound key, 8 for insufficient space with required length in R0, or 12 for a bad file or invalid input. Check return codes before using data. For a full application compare the command length and all bytes before dispatch.

## On-disk format and decoder scope

CPFS stores strings. ESA3270 1 is a versioned text envelope. DATA records hold the hexadecimal 3270 bytes beginning F5 C3. ID records associate zero-based field ordinals with names. KEY records preserve application bindings. No copy of the PANEL source is embedded. The decoder reads SBA positions, SF attributes, IC and CP037 bytes, infers widths from the closing SBA, then regenerates the data stream and checks it byte for byte.

Plain hex without the envelope is accepted for the same canonical stream layout. Missing field names are synthesized when necessary. Raw 3270 bytes cannot recover command bindings. Source comments, original capitalization of keywords and formatting are not preserved. Arbitrary external streams, extended attributes, graphics and general terminal captures are outside this codec.

Tests in test/esa390/stream_test.clj cover round trips, anonymous hex input, invalid fields, overwrite prevention, cross-language input and the assembler PF3 path.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
