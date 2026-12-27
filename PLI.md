# PL/I on ESA/390 0.82.4

[CMS list controls with a REXX filler](LIST-GUEST.md) — LSTPUT, LSTOPEN, LSTGET and ListItem for C90, PL/I, Fortran and COBOL.

[Programmable REXX ADDRESS environments](RXENV.md)

This teaching compiler targets the ESA/390 guest runtime. It accepts a
subset of PL/I. It does not produce standalone IBM Enterprise PL/I binaries.

## First run in CMS

Create a member on a writable disk, then compile it. The first command is
one line. The final command loads the TEXT deck and starts it.

    WRITE PLHELLO PLI A HELLO: PROC OPTIONS(MAIN); PUT SKIP LIST('HELLO WORLD'); END HELLO;
    PLI PLHELLO A (BOTH
    LOAD PLHELLO (START

Expected display

    HELLO WORLD
    RC 0

PL1 is an alias for PLI. Both read a file of type PLI. The default disk is A.
The assembler output and TEXT deck go to the source disk. Choose a writable
disk. Existing outputs of the selected type are replaced. BOTH performs two
writes. Check the command status before starting a program.

| Command | Result |
| --- | --- |
| PLI PLHELLO A | PLHELLO ASSEMBLE A |
| PLI PLHELLO A (ASM | Same as ASSEMBLE output |
| PLI PLHELLO A (TEXT | PLHELLO TEXT A only |
| PLI PLHELLO A (BOTH | Both members |
| ASSEMBLE PLHELLO | Rebuild TEXT from the assembler member |
| LOAD PLHELLO | Load without running |
| START | Start the loaded program |
| RUN PLHELLO | CMS searches EXEC and MODULE before TEXT |

## Examples

The demo installer includes the new members. On an existing image upload
the required files from CMS into your own disk. The update does not edit
existing user disks. Run PLDEMO only where PLDEMO DATA A may be replaced.

| Member | What to try |
| --- | --- |
| [PLNUM](CMS/PLNUM.PLI) | Compare a 31-digit fixed balance with floating point, packed and edited values. |
| [PLMEM](CMS/PLMEM.PLI) | Observe aliases, explicit allocation and stacked generations. |
| [PLPANEL](CMS/PLPANEL.PLI) | Use [PAIR](CMS/PAIR.PANEL) and inspect the submitted fields. |
| [PLKEY](CMS/PLKEY.PLI) | Insert, read, rewrite, position and delete rows on a disposable KSDS. |
| [PLDEMO](CMS/PLDEMO.PLI) | PLI PLDEMO A (BOTH then RUN PLDEMO. Expect HARRY 18 and arr 3. |
| [PLSTR](CMS/PLSTR.PLI) | Use [PLLIB](CMS/PLLIB.PLI) on the same disk. Expect HE RLD. |
| [PLSOCK](CMS/PLSOCK.PLI) | Local PING client. Prepare the endpoint before execution. |
| [PLVSAM](CMS/PLVSAM.PLI) | Batch DD F must refer to a writable, empty KSDS. |
| [PLMVS](CMS/PLMVS.JCL) | Build from SYSIN using PGM=PLI, then execute PGM=PLIRUN in the same job. |
| [PLVSE](CMS/PLVSE.JCL) | Compile [PLBATCH](CMS/PLBATCH.PLI), link the phase and run it. |

MVS SYSLIN receives the assembler listing when assigned. PLIRUN reuses
the job's last compiled listing and the existing CRUN supervisor path.
VSE EXEC PLI,SOURCE=member stages a PLI source member for LNKEDT.
Both batch examples print PL/I OK 12. They use the teaching system's JCL.
The historical PL1LFCLG catalog procedure and MVT IEBCOPY tape restoration
are not supplied. For historical fixed cards, extract only the PL/I source
from SYSIN and drop sequence columns 73 through 80 before compiling.

## Language boundaries

- A unit starts with a named PROC or PROCEDURE. The first procedure is
  the no-argument entry. END may repeat the name. Statements end in a
  semicolon. Comments use slash-star delimiters. Apostrophes inside
  strings are doubled. Keywords are case insensitive.
- MAIN selects the first top-level procedure. OPTIONS accepts MAIN,
  REENTRANT (RENT), RECURSIVE, INTERNAL, EXTERNAL, BYADDR and BYVALUE.
  Each run has private activations. REENTRANT documents this property.
  Re-entering an active procedure requires RECURSIVE. Set the JVM
  property -Desa390.pli.depth=80 to change the default depth of 64
  (range 1 to 128, including MAIN). STATIC persists across calls in one run.
- Use CALL or expression calls. For compatibility the default is BYVALUE.
  BYADDR aliases a writable variable. Use matching declarations. Do not
  pass literals, expressions or array elements by address. Internal
  procedures can access enclosing variables while their owner is active.
  Use unique procedure and generic names throughout a linked program.
- RETURNS requires a result at run time. The receiver checks pointer
  values, applies numeric range and scale rules, edits pictures and
  shortens character results to the declared width. CHAR(*) keeps the
  actual length. Character variables retain dynamic string semantics
  without fixed-width blank padding. A procedure without RETURNS retains
  the legacy result convention. STOP returns from the current activation.
- Each DCL introduces one variable or structure. INIT accepts an expression.
  Use DCL PRICE(0:2) FIXED DEC(9,2) for an automatic one-dimensional
  array. With one bound the first index is 1. LBOUND, HBOUND and DIMENSION
  query the bounds and count. Subscripts are checked. Whole-array
  expressions, multidimensional arrays and implicit declarations are absent.
- Use IF THEN ELSE, SELECT with WHEN and OTHERWISE, DO groups,
  DO WHILE (pre-test), DO UNTIL (post-test), or counted DO with TO and
  nonzero signed BY. ITERATE and LEAVE affect the innermost loop.
  See [the invoice example](CMS/PLLOOP.PLI). ON ERROR, ON ZERODIVIDE
  and ON OVERFLOW provide local recovery for supported statement errors.
- POINTER or PTR, BASED(P), ALLOCATE or ALLOC, SET(P), FREE, qualified
  access and pointer arrows work with checked runtime cells. A freed cell
  cannot be dereferenced. Addresses are not guest storage offsets.
  Structures support level 1 with level 2 scalar fields.
- CMS expands a standalone %INCLUDE member; line once from member PLI
  on the same disk. Place it inside the outer procedure. This mechanism
  allows reusable PL/I helpers without Java changes. It is not a macro processor.

## Typed procedure calls and separate units

[PLPROC](CMS/PLPROC.PLI) passes a procedure as an ENTRY argument, modifies a
caller variable and computes a factorial. Its overloads print the selected
type before any conversion to the target parameters.

    PLI PLPROC A (ASM
    ASSEMBLE PLPROC
    LOAD PLPROC
    START

Expected output

    INT DEC F24 F53 VAR8 OTHER
    5 120 25

GENERIC compares arity and each argument in order. A numeric pattern
distinguishes fixed and floating values, radix, signedness and varying
storage. Explicit precision and scale must match. Omitting precision
matches the same family. Character patterns distinguish varying storage
and length. CHAR(*) matches any fixed character length. A single * matches
any scalar. Picture masks must match exactly. A candidate wins only if
it improves at least one position without losing at any other position.
Ties and missing candidates are errors. Known argument types bind during
translation. Computed expressions without a static descriptor use their
runtime representation, which can lose the original width or scale.

A secondary entry such as ALT: ENTRY() RETURNS(FIXED BIN); starts at its
label after local initialization. Use DCL F ENTRY(FIXED BIN) RETURNS(FIXED BIN)
for a function parameter. For separately compiled exports see
[PLMAIN](CMS/PLMAIN.PLI) and [PLUS](CMS/PLUS.PLI).

    PLI PLMAIN A (OBJECT
    PLI PLUS A (OBJECT
    PLILINK PLTEST PLMAIN PLUS
    RUN PLTEST

Expect 42. PLIOBJ holds validated source with an ESAPLIO1 header.
PLILINK reads objects on disk A in the given order, checks external
prototypes against top-level definitions and generates ASSEMBLE and TEXT.
The combined source limit is 65,536 characters. This project format
requires the ESA390 guest runtime.

[PLMIX](CMS/PLMIX.PLI) calls guest C and assembler with signed fullwords.
COBOL and FORTRAN calls use zero-argument console programs. Sources must
be on disk A. [PLFROMC](CMS/PLFROMC.C) calls PLUS through pli_call.
For assembler, PLI PLUS A (CALLABLE emits an inline PLICALL member.
Supply the count in R0 and the address list in R1, mark the last address
with the high bit, then call PLSTUB via BASR. R15 receives the result.
See [the integration test](test/esa390/pli19_test.clj) for a complete caller.
These bridges do not implement a native Language Environment ABI.

## Built-ins

| Family | Supported calls |
| --- | --- |
| Text | LENGTH, SUBSTR, INDEX, CHAR, REPEAT, REVERSE, TRIM, LTRIM, RTRIM, SEARCH, VERIFY, TRANSLATE, UPPERCASE, LOWERCASE, UPPER, LOWER |
| Arithmetic | ABS, MAX, MIN, SIGN, MOD, CEIL, FLOOR, TRUNC, SQRT, EXP, LOG, LOG2, LOG10 |
| Angles | SIN, COS, TAN, SIND, COSD, TAND, ASIN, ACOS, ATAN, ATAN2, SINH, COSH, TANH, PI() |
| Pointer | NULL() |
| Guest socket extensions | TCPOPEN, TCPCONNECT, TCPSEND, TCPRECV, TCPSHUTDOWN, TCPEOF, TCPCLOSE |

SUBSTR starts at one. INDEX returns zero for no match. REPEAT('AB',2)
produces ABABAB. SEARCH and VERIFY accept two strings. TRANSLATE accepts
one or three arguments. Regular trigonometry uses radians. The D suffix
selects degrees. A domain or range error stops the invocation.
Built-ins are available directly or with DCL name BUILTIN.

Socket extensions use the existing [TCP/IP policy](TCPIP.md). They are
client helpers, not an implementation of IBM EZASOKET. With a local
test server on port 5099, allow only that endpoint on the host JVM
using -Desa390.tcpip.allow=127.0.0.1:5099 before -jar. Use numeric IPv4
and a port with TCPOPEN or TCPCONNECT. Send UTF-8 text with TCPSEND.
TCPRECV receives up to the requested byte count. One read may be short.
Use ASCII for simple protocols since multibyte characters can straddle
reads. No server, DNS or TLS support is added. Close handles explicitly.

## Real numbers and packed storage

The compiler uses checked [numeric descriptors](java/esa390/pli/Arithmetic.java)
and a [real math library](java/esa390/pli/RealMath.java). Values can be
entered with a decimal point or E/D exponent. Input is parsed in decimal.
Assignments apply the target precision. An integer typed as FIXED BIN(63)
can retain 9223372036854775807 without binary64 conversion.

| Declaration | Model |
| --- | --- |
| FIXED DEC(p,s) or PACKED DECIMAL(p,s) | 1 to 31 digits. Signed packed BCD with C or D sign. UNSIGNED uses F. |
| FIXED DEC(p,s) VARYING | A teaching extension. Omit unused leading digit pairs. The maximum remains p. |
| FIXED BIN(p,s) | Up to 63 magnitude bits signed or 64 unsigned. A scale of 3 uses steps of 1/8. |
| FLOAT BIN(p) | 24, 53 or 113 significant binary digits with subnormal steps. |
| FLOAT DEC(p) | 7, 16 or 34 significant decimal digits. |
| FLOAT HEX(p) | A teaching extension. 6, 14 or 28 significant hexadecimal digits and a base-16 exponent from -64 through 63. |

FIXED fractions truncate toward zero. A negative scale is accepted. Floating
formats round to nearest with ties to even. For example, 16777217 becomes
16777216 in FLOAT BIN(24) but remains 16777217 in FLOAT BIN(53).
The parser accepts adjustable precision and scale in declarations such as

    DCL P FIXED BIN INIT(9);
    DCL S FIXED BIN INIT(2);
    DCL VALUE FIXED DEC(P,S) VARYING;
    VALUE = -123.456;
    PUT SKIP LIST(VALUE,PACKEDHEX(VALUE),STORAGE(VALUE));

Expect -123.45 12345D 3. P and S are evaluated at declaration time.
SIZE(VALUE) reports maximum logical bytes. STORAGE(VALUE) reports the
current payload. The variable-length convention is local to this compiler.
Use PACKED(value,digits) to encode the current unscaled value as hex.
UNPACKED(hex,scale) validates digit and sign nibbles. PRECISION, SCALE,
PLACES, ROUND(value,places), DECIMAL, DEC, BINARY, BIN, FLOAT, FIXED and
TRUNCATE are available. For fixed DECIMAL and BINARY conversions pass the
precision and optional scale explicitly. Bare FIXED defaults to 15 digits.
Bare FLOAT defaults to 16 decimal digits. Bare FIXED BIN defaults to 31 bits.
Changing a declaration can now expose an overflow hidden by older releases.

For +, -, *, / and ** a floating operand selects floating arithmetic.
Within one radix, the wider operand wins. Decimal takes precedence over
binary, and either takes precedence over hexadecimal. Standalone fixed
operations use decimal intermediates. Division, powers and transcendental
functions use up to 80 working digits. SQRT, logarithms, exponentials and
trigonometric functions use guard digits, range reduction and series.
Angles above 64 integer digits are rejected for radian reduction. The
absolute argument limit for EXP is 15000. Overflow, division by zero,
underflow to zero and invalid domains raise errors. No NaN, infinity,
signed zero, complex arithmetic, IEEE status flags or selectable rounding
modes are provided. Transcendentals do not guarantee correctly rounded
last bits. The numeric model does not serialize IBM hardware float images.

## PICTURE and edited I/O

The [picture editor](java/esa390/pli/Picture.java) accepts PIC and PICTURE
declarations, the PIC(value,mask) and PICTURE(value,mask) functions,
and PUT EDIT using a list of P formats. For example

    DCL AMOUNT PIC 'ZZZ,ZZ9.99CR';
    AMOUNT = -123.45;
    PUT SKIP LIST(AMOUNT);
    PUT SKIP EDIT(-12.34)(P'(4)9.99CR');

The second line of output is 0012.34CR. A numeric picture retains its
value separately from its display text. A text field can be decoded by
assigning it to a numeric picture. The editor checks a decoded field by
formatting it again.

| Symbols | Meaning in this implementation |
| --- | --- |
| 9, Z, *, Y | Required digit, leading blank or star suppression, zero blanking |
| V, . | Implied point, visible point |
| S, +, -, $, CR, DB | Sign, currency and negative suffix editing |
| T, I, R | Sign overpunch for both signs, positive or negative |
| B, 0, comma, slash | Blank, zero and separator insertion |
| A, X, 9 | Alphabetic, character and digit positions in character pictures |
| E | Scientific exponent, for example 9.99E+99 |
| (n) | Repeat the following symbol, up to 1024 expanded positions |

Repeated signs and currency can float over suppressed digits. The editor
supports a single drifting symbol family. Mixed masks, all IBM legality
rules, locale-specific editing, nested format groups and GET EDIT are
outside this version. Use one leading mantissa digit for scientific editing.

## Memory and lifetime

Automatic objects live in their procedure frame. STATIC shares a cell
between calls in one run. CONTROLLED or CTL stores generations on a stack.
ALLOCATE pushes an initialized generation. FREE removes it and uncovers
the previous value. ALLOCATION or ALLOCN returns the current count.
BASED(P) resolves a checked pointer. ADDR(I) borrows the address of I.
FREE cannot release borrowed or static storage. Returning from a procedure
invalidates borrowed addresses of its automatic variables.

HEAPUSED() and HEAPFREE() report logical bytes for explicit allocations
and static cells. The budget is the smaller of 4 MiB and the remaining
guest storage at entry. SIZE and BYTESIZE report declared logical sizes.
The accounting excludes JVM overhead, automatic frames and stream buffers.
Always free owned cells before losing their last pointer. The model has
no raw addresses, pointer arithmetic, user-defined storage areas or
byte-level overlays. All execution state is discarded when MAIN ends.

## 3270 panel built-ins

Install PAIR PANEL A and PLPANEL PLI A. Compile PLPANEL with BOTH and
start it in CMS. PANEL first tries PANEL source and then a compiled STREAM.
The existing 3270 dialog supplies the AID and field contents. No REXX
program is needed. A response belongs to the current program run.

| Call | Result |
| --- | --- |
| PANEL('PAIR') | Display the form. Return 0 on success or 8 if unavailable. |
| PANELRC() | Last status, initially 8 |
| PANELAID() | ENTER or the pressed PF key |
| PANELCOUNT() | Visible input count, including empty fields |
| PANELNAME(i) | Name at one-based row and column order |
| PANELVALUE(i) | Text at that position |
| PANELGET('CITY') | Text by case-insensitive field name |

Protected labels and hidden entries are excluded. Check the return code
before reading values. Unknown names and invalid indices are errors.
The existing C panel interface keeps its original compact return order.

## File descriptors and VSAM

DCL F FILE RECORD declares a descriptor. OPEN FILE(F) INPUT uses DD:F.
Use TITLE('NAME DATA A') for CMS files. Ordinary text streams support
INPUT, OUTPUT, EXTEND, READ INTO, WRITE FROM, REWIND, PUT FILE and CLOSE.
Normal program return publishes buffered output. PUT LIST produces one
line per call. Structures with fixed CHAR or edited fields can be read
and written as positional text. Raw packed fields are not a text layout.

Use [PLKEY](CMS/PLKEY.PLI) only on an empty test KSDS with a four-byte
key at offset zero. Bind a writable cluster as DD F through the batch
adapter. OPEN FILE(F) UPDATE enables the following operations.

    WRITE FILE(F) FROM('0001Ada') KEYFROM('0001');
    READ FILE(F) INTO(ROW) KEY('0001');
    REWRITE FILE(F) FROM('0001Eve');
    POINT FILE(F) KEY('0001');
    READ FILE(F) INTO(ROW) KEYTO(K);
    DELETE FILE(F) KEY('0001');
    REWIND FILE(F);

The adapter calls the mounted [VSAM driver](VSAM.md). KSDS keys are
EBCDIC strings. RRDS and VRRDS use positive relative record numbers.
ESDS uses byte addresses assigned on insert. ESDS replacements preserve
record size and ESDS deletion is rejected. Fixed records are padded with
EBCDIC blanks. Text reads trim trailing whitespace. An explicit KSDS
KEYFROM must match the key embedded in the record. REWRITE and DELETE
can use the current record. POINT positions at or above the requested key.
ON ENDFILE(F) and ON KEY(F) accept a local action for EOF and missing or
duplicate keys. Unhandled feedback propagates as an error. Read-only SHR
assignments reject writes. Updates take effect immediately without rollback.
There is no LDS text interface, alternate index processing, cross-record
transaction or direct VSAM mount through CMS TITLE.

## Compiler design and tests

The [Java front end](java/esa390/pli/Pli.java) compiles expressions and
statements to executable closures. It checks syntax and call arity before
output. Many type and name checks occur at run time. The [Clojure backend](src/esa390/pli.clj)
emits a real assembler entry stub with SVC 254, a target exit and a
length-prefixed UTF-8 payload tagged PLI1 plus a zero byte. The runtime
recompiles the embedded source at entry. The existing assembler and
CMS object writer generate the TEXT deck. Source is recoverable from the deck.
This is the same execution model as the C runtime path. The source limit
is 65531 UTF-8 bytes after inclusion. Call depth is 64 and execution is
limited to one million statement and loop ticks. Run trusted teaching
examples. These limits are not a security sandbox.

Run sh build.sh --offline and sh tools/test-release.sh from the project root.
The [numeric and device tests](test/esa390/pli18_test.clj) exercise numeric bounds, generations, panels and VSAM. The [PL/I tests](test/esa390/pli_test.clj) use temporary disks, local
sockets, a KSDS, MVS and DOS/VSE. No personal state is needed.

## Design references

- [PL1CompInPy](https://github.com/hglabplh-tech/PL1CompInPy) for the front-end design, declarations and file model.
- [IBM Enterprise PL/I Language Reference](https://www.ibm.com/docs/en/SSY2V3_6.1/pdf/lrm.pdf) for expression and built-in terminology.
- [IBM REPEAT](https://www.ibm.com/docs/en/epfz/5.3.0?topic=subroutines-repeat) for the additional-copy convention.
- [IBM socket CALL API](https://www.ibm.com/docs/en/zos/3.2.0?topic=ciapi-call-instruction-application-programming-interface-api) for comparison.
