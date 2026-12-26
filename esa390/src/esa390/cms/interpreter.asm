* CMS script engine. R8 instruction number, R9 comparison mask.
* SVC 232 returns opcode in R0, operands R1/R2 and target in R3.
* SVC 233 writes R1 to the variable identified by the current record.
* SVC 234 provides CMS command and console I/O. SVC 235 exits.
SCRIPT   CSECT
         USING SCRIPT,12
         SR 8,8
FETCH    SVC 232
         C 0,OP0
         BE HALT
         C 0,OP1
         BE ASSIGN
         C 0,OP2
         BE PLUS
         C 0,OP3
         BE MINUS
         C 0,OP4
         BE TIMES
         C 0,OP5
         BE DIVIDE
         C 0,OP6
         BE JUMP
         C 0,OP7
         BE TEST
         C 0,OP8
         BE TEXT
         C 0,OP9
         BE HOST
         C 0,OP10
         BE REXX
         B BAD
REXX     SVC 236
         B NEXT
PLUS     AR 1,2
         BO BAD
         B ASSIGN
MINUS    SR 1,2
         BO BAD
         B ASSIGN
TIMES    MR 0,2
         LR 4,1
         SRA 4,31
         CR 0,4
         BNE BAD
         B ASSIGN
DIVIDE   LR 0,1
         SRA 0,31
         DR 0,2
ASSIGN   SVC 233
NEXT     LA 8,1(8)
         B FETCH
TEST     CR 1,2
         BE EQUAL
         BL LESS
         N 9,HIGHBIT
         B CHECK
EQUAL    N 9,EQBIT
         B CHECK
LESS     N 9,LOWBIT
CHECK    LTR 9,9
         BZ JUMP
         B NEXT
JUMP     LR 8,3
         B FETCH
TEXT     SVC 234
         B NEXT
HOST     SVC 234
         LTR 15,15
         BZ NEXT
         LTR 3,3
         BM NEXT
         B JUMP
BAD      LA 1,16
HALT     SVC 235
OP0      DC F'0'
OP1      DC F'1'
OP2      DC F'2'
OP3      DC F'3'
OP4      DC F'4'
OP5      DC F'5'
OP6      DC F'6'
OP7      DC F'7'
OP8      DC F'8'
OP9      DC F'9'
OP10     DC F'10'
EQBIT    DC F'8'
LOWBIT   DC F'4'
HIGHBIT  DC F'2'
         END SCRIPT
