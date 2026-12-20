* Return a sample result to the module caller.
ANSWER   CSECT
         USING ANSWER,12
         LHI 2,6
         MHI 2,7
         ST 2,RESULT
         LHI 15,0
         BR 14
RESULT   DS F
         END ANSWER
