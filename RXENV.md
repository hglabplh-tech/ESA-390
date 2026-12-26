# Programmable REXX ADDRESS environments in ESA390 0.82.3

A CMS program can install a named command handler, call an EXEC and
receive the EXEC's exit code. The EXEC addresses that handler with ordinary
REXX syntax. The handler returns a signed RC and optional lines of text.
The service is a guest extension of this teaching machine. It does not
implement IBM's native IRXSUBCM interface.

See [REXX output stems](REXX-RETURN.md) and [program transfer](HOST.md).

## Register a service from any language

Every registrar supplies an environment, handler language, CMS source
member and lifetime. The optional last field initializes a signed 32-bit
state word. It defaults to zero. The choice of handler language is
independent of the registering language.

| Lifetime | Visibility | Removed when |
| --- | --- | --- |
| TRANSIENT | Current invocation and nested synchronous calls | The registering call returns or unwinds |
| RESIDENT | Current CMS session, including reconnect | DROP, logoff or CP shutdown |
| SYSTEM | All CMS sessions of this CP instance | Authorized DROP or CP shutdown |

The following four registrations are alternatives. Install one at a time.
They expose the [RXSRV REXX handler](CMS/RXSRV.EXEC) as LABSVC.

### REXX

```rexx
/* REXX */
register environment LABSVC REXX RXSRV SYSTEM 100
exit rc
```

For variable operands use the function form. This is also available
as CALL RXREGISTER with the return code in RESULT.

```rexx
/* REXX */
service = 'LABSVC'
code = rxregister(service,'REXX','RXSRV','SYSTEM',100)
exit code
```

### Guest C90

```c
int main(void) {
    return rxregister("LABSVC", "REXX", "RXSRV", "SYSTEM", 100);
}
```

### Guest PL/I

```pli
PLISYS: PROC OPTIONS(MAIN);
  RETURN(RXREGISTER('LABSVC','REXX','RXSRV','SYSTEM',100));
END PLISYS;
```

### Assembler

[The complete RXSYS program](CMS/RXSYS.ASSEMBLE) sets R0 to 64 and
R1 to the address of the blank-padded field below, then issues SVC 242.

    CTRL     DC CL64'REGISTER ENVIRONMENT LABSVC REXX RXSRV SYSTEM 100'

### Invoke or remove the extension

Use EXEC RXSYS as MAIN in the new lab. In any CMS EXEC run

```rexx
/* REXX */
address LABSVC 'Next' with output stem result.
saved = rc
say result.1
exit saved
```

If MAIN calls first, expect LABSVC MAIN 101. If OTHER calls next,
expect LABSVC OTHER 102. USERID() identifies the current caller.
RXSET and RXWORD access the entry's word. RXCMD() returns the command.
PARSE ARG can also read it. RXNAME() returns LABSVC.
SAY supplies response lines and EXIT returns RC.

In a MAIN or OPERATOR EXEC use QUERY ENVIRONMENT LABSVC and
UNREGISTER ENVIRONMENT LABSVC. Alternatively use the control environment
ADDRESS RXENV 'DROP ENVIRONMENT LABSVC'. To try the short-lived version
with an initial word of 40, run EXEC RXREG.

### Security and lifecycle

Only MAIN and OPERATOR can create or remove SYSTEM registrations. They
are not added to cp.edn or the disk format. System names take precedence
over any earlier private names. A visible registration cannot be replaced.
A handler runs with the caller's authority, including CMS disk search,
device access and HOST policy. It never inherits the registrar's credentials.
Only publish reviewed code from a trusted source. The entire SYSTEM address space is shared
between callers and must not contain credentials or private data. A busy SYSTEM
entry queues concurrent top-level requests in FIFO order. The API does not provide a privileged
kernel plug-in, an automatic restart service or cross-machine persistence.

## Resident program storage in 0.82.3

Registration pins the program. The first ADDRESS request initializes its private
working storage under the caller's authority. Each subsequent request resumes
at the event boundary. A return ends one request. No thread runs while idle.
Place one marker at the outermost program level after initialization.
Without a marker the handler processes each event from the first statement
with retained data. Ordinary assignments run again, so move resets above
the marker. TRANSIENT still runs the entire handler on each call.

| Language | Boundary | Retained data |
| --- | --- | --- |
| [C90](CMS/RXMEMC.C) | RXREADY(); | Globals, outer main block, malloc objects and pointers |
| [PL/I](CMS/RXMEMP.PLI) | CALL RXREADY; | MAIN frame, STATIC, CONTROLLED and BASED allocations |
| [REXX](CMS/RXMEMR.EXEC) | RXREADY: on a line by itself | Variables and stems |
| [Assembler](CMS/RXMEMA.ASSEMBLE) | RXREADY instruction label | 64 KiB image with writable data |

These markers are teaching-machine extensions. Declare persistent variables
before the marker. In C and PL/I the service has a 1 MiB storage budget.
Helper call frames expire normally. In C the current argv and its strings
are temporary. Copy any text you want to keep. In REXX read the current
command after the label with PARSE ARG or RXCMD(). In assembler the
supervisor rebinds registers and overwrites request buffers on each call.
Keep data in the program's writable storage, outside the ABI buffers.

The four examples return 1, 2, 3 on successive calls without using RXWORD.
For an existing disk, put the four RXMEM files into the configured HOST
upload root. Import RXMLOAD.EXEC as RXMLOAD EXEC A in TEXT mode and run
EXEC RXMLOAD as MAIN. Existing members are skipped. The older RXLOAD
installer still covers the original examples. New labs have all four handlers.

```rexx
/* REXX */
register environment COUNTER C RXMEMC RESIDENT
if rc <> 0 then exit rc
address COUNTER 'first'
say rc
address COUNTER 'second'
say rc
exit 0
```

From another EXEC in that session issue ADDRESS COUNTER 'third' and
SAY RC. UNREGISTER ENVIRONMENT COUNTER releases the registration.
Register it again to start at 1. Two names for the same source have
independent storage. SYSTEM shares the same data between users including
after registrar logoff. Do not retain secrets or user-specific access decisions.
I/O handles, cancellation and execution budgets are request-local. Nested busy
calls return 12. A failed operation may have modified service memory.
Only RXWORD has a staged commit guarantee. Drop and reinstall a damaged
service. Removal releases the runtime for JVM garbage collection. It does
not promise immediate physical memory erasure. No heap is saved to disk.

## First experiment

On a fresh lab, sign in as MAIN and enter

    CC RXSTART A
    CRUN RXSTART A

[RXSTART.C](CMS/RXSTART.C) registers MYC for this invocation and calls
[RXTEST.EXEC](CMS/RXTEST.EXEC) with Harry as the argument. Its command
goes to [RXCHAND.C](CMS/RXCHAND.C). The one reply line is MYC: Hello Harry.
The handler returns 7. RXTEST verifies both the line and RC before it
returns 0. The registration disappears when RXSTART returns.

The [single-source version](CMS/RXSELF.C) calls rexx() directly and
registers its own CMS member. It starts with
argc equal to one. The second activation sees argc equal to two. Use
CC RXSELF A and CRUN RXSELF A with no additional operands. The two
activations have separate heaps.

For a migrated disk, transfer just the members you want from the CMS
folder using TEXT. New labs include the original 15 demonstration members and four memory examples.
For an existing disk, copy the 15 demo files into the configured HOST
upload root. Transfer [RXLOAD.EXEC](CMS/RXLOAD.EXEC) manually as RXLOAD
EXEC A in TEXT mode and run EXEC RXLOAD as MAIN. This optional installer
reports RC 4 for each existing file and never replaces an existing member.
Inspect any skipped handler source before registering it as SYSTEM.
No guest disk changes are required by the runtime. No VM-State format
or configuration UUID changes are required.

## Calls and control records

C90 exposes int rxenv(const char *request), int rxword(void) and
int rxset(int value) as built-ins. PL/I exposes RXENV, RXWORD and RXSET,
plus RXNAME() and RXCMD() for the callback. In either language RXENV
accepts one string. Assembler calls SVC 242 with a counted EBCDIC buffer.
Text command names and verbs are case insensitive. Arguments after the EXEC name keep
their case. The API accepts the following records.

| Request | Action |
| --- | --- |
| REGISTER MYC C RXCHAND TRANSIENT | Resolve RXCHAND C on the CMS search path and install a temporary command environment. |
| REGISTER MYPLI PLI RXPHAND RESIDENT | Keep this PL/I handler in the signed-in VM session. |
| REGISTER MYASM ASM RXAHAND RESIDENT | Assemble a bounded single-section command handler. |
| EXEC RXTEST Harry | Run RXTEST EXEC with its argument and return the EXEC exit code. |
| QUERY MYC | Return 0 if the name is registered, otherwise 8. |
| DROP MYC | Remove an inactive registration, releasing its state. |

The name is one to eight characters. Start with a letter, @, $ or #,
then use the same set plus digits. Use C, PLI, ASM or REXX to select the CMS
file type C, PLI, ASSEMBLE or EXEC. Use self-contained handler sources. The
registration stores a snapshot of the member. Drop and register again
after editing. There is no TEXT-deck dependency for a callback.

REGISTER ENVIRONMENT and REGISTER are equivalent in text records.
The optional fixed RXE1 record occupies 48 character positions. Fields
are left aligned and padded on the right with spaces. Use uppercase
verbs. QUERY and DROP leave the last three fields blank. EXEC uses the
variable text form so the argument can contain spaces.

| Offset | Width | Example | Meaning |
| ---: | ---: | --- | --- |
| 0 | 4 | RXE1 | Format identifier |
| 4 | 8 | REGISTER | Operation |
| 12 | 8 | MYASM | Environment |
| 20 | 8 | ASM | Handler language |
| 28 | 8 | RXAHAND | CMS member |
| 36 | 12 | RESIDENT | Lifetime |

An assembler caller sets R0 to the number of bytes and R1 to the record
address. SVC 242 returns the code in R15. The [assembler registrar](CMS/RXAREG.ASSEMBLE)
builds all six fields. C callers using this layout append a terminating
NUL after the 48 characters. PL/I passes all 48 positions as a string.

## Lifetimes and isolation

TRANSIENT entries belong to the running guest invocation and its synchronous
REXX calls. Returning or unwinding the program removes their visibility.
RESIDENT entries belong to the logged-in session, survive program return
and a reconnect to that session, and end with DROP, LOGOFF or VM shutdown.
SYSTEM entries survive the registering session. No background thread stays running.

A successful registration initializes its own record. The registry contains the environment name, language, member, lifetime,
handler snapshot, busy flag and one signed 32-bit user word initially zero unless supplied.
Only TRANSIENT starts with fresh working storage on each request. Update the word with rxset in C
or RXSET in PL/I and read it with rxword or RXWORD. A normal handler return
commits the word even when RC is nonzero. A thrown handler error discards
the staged word. Outside a handler RXWORD returns zero and RXSET returns 12.

The controller reserves built-in names including HOST, CMS, CP, COMMAND,
XEDIT, PANEL, TCPIP, MVS and TSO. Each call belongs to the current CMS
session. C and PL/I callbacks use the caller's device services and
permissions. A new environment does not grant host file access. Only
register trusted guest sources. TSO and isolated batch interpreters have
no CMS registration API.

## Handler calling conventions

- C receives argc 2, argv[0] as the environment name and argv[1] as the
  entire evaluated command. Send lines with printf and return an integer.
- PL/I uses a no-argument MAIN, RXNAME(), RXCMD(), PUT SKIP LIST and RETURN.
- Assembler receives R0 input length, R1 input pointer, R2 reply buffer,
  R3 initially zero, R4 pointer to the eight-byte padded name, R5 the
  user word, R13 save area, R14 return address and R15 entry address.
  Set R2 to the reply address and R3 to its byte length, update R5 if
  needed, set R15 to RC and return with BR 14. A zero length returns
  no data. The command and response are EBCDIC. This leaf routine runs
  in 64 KiB with a restricted instruction set, no supervisor calls and
  a 10,000-instruction budget. These restrictions apply to the callback.
  Its registering program is a normal CMS guest program.

REXX receives ordinary RC and CMDRESULT. or a chosen output stem. Capture
RC before the next command. WITH OUTPUT STEM suppresses automatic echo.

```rexx
/* REXX */
address MYPLI 'MiXeD command' with output stem lines.
saved = rc
do i = 1 to lines.0
  say lines.i
end
exit saved
```

## Resident examples

    PLI RXBEGIN A (BOTH
    RUN RXBEGIN
    EXEC RXCHECK

[RXBEGIN](CMS/RXBEGIN.PLI) registers [RXPHAND](CMS/RXPHAND.PLI) and
calls [RXCHECK](CMS/RXCHECK.EXEC). Expect MYPLI Hello PL/I 1 and then
MYPLI Hello PL/I 2. The last number demonstrates the retained word.

    ASSEMBLE RXAREG
    RUN RXAREG
    EXEC RXASM

[RXAHAND](CMS/RXAHAND.ASSEMBLE) echoes the command Check 123 and returns
3. [RXASM](CMS/RXASM.EXEC) reads a stem and returns the same code.
Manage both registrations using [RXCTL](CMS/RXCTL.C).

    CC RXCTL A
    CRUN RXCTL A "QUERY MYASM"
    CRUN RXCTL A "DROP MYASM"
    CRUN RXCTL A "DROP MYPLI"

## Diagnostics and limits

| Code | Control operation |
| ---: | --- |
| 0 | Success |
| 4 | Duplicate name |
| 8 | Missing member or absent registration |
| 12 | Reserved name, active handler or unavailable service |
| 16 | Invalid request, invalid control block or compilation error |
| 24 | Handler execution failed |
| 28 | Registration or source limit |

EXEC passes through the program result. A handler can return its own codes.
Unknown ADDRESS targets retain the interpreter's existing RC of -3.
Busy private handlers, nested waits and callback cycles return 12. The
limits are 32 registrations per table, 65,536 source characters per
member, eight nested handler names, 4,096 command characters, and 4,096
bytes per assembler input or reply. C and PL/I handlers get a separate
1 MiB guest context. See [the executable tests](test/esa390/rxenv_test.clj)
and [the controller](src/esa390/rxenv.clj).
