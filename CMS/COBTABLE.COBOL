000000* Inspect the second occurrence and the named condition.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. COBTABLE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 TABLE-AREA.
          05 ROW-ITEM OCCURS 2 TIMES.
             10 PART-NAME PIC X(3).
             10 QTY PIC 99.
       01 TABLE-VIEW REDEFINES TABLE-AREA PIC X(10).
       77 IDX PIC 9 VALUE 2.
       77 FLAG PIC X VALUE 'N'.
          88 READY-STATE VALUE 'Y'.
          88 WAIT-STATE VALUE 'N' 'W'.
       PROCEDURE DIVISION.
           MOVE 'ABC' TO PART-NAME(1).
           MOVE 12 TO QTY(1).
           MOVE 'XYZ' TO PART-NAME(IDX).
           ADD 34 TO QTY(IDX).
           DISPLAY TABLE-VIEW.
      * A group move changes both subordinate fields at once.
           MOVE 'MNO56' TO ROW-ITEM(2).
           DISPLAY PART-NAME(2) QTY(2).
           IF WAIT-STATE DISPLAY 'WAIT'.
           SET READY-STATE TO TRUE.
           IF READY-STATE DISPLAY 'READY'.
           STOP RUN.
