# Compile panels on CMS, VSE/CICS and MVS (0.70.0)

The shared compiler validates an ESA390 PANEL source and produces a reversible ESA3270 1 STREAM consisting of 3270 data records, field names and PF bindings. No host paths are accepted. Invalid source is rejected before the existing target is replaced.

## CMS

The already existing PANELC and PANELD commands remain unchanged.

```text
PANELC CLIENT A
PANELC CLIENT A AS FORM B
PANELD FORM B AS READBACK A
```

Source CLIENT PANEL A becomes CLIENT STREAM A or the indicated target. PANELD refuses to overwrite a PANEL. Normal CMS mode permissions apply. See [PANELS.md](PANELS.md).

## DOS/VSE

The logged-in VSE owner's private persistent member library supports:

```text
PANELSRC SCREEN TITLE 2 5 Customer screen
PANELC SCREEN
PANELGET SCREEN STREAM
PANELD SCREEN AS CHECK
PANELLIST
```

PANELSRC name source accepts the complete multiline source as its command payload; for example, use the lines in [VSE/PANELSRC.txt](VSE/PANELSRC.txt). PANELC name [AS target] validates and stores the STREAM. PANELGET name [PANEL or STREAM] retrieves a member. PANELD reverses the compiled representation but will not overwrite source. PANELLIST lists name/type pairs. Storage is in the existing authenticated VSE member library, not the CMS minidisk or the catalog of native IBM BMS binary mapsets.

## CICS

From a linked CMS terminal enter CICS and authenticate to the installed VSE account. Compile a readable CMS source directly into a mapset and associate it with a transaction:

```text
CICS VSE
CEDA DEFINE PROGRAM(HELLO) SOURCE(CICFORM)
PANELC CLIENT A AS FORM
CEDA DEFINE TRANSACTION(TEST) PROGRAM(HELLO) MAPSET(FORM)
START TEST
```

The equivalent definition is `CEDA DEFINE MAPSET(FORM) PANEL(CLIENT) MODE(A)`. Use `CEDA ALTER MAPSET(FORM) PANEL(CLIENT) MODE(A)` to replace an existing mapset after validation. The original `STREAM(CLIENT)` import still works.

From the VSE owner console, compile using PANELSRC/PANELC first, then enter CICS. Inside CICS use `PANELC SCREEN AS FORM` or `CEDA DEFINE MAPSET(FORM) STREAM(SCREEN)`. Omit MODE for VSE local library members. CICS PANELC creates a mapset and refuses replacement; use CEDA ALTER for replacement. Only the authenticated region owner can change resources, and normal binding/deletion checks apply.

## MVS TSO / ISPF

```text
PANELC HELLO
PANELC HELLO.PANEL AS COPY.STREAM
PANELD COPY AS READBACK
TYPE COPY.STREAM
```

HELLO.PANEL is provided as a starter example; a private file of the same name takes precedence for panel compilation and display. Other sources are private sequential data sets named NAME.PANEL. Output is NAME.STREAM or the named AS target. New output is RECFM V, LRECL 264, two allocated tracks. Existing output allocation is preserved; insufficient capacity fails. PANELD refuses to overwrite existing source. All access uses the signed-in TSO user's volume and normal write protections.

Use an EXEC:

```rexx
/* REXX */
address ISPEXEC 'DISPLAY PANEL(COPY)'
if rc=0 then say NAME
exit rc
```

The display reads COPY.PANEL first if present; if absent it uses COPY.STREAM. Invalid source never silently falls back to a stale stream. The TSO C panel() function likewise accepts compiled-only panel members.

The syntax and binary representation are ESA390 conventions, not a fully compatible implementation of native ISPF panel languages or CICS BMS macros.

## Tests

[CMS and stream](test/esa390/stream_test.clj), [CICS/VSE](test/esa390/cics_install_test.clj), [TSO/ISPF](test/esa390/ispf_test.clj).
