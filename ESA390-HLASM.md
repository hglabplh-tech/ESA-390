# ESA/390 assembler, macro processor and interpreter

**Version 0.11.0 · Clojure 1.11.1 · Engineering reference**

This project assembles a documented subset of IBM High Level Assembler (HLASM) syntax into classic 80-byte OBJ records. It also exposes an instruction interpreter with editable handlers. The encoder can produce a deck independently of the execution semantics. See [VSAM.md](VSAM.md) for execution limits and the new access methods.

## 1. Build and verify

Run from the directory containing project.clj. Use either Leiningen or Clojure CLI.

```sh
lein test
lein run -m esa390.emit examples/multi.asm MAIN examples/multi.obj
# Equivalent CLI commands
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M -m esa390.emit examples/multi.asm MAIN examples/multi.obj
python3 examples/check_deck.py
```

The example writes seven 80-byte records. The Python check reads the binary independently, applies two address adjustments and checks the entry point. The sample is a binding fixture. Do not execute it as a standalone application.

| Task | Entry point |
|---|---|
| Read machine instructions with numeric operands | esa390.parser/parse-line |
| Read an unexpanded mixed program | esa390.parser/parse-source |
| Expand macros and assemble source | esa390.assembly/assemble |
| Generate a Java byte array or write a file | esa390.emit/emit or emit! |
| Inspect the catalog | esa390.Instructions/lookup |
| Execute an IR instruction | esa390.interpreter/execute |
| Trace or limit a program | esa390.interpreter/run |

Namespace case matters on case-sensitive file systems. Hyphens in namespace names map to underscores in filenames.

## 2. Program status word and CPU

The map in esa390.PSW uses IBM bit numbering, starting at the most significant bit. The model stores reserved bits implicitly as zero. A cleared initial-reset PSW has all fields set to zero. It is an invalid execution PSW in ESA/390 mode because bit 12 must be one. A CPU entering IPL immediately after reset need not expose the intermediate zero state. The eight IPL bytes supply the actual initial address. The interpreter makes no attempt to boot a real operating system.

| Bit positions | Map keys in order | Meaning |
|---|---|---|
| 1, 5, 6, 7 | :per, :dat, :io, :external | Event recording, dynamic address translation, I/O and external masks |
| 8–11 | :key | Storage protection key |
| 12–15 | :ec, :machine-check, :wait, :problem | ESA format indicator, machine-check mask, wait and problem states |
| 16–17 | :asc | Address-space control |
| 18–19 | :cc | Condition code, 0 to 3 |
| 20–23 | :fixed-overflow, :decimal-overflow, :exponent-underflow, :significance | Program mask |
| 32 | :amode31 | 0 selects 24-bit addressing, 1 selects 31-bit addressing |
| 33–63 | :ia | Instruction address in bytes |

```clojure
(require '[esa390.PSW :as psw] '[esa390.interpreter :as vm]
         '[esa390.assembly :as asm] '[esa390.parser :as p]
         '[esa390.dispatch :as dispatch] '[esa390.emit :as emit])
(def cpu (vm/initial-state))
(reset! (:psw cpu) (psw/load-ipl [0 8 0 0 128 0 1 0]))
(:ia @(:psw cpu)) ; 256
(psw/set-cc! cpu 1)
(psw/matches? cpu 7) ; true
```

Each CPU owns a PSW atom. Steps share that atom. Retain (psw/snapshot cpu) for a historical value. Trace callbacks get independent copies. Initial PSW maps and :cc overrides are accepted. Use separate initial states for independent runs. Register and memory updates still require the returned CPU map.

BC, BCR, BRC, BRCL and aliases test mask bits 8, 4, 2, 1 for CC 0 through 3. BNE uses 7. Register zero suppresses BCR. run and step map byte addresses to IR indices from encoded lengths. Supply :origin or :program-locations for relocated or non-contiguous code. For standalone execute supply :address-index and :locations for taken branches. :pc remains an IR index. :ia is independent. See examples/interpreter.clj.

Comparison yields 0 equal, 1 low, 2 high. Signed arithmetic uses 3 for overflow. Logical arithmetic encodes carry in bit 1 and nonzero in bit 0 of the two-bit result. Supply :memory as a byte vector for storage operands and :fpr as numeric register values. Storage defaults to unavailable. No interrupt delivery, concurrent storage synchronization, full IEEE exception handling or address wrapping within a multi-byte operand is simulated.

### Implemented handler groups

- branch — B, BC, BCR, BE, BER, BH, BHE, BHER, BHR, BL, BLE, BLER, BLH, BLHR, BLR, BM, BMR, BNE, BNER, BNH, BNHE, BNHER, BNHR, BNL, BNLE, BNLER, BNLH, BNLHR, BNLR, BNM, BNMR, BNO, BNOR, BNP, BNPR, BNZ, BNZR, BO, BOR, BP, BPR, BR, BRC, BRCL, BZ, BZR, J, JC, JE, JH, JHE, JL, JLE, JLH, JM, JNE, JNH, JNHE, JNL, JNLE, JNLH, JNM, JNO, JNOP, JNP, JNZ, JO, JP, JZ, NOP, NOPR
- compare-long — CLCL, CLCLE
- compare-swap — CDS, CS
- decimal-op — AP, CP, SP, ZAP
- fp-compare — CD, CDBR, CDR, CE, CEBR, CER, CXBR, CXR, KDBR, KEBR, KXBR
- fp-sign — LCDBR, LCDR, LCEBR, LCER, LCXBR, LCXR, LNDBR, LNDR, LNEBR, LNER, LNXBR, LNXR, LPDBR, LPDR, LPEBR, LPER, LPXBR, LPXR, LTDBR, LTDR, LTEBR, LTER, LTXBR, LTXR
- integer-op — A, AH, AHI, AL, ALC, ALCR, ALR, AR, C, CH, CHI, CL, CLR, CR, L, LA, LCR, LH, LHI, LNR, LPR, LR, LTR, N, NR, O, OR, S, SH, SL, SLB, SLBR, SLR, SR, ST, X, XR
- masked — CLM, ICM
- program-mask — IPM, SPM
- shifts — SLA, SLDA, SRA, SRDA
- storage — CLC, CLI, MVI, NC, NI, OC, OI, TM, XC, XI
- test-mask — TMH, TML
- test-set — TS
- translate-test — TRT


See [EXECUTION.md](EXECUTION.md) for local and external routes. Missing machine providers now raise an exception.

## 3. Instructions and intermediate representation

```clojure
(require '[esa390.Instructions :as i] '[esa390.object-deck :as obj])
(i/lookup "AP")                           ; :format :SS, :variant :SS2
(def ir (p/parse-line "LR 3,5"))          ; [:LR :RR 24 3 5]
(obj/hex (obj/encode ir))                  ; "18 35"
(vm/run [ir] {:cpu cpu :table dispatch/esa93 :max-steps 10})
```

Each catalog tuple is [string keyword family]. Each executable vector is [base variant numeric-opcode operands...]. For example BR 14 expands to BCR 15,14. Metadata retains :mnemonic and optionally :label. Preserve metadata when writing EDN with *print-meta*. Without that metadata dispatch selects the canonical handler. The jump table contains Vars, allowing REPL replacement. The optional :trace function receives before, IR and after.

| Operand notation | Interpretation |
|---|---|
| r, m | Register or mask, 0–15 |
| u8, u16, s16 | Unsigned or signed immediate |
| db, dxb | Displacement and base, with optional index for dxb |
| dl4b, dl8b | Displacement, logical length, base. The encoder stores length minus one |
| drb | Displacement, register, base |
| rel16, rel32 | Signed halfword displacement. A star-relative source expression uses bytes |

RR generally occupies two bytes, RX and RS four, SS six. The variant column in Appendix B controls the precise field layout. Opcode values for split opcodes are logical numbers, not a byte dump. The catalog contains 432 directly encoded names and 71 parser aliases. The esa93 flag identifies the project's historical selection. It is not a certified IBM instruction inventory. Later extensions coexist with the ESA/390 entries.

## 4. Source, sections and symbols

Use free-form lines with an optional label, operation and comma-separated operands. A leading asterisk marks a comment. A semicolon starts a trailing comment outside quoted data. Quote an apostrophe twice. Use unambiguous symbol names. A symbolic instruction may initially be a map with :op and :operands. Only resolved IR vectors may be passed to the interpreter.

```asm
MAIN     CSECT
         USING *,12
MOVE     OPSYN LR
GO       MOVE 3,5
         BR 14
PTR      DC A(DATA)
LIMIT    EQU (3+5)*2
POOL     LOCTR
CONST    DC EH'1.000000476837158203125R4'
DATA     RSECT
BACK     DC A(MAIN+2)
         DC D'1.5'
         END GO
```

```clojure
(def source (slurp "examples/multi.asm"))
(def result (asm/assemble source))
(mapv (juxt :section :locations :symbols) (:sections result))
(emit/emit! "demo.obj" "MAIN" source)
```

For multiple sections, :sections is an ordered vector. Top-level fields mirror the first section with module entry metadata. For a single section use the result directly. The section argument of emit names the first SD record. Keep it identical to the source name. Each loadable section starts at offset zero. MAIN has 12 bytes and DATA has 16 bytes. The pointer at MAIN+4 refers to DATA. The pointer at DATA+0 refers to MAIN+2.

The layout pass groups named counters by first appearance and concatenates resumed fragments. New counters start on a doubleword boundary in this implementation. Keep USING and DROP within the intended layout group. DSECT defines offsets without emitting bytes. RSECT marks a read-only section in the module. The interpreter does not enforce storage protection.

Expressions support signed decimal integers, symbols, current location (*), unary signs, parentheses, addition, subtraction, multiplication and integer division. Products and quotients require absolute operands. An expression carries a constant and signed relocation coefficients. Two addresses in the same section subtract to an absolute difference. EQU and ORG need known values. ORG only advances. Forward instruction labels and address constants are resolved after layout. General expressions are available in EQU and address constants. The machine operand grammar accepts a narrower symbol-plus-offset form.

USING records a base assumption. It never writes a GPR. Resolution chooses the smallest nonnegative displacement up to 4095 and breaks ties in favor of the higher register. DROP removes assumptions. A relative branch must target an even byte distance. Use an address constant for references to other sections.

## 5. Data and floating point

| Types | Encoding |
|---|---|
| C, X, B | EBCDIC Cp037 text, hexadecimal digits, binary digits |
| H, F, FD | Signed big-endian integers, 2, 4 and 8 bytes |
| P, Z | Packed and zoned decimal integers with C/D sign |
| E/EH, D/DH, L/LH | IBM hexadecimal floating point, 4, 8 and 16 bytes |
| Y, A, V, Q | Short address, address, external reference, external dummy offset |

DC emits values. DS reserves zero-filled space in this compact deck model. For example DS 0F aligns without allocating a fullword. CL8 specifies a byte length. 3H repeats a halfword three times. DS and DC support subsets of HLASM modifiers. Identical literal text is shared within a pool. LTORG or section end emits the pool in descending alignment order. Pool placement uses a simplified doubleword boundary. Branch around executable-region pools when necessary.

IBM HFP uses a sign bit, a seven-bit excess-64 exponent and a fraction of 24, 56 or 112 bits. Extended format uses two 56-bit halves. For nonzero normalized values the magnitude is the fraction integer divided by 2 to the fraction width, multiplied by 16 to the unbiased exponent. The encoder starts with decimal arithmetic. Only natural storage widths are supported.

| Nominal suffix on EH, DH or LH | Rounding |
|---|---|
| R1 | Nearest, ties away from zero. Also the project default |
| R4 | Nearest, ties to even |
| R5 | Toward zero |
| R6 | Toward positive infinity |
| R7 | Toward negative infinity |

```clojure
(require '[esa390.floating-point :as fp])
(fp/encode :E "1.5")                        ; [65 24 0 0]
(fp/decode [65 24 0 0])                     ; 1.5M
(def memory (:bytes (asm/assemble "DC D'-2.5'")))
(vm/read-floating (assoc cpu :memory memory) 0 :D)
```

decode returns BigDecimal. read-floating converts short and long values to JVM Float and Double and keeps extended values as BigDecimal. This conversion may lose range or precision. Supply a function of memory, byte address and type under :read-hfp to change it. The decoder assumes a valid extended representation. It does not validate the second exponent.

## 6. Macro assembler

The expansion stage runs on source strings before operation synonyms and parsing. Use assemble directly for macro source. COPY obtains source from the :copies map. It has no implicit host library search.

```asm
         MACRO
&LABEL   FLOAT &NUMBER,&TYPE=E
         AIF ('&TYPE' EQ 'D').LONG
&LABEL   DC E'&NUMBER'
         MEXIT
.LONG    ANOP
&LABEL   DC D'&NUMBER'
         MEND
DEMO     CSECT
ONE      FLOAT 1.5
TWO      FLOAT -2.5,TYPE=D
         END
```

FLOAT is a user macro in examples/float_macro.asm. The optional label is passed through the prototype. Positional parameters precede keyword overrides. A period terminates a substituted variable name. Calls can generate further macro calls. The macro processor bounds expansion and body execution to prevent runaway recursion.

- LCLA, LCLB and LCLC initialize local scalar variables. GBLA, GBLB and GBLC share values within one assembly. SETA uses integer arithmetic. SETB accepts boolean expressions. SETC substitutes text.
- AIF supports comparisons EQ, NE, LT, LE, GT and GE, parentheses, NOT, AND, OR and XOR. Quoted strings compare using JVM string ordering. AGO accepts a sequence symbol or a one-based computed target list. ANOP marks a target and MEXIT exits early.
- &SYSNDX, &SYSMAC and &SYSLIST are simplified substitution strings. This processor does not provide complete IBM system-variable semantics, indexed SET arrays, full attribute syntax, arbitrary nested macro definitions or the complete conditional assembly language.

## 7. Hooks and extension points

```clojure
(def options
  {:data-hooks {:C (fn [{:keys [value]}]
                     (mapv #(bit-and 255 %) (.getBytes ^String value "UTF-8")))}
   :directive-hooks {:PUNCH (fn [state row]
                              (update state :punch (fnil conj []) (:args row)))}
   :copies {"FIELDS" "FIELD DS F"}})
(asm/assemble "COPY FIELDS\nDC C'Hi'\nPUNCH 'CARD'" options)
```

A data hook returns unsigned bytes for one unit. It owns explicit length handling. Assembly applies repetition and alignment. A specific key such as [:DC :C] overrides :C. Use [:DS :F] for reservations. A directive hook takes state and row and returns a state. Preprocessor and section boundaries are consumed before ordinary dispatch. User-provided hooks are trusted Clojure code.

| Namespace group | Responsibility |
|---|---|
| macros, conditions, source | Expansion, predicates and operation synonyms |
| parser, Instructions, formats, opcodes | Lexing, catalog and operand checking |
| sections, assembly, directives, controls | Layout, data and assembler state |
| expressions, address-resolution, literal-pools | Symbol arithmetic, deferred operands and pools |
| floating-point | IBM HFP conversion |
| relocations, linkage, object-deck, emit | Address fixups, card generation and file output |
| PSW, interpreter, dispatch, handlers | Processor state and editable instruction handlers |

## 8. Object modules and validation

The emitter writes binary FB 80 records with Cp037 identifiers and sequence numbers. SD defines a section. LD exports an entry. ER and WX identify strong and weak external references. XD describes an external dummy. TXT carries up to 56 bytes. Each uncompressed RLD item contains a reference ID, a position ID, a flag and a three-byte offset. The sign flag selects addition or subtraction. END identifies the entry section and offset.

For a real binder check, transfer examples/multi.obj in binary mode to an FB 80 dataset. Adapt examples/bind.jcl to local JOB and dataset conventions. Run IEWL and inspect SYSPRINT for return code, ESD entries, map and unresolved symbols. The job creates a temporary output library. It does not execute the module. No IBM binder run was available for this release. The independent Python check only verifies the supplied fixture.

**Compatibility limits.** This implementation targets classic OBJ with AMODE 31 and RMODE 24. It does not implement GOFF, every IBM macro facility, all relocation classes, full card-column handling or a complete CPU. Basic DXD/Q, signed A and V references, multiple sections and named counters are implemented. Keep external names within eight characters. COM records use a project shorthand with data descriptors. Unsupported directives fail unless a hook handles them. Source with literal pools or mutable macro state across reordered counter fragments needs manual verification.

## 9. References

1. IBM, [High Level Assembler Language Reference](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf), especially literal pools, DC, DS, conditional assembly and Figure 24 on rounding.
2. IBM, [Hexadecimal floating-point representation](https://www.ibm.com/docs/en/hla-and-tf/1.6.0?topic=lq-representation-hexadecimal-floating-point).
3. IBM, [Principles of Operation](https://publibfp.dhe.ibm.com/epubs/pdf/dz9zr001.pdf#page=153), ESA/390 mode and initial reset.
4. IBM, [ESA/390 Reference Summary](https://publibfp.boulder.ibm.com/epubs/pdf/dz9ar900.pdf).
5. IBM, [Object record layout](https://www.ibm.com/support/pages/zvm/pubs/cp730/objstmt.html) and [linkage editing](https://public.dhe.ibm.com/software/websphere/awdtools/hlasm/s8169h.pdf).
6. IBM, [Invoking the binder](https://www.ibm.com/docs/en/zos/3.1.0?topic=considerations-migrating-from-linkage-editor-binder).

The tables below come from the project source. IDs, profile membership and hook behavior describe this implementation.

## Appendix A. Directive registry

IDs are local dispatch identifiers. They never enter the machine instruction stream.

| Directive | ID | Behavior in this release |
|---|---|---|
| DSECT | 0x0A | Define a storage layout without output |
| CSECT | 0x0B | Start or resume a loadable section |
| DC | 0x0C | Encode constants through data hooks |
| DS | 0x0D | Reserve zero-filled storage or align |
| START | 0x0E | Start the first section at zero |
| END | 0x0F | Finish the module and select the entry |
| EQU | 0x10 | Bind a symbol to a known expression |
| ORG | 0x11 | Advance to a known offset |
| USING | 0x12 | Assume one or more base registers |
| DROP | 0x13 | Remove base assumptions |
| LTORG | 0x14 | Flush pending literals |
| CNOP | 0x15 | Pad to an offset using NOPR 0 |
| TITLE | 0x16 | Retain title in listing metadata |
| SPACE | 0x17 | Retain spacing request |
| EJECT | 0x18 | Retain page break request |
| PRINT | 0x19 | Track listing options |
| PUSH | 0x1A | Save PRINT or USING state |
| POP | 0x1B | Restore PRINT or USING state |
| AMODE | 0x1C | Accept 31 |
| RMODE | 0x1D | Accept 24 |
| ENTRY | 0x1E | Export a code-section symbol |
| EXTRN | 0x1F | Declare an external symbol |
| WXTRN | 0x20 | Declare a weak external symbol |
| COPY | 0x21 | Expand a named member from the supplied source map |
| RSECT | 0x22 | Start a read-only control section |
| LOCTR | 0x23 | Switch to a named location counter |
| COM | 0x24 | Register a common block using project descriptors |
| DXD | 0x25 | Describe a named external dummy for Q constants |
| CCW | 0x26 | Emit an eight-byte format-0 channel command |
| CCW0 | 0x27 | Emit a format-0 channel command |
| CCW1 | 0x28 | Emit a format-1 channel command |
| MACRO | 0x29 | Begin a macro definition |
| MEND | 0x2A | End a macro definition |
| MEXIT | 0x2B | Return from macro expansion |
| ANOP | 0x2C | Declare a conditional assembly target |
| AGO | 0x2D | Branch directly or by a computed index |
| AIF | 0x2E | Branch on a macro predicate |
| SETA | 0x2F | Assign an integer expression |
| SETB | 0x30 | Assign a boolean value |
| SETC | 0x31 | Assign character text |
| GBLA | 0x32 | Declare a shared integer |
| GBLB | 0x33 | Declare a shared boolean |
| GBLC | 0x34 | Declare a shared character variable |
| LCLA | 0x35 | Declare a local integer |
| LCLB | 0x36 | Declare a local boolean |
| LCLC | 0x37 | Declare a local character variable |
| OPSYN | 0x38 | Define or remove an operation synonym |
| ICTL | 0x39 | Hook only, source-column control |
| ISEQ | 0x3A | Hook only, sequence checking |
| REPRO | 0x3B | Hook only, raw card reproduction |
| MNOTE | 0x3C | Record a diagnostic, abort at severity 8 or greater |
| ALIAS | 0x3D | Hook only, alternate external name |
| CNTRL | 0x3E | Hook only, control statement |
| PUNCH | 0x3F | Hook only, user-defined card output |

## Appendix B. Instruction catalog

All 503 source names appear below. The base column identifies the canonical operation. A fixed mask is implicit in a short form. The last column marks the historical project profile. See section 3 for operand notation. A catalog entry confirms parsing and dispatch metadata, not implemented CPU effects.

| Source | Base | Family | Variant | Hex opcode | Fixed mask | Source operands | esa93 |
|---|---|---|---|---|---|---|---|
| A | A | RX | RX | 5A | — | r, dxb | yes |
| AD | AD | RX | RX | 6A | — | r, dxb | yes |
| ADB | ADB | RXE | RXE | ED1A | — | r, dxb | — |
| ADBR | ADBR | RRE | RRE | B31A | — | r, r | — |
| ADR | ADR | RR | RR | 2A | — | r, r | yes |
| AE | AE | RX | RX | 7A | — | r, dxb | yes |
| AEB | AEB | RXE | RXE | ED0A | — | r, dxb | — |
| AEBR | AEBR | RRE | RRE | B30A | — | r, r | — |
| AER | AER | RR | RR | 3A | — | r, r | yes |
| AH | AH | RX | RX | 4A | — | r, dxb | yes |
| AHI | AHI | RI | RI | A7A | — | r, s16 | — |
| AL | AL | RX | RX | 5E | — | r, dxb | yes |
| ALC | ALC | RXE | RXE | E398 | — | r, dxb | — |
| ALCR | ALCR | RRE | RRE | B998 | — | r, r | — |
| ALR | ALR | RR | RR | 1E | — | r, r | yes |
| AP | AP | SS | SS2 | FA | — | dl4b, dl4b | yes |
| AR | AR | RR | RR | 1A | — | r, r | yes |
| AU | AU | RX | RX | 7E | — | r, dxb | yes |
| AUR | AUR | RR | RR | 3E | — | r, r | yes |
| AW | AW | RX | RX | 6E | — | r, dxb | yes |
| AWR | AWR | RR | RR | 2E | — | r, r | yes |
| AXBR | AXBR | RRE | RRE | B34A | — | r, r | — |
| AXR | AXR | RR | RR | 36 | — | r, r | yes |
| B | BC | RX | RX-mask | 47 | 15 | dxb | yes |
| BAKR | BAKR | RRE | RRE | B240 | — | r, r | yes |
| BAL | BAL | RX | RX | 45 | — | r, dxb | yes |
| BALR | BALR | RR | RR | 05 | — | r, r | yes |
| BAS | BAS | RX | RX | 4D | — | r, dxb | yes |
| BASR | BASR | RR | RR | 0D | — | r, r | yes |
| BASSM | BASSM | RR | RR | 0C | — | r, r | yes |
| BC | BC | RX | RX-mask | 47 | — | m, dxb | yes |
| BCR | BCR | RR | RR-mask | 07 | — | m, r | yes |
| BCT | BCT | RX | RX | 46 | — | r, dxb | yes |
| BCTR | BCTR | RR | RR | 06 | — | r, r | yes |
| BE | BC | RX | RX-mask | 47 | 8 | dxb | yes |
| BER | BCR | RR | RR-mask | 07 | 8 | r | yes |
| BH | BC | RX | RX-mask | 47 | 2 | dxb | yes |
| BHE | BC | RX | RX-mask | 47 | 10 | dxb | yes |
| BHER | BCR | RR | RR-mask | 07 | 10 | r | yes |
| BHR | BCR | RR | RR-mask | 07 | 2 | r | yes |
| BL | BC | RX | RX-mask | 47 | 4 | dxb | yes |
| BLE | BC | RX | RX-mask | 47 | 12 | dxb | yes |
| BLER | BCR | RR | RR-mask | 07 | 12 | r | yes |
| BLH | BC | RX | RX-mask | 47 | 6 | dxb | yes |
| BLHR | BCR | RR | RR-mask | 07 | 6 | r | yes |
| BLR | BCR | RR | RR-mask | 07 | 4 | r | yes |
| BM | BC | RX | RX-mask | 47 | 4 | dxb | yes |
| BMR | BCR | RR | RR-mask | 07 | 4 | r | yes |
| BNE | BC | RX | RX-mask | 47 | 7 | dxb | yes |
| BNER | BCR | RR | RR-mask | 07 | 7 | r | yes |
| BNH | BC | RX | RX-mask | 47 | 13 | dxb | yes |
| BNHE | BC | RX | RX-mask | 47 | 4 | dxb | yes |
| BNHER | BCR | RR | RR-mask | 07 | 4 | r | yes |
| BNHR | BCR | RR | RR-mask | 07 | 13 | r | yes |
| BNL | BC | RX | RX-mask | 47 | 11 | dxb | yes |
| BNLE | BC | RX | RX-mask | 47 | 2 | dxb | yes |
| BNLER | BCR | RR | RR-mask | 07 | 2 | r | yes |
| BNLH | BC | RX | RX-mask | 47 | 9 | dxb | yes |
| BNLHR | BCR | RR | RR-mask | 07 | 9 | r | yes |
| BNLR | BCR | RR | RR-mask | 07 | 11 | r | yes |
| BNM | BC | RX | RX-mask | 47 | 11 | dxb | yes |
| BNMR | BCR | RR | RR-mask | 07 | 11 | r | yes |
| BNO | BC | RX | RX-mask | 47 | 14 | dxb | yes |
| BNOR | BCR | RR | RR-mask | 07 | 14 | r | yes |
| BNP | BC | RX | RX-mask | 47 | 13 | dxb | yes |
| BNPR | BCR | RR | RR-mask | 07 | 13 | r | yes |
| BNZ | BC | RX | RX-mask | 47 | 7 | dxb | yes |
| BNZR | BCR | RR | RR-mask | 07 | 7 | r | yes |
| BO | BC | RX | RX-mask | 47 | 1 | dxb | yes |
| BOR | BCR | RR | RR-mask | 07 | 1 | r | yes |
| BP | BC | RX | RX-mask | 47 | 2 | dxb | yes |
| BPR | BCR | RR | RR-mask | 07 | 2 | r | yes |
| BR | BCR | RR | RR-mask | 07 | 15 | r | yes |
| BRAS | BRAS | RI | RI-rel | A75 | — | r, rel16 | — |
| BRASL | BRASL | RIL | RIL | C05 | — | r, rel32 | — |
| BRC | BRC | RI | RI-branch | A74 | — | m, rel16 | — |
| BRCL | BRCL | RIL | RIL-branch | C04 | — | m, rel32 | — |
| BRCT | BRCT | RI | RI-rel | A76 | — | r, rel16 | — |
| BRXH | BRXH | RSI | RSI | 84 | — | r, r, rel16 | — |
| BRXLE | BRXLE | RSI | RSI | 85 | — | r, r, rel16 | — |
| BSM | BSM | RR | RR | 0B | — | r, r | yes |
| BXH | BXH | RS | RS | 86 | — | r, r, db | yes |
| BXLE | BXLE | RS | RS | 87 | — | r, r, db | yes |
| BZ | BC | RX | RX-mask | 47 | 8 | dxb | yes |
| BZR | BCR | RR | RR-mask | 07 | 8 | r | yes |
| C | C | RX | RX | 59 | — | r, dxb | yes |
| CD | CD | RX | RX | 69 | — | r, dxb | yes |
| CDB | CDB | RXE | RXE | ED19 | — | r, dxb | — |
| CDBR | CDBR | RRE | RRE | B319 | — | r, r | — |
| CDFBR | CDFBR | RRE | RRE | B395 | — | r, r | — |
| CDFR | CDFR | RRE | RRE | B3B5 | — | r, r | — |
| CDR | CDR | RR | RR | 29 | — | r, r | yes |
| CDS | CDS | RS | RS | BB | — | r, r, db | yes |
| CE | CE | RX | RX | 79 | — | r, dxb | yes |
| CEB | CEB | RXE | RXE | ED09 | — | r, dxb | — |
| CEBR | CEBR | RRE | RRE | B309 | — | r, r | — |
| CEFBR | CEFBR | RRE | RRE | B394 | — | r, r | — |
| CEFR | CEFR | RRE | RRE | B3B4 | — | r, r | — |
| CER | CER | RR | RR | 39 | — | r, r | yes |
| CFC | CFC | S | S | B21A | — | db | yes |
| CFDBR | CFDBR | RRF | RRF2 | B399 | — | r, m, r | — |
| CFDR | CFDR | RRF | RRF2 | B3B9 | — | r, m, r | — |
| CFEBR | CFEBR | RRF | RRF2 | B398 | — | r, m, r | — |
| CFER | CFER | RRF | RRF2 | B3B8 | — | r, m, r | — |
| CFXBR | CFXBR | RRF | RRF2 | B39A | — | r, m, r | — |
| CFXR | CFXR | RRF | RRF2 | B3BA | — | r, m, r | — |
| CH | CH | RX | RX | 49 | — | r, dxb | yes |
| CHI | CHI | RI | RI | A7E | — | r, s16 | — |
| CHSC | CHSC | S | S-none | B25F | — |  | yes |
| CKSM | CKSM | RRE | RRE | B241 | — | r, r | — |
| CL | CL | RX | RX | 55 | — | r, dxb | yes |
| CLC | CLC | SS | SS | D5 | — | dl8b, db | yes |
| CLCL | CLCL | RR | RR | 0F | — | r, r | yes |
| CLCLE | CLCLE | RS | RS | A9 | — | r, r, db | — |
| CLCLU | CLCLU | RSE | RSE | EB8F | — | r, r, db | — |
| CLI | CLI | SI | SI | 95 | — | db, u8 | yes |
| CLM | CLM | RS | RS2 | BD | — | r, m, db | yes |
| CLR | CLR | RR | RR | 15 | — | r, r | yes |
| CLST | CLST | RRE | RRE | B25D | — | r, r | yes |
| CMPSC | CMPSC | RRE | RRE | B263 | — | r, r | yes |
| CP | CP | SS | SS2 | F9 | — | dl4b, dl4b | yes |
| CPYA | CPYA | RRE | RRE | B24D | — | r, r | yes |
| CR | CR | RR | RR | 19 | — | r, r | yes |
| CS | CS | RS | RS | BA | — | r, r, db | yes |
| CSCH | CSCH | S | S-none | B230 | — |  | yes |
| CSP | CSP | RRE | RRE | B250 | — | r, r | yes |
| CUSE | CUSE | RRE | RRE | B257 | — | r, r | yes |
| CUTFU | CUTFU | RRE | RRE | B2A7 | — | r, r | — |
| CUUTF | CUUTF | RRE | RRE | B2A6 | — | r, r | — |
| CVB | CVB | RX | RX | 4F | — | r, dxb | yes |
| CVD | CVD | RX | RX | 4E | — | r, dxb | yes |
| CXBR | CXBR | RRE | RRE | B349 | — | r, r | — |
| CXFBR | CXFBR | RRE | RRE | B396 | — | r, r | — |
| CXFR | CXFR | RRE | RRE | B3B6 | — | r, r | — |
| CXR | CXR | RRE | RRE | B369 | — | r, r | — |
| D | D | RX | RX | 5D | — | r, dxb | yes |
| DD | DD | RX | RX | 6D | — | r, dxb | yes |
| DDB | DDB | RXE | RXE | ED1D | — | r, dxb | — |
| DDBR | DDBR | RRE | RRE | B31D | — | r, r | — |
| DDR | DDR | RR | RR | 2D | — | r, r | yes |
| DE | DE | RX | RX | 7D | — | r, dxb | yes |
| DEB | DEB | RXE | RXE | ED0D | — | r, dxb | — |
| DEBR | DEBR | RRE | RRE | B30D | — | r, r | — |
| DER | DER | RR | RR | 3D | — | r, r | yes |
| DIAG | DIAG | RS | RS | 83 | — | r, r, db | yes |
| DIDBR | DIDBR | RRF | RRF3 | B35B | — | r, r, r, m | — |
| DIEBR | DIEBR | RRF | RRF3 | B353 | — | r, r, r, m | — |
| DL | DL | RXE | RXE | E397 | — | r, dxb | — |
| DLR | DLR | RRE | RRE | B997 | — | r, r | — |
| DP | DP | SS | SS2 | FD | — | dl4b, dl4b | yes |
| DR | DR | RR | RR | 1D | — | r, r | yes |
| DXBR | DXBR | RRE | RRE | B34D | — | r, r | — |
| DXR | DXR | RRE | RRE | B22D | — | r, r | yes |
| EAR | EAR | RRE | RRE | B24F | — | r, r | yes |
| ED | ED | SS | SS | DE | — | dl8b, db | yes |
| EDMK | EDMK | SS | SS | DF | — | dl8b, db | yes |
| EFPC | EFPC | RRE | RRE-single | B38C | — | r | — |
| EPAR | EPAR | RRE | RRE-single | B226 | — | r | yes |
| EPSW | EPSW | RRE | RRE | B98D | — | r, r | — |
| EREG | EREG | RRE | RRE | B249 | — | r, r | yes |
| ESAR | ESAR | RRE | RRE-single | B227 | — | r | yes |
| ESTA | ESTA | RRE | RRE | B24A | — | r, r | yes |
| EX | EX | RX | RX | 44 | — | r, dxb | yes |
| FIDBR | FIDBR | RRF | RRF2 | B35F | — | r, m, r | — |
| FIDR | FIDR | RRE | RRE | B37F | — | r, r | — |
| FIEBR | FIEBR | RRF | RRF2 | B357 | — | r, m, r | — |
| FIER | FIER | RRE | RRE | B377 | — | r, r | — |
| FIXBR | FIXBR | RRF | RRF2 | B347 | — | r, m, r | — |
| FIXR | FIXR | RRE | RRE | B367 | — | r, r | — |
| HDR | HDR | RR | RR | 24 | — | r, r | yes |
| HER | HER | RR | RR | 34 | — | r, r | yes |
| HSCH | HSCH | S | S-none | B231 | — |  | yes |
| IAC | IAC | RRE | RRE-single | B224 | — | r | yes |
| IC | IC | RX | RX | 43 | — | r, dxb | yes |
| ICM | ICM | RS | RS2 | BF | — | r, m, db | yes |
| IPK | IPK | S | S-none | B20B | — |  | yes |
| IPM | IPM | RRE | RRE-single | B222 | — | r | yes |
| IPTE | IPTE | RRE | RRE | B221 | — | r, r | yes |
| ISKE | ISKE | RRE | RRE | B229 | — | r, r | yes |
| IVSK | IVSK | RRE | RRE | B223 | — | r, r | yes |
| J | BRC | RI | RI-branch | A74 | 15 | rel16 | — |
| JAS | BRAS | RI | RI-rel | A75 | — | r, rel16 | — |
| JC | BRC | RI | RI-branch | A74 | — | m, rel16 | — |
| JCT | BRCT | RI | RI-rel | A76 | — | r, rel16 | — |
| JE | BRC | RI | RI-branch | A74 | 8 | rel16 | — |
| JH | BRC | RI | RI-branch | A74 | 2 | rel16 | — |
| JHE | BRC | RI | RI-branch | A74 | 10 | rel16 | — |
| JL | BRC | RI | RI-branch | A74 | 4 | rel16 | — |
| JLE | BRC | RI | RI-branch | A74 | 12 | rel16 | — |
| JLH | BRC | RI | RI-branch | A74 | 6 | rel16 | — |
| JM | BRC | RI | RI-branch | A74 | 4 | rel16 | — |
| JNE | BRC | RI | RI-branch | A74 | 7 | rel16 | — |
| JNH | BRC | RI | RI-branch | A74 | 13 | rel16 | — |
| JNHE | BRC | RI | RI-branch | A74 | 4 | rel16 | — |
| JNL | BRC | RI | RI-branch | A74 | 11 | rel16 | — |
| JNLE | BRC | RI | RI-branch | A74 | 2 | rel16 | — |
| JNLH | BRC | RI | RI-branch | A74 | 9 | rel16 | — |
| JNM | BRC | RI | RI-branch | A74 | 11 | rel16 | — |
| JNO | BRC | RI | RI-branch | A74 | 14 | rel16 | — |
| JNOP | BRC | RI | RI-branch | A74 | 0 | rel16 | — |
| JNP | BRC | RI | RI-branch | A74 | 13 | rel16 | — |
| JNZ | BRC | RI | RI-branch | A74 | 7 | rel16 | — |
| JO | BRC | RI | RI-branch | A74 | 1 | rel16 | — |
| JP | BRC | RI | RI-branch | A74 | 2 | rel16 | — |
| JXH | BRXH | RSI | RSI | 84 | — | r, r, rel16 | — |
| JXLE | BRXLE | RSI | RSI | 85 | — | r, r, rel16 | — |
| JZ | BRC | RI | RI-branch | A74 | 8 | rel16 | — |
| KDB | KDB | RXE | RXE | ED18 | — | r, dxb | — |
| KDBR | KDBR | RRE | RRE | B318 | — | r, r | — |
| KEB | KEB | RXE | RXE | ED08 | — | r, dxb | — |
| KEBR | KEBR | RRE | RRE | B308 | — | r, r | — |
| KIMD | KIMD | RRE | RRE | B93E | — | r, r | — |
| KLMD | KLMD | RRE | RRE | B93F | — | r, r | — |
| KM | KM | RRE | RRE | B92E | — | r, r | — |
| KMAC | KMAC | RRE | RRE | B91E | — | r, r | — |
| KMC | KMC | RRE | RRE | B92F | — | r, r | — |
| KXBR | KXBR | RRE | RRE | B348 | — | r, r | — |
| L | L | RX | RX | 58 | — | r, dxb | yes |
| LA | LA | RX | RX | 41 | — | r, dxb | yes |
| LAE | LAE | RX | RX | 51 | — | r, dxb | yes |
| LAM | LAM | RS | RS | 9A | — | r, r, db | yes |
| LARL | LARL | RIL | RIL | C00 | — | r, rel32 | — |
| LASP | LASP | SSE | SSE | E500 | — | db, db | yes |
| LCDBR | LCDBR | RRE | RRE | B313 | — | r, r | — |
| LCDR | LCDR | RR | RR | 23 | — | r, r | yes |
| LCEBR | LCEBR | RRE | RRE | B303 | — | r, r | — |
| LCER | LCER | RR | RR | 33 | — | r, r | yes |
| LCR | LCR | RR | RR | 13 | — | r, r | yes |
| LCTL | LCTL | RS | RS | B7 | — | r, r, db | yes |
| LCXBR | LCXBR | RRE | RRE | B343 | — | r, r | — |
| LCXR | LCXR | RRE | RRE | B363 | — | r, r | — |
| LD | LD | RX | RX | 68 | — | r, dxb | yes |
| LDE | LDE | RXE | RXE | ED24 | — | r, dxb | — |
| LDEB | LDEB | RXE | RXE | ED04 | — | r, dxb | — |
| LDEBR | LDEBR | RRE | RRE | B304 | — | r, r | — |
| LDER | LDER | RRE | RRE | B324 | — | r, r | — |
| LDR | LDR | RR | RR | 28 | — | r, r | yes |
| LDXBR | LDXBR | RRE | RRE | B345 | — | r, r | — |
| LDXR | LDXR | RR | RR | 25 | — | r, r | — |
| LE | LE | RX | RX | 78 | — | r, dxb | yes |
| LEDBR | LEDBR | RRE | RRE | B344 | — | r, r | — |
| LEDR | LEDR | RR | RR | 35 | — | r, r | — |
| LER | LER | RR | RR | 38 | — | r, r | yes |
| LEXBR | LEXBR | RRE | RRE | B346 | — | r, r | — |
| LEXR | LEXR | RRE | RRE | B366 | — | r, r | — |
| LFPC | LFPC | S | S | B29D | — | db | — |
| LH | LH | RX | RX | 48 | — | r, dxb | yes |
| LHI | LHI | RI | RI | A78 | — | r, s16 | — |
| LM | LM | RS | RS | 98 | — | r, r, db | yes |
| LNDBR | LNDBR | RRE | RRE | B311 | — | r, r | — |
| LNDR | LNDR | RR | RR | 21 | — | r, r | yes |
| LNEBR | LNEBR | RRE | RRE | B301 | — | r, r | — |
| LNER | LNER | RR | RR | 31 | — | r, r | yes |
| LNR | LNR | RR | RR | 11 | — | r, r | yes |
| LNXBR | LNXBR | RRE | RRE | B341 | — | r, r | — |
| LNXR | LNXR | RRE | RRE | B361 | — | r, r | — |
| LPDBR | LPDBR | RRE | RRE | B310 | — | r, r | — |
| LPDR | LPDR | RR | RR | 20 | — | r, r | yes |
| LPEBR | LPEBR | RRE | RRE | B300 | — | r, r | — |
| LPER | LPER | RR | RR | 30 | — | r, r | yes |
| LPR | LPR | RR | RR | 10 | — | r, r | yes |
| LPSW | LPSW | S | S | 8200 | — | db | yes |
| LPXBR | LPXBR | RRE | RRE | B340 | — | r, r | — |
| LPXR | LPXR | RRE | RRE | B360 | — | r, r | — |
| LR | LR | RR | RR | 18 | — | r, r | yes |
| LRA | LRA | RX | RX | B1 | — | r, dxb | yes |
| LRDR | LRDR | RR | RR | 25 | — | r, r | yes |
| LRER | LRER | RR | RR | 35 | — | r, r | yes |
| LRV | LRV | RXE | RXE | E31E | — | r, dxb | — |
| LRVH | LRVH | RXE | RXE | E31F | — | r, dxb | — |
| LRVR | LRVR | RRE | RRE | B91F | — | r, r | — |
| LTDBR | LTDBR | RRE | RRE | B312 | — | r, r | — |
| LTDR | LTDR | RR | RR | 22 | — | r, r | yes |
| LTEBR | LTEBR | RRE | RRE | B302 | — | r, r | — |
| LTER | LTER | RR | RR | 32 | — | r, r | yes |
| LTR | LTR | RR | RR | 12 | — | r, r | yes |
| LTXBR | LTXBR | RRE | RRE | B342 | — | r, r | — |
| LTXR | LTXR | RRE | RRE | B362 | — | r, r | — |
| LURA | LURA | RRE | RRE | B24B | — | r, r | yes |
| LXD | LXD | RXE | RXE | ED25 | — | r, dxb | — |
| LXDB | LXDB | RXE | RXE | ED05 | — | r, dxb | — |
| LXDBR | LXDBR | RRE | RRE | B305 | — | r, r | — |
| LXDR | LXDR | RRE | RRE | B325 | — | r, r | — |
| LXE | LXE | RXE | RXE | ED26 | — | r, dxb | — |
| LXEB | LXEB | RXE | RXE | ED06 | — | r, dxb | — |
| LXEBR | LXEBR | RRE | RRE | B306 | — | r, r | — |
| LXER | LXER | RRE | RRE | B326 | — | r, r | — |
| LXR | LXR | RRE | RRE | B365 | — | r, r | — |
| LZDR | LZDR | RRE | RRE-single | B375 | — | r | — |
| LZER | LZER | RRE | RRE-single | B374 | — | r | — |
| LZXR | LZXR | RRE | RRE-single | B376 | — | r | — |
| M | M | RX | RX | 5C | — | r, dxb | yes |
| MAD | MAD | RXF | RXF | ED3E | — | r, r, dxb | — |
| MADB | MADB | RXF | RXF | ED1E | — | r, r, dxb | — |
| MADBR | MADBR | RRF | RRF1 | B31E | — | r, r, r | — |
| MADR | MADR | RRF | RRF1 | B33E | — | r, r, r | — |
| MAE | MAE | RXF | RXF | ED2E | — | r, r, dxb | — |
| MAEB | MAEB | RXF | RXF | ED0E | — | r, r, dxb | — |
| MAEBR | MAEBR | RRF | RRF1 | B30E | — | r, r, r | — |
| MAER | MAER | RRF | RRF1 | B32E | — | r, r, r | — |
| MC | MC | SI | SI | AF | — | db, u8 | yes |
| MD | MD | RX | RX | 6C | — | r, dxb | yes |
| MDB | MDB | RXE | RXE | ED1C | — | r, dxb | — |
| MDBR | MDBR | RRE | RRE | B31C | — | r, r | — |
| MDE | MDE | RX | RX | 7C | — | r, dxb | — |
| MDEB | MDEB | RXE | RXE | ED0C | — | r, dxb | — |
| MDEBR | MDEBR | RRE | RRE | B30C | — | r, r | — |
| MDER | MDER | RR | RR | 3C | — | r, r | — |
| MDR | MDR | RR | RR | 2C | — | r, r | yes |
| ME | ME | RX | RX | 7C | — | r, dxb | yes |
| MEE | MEE | RXE | RXE | ED37 | — | r, dxb | — |
| MEEB | MEEB | RXE | RXE | ED17 | — | r, dxb | — |
| MEEBR | MEEBR | RRE | RRE | B317 | — | r, r | — |
| MEER | MEER | RRE | RRE | B337 | — | r, r | — |
| MER | MER | RR | RR | 3C | — | r, r | yes |
| MH | MH | RX | RX | 4C | — | r, dxb | yes |
| MHI | MHI | RI | RI | A7C | — | r, s16 | — |
| ML | ML | RXE | RXE | E396 | — | r, dxb | — |
| MLR | MLR | RRE | RRE | B996 | — | r, r | — |
| MP | MP | SS | SS2 | FC | — | dl4b, dl4b | yes |
| MR | MR | RR | RR | 1C | — | r, r | yes |
| MS | MS | RX | RX | 71 | — | r, dxb | — |
| MSCH | MSCH | S | S | B232 | — | db | yes |
| MSD | MSD | RXF | RXF | ED3F | — | r, r, dxb | — |
| MSDB | MSDB | RXF | RXF | ED1F | — | r, r, dxb | — |
| MSDBR | MSDBR | RRF | RRF1 | B31F | — | r, r, r | — |
| MSDR | MSDR | RRF | RRF1 | B33F | — | r, r, r | — |
| MSE | MSE | RXF | RXF | ED2F | — | r, r, dxb | — |
| MSEB | MSEB | RXF | RXF | ED0F | — | r, r, dxb | — |
| MSEBR | MSEBR | RRF | RRF1 | B30F | — | r, r, r | — |
| MSER | MSER | RRF | RRF1 | B32F | — | r, r, r | — |
| MSR | MSR | RRE | RRE | B252 | — | r, r | — |
| MSTA | MSTA | RRE | RRE-single | B247 | — | r | yes |
| MVC | MVC | SS | SS | D2 | — | dl8b, db | yes |
| MVCIN | MVCIN | SS | SS | E8 | — | dl8b, db | yes |
| MVCK | MVCK | SS | SS4 | D9 | — | drb, db, r | yes |
| MVCL | MVCL | RR | RR | 0E | — | r, r | yes |
| MVCLE | MVCLE | RS | RS | A8 | — | r, r, db | — |
| MVCLU | MVCLU | RSE | RSE | EB8E | — | r, r, db | — |
| MVCP | MVCP | SS | SS4 | DA | — | drb, db, r | yes |
| MVCS | MVCS | SS | SS4 | DB | — | drb, db, r | yes |
| MVI | MVI | SI | SI | 92 | — | db, u8 | — |
| MVN | MVN | SS | SS | D1 | — | dl8b, db | yes |
| MVO | MVO | SS | SS2 | F1 | — | dl4b, dl4b | yes |
| MVPG | MVPG | RRE | RRE | B254 | — | r, r | yes |
| MVST | MVST | RRE | RRE | B255 | — | r, r | yes |
| MVZ | MVZ | SS | SS | D3 | — | dl8b, db | yes |
| MXBR | MXBR | RRE | RRE | B34C | — | r, r | — |
| MXD | MXD | RX | RX | 67 | — | r, dxb | yes |
| MXDB | MXDB | RXE | RXE | ED07 | — | r, dxb | — |
| MXDBR | MXDBR | RRE | RRE | B307 | — | r, r | — |
| MXDR | MXDR | RR | RR | 27 | — | r, r | yes |
| MXR | MXR | RR | RR | 26 | — | r, r | yes |
| N | N | RX | RX | 54 | — | r, dxb | yes |
| NC | NC | SS | SS | D4 | — | dl8b, db | yes |
| NI | NI | SI | SI | 94 | — | db, u8 | yes |
| NOP | BC | RX | RX-mask | 47 | 0 | dxb | yes |
| NOPR | BCR | RR | RR-mask | 07 | 0 | r | yes |
| NR | NR | RR | RR | 14 | — | r, r | yes |
| O | O | RX | RX | 56 | — | r, dxb | yes |
| OC | OC | SS | SS | D6 | — | dl8b, db | yes |
| OI | OI | SI | SI | 96 | — | db, u8 | yes |
| OR | OR | RR | RR | 16 | — | r, r | yes |
| PACK | PACK | SS | SS2 | F2 | — | dl4b, dl4b | yes |
| PALB | PALB | S | S-none | B248 | — |  | yes |
| PC | PC | S | S | B218 | — | db | yes |
| PGIN | PGIN | RRE | RRE | B22E | — | r, r | yes |
| PGOUT | PGOUT | RRE | RRE | B22F | — | r, r | yes |
| PKA | PKA | SS | SS-src | E9 | — | db, dl8b | — |
| PKU | PKU | SS | SS-src | E1 | — | db, dl8b | — |
| PLO | PLO | SS | SS5 | EE | — | r, db, r, db | — |
| PR | PR | E | E | 101 | — |  | yes |
| PT | PT | RRE | RRE | B228 | — | r, r | yes |
| PTLB | PTLB | S | S-none | B20D | — |  | yes |
| RCHP | RCHP | S | S-none | B23B | — |  | yes |
| RLL | RLL | RSE | RSE | EB1D | — | r, r, db | — |
| RRBE | RRBE | RRE | RRE | B22A | — | r, r | yes |
| RSCH | RSCH | S | S-none | B238 | — |  | yes |
| S | S | RX | RX | 5B | — | r, dxb | yes |
| SAC | SAC | S | S | B219 | — | db | yes |
| SACF | SACF | S | S | B279 | — | db | yes |
| SAL | SAL | S | S-none | B237 | — |  | yes |
| SAM24 | SAM24 | E | E | 10C | — |  | — |
| SAM31 | SAM31 | E | E | 10D | — |  | — |
| SAR | SAR | RRE | RRE | B24E | — | r, r | yes |
| SCHM | SCHM | S | S-none | B23C | — |  | yes |
| SCK | SCK | S | S | B204 | — | db | yes |
| SCKC | SCKC | S | S | B206 | — | db | yes |
| SD | SD | RX | RX | 6B | — | r, dxb | yes |
| SDB | SDB | RXE | RXE | ED1B | — | r, dxb | — |
| SDBR | SDBR | RRE | RRE | B31B | — | r, r | — |
| SDR | SDR | RR | RR | 2B | — | r, r | yes |
| SE | SE | RX | RX | 7B | — | r, dxb | yes |
| SEB | SEB | RXE | RXE | ED0B | — | r, dxb | — |
| SEBR | SEBR | RRE | RRE | B30B | — | r, r | — |
| SER | SER | RR | RR | 3B | — | r, r | yes |
| SFPC | SFPC | RRE | RRE-single | B384 | — | r | — |
| SH | SH | RX | RX | 4B | — | r, dxb | yes |
| SIE | SIE | S | S | B214 | — | db | yes |
| SIGP | SIGP | RS | RS | AE | — | r, r, db | yes |
| SL | SL | RX | RX | 5F | — | r, dxb | yes |
| SLA | SLA | RS | RS-shift | 8B | — | r, db | yes |
| SLB | SLB | RXE | RXE | E399 | — | r, dxb | — |
| SLBR | SLBR | RRE | RRE | B999 | — | r, r | — |
| SLDA | SLDA | RS | RS-shift | 8F | — | r, db | yes |
| SLDL | SLDL | RS | RS-shift | 8D | — | r, db | yes |
| SLL | SLL | RS | RS-shift | 89 | — | r, db | yes |
| SLR | SLR | RR | RR | 1F | — | r, r | yes |
| SP | SP | SS | SS2 | FB | — | dl4b, dl4b | yes |
| SPKA | SPKA | S | S | B20A | — | db | yes |
| SPM | SPM | RR | RR-single | 04 | — | r | yes |
| SPT | SPT | S | S | B208 | — | db | yes |
| SPX | SPX | S | S | B210 | — | db | yes |
| SQD | SQD | RXE | RXE | ED35 | — | r, dxb | — |
| SQDB | SQDB | RXE | RXE | ED15 | — | r, dxb | — |
| SQDBR | SQDBR | RRE | RRE | B315 | — | r, r | — |
| SQDR | SQDR | RRE | RRE | B244 | — | r, r | yes |
| SQE | SQE | RXE | RXE | ED34 | — | r, dxb | — |
| SQEB | SQEB | RXE | RXE | ED14 | — | r, dxb | — |
| SQEBR | SQEBR | RRE | RRE | B314 | — | r, r | — |
| SQER | SQER | RRE | RRE | B245 | — | r, r | yes |
| SQXBR | SQXBR | RRE | RRE | B316 | — | r, r | — |
| SQXR | SQXR | RRE | RRE | B336 | — | r, r | — |
| SR | SR | RR | RR | 1B | — | r, r | yes |
| SRA | SRA | RS | RS-shift | 8A | — | r, db | yes |
| SRDA | SRDA | RS | RS-shift | 8E | — | r, db | yes |
| SRDL | SRDL | RS | RS-shift | 8C | — | r, db | yes |
| SRL | SRL | RS | RS-shift | 88 | — | r, db | yes |
| SRNM | SRNM | S | S | B299 | — | db | — |
| SRP | SRP | SS | SS3 | F0 | — | dl4b, db, m | yes |
| SRST | SRST | RRE | RRE | B25E | — | r, r | yes |
| SSAR | SSAR | RRE | RRE-single | B225 | — | r | yes |
| SSCH | SSCH | S | S | B233 | — | db | yes |
| SSKE | SSKE | RRE | RRE | B22B | — | r, r | yes |
| SSM | SSM | S | S | 8000 | — | db | yes |
| ST | ST | RX | RX | 50 | — | r, dxb | yes |
| STAM | STAM | RS | RS | 9B | — | r, r, db | yes |
| STAP | STAP | S | S | B212 | — | db | yes |
| STC | STC | RX | RX | 42 | — | r, dxb | yes |
| STCK | STCK | S | S | B205 | — | db | yes |
| STCKC | STCKC | S | S | B207 | — | db | yes |
| STCKE | STCKE | S | S | B278 | — | db | — |
| STCM | STCM | RS | RS2 | BE | — | r, m, db | yes |
| STCPS | STCPS | S | S | B23A | — | db | yes |
| STCRW | STCRW | S | S | B239 | — | db | yes |
| STCTL | STCTL | RS | RS | B6 | — | r, r, db | yes |
| STD | STD | RX | RX | 60 | — | r, dxb | yes |
| STE | STE | RX | RX | 70 | — | r, dxb | yes |
| STFPC | STFPC | S | S | B29C | — | db | — |
| STH | STH | RX | RX | 40 | — | r, dxb | yes |
| STIDP | STIDP | S | S | B202 | — | db | yes |
| STM | STM | RS | RS | 90 | — | r, r, db | yes |
| STNSM | STNSM | SI | SI | AC | — | db, u8 | yes |
| STOSM | STOSM | SI | SI | AD | — | db, u8 | yes |
| STPT | STPT | S | S | B209 | — | db | yes |
| STPX | STPX | S | S | B211 | — | db | yes |
| STRV | STRV | RXE | RXE | E33E | — | r, dxb | — |
| STRVH | STRVH | RXE | RXE | E33F | — | r, dxb | — |
| STSCH | STSCH | S | S | B234 | — | db | yes |
| STURA | STURA | RRE | RRE | B246 | — | r, r | yes |
| SU | SU | RX | RX | 7F | — | r, dxb | yes |
| SUR | SUR | RR | RR | 3F | — | r, r | yes |
| SVC | SVC | I | I | 0A | — | u8 | yes |
| SW | SW | RX | RX | 6F | — | r, dxb | yes |
| SWR | SWR | RR | RR | 2F | — | r, r | yes |
| SXBR | SXBR | RRE | RRE | B34B | — | r, r | — |
| SXR | SXR | RR | RR | 37 | — | r, r | yes |
| TAM | TAM | E | E | 10B | — |  | — |
| TAR | TAR | RRE | RRE | B24C | — | r, r | yes |
| TB | TB | RRE | RRE | B22C | — | r, r | yes |
| TBDR | TBDR | RRF | RRF2 | B351 | — | r, m, r | — |
| TBEDR | TBEDR | RRF | RRF2 | B350 | — | r, m, r | — |
| TCDB | TCDB | RXE | RXE | ED11 | — | r, dxb | — |
| TCEB | TCEB | RXE | RXE | ED10 | — | r, dxb | — |
| TCXB | TCXB | RXE | RXE | ED12 | — | r, dxb | — |
| THDER | THDER | RRE | RRE | B358 | — | r, r | — |
| THDR | THDR | RRE | RRE | B359 | — | r, r | — |
| TM | TM | SI | SI | 91 | — | db, u8 | yes |
| TMH | TMH | RI | RI-mask | A70 | — | r, u16 | — |
| TML | TML | RI | RI-mask | A71 | — | r, u16 | — |
| TP | TP | RSL | RSL | EBC0 | — | dl4b | — |
| TPI | TPI | S | S | B236 | — | db | yes |
| TPROT | TPROT | SSE | SSE | E501 | — | db, db | yes |
| TR | TR | SS | SS | DC | — | dl8b, db | yes |
| TRACE | TRACE | RS | RS | 99 | — | r, r, db | yes |
| TRE | TRE | RRE | RRE | B2A5 | — | r, r | — |
| TROO | TROO | RRE | RRE | B993 | — | r, r | — |
| TROT | TROT | RRE | RRE | B992 | — | r, r | — |
| TRT | TRT | SS | SS | DD | — | dl8b, db | yes |
| TRTO | TRTO | RRE | RRE | B991 | — | r, r | — |
| TRTT | TRTT | RRE | RRE | B990 | — | r, r | — |
| TS | TS | S | S | 9300 | — | db | yes |
| TSCH | TSCH | S | S | B235 | — | db | yes |
| UNPK | UNPK | SS | SS2 | F3 | — | dl4b, dl4b | yes |
| UNPKA | UNPKA | SS | SS | EA | — | dl8b, db | — |
| UNPKU | UNPKU | SS | SS | E2 | — | dl8b, db | — |
| UPT | UPT | E | E | 102 | — |  | yes |
| X | X | RX | RX | 57 | — | r, dxb | yes |
| XC | XC | SS | SS | D7 | — | dl8b, db | yes |
| XI | XI | SI | SI | 97 | — | db, u8 | yes |
| XR | XR | RR | RR | 17 | — | r, r | yes |
| XSCH | XSCH | S | S-none | B276 | — |  | yes |
| ZAP | ZAP | SS | SS2 | F8 | — | dl4b, dl4b | yes |

## Supervisor calls in 0.10.0

SVC 35 encodes as 0A 23. The instruction handler delegates to esa390.svc/dispatch. The numeric catalog maps codes to metadata. The separate jump-table maps each code to its own editable Var. See [the complete table](SVC.md). Use (svc/install cpu 35 demo-wto) for per-VM overrides. Pass the returned CPU to vm/run under :cpu. Each handler receives the CPU with :last-svc metadata and the complete IR. Return nil for no other effect or a CPU map with normal interpreter fields such as :next-pc or :halted?. Avoid global Var replacement in concurrent guests.

The default records the stub call and advances. Set :strict-svc? true in the CPU to throw on a default stub. No host service, guest privilege transition, low-core PSW exchange or automatic return code is implemented. A VM providing real services must validate guest parameters and authorization. Multiple macros may share one code. Resolve subfunctions inside the service handler. The z/OS V1R13 catalog is a reference profile and can differ from historical MVS/ESA installations.

## VM/CMS input adapters

Use (esa390.cms/install (esa390.interpreter/initial-state)) before applying any per-CPU overrides. See [CMS.md](CMS.md) for the register and storage reference. The decoder deliberately stops before guest services, linkage and return processing. Install a replacement through esa390.svc/install or edit the corresponding stub. The historical corpus remains unchanged.

## 0.10.0 · Java disk storage and DOS/VSE job execution

The Java 17 class esa390.dasd.Volume provides a persistent track store with two format profiles. The Clojure namespaces esa390.dasd, esa390.vse and esa390.jcl provide record operations, a guest profile and restricted job control. See [DASD-JCL.md](DASD-JCL.md) and examples/volumes.clj. The example uses private SVC bindings for record I/O. It does not emulate CCWs or IPL.

## 0.10.0 · Control Program

Use esa390.cp/open! with with-open. See [CP.md](CP.md) for persistent users, volume ownership, session handles, messaging and the private guest ABI. The Java class esa390.dasd.ClassicDisk implements uncompressed Hercules 3390 and raw 3370 media. It is separate from the JCL Volume class. Use tools/check-hercules.sh with the Hercules utilities on PATH for an independent interoperability check.

## 0.10.0 · Display and system services

The new terminal, guest, channel, vtoc, spool, auth and cmsfs namespaces extend the simulator. Private SVC 248 writes a 3270 stream and 249 reads a pending reply. See SYSTEM.md for the guest ABI and the external native boot harness. The Hercules process is independent of the Clojure IR execution path.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
