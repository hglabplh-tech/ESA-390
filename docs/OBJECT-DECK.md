# From source text to object deck

This specification describes the classical OBJ subformat produced in the project. The column numbers below start at **1**. Clojure vectors and the offsets in the Python tester start at **0**. The difference is crucial when changing the map fields.

## Where Changes Belong

1. [assembly.clj](../src/esa390/assembly.clj) Expand macros and OPSYN. The parser provides IR lines. Section management separates executable sections from DSECTs. The assembler collects symbols, open addresses, relocations and the entry point.
2. [object_deck.clj](../src/esa390/object_deck.clj) Checks Mnemonic, format and opcode before bytecting. For LR 3.5, X'18' and X'35' are obtained. The first register is in the upper four bits. RX has base registers and twelve bit shifts in the last two bytes.
3. [linkage.clj](../src/esa390/linkage.clj) Assigns sections and external names to IDs. Only after concatenation of all cards do they receive continuous sequence numbers. The shorter path over object-deck/deck-bytes only supports a section without RLD.
4. [emit.clj](../src/esa390/emit.clj) The cards are displayed as byte[] or binary. Do not insert ends of lines. For a transfer, the binary or Select deck mode.
5. [cms/module.clj](../src/esa390/cms/module.clj) Read the cards and bind symbols. The internal CMS-TEXT representation has the prefix ESATEXT1 followed by Base64. A bound MODULE bears ESAMOD1, entry address, Base64 image and icon lines. These two containers are project-specific.

## Card structure

80 bytes per card, fill byte X'40', numeric fields Big Endian. Text fields use Cp037. The following fields depend on the type of card.

| Columns | Length | Use of the product |
|---|---:|---|
| 1 | 1 | X'02' |
| 2–4 | 3 | ESD, TXT, RLD or END |
| 6–8 | 3 | TXT offset relative to the section or END entry offset |
| 11–12 | 2 | Useful length of ESD, TXT or RLD |
| 15–16 | 2 | ESD ID, TXT section or END entry section. If the ENTRY has no ID, the field remains empty |
| 17–72 | 56 | Useful data with subsequent filling |
| 73–80 | 8 | Eight decimal EBCDIC digits, starting at 00000001 |

**ESD** contains a 16-byte entry per card. Columns 17-24 have the eight-digit name. Column 25 contains the species (SD 0, ENTRY 1, EXTRN 2, COM 5, DXD 6, WXTRN 10). This is followed by three address bytes, one flag byte and three bytes for length or reference. ENTRY refers to the possessing section.

**TXT** takes up a maximum of 56 bytes. A 57-byte section requires two cards with offset 0 and 56 and length 56 and 1. The last card must not count any fill bytes in the useful length. A card change is not a command boundary.

**RLD** contains a maximum of seven eight bytes long entries. Each entry contains the target ID (2), position ID (2), flags (1) and offset in the section (3) to be modified. The flag byte is obtained from four times the field width reduced by one, plus 16 for V or 32 for Q and plus 2 for subtraction. See also [relocations.clj](../src/esa390/relocations.clj). A wrong position ID corrects the wrong section even if the symbol value is correct.

**END** denotes the section and the relative entry. The loader shall take into account the base of the designated section.

## Reference case and troubleshooting

[examples/multi.asm](../examples/multi.asm) Creates seven cards with two ESD, two TXT, two RLD and one END card. MAIN contains the address of DATA from offset 4. DATA contains the address MAIN+2 starting from offset 0. The [independent checker](../examples/check_deck.py) MAIN is placed at X'1000' and DATA at X'2000'. The corrected full words must contain X'00002000' and X'00001002'.

Check from the project directory with the supplied JAR. The reference deck remains unchanged.

```sh
tmp=$(mktemp -d)
java -cp ESA390-0.43.0.jar:src clojure.main -m esa390.emit examples/multi.asm MAIN "$tmp/multi.obj"
cmp examples/multi.obj "$tmp/multi.obj"
cp examples/check_deck.py "$tmp/"
python3 "$tmp/check_deck.py"
```

If the card is different, check the sequence and length first, then the symbol IDs and lastly the encoded operand. The tests under [core_test.clj](../test/esa390/core_test.clj) also cover the transitions between IR and machine bytes.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
