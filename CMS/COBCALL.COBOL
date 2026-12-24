000000* Inspect RETURN-CODE and the record changed by reference.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. COBCALL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
           COPY COBARGS.
       PROCEDURE DIVISION.
           MOVE 12.50 TO ARG-AMOUNT.
           MOVE 1 TO ARG-COUNT.
           CALL 'COBSUB' USING ARG-REC.
           IF RETURN-CODE = 7 DISPLAY 'RC=7'.
           DISPLAY 'REF=' ARG-AMOUNT '/' ARG-COUNT.
      * BY CONTENT protects the original record from further changes.
           CALL 'COBSUB' USING BY CONTENT ARG-REC.
           DISPLAY 'CONTENT=' ARG-AMOUNT '/' ARG-COUNT.
           MOVE 0 TO RETURN-CODE.
           STOP RUN.
