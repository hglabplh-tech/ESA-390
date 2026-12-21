# CP, CMS, 3270 and HFP · 0.12.0

From the project directory with JDK 17+ run `sh build-java.sh` then `clojure -M -m esa390.console cp-home`. This is the trusted local administration console. Do not expose it as a guest shell. Fresh directories include OPERATOR and MAIN. For older directories use INSTALL DEFAULTS once at the trusted prompt. The command refuses existing names. Both logins are disabled until provisioned. Use separate passwords of 12 to 512 characters at the hidden prompts.

```text
PASSWORD OPERATOR
PASSWORD MAIN
LOGIN MAIN
QUERY SYSTEM
CP MSG OPERATOR CREATE USER TEST 64K
MSG OPERATOR QUERY USERS
RUNASM examples/operator.asm
RECEIVE MSG
PANEL
```

The example displays the session's 24 by 80 screen. Enter a name, press Enter to redisplay and PF3 to exit. If closed prematurely, use SCREEN GUEST to reconnect to a waiting program. Use RUNASM examples/fortran.asm to calculate 1.5 × 4 + 2 × 5 − 3 × 2 in FPR0. RUNASM is synchronous and PANEL starts a worker. Both take a local path at the trusted console only. Use LOGIN with passwords, not the legacy passwordless LOGON. MAIN runs the built-in CMS command environment. The VM/370 IPL is a separate workflow.

OPERATOR holds all implemented CP administrative rights. MAIN has equivalent command authority via the built-in synchronous OPERATOR service even without an interactive OPERATOR login. Its MSG body is an administrative command. Result and RC are returned directly and queued for RECEIVE MSG. MAIN has the predefined delegation. Other users may receive explicit transport and command grants as described in [Privileges](PRIVILEGES.md). Without transport authority ordinary users send text to a logged-on OPERATOR. SMSG and NOTE do not execute. Trust MAIN programs as administrator code. SVC 202 can issue these commands via eight-byte Cp037 tokens terminated by eight FF bytes. The operator service implements QUERY USER id, QUERY USERS, QUERY NAMES, QUERY TIME, CREATE USER, CHANGE USER, DROP USER, SET PRIVILEGE, ASSIGN DISK, DROP DISK, LINK DISK, DETACH DISK and FORCE id or FORCE USER id. FORCE revokes a live session and wakes blocked reads, discarding unsaved guest state. Directory data survives. It does not synchronously kill running JVM threads. This is a local subset of CP.

## Panel interface

Use cp/execute! for synchronous source or cp/launch! for a Future. Programs are single sections at address zero with a fresh CPU and storage. COPY PANEL defines the following private macros. R1 holds a byte address, R0 holds length or capacity. Reads return length in R0. R15 is zero on success. A short buffer raises an exception without consuming the reply.

| Macro | SVC | Operation |
|---|---:|---|
| PWRITE buffer,length | 248 | Write or erase/write stream |
| PPOLL buffer,length | 249 | Read modified, RC 4 if empty |
| PWAIT buffer,length | 245 | Wait for AID and consume modified data |
| PBUFFER buffer,length | 244 | Read all cells with SF attributes, preserving pending input. Allow 3843 bytes |
| SVC 246 | 246 | Stop program |

Use WCC keyboard restore and reset MDT when redisplaying. The terminal supports SBA, SF, IC, PT, RA, EUA, protected, hidden and numeric fields, Tab, arrows, backspace, Enter, Escape for Clear, F1–F12, Shift for PF13–24 and Alt+1–3 for PA. Read Modified returns AID, cursor address and SBA-delimited modified fields. PA and Clear have short replies. See terminal/parse-reply and examples/panel.asm. This is a local model 2 subset. Extended attributes, structured fields and TN3270 networking remain outside the implementation. Each blocking panel occupies a worker of the four-thread pool.

## Numerical changes

Selected normalized hexadecimal operations in execute/hfp-ops now use decimal intermediates, normalized hexadecimal fractions of 24, 56 or 112 bits, one hexadecimal alignment guard digit for addition and subtraction, and truncation or explicit rounding at result width. Division and square root use 96 decimal digits internally. ME and MER widen the product. Numeric FPRs do not preserve raw overlays, noncanonical zeros, or extended register pairs. Binary operations and unnormalized arithmetic retain the older approximations. Interrupt masks and all exceptional cases are not fully emulated. The example is a hand-written assembler equivalent of a Fortran dot product. No specific external Fortran binary was supplied.

Run `clojure -M -m esa390.core-test`. Tests exercise the panel headlessly. Swing requires a desktop.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
