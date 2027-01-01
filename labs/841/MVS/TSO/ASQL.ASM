ASQL     CSECT
         USING ASQL,12
         LA 1,PLIST
         SVC 203
         SVC 3
PLIST    DC CL8'REXX'
         DC CL8'RTXLAB'
         DC X'FFFFFFFFFFFFFFFF'
         END ASQL
