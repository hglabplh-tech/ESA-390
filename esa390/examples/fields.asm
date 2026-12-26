* Map record fields without allocating bytes in the program.
RECORD DSECT
ID     DS F
TEXT   DS CL12
DEMO   CSECT
       USING *,12
BEGIN  LR 3,5
       BR 14
MSG    DC CL8'Hallo!'
NUM    DC F'42',H'-2'
PRICE  DC PL3'12345'
FLAGS  DC X'F0',B'00001111'
       DS 0F
BUF    DS 2F
       DROP 12
       END BEGIN
