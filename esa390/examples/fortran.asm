* DOUBLE PRECISION DOT PRODUCT, THREE COMPONENTS
DOT      CSECT
         USING DOT,12
         LHI 2,3
         LHI 3,0
         LD 0,ZERO
LOOP     LD 2,X(3)
         MD 2,Y(3)
         ADR 0,2
         AHI 3,8
         BCT 2,LOOP
         STD 0,RESULT
         CD 0,EXPECT
         BE DONE
         LHI 15,8
DONE     SVC 246
ZERO     DC D'0'
X        DC D'1.5,2.0,-3.0'
Y        DC D'4.0,5.0,2.0'
EXPECT   DC D'10.0'
RESULT   DS D
         END DOT
