* Authenticate before allocating a task. See CICS/COMMANDS.md.
* Private low page holds the EIB at 0, COMMAREA at 128 and TWA at 384.
* R8 shared window, R9 private, R10 second code base, R11 EIB.
BOOT     LHI 8,8192
         LHI 9,12288
         LHI 10,4096
         LR 11,9
         LHI 12,0
         L 4,SITBASE+24
         CHI 4,1
         BNE DENIED
* Terminal, authenticated userid and transaction must be defined.
         L 4,TCTBASE
         LA 5,TCTBASE+4
FINDTERM CLC 8(4,11),0(5)
         BE TERMOK
         LA 5,12(5)
         BCT 4,FINDTERM
         B DENIED
TERMOK   L 4,8(5)
         CHI 4,1
         BNE DENIED
         L 4,SNTBASE
         LA 5,SNTBASE+4
FINDUSER CLC 12(8,11),0(5)
         BE USEROK
         LA 5,20(5)
         BCT 4,FINDUSER
         B DENIED
USEROK   L 4,16(5)
         CHI 4,1
         BNE DENIED
         MVC ROLE(8),8(5)
         L 4,PCTBASE
         LA 5,PCTBASE+4
FINDTRAN CLC 4(4,11),0(5)
         BE TRANOK
         LA 5,24(5)
         BCT 4,FINDTRAN
         B DENIED
TRANOK   L 4,20(5)
         CHI 4,1
         BNE DENIED
         MVC PROGRAM(8),4(5)
         MVC PRIORITY(4),12(5)
         MVC TWASIZE(4),16(5)
         MVC CLASS(8),TRANSCL
         MVC RESNAME(8),SPACES
         MVC RESNAME(4),4(11)
         MVC ACCESS(8),EXECACC
         BAS 7,AUTH
         L 4,PPTBASE
         LA 5,PPTBASE+4
FINDPROG CLC PROGRAM(8),0(5)
         BE PROGOK
         LA 5,24(5)
         BCT 4,FINDPROG
         B DENIED
PROGOK   L 4,16(5)
         CHI 4,1
         BNE DENIED
         MVC MEMBER(8),8(5)
* Acquire shared memory window, scan live slots and reserve a terminal.
         SVC 238
         L 4,0(8)
         C 4,SITBASE+12
         BNL FULL
         LHI 4,8
         LA 5,32(8)
         LHI 13,0
SLOT     L 6,0(5)
         LTR 6,6
         BNZ TAKEN
         LR 13,5
         B ADVANCE
TAKEN    CLC 8(4,5),8(11)
         BE FULL
ADVANCE  LA 5,80(5)
         BCT 4,SLOT
         LTR 13,13
         BZ FULL
         L 4,0(8)
         AHI 4,1
         ST 4,0(8)
         L 4,4(8)
         AHI 4,1
         ST 4,4(8)
         ST 4,0(11)
         MVC 0(20,13),0(11)
         MVC 20(8,13),PROGRAM
         MVC 28(4,13),PRIORITY
         MVC 32(8,13),RUNNING
         MVC 40(4,13),ONE
         MVC 48(4,13),ONE
         ST 4,52(13)
         MVC 56(4,13),8(8)
         MVC 64(8,13),RUNNING
         SVC 239
         MVC 3072(256,9),128(9)
         MVC 3328(256,9),384(9)
         MVC 3584(4,9),28(9)
         B DISPATCH
FULL     SVC 239
         LHI 15,16
         ST 15,20(11)
         SVC 246
* RCT entries are 32 bytes. Access fails closed.
AUTH     L 4,RCTBASE
         LA 5,RCTBASE+4
CHECKACL CLC ROLE(32),0(5)
         BER 7
         LA 5,32(5)
         BCT 4,CHECKACL
DENIED   LHI 15,8
         ST 15,20(11)
         L 4,0(11)
         LTR 4,4
         BNZ CERROR
         SVC 246
ROLE     DS CL8
CLASS    DS CL8
RESNAME  DS CL8
ACCESS   DS CL8
PROGRAM  DS CL8
MEMBER   DS CL8
PRIORITY DS F
TWASIZE  DS F
ONE      DC F'1'
RUNNING  DC CL8'RUNNING'
SPACES   DC CL8' '
TRANSCL  DC CL8'TRANS'
EXECACC  DC CL8'EXEC'
