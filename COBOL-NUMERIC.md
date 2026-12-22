# COBOL numeric storage and editing (0.75.0)

This release builds on the byte-addressed [structured data](COBOL-DATA.md)
introduced in 0.74. The supported computational types are real storage
encodings, not display strings.

| USAGE | Stored representation | Supported picture |
| --- | --- | --- |
| DISPLAY | Text digits, explicit leading sign for S | up to 31 digits |
| COMP / COMPUTATIONAL / BINARY | Big-endian binary, signed two's complement when S is present | up to 18 digits |
| COMP-3 / COMPUTATIONAL-3 / PACKED-DECIMAL | Packed decimal digits and trailing sign nibble | up to 31 digits |

For COMP, pictures of 1–4, 5–9 and 10–18 digits occupy two, four
and eight bytes respectively. For COMP-3 the byte count is
floor((digits+2)/2). The sign nibble is C (non-negative signed),
D (negative signed), or F (unsigned). Invalid packed digits, pad and sign
are checked when a value is decoded. V describes an implied decimal
scale and consumes no stored byte. The numeric result is truncated
toward zero to the declared scale and to the low-order picture digits
on assignment; the interpreter does not implement IBM compiler TRUNC
options or ON SIZE ERROR yet.

```cobol
       77 QUANTITY PIC S9(4) COMP VALUE 12.
       77 PRICE PIC S9(3)V99 COMP-3 VALUE 3.25.
       77 TOTAL PIC S9(6)V99 COMP-3.
       77 REPORT-AMOUNT PIC ZZ,ZZ9.99.
```

MOVE, ADD, SUBTRACT, MULTIPLY, DIVIDE and COMPUTE operate on the
decoded exact decimal values. DISPLAY of a computational field
renders a sign (if signed) followed by its picture digits. A REDEFINES
view can inspect/change the actual binary or packed bytes.

## Editing

Use numeric-edited DISPLAY pictures as receiving fields:

- 9: required digit.
- Z: leading zero suppression with blanks.
- *: leading zero suppression with asterisks.
- Decimal point and comma insertion.
- Fixed currency dollar, plus/minus sign, and trailing CR or DB.
- B, 0 and / insertion.
- All-Z or all-asterisk zero suppression, including fractional positions.

For example, MOVE a computed 39.00 to PIC ZZ,ZZ9.99, or a negative
amount to PIC ZZZ9.99CR. DISPLAY emits the actual edited characters.
Moving the edited result back into numeric storage de-edits it; an
invalid edited representation is rejected. Decimal fractional 9
positions are supported; mixed or floating signs/currency, P scaling,
DECIMAL-POINT IS COMMA, BLANK WHEN ZERO, COMP-1/2, ROUNDED and SIZE ERROR
are not implemented. Numeric-edited fields can also be interpreted
arithmetically as an ESA390 convenience; use unedited computational
fields in portable code.

The CMS file adapter is still text only, so binary/packed FD layouts
are rejected rather than corrupting binary records. The Latin-1 text
bridge and separate DISPLAY sign differ from native EBCDIC zoned data.

## Example and verification

[COBNUM.COBOL](CMS/COBNUM.COBOL) mixes binary and packed decimal data,
computes a price, edits a credit amount, and moves the edited amount
back into packed storage. Run `COBOL COBNUM A`, then `RUN COBNUM`.
The [COBOL tests](test/esa390/cobol_test.clj) validate raw bytes via
REDEFINES, including signed halfword, fullword, doubleword, packed
negative and unsigned examples, plus invalid data and edited values.

IBM references for the common semantics (not a full claim of compatibility):
[Computational items](https://www.ibm.com/docs/en/cobol-zos/6.4.0?topic=clause-computational-items),
[PICTURE editing](https://www.ibm.com/docs/en/cobol-zos/6.4.0?topic=clause-picture-editing),
[Zero suppression](https://www.ibm.com/docs/en/cobol-zos/6.3.0?topic=clause-zero-suppression-replacement-editing).
