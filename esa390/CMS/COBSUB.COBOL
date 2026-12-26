000000* GOBACK returns both status 7 and the updated argument.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. COBSUB.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       77 CALL-COUNT PIC 9 VALUE 0.
       LINKAGE SECTION.
           COPY COBARGS.
       PROCEDURE DIVISION USING ARG-REC.
           ADD 1 TO CALL-COUNT.
           DISPLAY 'CALL=' CALL-COUNT.
           ADD 1.25 TO ARG-AMOUNT.
           ADD 1 TO ARG-COUNT.
           MOVE 7 TO RETURN-CODE.
           GOBACK.
