# ESA/390 – Host data, addresses and object decks

## Entry

Under Clojure 1.11.1 in the project directory.

```sh
lein test
lein run -m esa390.emit examples/host.asm DEMO examples/host.obj
```

The assembler processes macros before the parser. This provides maps with :op and :operands for still open commands. The literal pool replaces literals with internal symbols. The first run reserves space and remembers the respective valid base registers. The second resolves these locations and the address constants. Only after that does the emitter write the deck. For macros, pass the source code directly to assemble or emit.

| Namespace under esa390 | Task |
|---|---|
| Floating point | Decimal text, IBM HFP bytes and numerical Clojure values |
| address-resolution | Symbols, baseline choice, forward goals and relative jumps |
| Literal pools | Collect, aggregate and spend literals per pool |
| Relocations | Reserve, correct and determine RLD records |
| Linkage | SD, ER, WX, LD, TXT, RLD and END as 80-byte cards |
| Macros | Macros, Parameters, Conditional Expansion and COPY |
| Controls | Channel command words, PUSH/POP, PRINT and MNOTE |
| Assembly | Merging of the passes and interchangeable hooks |

## floating point in memory and in VM

```clojure
(require '[esa390.floating-point :as fp] '[esa390.assembly :as a]
         '[esa390.interpreter :as vm] '[esa390.object-deck :as obj])
(def program (a/assemble (slurp "examples/host.asm")))
(def cpu (assoc (vm/initial-state) :memory (:bytes program)))
(obj/hex (fp/encode :E "1.5"))            ; "41 18 00 00"
(fp/decode [0x41 0x18 0 0])                ; 1.5M
(vm/read-floating cpu 16 :E)               ; Float 1.5
(vm/read-floating cpu (get-in program [:symbols :VALUE]) :D) ; Double -2.5
```

For the host, the hexadecimal IBM representation applies. E/EH occupy 4, D/DH 8 and L/LH 16 bytes. The first byte contains the sign and the exponent shifted by 64. The mantissa has 24, 56 or 112 bits. L stores two halves with 56 mantissa bits each. For normalized values, the amount corresponds to the integer mantissa value divided by 2 to the mantissa width multiplied by 16 to the exponent. For 1.5, that's 0.18 hexadecimal times 16 to the first power.

The encoder normalizes with BigDecimal and rounds up the amount at half steps (HALF_UP). It supports natural lengths without explicit HLASM rounding or scaling modifiers. Zero is written as null bytes. The conversion expects regular HFP values and does not validate at L the second exponent. For exact further processing use fp/decode. Float and double can lose precision. At E, an overflow to infinity or an underflow to zero can also occur. Loading into the floating point register and the computing commands remain in the open handlers.

### Register custom functions

```clojure
(defn custom-encoder
  "Encode one hexadecimal floating-point constant."
  [{:keys [type value]}]
  (fp/encode type value)) ; provide a custom conversion for one value here
(a/assemble "DC E'1.5'" {:data-hooks {:E custom-encoder}})

(defn exact-reader
  "Read a floating-point operand from guest memory."
  [memory address type]
  (fp/decode (subvec memory address (+ address (fp/sizes type)))))
(vm/read-floating (assoc cpu :read-hfp exact-reader) 16 :E) ; BigDecimal
```

The example examples/float_macro.asm defines FLOAT as its own macro. The IBM data definition is done with DC. DS reserves space.

## Addressing, Pools and Linkage

USING and DROP manage base assumptions. If there are several matching registers, the smallest non-negative distance gains up to 4095, and if there is a tie, the higher register number. The assumptions do not load a CPU register. DSECT fields are bound to their own base. The VM still uses IR indices. :locations contains the associated byte addresses. Code and data can be separated by alignment and pools.

The same literal texts are stored once until LTORG or END. Without END, it is terminated at the source end. The simplified sorting is done according to natural orientation, the pool starts on a double word border. A jump over embedded data must be in the source code.

| Offset in host.asm | Content |
|---|---|
| 0, 4, 8 | LE, LD and B with R12 as base |
| 16 | E-Literal 1.5 |
| 24 | VALUE as D-constant −2.5 |
| 32 | A(VALUE) with local RLD reference |
| 36 | V(OTHER) with external RLD reference |
| 40 | DONE and BR 14 |

The sample deck includes three ESD cards, TXT, RLD and END. OTHER must be provided when tying. EXTRN and WXTRN declare external names. ENTRY publishes local code section symbols. END can specify a straight entry in the section. A, Y and V generate address fields. For absolute numbers, the relocation is omitted. The current output supports positive relocations of 1 to 4 bytes and a loadable CSECT. No binder or loader is included.

## Further directives and borders

- MACRO/MEND, MEXIT, position and key parameters, AIF with a comparison, AGO, ANOP, local and global scalar variables. SETA supports sums and differences, SETB 0 or 1, SETC text. Global values apply to each assembly. COPY receives texts about the option `{:copies {"NAME" "DC F'1'"}}`. No complete HLASM macro language.
- CCW and CCW0 write format 0, CCW1 format 1. PUSH and POP secure USING or PRINT. MNOTE drops out of level 8. Printing options are metadata.
- Symbolic machine operands are allowed to point forward. EQU, ORG and USING require already known values. Expressions are limited to symbol, star or decimal number with optional numerical offset. No general expression algebra or backward-facing ORG.
- RSECT, LOCTR, COM, DXD, OPSYN, ICTL, ISEQ, REPRO, ALIAS, CNTRL and PUNCH remain registered extension points. Without their own handlers, they report an error. No certified HLASM compatibility. No test with IBM binder or real host.

## Evidence

The tests in test/esa390/core_test.clj test, among other things, known HFP byte sequences, the exponents −64 to 63 with one test mantissa per width, both types of RLD references, pool boundaries, DSECT, macros and CCW. They do not constitute a complete examination of all rounding cases.

- [IBM HLASM Language Reference – Gleitkomma](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=171)
- [IBM – HFP-Darstellung](https://www.ibm.com/docs/en/hla-and-tf/1.6.0?topic=lq-representation-hexadecimal-floating-point)
- [IBM – LTORG and literal pools](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=84)
- [IBM – CCW0 and CCW1](https://publib.boulder.ibm.com/epubs/pdf/asmr1010.pdf#page=136)
- [IBM – Object Module Input Records](https://publibz.boulder.ibm.com/epubs/pdf/iea2b221.pdf)

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
