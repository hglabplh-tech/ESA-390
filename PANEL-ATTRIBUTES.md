# Extended 3270 fields · 0.50.0

See [COLORS.md](COLORS.md) for all standard and EXT color names.
Run PANELDEMO once on an older CMS installation. It preserves existing files. Run EXEC COLORS in a graphical guest. The example uses CMS/COLORS.PANEL and CMS/COLORS.EXEC. PANELC compiles to STREAM and PANELD reconstructs canonical fields and key bindings. Attribute group names are expanded at compile time. Existing unstyled panels retain SF encoding.

    )ATTR
    LABEL TYPE(OUTPUT) COLOR(TURQ)
    ENTRY TYPE(INPUT) COLOR(WHITE) HILITE(USCORE) CAPS(ON)
    )BODY
    OUTPUT L1 5 5 12 ATTR(LABEL) Customer
    FIELD USER 5 20 24 ATTR(ENTRY),CURSOR,REQUIRED
    OUTPUT MSG 8 5 30 COLOR(YELLOW),BLINK Attention
    KEY PF3 CANCEL

This is an ISPF-inspired extension to the existing coordinate syntax. The first option token accepts comma-separated attributes. Additional KEYWORD(value) options may follow separated by spaces. Use OUTPUT for a protected constant, FIELD for input. A lone dash means defaults. A literal value follows the options. REXX uses the same declarations.

    address panel
    'clear'
    'attr entry color(blue) hilite(uscore)'
    'field account 4 5 16 attr(entry),cursor'
    'display'

| Option | Semantics |
|---|---|
| COLOR, BGCOLOR | Named IBM color or local index 0–255 |
| HILITE | NORMAL, BLINK, REVERSE or USCORE. Choose one. UNDERSCORE is an alias |
| INTENS | HIGH, LOW, NON. BRIGHT and HIDDEN remain available |
| NUMERIC, CURSOR, PROTECTED, UNPROT, SKIP, MDT | Numeric input, initial cursor, protection, bypass and modified data |
| CAPS | ON, OFF, IN or OUT |
| REQUIRED, FILL | Enforce modification or complete input on ENTER. PF3 can cancel |
| OUTLINE | BOX, LEFT, RIGHT, OVER, UNDER, NONE or mask 0–15. Bits 8, 2, 4 and 1 select left, right, top and bottom |
| SELECTABLE, TRIGGER, TRANSPARENCY, CHARSET | Stored and decoded. No selector pen, host trigger handshake, graphics overlay or loadable fonts |
| VALIDATE | Mask 0–7. Fill 4, entry 2, trigger 1 |

The emulator accepts SFE (29 hex), MF (2C) and SA (28) in raw output. PANELD reconstructs the canonical panel compiler stream only. Standard types include C0 basic attribute, C1 validation, C2 outline, 41 highlighting, 42 foreground, 43 charset, 45 background, 46 transparency. Private E1, E2 and E3 encode palette indexes and CAPS. These private types are local to the emulator. Rendering uses the Swing 24 by 80 view. Text mode shows plain text.

[IBM 3270 Data Stream Programmer’s Reference, 4.4.6](https://www.bitsavers.org/pdf/ibm/3174/GA23-0059-07_3270_Data_Stream_Programmers_Reference_199206.pdf) · [ISPF Reference Summary](https://publib.boulder.ibm.com/epubs/pdf/ispzrs61.pdf)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
