* Multiple sections for the deck test. See docs/OBJECT-DECK.md.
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
