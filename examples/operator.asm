* Issue a request from a guest to the operator.
REQUEST  CSECT
         USING REQUEST,12
         LA 1,PLIST
         SVC 202
         SVC 246
PLIST    DC CL8'CP'
         DC CL8'MSG'
         DC CL8'OPERATOR'
         DC CL8'QUERY'
         DC CL8'NAMES'
         DC X'FFFFFFFFFFFFFFFF'
         END REQUEST
