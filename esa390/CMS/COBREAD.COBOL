000000* Read a name and quantity before calculating the total.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. COBREAD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       77 NAME-IN PIC X(12).
       77 PRICE PIC 9(3)V99 VALUE 1.25.
       77 QTY PIC 9(2) VALUE 0.
       77 TOTAL PIC 9(5)V99.
       PROCEDURE DIVISION.
           DISPLAY "NAME?".
           ACCEPT NAME-IN.
           DISPLAY "QUANTITY?".
           ACCEPT QTY.
           COMPUTE TOTAL = PRICE * QTY.
           DISPLAY NAME-IN " CENTS=" TOTAL.
           STOP RUN.
